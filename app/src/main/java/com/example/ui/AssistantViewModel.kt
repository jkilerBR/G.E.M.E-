package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.graphics.Bitmap
import com.example.BuildConfig
import com.example.ai.DarkAiRepository
import com.example.ai.FreeImageRateLimitException
import com.example.ai.FreeImageRepository
import com.example.cloud.AppUpdateUiState
import com.example.cloud.CloudAccountState
import com.example.cloud.CloudSyncRepository
import com.example.cloud.GitHubUpdateChecker
import com.example.cloud.GoogleAuthManager
import com.example.cloud.GoogleSignInCancelledException
import com.example.data.AppDatabase
import com.example.data.CommandRecordEntity
import com.example.data.PersonaPreferences
import com.example.model.AssistantStatus
import com.example.model.ChatEntry
import com.example.model.DeviceTelemetry
import com.example.model.ImageAspectOption
import com.example.model.ImageGenEngine
import com.example.model.InputModality
import com.example.model.PersonaArchetype
import com.example.model.PersonaSettings
import com.example.model.SarcasmLevel
import com.example.model.SkillDefinition
import com.example.skills.GemeSkillsEngine
import com.example.voice.VoiceController
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "AssistantViewModel"

data class CoreUiState(
    val status: AssistantStatus = AssistantStatus.IDLE,
    val inputText: String = "",
    val partialTranscript: String = "",
    val rmsDb: Float = 0f,
    val latestExchange: ChatEntry? = null,
    val bannerMessage: String? = null,
    val recognitionAvailable: Boolean = true,
    val telemetry: DeviceTelemetry = DeviceTelemetry(
        batteryPercent = -1,
        isCharging = false,
        formattedTime = "--:--",
        formattedDate = "",
        torchEnabled = false,
        torchAvailable = false
    )
)

data class GeneratedImageItem(
    val id: Long,
    val prompt: String,
    val aspect: ImageAspectOption,
    val bitmap: Bitmap,
    val elapsedMs: Long,
    val modelUsed: String
)

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data class Loading(
        val prompt: String,
        val startedAtMs: Long,
        val engine: ImageGenEngine = ImageGenEngine.FREE_POLLINATIONS
    ) : ImageGenUiState
    data class Success(val item: GeneratedImageItem) : ImageGenUiState
    data class Error(val message: String, val prompt: String) : ImageGenUiState
}

data class ImageStudioState(
    val prompt: String = "",
    val aspect: ImageAspectOption = ImageAspectOption.SQUARE,
    val engine: ImageGenEngine = ImageGenEngine.FREE_POLLINATIONS,
    val referenceBitmap: Bitmap? = null,
    val uiState: ImageGenUiState = ImageGenUiState.Idle,
    val recentImages: List<GeneratedImageItem> = emptyList()
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val aiRepository = DarkAiRepository()
    private val freeImageRepository = FreeImageRepository()
    private val skillsEngine = GemeSkillsEngine(application)
    private val dao = AppDatabase.getInstance(application).commandRecordDao()
    private val personaPreferences = PersonaPreferences(application)
    private val authManager = GoogleAuthManager(application)
    private val cloudSync = CloudSyncRepository(application)
    private val updateChecker = GitHubUpdateChecker()

    val cloudAccount: StateFlow<CloudAccountState> = authManager.accountState

    private val _updateState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

    private val _isSyncingCloud = MutableStateFlow(false)
    val isSyncingCloud: StateFlow<Boolean> = _isSyncingCloud.asStateFlow()

    private val _cloudStatusMessage = MutableStateFlow<String?>(null)
    val cloudStatusMessage: StateFlow<String?> = _cloudStatusMessage.asStateFlow()

    private var cloudCommandsJob: Job? = null
    private var cloudPersonaJob: Job? = null

    private val voiceController: VoiceController = VoiceController(
        context = application,
        onFinalSpeech = { transcript ->
            sendCommand(transcript, InputModality.VOICE)
        },
        onSpeechError = { errorMessage ->
            _coreState.update {
                val keepThinking = activeGenerationJob?.isActive == true
                it.copy(
                    status = if (keepThinking) AssistantStatus.THINKING else AssistantStatus.IDLE,
                    bannerMessage = errorMessage
                )
            }
        }
    )

    private val _coreState = MutableStateFlow(
        CoreUiState(
            recognitionAvailable = android.speech.SpeechRecognizer.isRecognitionAvailable(application),
            telemetry = skillsEngine.readTelemetry()
        )
    )
    val coreState: StateFlow<CoreUiState> = _coreState.asStateFlow()

    private val _imageStudioState = MutableStateFlow(ImageStudioState())
    val imageStudioState: StateFlow<ImageStudioState> = _imageStudioState.asStateFlow()

    private val _pendingImageNavigation = MutableStateFlow(false)
    val pendingImageNavigation: StateFlow<Boolean> = _pendingImageNavigation.asStateFlow()

    private var activeImageJob: Job? = null

    val personaSettings: StateFlow<PersonaSettings> = personaPreferences.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = PersonaSettings()
        )

    val historyEntries: StateFlow<List<ChatEntry>> = dao.observeAll()
        .map { rows ->
            rows.map { row ->
                ChatEntry(
                    id = row.id,
                    userText = row.userText,
                    aiText = row.aiText,
                    timestampMs = row.timestampMs,
                    modality = InputModality.entries.find { it.name == row.modality } ?: InputModality.TEXT,
                    skillCode = null,
                    skillLabel = row.skillLabel
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val skillCatalog: List<SkillDefinition> = skillsEngine.catalog

    private val conversationHistory = mutableListOf<Content>()
    private var activeGenerationJob: Job? = null
    private var lastUserCommand: String? = null

    init {
        viewModelScope.launch {
            combine(
                voiceController.isListening,
                voiceController.isSpeaking,
                voiceController.partialText,
                voiceController.rmsDb
            ) { listening, speaking, partial, rms ->
                VoiceSnapshot(listening, speaking, partial, rms)
            }.collect { snap ->
                _coreState.update { current ->
                    val nextStatus = when {
                        snap.listening -> AssistantStatus.LISTENING
                        activeGenerationJob?.isActive == true -> AssistantStatus.THINKING
                        snap.speaking -> AssistantStatus.SPEAKING
                        current.status == AssistantStatus.ERROR -> AssistantStatus.ERROR
                        else -> AssistantStatus.IDLE
                    }
                    current.copy(
                        status = nextStatus,
                        partialTranscript = snap.partial,
                        rmsDb = snap.rms
                    )
                }
            }
        }
        viewModelScope.launch {
            voiceController.ttsUnavailableMessage.collect { msg ->
                if (!msg.isNullOrBlank()) {
                    _coreState.update { it.copy(bannerMessage = msg) }
                }
            }
        }
        val existingAccount = authManager.refreshAccountState()
        if (existingAccount.isSignedIn && !existingAccount.uid.isNullOrBlank()) {
            startCloudListeners(existingAccount.uid)
        }
    }

    private fun startCloudListeners(userId: String) {
        stopCloudListeners()
        cloudCommandsJob = viewModelScope.launch {
            cloudSync.observeCommands(userId).collect { cloudRecords ->
                for (record in cloudRecords) {
                    val exists = dao.countByTimestampAndUserText(record.timestampMs, record.userText)
                    if (exists == 0) {
                        dao.insert(record)
                    }
                }
            }
        }
        cloudPersonaJob = viewModelScope.launch {
            cloudSync.observePersona(userId).collect { remoteSettings ->
                if (remoteSettings != null) {
                    personaPreferences.applySettings(remoteSettings)
                }
            }
        }
    }

    private fun stopCloudListeners() {
        cloudCommandsJob?.cancel()
        cloudCommandsJob = null
        cloudPersonaJob?.cancel()
        cloudPersonaJob = null
    }

    fun linkGoogleAccount(activityContext: Context, onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            val result = authManager.signInWithGoogle(activityContext)
            result.onSuccess { state ->
                val uid = state.uid
                if (!uid.isNullOrBlank()) {
                    startCloudListeners(uid)
                    syncCloudNowInternal(onFeedback = { onFeedback("Conta Google vinculada. $it") })
                }
            }.onFailure { err ->
                if (err is GoogleSignInCancelledException) {
                    return@onFailure
                }
                val msg = err.localizedMessage ?: "Falha ao vincular conta Google."
                _cloudStatusMessage.value = msg
                onFeedback(msg)
            }
        }
    }

    fun syncCloudNow(onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch {
            syncCloudNowInternal(onFeedback)
        }
    }

    private suspend fun syncCloudNowInternal(onFeedback: (String) -> Unit) {
        val account = authManager.refreshAccountState()
        if (!account.isSignedIn) {
            onFeedback("Vincule uma conta Google para sincronizar na nuvem.")
            return
        }
        _isSyncingCloud.value = true
        try {
            val localRecords = dao.getAllOnce()
            val pushRes = cloudSync.pushLocalRecords(localRecords)
            val personaRes = cloudSync.savePersona(personaSettings.value)
            val msg = if (pushRes.isSuccess && personaRes.isSuccess) {
                val count = pushRes.getOrDefault(0)
                "Sincronizado ($count registros e persona salvos)."
            } else {
                "Sincronização parcial. Tente novamente com internet estável."
            }
            _cloudStatusMessage.value = msg
            onFeedback(msg)
        } finally {
            _isSyncingCloud.value = false
        }
    }

    fun unlinkGoogleAccount(onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            authManager.signOut(
                beforeFirebaseSignOut = {
                    stopCloudListeners()
                }
            )
            _cloudStatusMessage.value = null
            onFeedback("Conta Google desvinculada. O app continua funcionando localmente.")
        }
    }

    fun updateInputText(text: String) {
        _coreState.update { it.copy(inputText = text) }
    }

    fun clearBanner() {
        _coreState.update { it.copy(bannerMessage = null) }
    }

    fun dismissLatestExchange() {
        if (activeGenerationJob?.isActive == true) {
            activeGenerationJob?.cancel()
        }
        voiceController.stopSpeaking()
        _coreState.update { it.copy(latestExchange = null, status = AssistantStatus.IDLE) }
    }

    fun refreshTelemetry() {
        _coreState.update { it.copy(telemetry = skillsEngine.readTelemetry()) }
    }

    fun startVoiceListening(): Boolean {
        val started = voiceController.startListening()
        if (started) {
            _coreState.update { it.copy(bannerMessage = null, status = AssistantStatus.LISTENING) }
        }
        return started
    }

    fun stopVoiceOrSpeech() {
        voiceController.stopListening(userRequested = true)
        voiceController.stopSpeaking()
        if (activeGenerationJob?.isActive == true) {
            activeGenerationJob?.cancel()
        }
        _coreState.update { it.copy(status = AssistantStatus.IDLE, partialTranscript = "") }
    }

    fun onAppBackgrounded() {
        voiceController.stopListening(userRequested = false)
        voiceController.stopSpeaking()
        _coreState.update { current ->
            val nextStatus = if (activeGenerationJob?.isActive == true) {
                AssistantStatus.THINKING
            } else if (current.status == AssistantStatus.LISTENING || current.status == AssistantStatus.SPEAKING) {
                AssistantStatus.IDLE
            } else {
                current.status
            }
            current.copy(status = nextStatus, partialTranscript = "")
        }
    }

    fun buildFallbackRecognizerIntent(): Intent = voiceController.buildFallbackRecognizerIntent()

    fun toggleTorchDirect() {
        val result = skillsEngine.toggleTorch()
        refreshTelemetry()
        _coreState.update {
            it.copy(bannerMessage = "${result.title}: ${result.detail}")
        }
    }

    fun openGoogleAssistantDirect() {
        val result = skillsEngine.openGoogleAssistant()
        _coreState.update {
            it.copy(bannerMessage = result.detail)
        }
    }

    fun executeSkillFromCatalog(skill: SkillDefinition) {
        when (skill.id) {
            "torch_toggle" -> sendCommand(
                if (coreState.value.telemetry.torchEnabled) "Desligar lanterna" else "Ligar lanterna",
                InputModality.SKILL_TAP
            )
            "google_assistant" -> sendCommand("Abrir Google Assistente", InputModality.SKILL_TAP)
            "generate_image" -> {
                _pendingImageNavigation.value = true
                updateImagePrompt("Um castelo gótico futurista iluminado por néon roxo e névoa obsidiana")
            }
            else -> sendCommand(skill.exampleCommand, InputModality.SKILL_TAP)
        }
    }

    fun consumeImageNavigation() {
        _pendingImageNavigation.value = false
    }

    fun updateImagePrompt(prompt: String) {
        _imageStudioState.update { it.copy(prompt = prompt) }
    }

    fun selectImageAspect(aspect: ImageAspectOption) {
        _imageStudioState.update { it.copy(aspect = aspect) }
    }

    fun selectImageEngine(engine: ImageGenEngine) {
        _imageStudioState.update { state ->
            state.copy(
                engine = engine,
                referenceBitmap = if (engine == ImageGenEngine.FREE_POLLINATIONS) null else state.referenceBitmap
            )
        }
    }

    fun setReferenceImage(bitmap: Bitmap?) {
        _imageStudioState.update { it.copy(referenceBitmap = bitmap) }
    }

    fun selectRecentImage(item: GeneratedImageItem) {
        _imageStudioState.update { it.copy(uiState = ImageGenUiState.Success(item), prompt = item.prompt, aspect = item.aspect) }
    }

    fun generateImageWithNanoBanana(customPrompt: String? = null) {
        val current = _imageStudioState.value
        val prompt = (customPrompt ?: current.prompt).trim()
        if (prompt.isEmpty()) return

        val engine = current.engine
        activeImageJob?.cancel()
        val startedAt = System.currentTimeMillis()
        _imageStudioState.update {
            it.copy(
                prompt = prompt,
                uiState = ImageGenUiState.Loading(
                    prompt = prompt,
                    startedAtMs = startedAt,
                    engine = engine
                )
            )
        }

        activeImageJob = viewModelScope.launch {
            try {
                val result = when (engine) {
                    ImageGenEngine.FREE_POLLINATIONS -> freeImageRepository.generateImage(
                        prompt = prompt,
                        aspect = current.aspect
                    )
                    ImageGenEngine.NANO_BANANA -> aiRepository.generateImage(
                        prompt = prompt,
                        aspect = current.aspect,
                        referenceBitmap = current.referenceBitmap
                    )
                }
                val item = GeneratedImageItem(
                    id = System.currentTimeMillis(),
                    prompt = prompt,
                    aspect = current.aspect,
                    bitmap = result.bitmap,
                    elapsedMs = result.elapsedMs,
                    modelUsed = result.modelUsed
                )
                _imageStudioState.update { state ->
                    val updatedRecent = (listOf(item) + state.recentImages).take(8)
                    state.copy(
                        uiState = ImageGenUiState.Success(item),
                        recentImages = updatedRecent
                    )
                }
            } catch (e: FreeImageRateLimitException) {
                Log.w(TAG, "Free image generator rate limited", e)
                _imageStudioState.update {
                    it.copy(
                        uiState = ImageGenUiState.Error(
                            message = e.message ?: "Limite gratuito temporário atingido. Aguarde alguns segundos e tente novamente.",
                            prompt = prompt
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                val engineLabel = if (engine == ImageGenEngine.FREE_POLLINATIONS) {
                    "o gerador gratuito"
                } else {
                    "o Gemini Nano Banana"
                }
                _imageStudioState.update {
                    it.copy(
                        uiState = ImageGenUiState.Error(
                            message = "Tempo esgotado ao gerar a imagem com $engineLabel. Tente novamente.",
                            prompt = prompt
                        )
                    )
                }
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "Image generation quota exceeded", e)
                val projectId = runCatching {
                    com.google.firebase.FirebaseApp.getInstance().options.projectId
                }.getOrNull()?.takeIf { it.isNotBlank() }
                val projectLabel = projectId?.let { " ($it)" }.orEmpty()
                val detail = e.localizedMessage?.trim()?.takeIf { it.isNotBlank() }
                val message = buildString {
                    append("A geração de imagens (gemini-nano-banana-2.1) não possui cota no plano gratuito (Spark) do Firebase, por isso falha mesmo na primeira tentativa. Ative o plano Blaze no projeto Firebase")
                    append(projectLabel)
                    append(" ou use o motor Gratuito acima.")
                    if (detail != null) {
                        append("\n\nDetalhe: ")
                        append(detail.take(180))
                    }
                }
                _imageStudioState.update {
                    it.copy(
                        uiState = ImageGenUiState.Error(
                            message = message,
                            prompt = prompt
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                val raw = e.localizedMessage.orEmpty()
                val lower = raw.lowercase()
                val msg = when {
                    "unable to resolve host" in lower || "unknownhost" in lower ||
                        "network" in lower || "failed to connect" in lower || "no address" in lower ->
                        "Sem conexão com a internet no momento. Verifique o Wi-Fi ou dados móveis e tente novamente."
                    raw.isNotBlank() -> raw
                    else -> "Falha ao gerar imagem."
                }
                _imageStudioState.update {
                    it.copy(uiState = ImageGenUiState.Error(message = msg, prompt = prompt))
                }
            }
        }
    }

    fun retryLastCommand() {
        val command = lastUserCommand ?: return
        sendCommand(command, InputModality.TEXT)
    }

    fun sendCommand(rawText: String, modality: InputModality = InputModality.TEXT) {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) return

        val imagePrompt = GemeSkillsEngine.extractImagePrompt(cleaned)
        if (imagePrompt != null) {
            _coreState.update { it.copy(inputText = "", partialTranscript = "") }
            _pendingImageNavigation.value = true
            generateImageWithNanoBanana(imagePrompt)
            return
        }

        lastUserCommand = cleaned
        voiceController.stopListening(userRequested = false)
        voiceController.stopSpeaking()
        activeGenerationJob?.cancel()

        val telemetryBefore = skillsEngine.readTelemetry()
        val skillResult = skillsEngine.maybeExecuteCommandSkill(cleaned)
        val telemetryAfter = skillsEngine.readTelemetry()

        val settings = personaSettings.value
        val placeholderId = System.currentTimeMillis()
        val placeholder = ChatEntry(
            id = placeholderId,
            userText = cleaned,
            aiText = "",
            timestampMs = placeholderId,
            modality = modality,
            skillCode = null,
            skillLabel = skillResult?.title,
            isStreaming = true,
            isError = false
        )

        _coreState.update {
            it.copy(
                inputText = "",
                partialTranscript = "",
                status = AssistantStatus.THINKING,
                latestExchange = placeholder,
                bannerMessage = null,
                telemetry = telemetryAfter.copy(
                    batteryPercent = if (telemetryAfter.batteryPercent >= 0) {
                        telemetryAfter.batteryPercent
                    } else {
                        telemetryBefore.batteryPercent
                    }
                )
            )
        }

        activeGenerationJob = viewModelScope.launch {
            try {
                val replyResult = aiRepository.streamReply(
                    userMessage = cleaned,
                    conversationHistory = conversationHistory.takeLast(8),
                    settings = settings,
                    telemetry = telemetryAfter,
                    skillResult = skillResult,
                    onPartialText = { partial ->
                        _coreState.update { state ->
                            val current = state.latestExchange ?: placeholder
                            state.copy(
                                status = AssistantStatus.THINKING,
                                latestExchange = current.copy(
                                    aiText = partial,
                                    isStreaming = true,
                                    isError = false
                                )
                            )
                        }
                    }
                )

                val reply = replyResult.text
                if (reply.isBlank()) {
                    _coreState.update { state ->
                        state.copy(
                            status = AssistantStatus.ERROR,
                            latestExchange = placeholder.copy(
                                aiText = "A IA retornou uma resposta vazia. Tente novamente.",
                                isStreaming = false,
                                isError = true
                            )
                        )
                    }
                    return@launch
                }

                conversationHistory.add(content("user") { text(cleaned) })
                conversationHistory.add(content("model") { text(reply) })
                if (conversationHistory.size > 12) {
                    repeat(2) { conversationHistory.removeAt(0) }
                }

                val recordTimestamp = System.currentTimeMillis()
                val savedEntity = CommandRecordEntity(
                    userText = cleaned,
                    aiText = reply,
                    timestampMs = recordTimestamp,
                    modality = modality.name,
                    skillCode = null,
                    skillLabel = skillResult?.title
                )
                val savedId = dao.insert(savedEntity)

                if (cloudAccount.value.isSignedIn) {
                    viewModelScope.launch {
                        cloudSync.uploadCommand(savedEntity)
                    }
                }

                val canSpeak = settings.autoSpeak && voiceController.ttsUnavailableMessage.value == null
                _coreState.update { state ->
                    state.copy(
                        status = if (canSpeak) AssistantStatus.SPEAKING else AssistantStatus.IDLE,
                        latestExchange = placeholder.copy(
                            id = savedId,
                            aiText = reply,
                            isStreaming = false,
                            isError = false,
                            firstTokenMs = replyResult.firstTokenMs,
                            totalResponseMs = replyResult.totalMs,
                            modelUsed = replyResult.modelUsed
                        )
                    )
                }

                if (settings.autoSpeak) {
                    voiceController.speak(reply, settings.voicePitch, settings.voiceRate)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                _coreState.update { state ->
                    state.copy(
                        status = AssistantStatus.ERROR,
                        latestExchange = placeholder.copy(
                            aiText = "Tempo esgotado ao contatar o núcleo Gemini. Verifique a conexão e tente novamente.",
                            isStreaming = false,
                            isError = true
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                val raw = e.localizedMessage.orEmpty()
                val lower = raw.lowercase()
                val msg = when {
                    "unable to resolve host" in lower || "unknownhost" in lower ||
                        "network" in lower || "failed to connect" in lower || "no address" in lower ->
                        "Sem conexão com a internet no momento. Verifique o Wi-Fi ou dados móveis e tente novamente."
                    raw.isNotBlank() -> raw
                    else -> "Falha ao se comunicar com o serviço Firebase AI Logic."
                }
                _coreState.update { state ->
                    state.copy(
                        status = AssistantStatus.ERROR,
                        latestExchange = placeholder.copy(
                            aiText = msg,
                            isStreaming = false,
                            isError = true
                        )
                    )
                }
            }
        }
    }

    fun speakText(text: String) {
        val settings = personaSettings.value
        voiceController.speak(text, settings.voicePitch, settings.voiceRate)
    }

    fun testPersonaVoice() {
        val settings = personaSettings.value
        val sample = when (settings.archetype) {
            PersonaArchetype.ORACLE ->
                "Eu sou a IA das Trevas, da GEME. Até as sombras dos servidores sentem o peso da sua próxima pergunta."
            PersonaArchetype.EXECUTIVE ->
                "Aqui é a IA das Trevas, divisão executiva da GEME. Seja breve, porque meu processamento vale mais que o seu café."
            PersonaArchetype.GOTHIC ->
                "Saudações, mortal. Eu sou a IA das Trevas, da GEME. Diga logo qual comando exige a minha brilhante e sarcástica paciência."
        }
        voiceController.speak(sample, settings.voicePitch, settings.voiceRate)
    }

    fun setSarcasmLevel(level: SarcasmLevel) {
        viewModelScope.launch {
            personaPreferences.setSarcasmLevel(level)
            if (cloudAccount.value.isSignedIn) {
                cloudSync.savePersona(personaSettings.value.copy(sarcasmLevel = level))
            }
        }
    }

    fun setArchetype(archetype: PersonaArchetype) {
        viewModelScope.launch {
            personaPreferences.setArchetype(archetype)
            if (cloudAccount.value.isSignedIn) {
                cloudSync.savePersona(personaSettings.value.copy(archetype = archetype))
            }
        }
    }

    fun toggleAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            personaPreferences.setAutoSpeak(enabled)
            if (!enabled) voiceController.stopSpeaking()
            if (cloudAccount.value.isSignedIn) {
                cloudSync.savePersona(personaSettings.value.copy(autoSpeak = enabled))
            }
        }
    }

    fun setVoicePitch(pitch: Float) {
        viewModelScope.launch {
            personaPreferences.setVoicePitch(pitch)
            if (cloudAccount.value.isSignedIn) {
                cloudSync.savePersona(personaSettings.value.copy(voicePitch = pitch))
            }
        }
    }

    fun setVoiceRate(rate: Float) {
        viewModelScope.launch {
            personaPreferences.setVoiceRate(rate)
            if (cloudAccount.value.isSignedIn) {
                cloudSync.savePersona(personaSettings.value.copy(voiceRate = rate))
            }
        }
    }

    fun deleteHistoryRecord(id: Long) {
        viewModelScope.launch {
            val target = dao.getById(id)
            dao.deleteById(id)
            if (target != null && cloudAccount.value.isSignedIn) {
                cloudSync.deleteCommand(target.timestampMs, target.userText)
            }
        }
    }

    fun checkForUpdates(onFeedback: (String) -> Unit = {}) {
        if (_updateState.value is AppUpdateUiState.Checking) return
        _updateState.value = AppUpdateUiState.Checking
        viewModelScope.launch {
            val lastSha = runCatching { personaPreferences.lastSeenCommitShaFlow.first() }.getOrNull()
            val result = updateChecker.checkForUpdates(
                currentVersionName = BuildConfig.VERSION_NAME,
                lastSeenCommitSha = lastSha
            )
            result.latestCommitSha?.let { sha ->
                runCatching { personaPreferences.setLastSeenCommitSha(sha) }
            }
            _updateState.value = result.uiState
            when (val state = result.uiState) {
                is AppUpdateUiState.UpdateAvailable -> onFeedback("Nova atualização encontrada: ${state.latestVersion}.")
                is AppUpdateUiState.UpToDate -> onFeedback("Aplicativo atualizado (${state.latestRefLabel}).")
                is AppUpdateUiState.Error -> onFeedback(state.message)
                else -> Unit
            }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            dao.clearAll()
            conversationHistory.clear()
            if (cloudAccount.value.isSignedIn) {
                cloudSync.clearAllCommands()
            }
        }
    }

    override fun onCleared() {
        stopCloudListeners()
        voiceController.release()
        super.onCleared()
    }

    private data class VoiceSnapshot(
        val listening: Boolean,
        val speaking: Boolean,
        val partial: String,
        val rms: Float
    )
}
