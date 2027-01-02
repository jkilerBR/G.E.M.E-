package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceController"

class VoiceController(
    private val context: Context,
    private val onFinalSpeech: (String) -> Unit,
    private val onSpeechError: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    @Volatile
    private var ttsReady: Boolean = false
    @Volatile
    private var ttsInitialized: Boolean = false
    @Volatile
    private var pendingSpeech: Triple<String, Float, Float>? = null
    private var suppressErrorCallback: Boolean = false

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

    val isRecognitionAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    init {
        initTts()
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
                    }
                    textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            _isSpeaking.value = false
                        }
                    })
                    Log.d(TAG, "TTS initialized (ready=$ttsReady)")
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

    private fun destroyRecognizerOnly() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    fun startListening(): Boolean {
        if (!isRecognitionAvailable) {
            return false
        }
        stopSpeaking()
        _partialText.value = ""
        _rmsDb.value = 0f
        suppressErrorCallback = false

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }

        return try {
            runOnMain {
                // Always start from a clean SpeechRecognizer instance to avoid ERROR_CLIENT (5).
                destroyRecognizerOnly()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                recognizer.setRecognitionListener(createListener())
                speechRecognizer = recognizer
                recognizer.startListening(intent)
                _isListening.value = true
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "startListening failed", e)
            _isListening.value = false
            destroyRecognizerOnly()
            onSpeechError("Não foi possível iniciar o microfone neste dispositivo.")
            false
        }
    }

    fun stopListening(userRequested: Boolean = false) {
        if (!_isListening.value && speechRecognizer == null) {
            return
        }
        suppressErrorCallback = !userRequested
        _isListening.value = false
        _rmsDb.value = 0f
        _partialText.value = ""
        runOnMain {
            runCatching {
                if (userRequested) {
                    speechRecognizer?.stopListening()
                } else {
                    destroyRecognizerOnly()
                }
            }
        }
    }

    fun speak(text: String, pitch: Float, rate: Float) {
        val cleanText = sanitizeForSpeech(text)
        if (cleanText.isEmpty()) return

        if (!ttsInitialized) {
            pendingSpeech = Triple(cleanText, pitch, rate)
            _isSpeaking.value = true
            Log.d(TAG, "TTS initializing; queued speech (${cleanText.length} chars)")
            return
        }
        if (!ttsReady) {
            _isSpeaking.value = false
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
            _isSpeaking.value = true
            val speakResult = textToSpeech?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (speakResult == TextToSpeech.ERROR) {
                _isSpeaking.value = false
            }
        }.onFailure { e ->
            Log.e(TAG, "TTS speak failed", e)
            _isSpeaking.value = false
        }
    }

    fun stopSpeaking() {
        pendingSpeech = null
        if (!_isSpeaking.value) return
        runCatching { textToSpeech?.stop() }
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

    fun buildFallbackRecognizerIntent(): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale com o ASSISTENTE…")
        }
    }

    fun release() {
        suppressErrorCallback = true
        runOnMain {
            destroyRecognizerOnly()
        }
        runCatching {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        }
        textToSpeech = null
        _isListening.value = false
        _isSpeaking.value = false
    }

    private fun createListener(): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _isListening.value = true
        }

        override fun onBeginningOfSpeech() {
            _isListening.value = true
        }

        override fun onRmsChanged(rmsdB: Float) {
            _rmsDb.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _isListening.value = false
            _rmsDb.value = 0f
        }

        override fun onError(error: Int) {
            val wasListening = _isListening.value
            val shouldSuppress = suppressErrorCallback
            suppressErrorCallback = false
            _isListening.value = false
            _rmsDb.value = 0f

            if (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                runOnMain { destroyRecognizerOnly() }
            }

            if (shouldSuppress || (!wasListening && error == SpeechRecognizer.ERROR_CLIENT)) {
                Log.d(TAG, "Ignoring benign/cancelled speech error: $error")
                return
            }

            val msg = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Falha ao capturar o áudio do microfone."
                SpeechRecognizer.ERROR_CLIENT ->
                    "Microfone de voz reiniciado. Toque no microfone ou digite seu comando."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permissão de microfone negada."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "Sem rede para transcrever sua voz."
                SpeechRecognizer.ERROR_NO_MATCH -> "Não entendi o que você murmurou. Tente de novo."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Silêncio detectado. Quando quiser falar, toque no núcleo."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Reconhecedor ocupado. Tente novamente em instantes."
                SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
                    "Serviço de voz do Android indisponível no momento."
                SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "Muitas tentativas seguidas. Aguarde um segundo."
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                    "Pacote de voz em português indisponível neste aparelho."
                else -> "Não foi possível usar o microfone agora. Tente digitar seu comando."
            }
            onSpeechError(msg)
        }

        override fun onResults(results: Bundle?) {
            suppressErrorCallback = false
            _isListening.value = false
            _rmsDb.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val transcript = matches?.firstOrNull()?.trim().orEmpty()
            _partialText.value = ""
            if (transcript.isNotEmpty()) {
                onFinalSpeech(transcript)
            } else {
                onSpeechError("Nada compreensível foi captado.")
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                _partialText.value = partial
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
