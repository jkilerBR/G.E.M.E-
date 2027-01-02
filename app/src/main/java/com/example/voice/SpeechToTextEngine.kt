package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat

private const val TAG = "SpeechToTextEngine"

enum class SpeechSessionMode {
    WAKE_WORD,
    COMMAND
}

data class SpeechStartResult(
    val started: Boolean,
    val usingOnDevice: Boolean,
    val blockedReason: String? = null
)

interface SpeechEngineCallbacks {
    fun onReady(mode: SpeechSessionMode, usingOnDevice: Boolean)
    fun onRmsChanged(normalizedRms: Float)
    fun onPartialHypotheses(mode: SpeechSessionMode, hypotheses: List<String>)
    fun onFinalHypotheses(mode: SpeechSessionMode, hypotheses: List<String>)
    fun onError(mode: SpeechSessionMode, errorCode: Int, message: String, isRecoverable: Boolean)
    fun onPermissionRevoked()
}

/**
 * Speech-to-Text Engine (STTE) for Portuguese (pt-BR).
 *
 * Prioritizes Android's on-device recognizer (API 31+) via createOnDeviceSpeechRecognizer()
 * so wake word monitoring does NOT stream ambient audio to external servers.
 * Enforces explicit RECORD_AUDIO permission verification before every session and a hard
 * maximum capture timeout so the microphone never stays open indefinitely.
 */
class SpeechToTextEngine(
    private val context: Context,
    private val callbacks: SpeechEngineCallbacks
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var activeMode: SpeechSessionMode? = null
    private var activeUsingOnDevice: Boolean = false
    private var suppressBenignErrors: Boolean = false
    private var watchdogRunnable: Runnable? = null

    val isStandardRecognitionAvailable: Boolean
        get() = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)

    val isOnDeviceRecognitionAvailable: Boolean
        get() = isOnDeviceAvailable(context)

    fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun startSession(
        mode: SpeechSessionMode,
        preferOffline: Boolean,
        allowOnlineFallbackForWake: Boolean = false
    ): SpeechStartResult {
        if (!hasRecordAudioPermission()) {
            callbacks.onPermissionRevoked()
            return SpeechStartResult(
                started = false,
                usingOnDevice = false,
                blockedReason = "Permissão de microfone negada ou revogada."
            )
        }

        val onDeviceReady = isOnDeviceRecognitionAvailable
        val standardReady = isStandardRecognitionAvailable

        // Strict privacy rule: never loop online SpeechRecognizer continuously for wake word
        // unless the user explicitly allowed it (we keep continuous wake strictly on-device when offline is preferred).
        val useOnDevice = when {
            preferOffline && onDeviceReady -> true
            mode == SpeechSessionMode.WAKE_WORD && !onDeviceReady && !allowOnlineFallbackForWake -> {
                return SpeechStartResult(
                    started = false,
                    usingOnDevice = false,
                    blockedReason = "Reconhecimento de voz offline indisponível neste dispositivo. Para não enviar áudio contínuo à nuvem, use o botão de microfone ou instale o pacote de voz offline (pt-BR) do Android."
                )
            }
            !onDeviceReady && !standardReady -> {
                return SpeechStartResult(
                    started = false,
                    usingOnDevice = false,
                    blockedReason = "Nenhum serviço de reconhecimento de voz está disponível neste aparelho."
                )
            }
            else -> onDeviceReady && preferOffline
        }

        val intent = buildIntent(mode = mode, preferOffline = preferOffline || useOnDevice)
        val maxDurationMs = if (mode == SpeechSessionMode.COMMAND) {
            MAX_COMMAND_CAPTURE_MS
        } else {
            MAX_WAKE_WINDOW_MS
        }

        suppressBenignErrors = false
        activeMode = mode
        activeUsingOnDevice = useOnDevice

        return try {
            runOnMain {
                destroyInternal()
                val instance = if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                }
                instance.setRecognitionListener(createListener(mode))
                recognizer = instance
                activeMode = mode
                activeUsingOnDevice = useOnDevice
                scheduleWatchdog(mode, maxDurationMs)
                instance.startListening(intent)
            }
            SpeechStartResult(started = true, usingOnDevice = useOnDevice)
        } catch (e: SecurityException) {
            Log.w(TAG, "RECORD_AUDIO revoked while starting SpeechRecognizer", e)
            cancel()
            callbacks.onPermissionRevoked()
            SpeechStartResult(
                started = false,
                usingOnDevice = false,
                blockedReason = "Permissão de microfone revogada."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start speech recognizer ($mode, onDevice=$useOnDevice)", e)
            cancel()
            callbacks.onError(
                mode = mode,
                errorCode = SpeechRecognizer.ERROR_CLIENT,
                message = "Não foi possível iniciar o reconhecimento de voz neste aparelho.",
                isRecoverable = false
            )
            SpeechStartResult(
                started = false,
                usingOnDevice = false,
                blockedReason = "Falha ao iniciar o reconhecedor de voz."
            )
        }
    }

    fun stopGracefully() {
        clearWatchdog()
        runOnMain {
            runCatching { recognizer?.stopListening() }
        }
    }

    fun cancel() {
        clearWatchdog()
        suppressBenignErrors = true
        activeMode = null
        activeUsingOnDevice = false
        runOnMain {
            destroyInternal()
        }
    }

    fun release() {
        cancel()
    }

    private fun destroyInternal() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun scheduleWatchdog(mode: SpeechSessionMode, durationMs: Long) {
        clearWatchdog()
        val runnable = Runnable {
            if (activeMode == mode) {
                Log.d(TAG, "Watchdog ended $mode session after ${durationMs}ms")
                if (mode == SpeechSessionMode.COMMAND) {
                    stopGracefully()
                    callbacks.onError(
                        mode = mode,
                        errorCode = SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                        message = "Tempo limite de captura atingido.",
                        isRecoverable = true
                    )
                } else {
                    // Restartable quiet window rotation prevents stuck sessions and saves power.
                    suppressBenignErrors = true
                    destroyInternal()
                    activeMode = null
                    callbacks.onError(
                        mode = mode,
                        errorCode = SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                        message = "",
                        isRecoverable = true
                    )
                }
            }
        }
        watchdogRunnable = runnable
        mainHandler.postDelayed(runnable, durationMs)
    }

    private fun clearWatchdog() {
        watchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        watchdogRunnable = null
    }

    private fun buildIntent(mode: SpeechSessionMode, preferOffline: Boolean): Intent {
        val silenceCompleteMs = if (mode == SpeechSessionMode.COMMAND) 1_500L else 950L
        val possiblyCompleteMs = if (mode == SpeechSessionMode.COMMAND) 1_150L else 700L
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silenceCompleteMs)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, possiblyCompleteMs)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 500L)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
    }

    private fun createListener(mode: SpeechSessionMode): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            callbacks.onReady(mode, activeUsingOnDevice)
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            callbacks.onRmsChanged(normalized)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            callbacks.onRmsChanged(0f)
        }

        override fun onError(error: Int) {
            clearWatchdog()
            val shouldSuppress = suppressBenignErrors
            suppressBenignErrors = false
            activeMode = null
            callbacks.onRmsChanged(0f)

            if (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                runOnMain { destroyInternal() }
            }

            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                callbacks.onPermissionRevoked()
                return
            }

            if (shouldSuppress) {
                return
            }

            val isRecoverable = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> true
                else -> false
            }

            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Falha ao capturar áudio do microfone."
                SpeechRecognizer.ERROR_CLIENT -> "Reconhecedor de voz reiniciado."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permissão de microfone negada."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "Sem rede para transcrever voz online."
                SpeechRecognizer.ERROR_NO_MATCH -> "Não foi possível entender a fala."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Silêncio detectado."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Reconhecedor ocupado. Tentando novamente."
                SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
                    "Serviço de voz indisponível no momento."
                SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "Muitas tentativas seguidas. Aguardando."
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                    "Pacote de voz pt-BR offline indisponível neste aparelho."
                else -> "Erro no reconhecimento de voz (código $error)."
            }
            callbacks.onError(mode, error, message, isRecoverable)
        }

        override fun onResults(results: Bundle?) {
            clearWatchdog()
            suppressBenignErrors = false
            activeMode = null
            callbacks.onRmsChanged(0f)
            val hypotheses = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()
            callbacks.onFinalHypotheses(mode, hypotheses)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val hypotheses = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()
            if (hypotheses.isNotEmpty()) {
                callbacks.onPartialHypotheses(mode, hypotheses)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        const val MAX_COMMAND_CAPTURE_MS = 15_000L
        const val MAX_WAKE_WINDOW_MS = 18_000L

        fun isOnDeviceAvailable(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(context.applicationContext)
                }.getOrDefault(false)
            } else {
                false
            }
        }

        fun buildCapabilityReport(
            context: Context,
            hasMicPermission: Boolean,
            hasNotificationPermission: Boolean
        ): WakeWordCapabilityReport {
            val onDevice = isOnDeviceAvailable(context)
            val standard = runCatching {
                SpeechRecognizer.isRecognitionAvailable(context.applicationContext)
            }.getOrDefault(false)
            val note = when {
                !hasMicPermission ->
                    "Permissão de microfone necessária para ativar a escuta por voz."
                onDevice ->
                    "Reconhecimento local (pt-BR) disponível via Android on-device. A palavra \"ASSISTENTE\" é verificada localmente sem enviar áudio contínuo à nuvem. Nota: detecção em chip DSP com tela apagada é restrita pelo Android a assistentes de sistema."
                standard ->
                    "Reconhecedor on-device não detectado neste aparelho. Por privacidade, a escuta contínua não envia áudio ambiental para servidores externos; use o toque no núcleo para comandos de voz ou baixe o pacote offline de fala (pt-BR) nas configurações do Android."
                else ->
                    "Nenhum serviço de reconhecimento de voz instalado neste dispositivo."
            }
            return WakeWordCapabilityReport(
                onDeviceRecognizerAvailable = onDevice,
                standardRecognizerAvailable = standard,
                hasMicPermission = hasMicPermission,
                hasNotificationPermission = hasNotificationPermission,
                supportsForegroundMicService = true,
                hardwareDspHotwordAvailable = false,
                summaryNote = note
            )
        }
    }
}
