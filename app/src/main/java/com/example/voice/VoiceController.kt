package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceController"

/**
 * Unified Voice Response Engine (VRE) + SpeechToTextEngine (STTE) + ActiveListeningEngine (ALE)
 * coordinator preserving existing VoiceController APIs while adding:
 * - Official "ASSISTENTE" wake word monitoring (on-device priority)
 * - Real installed pt-BR TTS voice selection & interruption
 * - Optional activation chime via ToneGenerator
 * - Immediate permission revocation handling
 * - Foreground microphone service coordination when explicitly authorized
 */
class VoiceController(
    private val context: Context,
    private val onFinalSpeech: (String) -> Unit,
    private val onSpeechError: (String) -> Unit,
    private val onWakeStateStatusMessage: (String) -> Unit = {}
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var textToSpeech: TextToSpeech? = null
    private var currentSettings: VoiceAssistantSettings = VoiceAssistantSettings()
    private val scheduledRunnables = mutableListOf<Runnable>()

    @Volatile
    private var ttsReady: Boolean = false
    @Volatile
    private var ttsInitialized: Boolean = false
    @Volatile
    private var pendingSpeech: Triple<String, Float, Float>? = null
    @Volatile
    private var lastSpokenText: String = ""

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _ttsUnavailableMessage = MutableStateFlow<String?>(null)
    val ttsUnavailableMessage: StateFlow<String?> = _ttsUnavailableMessage.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _rmsDb = MutableStateFlow(0f)
    val rmsDb: StateFlow<Float> = _rmsDb.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<AvailableVoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<AvailableVoiceOption>> = _availableVoices.asStateFlow()

    private val speechEngine: SpeechToTextEngine = SpeechToTextEngine(
        context = context.applicationContext,
        callbacks = object : SpeechEngineCallbacks {
            override fun onReady(mode: SpeechSessionMode, usingOnDevice: Boolean) {
                if (mode == SpeechSessionMode.COMMAND) {
                    _isListening.value = true
                }
            }

            override fun onRmsChanged(normalizedRms: Float) {
                _rmsDb.value = normalizedRms
            }

            override fun onPartialHypotheses(mode: SpeechSessionMode, hypotheses: List<String>) {
                when (mode) {
                    SpeechSessionMode.COMMAND -> {
                        val first = hypotheses.firstOrNull().orEmpty()
                        if (first.isNotEmpty()) {
                            if (_isSpeaking.value && isLikelyBargeIn(first)) {
                                interruptResponse()
                            }
                            _partialText.value = first
                        }
                    }
                    SpeechSessionMode.WAKE_WORD -> {
                        activeListeningEngine.onPartialWakeHypotheses(hypotheses)
                    }
                }
            }

            override fun onFinalHypotheses(mode: SpeechSessionMode, hypotheses: List<String>) {
                _isListening.value = false
                _rmsDb.value = 0f
                _partialText.value = ""
                when (mode) {
                    SpeechSessionMode.COMMAND -> {
                        val transcript = hypotheses.firstOrNull()?.trim().orEmpty()
                        if (transcript.isNotEmpty()) {
                            activeListeningEngine.onCommandTranscript(transcript)
                        } else {
                            activeListeningEngine.onSpeechError(
                                SpeechSessionMode.COMMAND,
                                "Nada compreensível foi captado.",
                                isRecoverable = true
                            )
                            onSpeechError("Nada compreensível foi captado.")
                        }
                    }
                    SpeechSessionMode.WAKE_WORD -> {
                        activeListeningEngine.onFinalWakeHypotheses(hypotheses)
                    }
                }
            }

            override fun onError(
                mode: SpeechSessionMode,
                errorCode: Int,
                message: String,
                isRecoverable: Boolean
            ) {
                _isListening.value = false
                _rmsDb.value = 0f
                activeListeningEngine.onSpeechError(mode, message, isRecoverable)
                if (mode == SpeechSessionMode.COMMAND && message.isNotBlank()) {
                    onSpeechError(message)
                }
            }

            override fun onPermissionRevoked() {
                _isListening.value = false
                _rmsDb.value = 0f
                WakeWordForegroundService.stop(context.applicationContext)
                activeListeningEngine.onPermissionRevoked()
                onSpeechError("Permissão de microfone revogada. Escuta ativa encerrada.")
            }
        }
    )

    val activeListeningEngine: ActiveListeningEngine = ActiveListeningEngine(
        actions = object : ActiveListeningEngine.ListeningActions {
            override fun hasMicPermission(): Boolean = speechEngine.hasRecordAudioPermission()

            override fun isOnDeviceAvailable(): Boolean = speechEngine.isOnDeviceRecognitionAvailable

            override fun startWakeWordCapture(preferOffline: Boolean): SpeechStartResult {
                return speechEngine.startSession(
                    mode = SpeechSessionMode.WAKE_WORD,
                    preferOffline = preferOffline,
                    allowOnlineFallbackForWake = false
                )
            }

            override fun startCommandCapture(preferOffline: Boolean): SpeechStartResult {
                _partialText.value = ""
                _rmsDb.value = 0f
                val res = speechEngine.startSession(
                    mode = SpeechSessionMode.COMMAND,
                    preferOffline = preferOffline,
                    allowOnlineFallbackForWake = true
                )
                if (res.started) {
                    _isListening.value = true
                }
                return res
            }

            override fun stopCapture() {
                _isListening.value = false
                _rmsDb.value = 0f
                speechEngine.cancel()
            }

            override fun playActivationChime() {
                playChimeInternal()
            }

            override fun stopSpeaking() {
                this@VoiceController.stopSpeaking()
            }

            override fun onCommandReady(commandText: String) {
                onFinalSpeech(commandText)
            }

            override fun onStatusMessage(message: String) {
                onWakeStateStatusMessage(message)
            }

            override fun scheduleDelayed(delayMs: Long, task: () -> Unit) {
                val r = Runnable {
                    scheduledRunnables.removeAll { it == null }
                    task()
                }
                scheduledRunnables.add(r)
                mainHandler.postDelayed(r, delayMs)
            }

            override fun cancelScheduled() {
                for (r in scheduledRunnables) {
                    mainHandler.removeCallbacks(r)
                }
                scheduledRunnables.clear()
            }
        }
    )

    val voiceTelemetry: StateFlow<VoiceAssistantTelemetry> = activeListeningEngine.telemetry

    val isRecognitionAvailable: Boolean
        get() = speechEngine.isStandardRecognitionAvailable || speechEngine.isOnDeviceRecognitionAvailable

    init {
        initTts()
        refreshCapabilityReport()
        WakeWordForegroundService.onStopRequestedByNotification = {
            runOnMain {
                currentSettings = currentSettings.copy(activeListeningEnabled = false)
                activeListeningEngine.disable()
                onWakeStateStatusMessage("Escuta ativa encerrada pela notificação.")
            }
        }
    }

    fun refreshCapabilityReport(): WakeWordCapabilityReport {
        val hasMic = speechEngine.hasRecordAudioPermission()
        val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val report = SpeechToTextEngine.buildCapabilityReport(context, hasMic, hasNotif)
        activeListeningEngine.updateCapabilityReport(report)
        return report
    }

    fun applyVoiceSettings(settings: VoiceAssistantSettings) {
        currentSettings = settings
        refreshCapabilityReport()
        applySelectedVoiceToTts(settings.selectedVoiceName)
        activeListeningEngine.updateSettings(settings)
        if (!settings.activeListeningEnabled || !settings.backgroundListeningAllowed) {
            WakeWordForegroundService.stop(context.applicationContext)
            activeListeningEngine.setForegroundServiceRunning(false)
        }
    }

    fun setActiveListeningEnabled(enabled: Boolean): Boolean {
        refreshCapabilityReport()
        currentSettings = currentSettings.copy(activeListeningEnabled = enabled)
        return if (enabled) {
            val started = activeListeningEngine.enable()
            if (started && currentSettings.backgroundListeningAllowed) {
                val fgsOk = WakeWordForegroundService.start(
                    context.applicationContext,
                    "Aguardando \"ASSISTENTE\""
                )
                activeListeningEngine.setForegroundServiceRunning(fgsOk)
            }
            started
        } else {
            WakeWordForegroundService.stop(context.applicationContext)
            activeListeningEngine.setForegroundServiceRunning(false)
            activeListeningEngine.disable()
            true
        }
    }

    fun updateForegroundNotificationStatus(label: String) {
        if (WakeWordForegroundService.isRunning.value) {
            WakeWordForegroundService.updateStatus(context.applicationContext, label)
        }
    }

    fun onPermissionRevoked() {
        WakeWordForegroundService.stop(context.applicationContext)
        activeListeningEngine.onPermissionRevoked()
    }

    fun onAppForegrounded() {
        refreshCapabilityReport()
        activeListeningEngine.onAppForegrounded()
    }

    fun onAppBackgrounded() {
        if (currentSettings.activeListeningEnabled && currentSettings.backgroundListeningAllowed) {
            val started = WakeWordForegroundService.start(
                context.applicationContext,
                "Aguardando \"ASSISTENTE\""
            )
            activeListeningEngine.setForegroundServiceRunning(started)
            if (!started) {
                activeListeningEngine.onAppBackgrounded()
                onWakeStateStatusMessage(
                    "O Android não permitiu manter o microfone em segundo plano. A escuta será retomada ao abrir o aplicativo."
                )
            }
        } else {
            stopListening(userRequested = false)
            stopSpeaking()
            activeListeningEngine.onAppBackgrounded()
        }
    }

    fun notifyProcessingStarted() {
        activeListeningEngine.onProcessingStarted()
        updateForegroundNotificationStatus("Processando comando…")
    }

    fun notifyResponseFinishedIfNotSpeaking() {
        if (!_isSpeaking.value) {
            activeListeningEngine.onResponseCompleted()
            updateForegroundNotificationStatus("Aguardando \"ASSISTENTE\"")
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun initTts() {
        runCatching {
            textToSpeech = TextToSpeech(context.applicationContext) { status ->
                ttsInitialized = true
                if (status == TextToSpeech.SUCCESS) {
                    val ptBr = Locale.forLanguageTag("pt-BR")
                    val result = textToSpeech?.setLanguage(ptBr)
                    ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                        result != TextToSpeech.LANG_NOT_SUPPORTED
                    if (!ttsReady) {
                        val fallback = textToSpeech?.setLanguage(Locale.forLanguageTag("pt"))
                        ttsReady = fallback != TextToSpeech.LANG_MISSING_DATA &&
                            fallback != TextToSpeech.LANG_NOT_SUPPORTED
                    }
                    if (!ttsReady) {
                        _ttsUnavailableMessage.value =
                            "Síntese de voz em português indisponível neste aparelho. As respostas continuarão em texto."
                    } else {
                        _ttsUnavailableMessage.value = null
                        loadAvailablePortugueseVoices()
                        applySelectedVoiceToTts(currentSettings.selectedVoiceName)
                    }
                    textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                            activeListeningEngine.onResponseStarted()
                            updateForegroundNotificationStatus("Respondendo por voz…")
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                            activeListeningEngine.onResponseCompleted()
                            updateForegroundNotificationStatus("Aguardando \"ASSISTENTE\"")
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                            activeListeningEngine.onResponseCompleted()
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            _isSpeaking.value = false
                            activeListeningEngine.onResponseCompleted()
                        }
                    })
                    Log.d(TAG, "TTS initialized (ready=$ttsReady, voices=${_availableVoices.value.size})")
                    val queued = pendingSpeech
                    pendingSpeech = null
                    if (ttsReady && queued != null) {
                        runOnMain {
                            speakInternal(queued.first, queued.second, queued.third)
                        }
                    }
                } else {
                    ttsReady = false
                    pendingSpeech = null
                    _ttsUnavailableMessage.value =
                        "Motor de voz indisponível neste dispositivo. As respostas continuarão em texto."
                    Log.w(TAG, "TTS init failed with status $status")
                }
            }
        }.onFailure { e ->
            ttsInitialized = true
            ttsReady = false
            pendingSpeech = null
            _ttsUnavailableMessage.value =
                "Motor de voz indisponível neste dispositivo. As respostas continuarão em texto."
            Log.e(TAG, "Failed to construct TextToSpeech", e)
        }
    }

    private fun loadAvailablePortugueseVoices() {
        runCatching {
            val allVoices = textToSpeech?.voices.orEmpty()
            val ptVoices = allVoices
                .filter { v ->
                    val lang = v.locale?.language?.lowercase(Locale.ROOT).orEmpty()
                    lang == "pt"
                }
                .sortedWith(
                    compareByDescending<android.speech.tts.Voice> {
                        it.locale?.country.equals("BR", ignoreCase = true)
                    }.thenBy { it.isNetworkConnectionRequired }
                        .thenBy { it.name }
                )
                .mapIndexed { idx, voice ->
                    val region = voice.locale?.country?.takeIf { it.isNotBlank() } ?: "PT"
                    val modeLabel = if (voice.isNetworkConnectionRequired) "online" else "local"
                    AvailableVoiceOption(
                        name = voice.name,
                        displayLabel = "Voz ${idx + 1} (pt-$region • $modeLabel)",
                        localeTag = voice.locale?.toLanguageTag().orEmpty(),
                        requiresNetwork = voice.isNetworkConnectionRequired
                    )
                }
            _availableVoices.value = ptVoices
        }.onFailure { e ->
            Log.w(TAG, "Unable to query TTS voices", e)
        }
    }

    private fun applySelectedVoiceToTts(voiceName: String?) {
        if (!ttsReady || voiceName.isNullOrBlank()) return
        runCatching {
            val match = textToSpeech?.voices?.firstOrNull { it.name == voiceName }
            if (match != null) {
                textToSpeech?.voice = match
            }
        }.onFailure { e ->
            Log.w(TAG, "Unable to apply selected voice $voiceName", e)
        }
    }

    private fun playChimeInternal() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 110)
            mainHandler.postDelayed({
                runCatching { tone.release() }
            }, 180L)
        }.onFailure { e ->
            Log.d(TAG, "Activation chime skipped: ${e.localizedMessage}")
        }
    }

    fun startListening(): Boolean {
        if (!isRecognitionAvailable) {
            return false
        }
        stopSpeaking()
        _partialText.value = ""
        _rmsDb.value = 0f
        activeListeningEngine.triggerManualListen()
        return _isListening.value
    }

    fun stopListening(userRequested: Boolean = false) {
        if (!_isListening.value) {
            if (!userRequested) speechEngine.cancel()
            return
        }
        _isListening.value = false
        _rmsDb.value = 0f
        _partialText.value = ""
        if (userRequested) {
            speechEngine.stopGracefully()
        } else {
            speechEngine.cancel()
        }
    }

    fun speak(text: String, pitch: Float, rate: Float) {
        val cleanText = sanitizeForSpeech(text)
        if (cleanText.isEmpty()) {
            activeListeningEngine.onResponseCompleted()
            return
        }

        if (!ttsInitialized) {
            pendingSpeech = Triple(cleanText, pitch, rate)
            _isSpeaking.value = true
            activeListeningEngine.onResponseStarted()
            Log.d(TAG, "TTS initializing; queued speech (${cleanText.length} chars)")
            return
        }
        if (!ttsReady) {
            _isSpeaking.value = false
            activeListeningEngine.onResponseCompleted()
            val msg = _ttsUnavailableMessage.value
                ?: "Síntese de voz em português indisponível neste aparelho."
            Log.w(TAG, "TTS not ready: $msg")
            return
        }
        runOnMain {
            speakInternal(cleanText, pitch, rate)
        }
    }

    private fun speakInternal(cleanText: String, pitch: Float, rate: Float) {
        runCatching {
            textToSpeech?.setPitch(pitch.coerceIn(0.55f, 1.35f))
            textToSpeech?.setSpeechRate(rate.coerceIn(0.65f, 1.45f))
            val utteranceId = UUID.randomUUID().toString()
            lastSpokenText = cleanText
            _isSpeaking.value = true
            activeListeningEngine.onResponseStarted()
            val speakResult = textToSpeech?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (speakResult == TextToSpeech.ERROR) {
                _isSpeaking.value = false
                activeListeningEngine.onResponseCompleted()
            }
        }.onFailure { e ->
            Log.e(TAG, "TTS speak failed", e)
            _isSpeaking.value = false
            activeListeningEngine.onResponseCompleted()
        }
    }

    fun stopSpeaking() {
        pendingSpeech = null
        if (!_isSpeaking.value) return
        runCatching { textToSpeech?.stop() }
        _isSpeaking.value = false
    }

    fun isLikelyBargeIn(transcript: String): Boolean =
        VoiceBargeInMonitor.isLikelyUserBargeIn(
            transcript = transcript,
            lastSpokenAssistantText = lastSpokenText,
            sensitivity = currentSettings.sensitivity
        )

    fun interruptResponse() {
        activeListeningEngine.onInterruptResponse()
    }

    fun buildFallbackRecognizerIntent(): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, currentSettings.preferOfflineRecognition)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale com o ASSISTENTE…")
        }
    }

    fun release() {
        WakeWordForegroundService.onStopRequestedByNotification = null
        WakeWordForegroundService.stop(context.applicationContext)
        activeListeningEngine.disable()
        speechEngine.release()
        runCatching {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        }
        textToSpeech = null
        _isListening.value = false
        _isSpeaking.value = false
    }

    companion object {
        internal fun sanitizeForSpeech(raw: String): String {
            return raw
                .replace(Regex("\\[REA[CÇ][AÃ]O\\s*:\\s*[A-Z_]+\\s*\\]\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\[AJUSTE_UI\\s*:\\s*[^\\]]+\\]\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\[MANUTENCAO\\s*:\\s*[A-Z_]+\\s*\\]\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\[SKILL[^\\]]*]\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\bSK-[A-Z0-9_-]+\\b\\s*[•\\-:—]?\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("[*_`#~]+"), "")
                .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
