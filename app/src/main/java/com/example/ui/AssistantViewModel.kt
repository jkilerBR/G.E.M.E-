package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.MemoryEntryEntity
import com.example.data.PersonaPreferences
import com.example.data.SkillEvolutionEntity
import com.example.model.AdaptiveUiConfig
import com.example.model.AssistantStatus
import com.example.model.ChatEntry
import com.example.model.DeviceTelemetry
import com.example.model.EvolutionApprovalStatus
import com.example.model.EvolutionRiskLevel
import com.example.model.EvolutionTestStatus
import com.example.model.HoloScaleOption
import com.example.model.HologramReaction
import com.example.model.detectHologramReaction
import com.example.model.ImageAspectOption
import com.example.model.InputModality
import com.example.model.MaintenanceActionType
import com.example.model.MaintenanceReport
import com.example.model.MemoryItem
import com.example.model.MemoryType
import com.example.model.ModuleDiagnostic
import com.example.model.PersonaArchetype
import com.example.model.PersonaSettings
import com.example.model.SarcasmLevel
import com.example.model.SkillDefinition
import com.example.model.SkillEvolutionItem
import com.example.model.UiAdjustmentPatch
import com.example.model.UiDensityOption
import com.example.model.UiThemePreset
import com.example.skills.GemeSkillsEngine
import com.example.skills.SystemMaintenanceEngine
import com.example.voice.VoiceController
import com.google.firebase.ai.type.Content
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
    val searchStatusLabel: String? = null,
    val recognitionAvailable: Boolean = true,
    val currentReaction: HologramReaction = HologramReaction.NEUTRAL,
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
    data class Loading(val prompt: String, val startedAtMs: Long) : ImageGenUiState
    data class Success(val item: GeneratedImageItem) : ImageGenUiState
    data class Error(val message: String, val prompt: String) : ImageGenUiState
}

data class ImageStudioState(
    val prompt: String = "",
    val aspect: ImageAspectOption = ImageAspectOption.SQUARE,
    val uiState: ImageGenUiState = ImageGenUiState.Idle,
    val recentImages: List<GeneratedImageItem> = emptyList()
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val aiRepository = DarkAiRepository()
    private val freeImageRepository = FreeImageRepository()
    private val skillsEngine = GemeSkillsEngine(application)
    private val db = AppDatabase.getInstance(application)
    private val dao = db.commandRecordDao()
    private val memoryDao = db.memoryEntryDao()
    private val evolutionDao = db.skillEvolutionDao()
    private val personaPreferences = PersonaPreferences(application)
    private val authManager = GoogleAuthManager(application)
    private val cloudSync = CloudSyncRepository(application)
    private val updateChecker = GitHubUpdateChecker()
    private val maintenanceEngine = SystemMaintenanceEngine(application, db)

    val cloudAccount: StateFlow<CloudAccountState> = authManager.accountState

    private val _updateState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

    private val _isSyncingCloud = MutableStateFlow(false)
    val isSyncingCloud: StateFlow<Boolean> = _isSyncingCloud.asStateFlow()

    private val _cloudStatusMessage = MutableStateFlow<String?>(null)
    val cloudStatusMessage: StateFlow<String?> = _cloudStatusMessage.asStateFlow()

    private val _isGeneratingProposal = MutableStateFlow(false)
    val isGeneratingProposal: StateFlow<Boolean> = _isGeneratingProposal.asStateFlow()

    private val _proposalFeedback = MutableStateFlow<String?>(null)
    val proposalFeedback: StateFlow<String?> = _proposalFeedback.asStateFlow()

    private val _maintenanceReport = MutableStateFlow<MaintenanceReport?>(null)
    val maintenanceReport: StateFlow<MaintenanceReport?> = _maintenanceReport.asStateFlow()

    private val _isRunningMaintenance = MutableStateFlow(false)
    val isRunningMaintenance: StateFlow<Boolean> = _isRunningMaintenance.asStateFlow()

    private val _maintenanceFeedback = MutableStateFlow<String?>(null)
    val maintenanceFeedback: StateFlow<String?> = _maintenanceFeedback.asStateFlow()

    private val _pendingUiAdjustment = MutableStateFlow<UiAdjustmentPatch?>(null)
    val pendingUiAdjustment: StateFlow<UiAdjustmentPatch?> = _pendingUiAdjustment.asStateFlow()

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

    val uiConfig: StateFlow<AdaptiveUiConfig> = personaPreferences.uiConfigFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = AdaptiveUiConfig()
        )

    val canRollbackUi: StateFlow<Boolean> = personaPreferences.previousUiConfigFlow
        .map { it != null }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = false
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

    val memoryEntries: StateFlow<List<MemoryItem>> = memoryDao.observeAll()
        .map { rows ->
            rows.map { row ->
                MemoryItem(
                    id = row.id,
                    type = MemoryType.entries.find { it.name == row.type } ?: MemoryType.ADAPTIVE,
                    title = row.title,
                    content = row.content,
                    source = row.source,
                    createdAtMs = row.createdAtMs,
                    updatedAtMs = row.updatedAtMs
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val skillEvolutions: StateFlow<List<SkillEvolutionItem>> = evolutionDao.observeAll()
        .map { rows ->
            rows.map { row ->
                SkillEvolutionItem(
                    id = row.id,
                    skillId = row.skillId,
                    version = row.version,
                    title = row.title,
                    summary = row.summary,
                    justification = row.justification,
                    safetyCheckPassed = row.safetyCheckPassed,
                    testStatus = EvolutionTestStatus.entries.find { it.name == row.testStatus } ?: EvolutionTestStatus.PENDING,
                    approvalStatus = EvolutionApprovalStatus.entries.find { it.name == row.approvalStatus } ?: EvolutionApprovalStatus.PROPOSED,
                    riskLevel = EvolutionRiskLevel.entries.find { it.name == row.riskLevel } ?: EvolutionRiskLevel.LOW,
                    createdAtMs = row.createdAtMs
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val skillCatalog: List<SkillDefinition> = skillsEngine.catalog

    val moduleDiagnostics: StateFlow<List<ModuleDiagnostic>> = combine(
        coreState,
        memoryEntries,
        skillEvolutions,
        personaSettings
    ) { core, mems, evos, settings ->
        val applied = evos.count { it.approvalStatus == EvolutionApprovalStatus.APPLIED }
        val latency = core.latestExchange?.totalResponseMs?.let { DarkAiRepository.formatLatency(it) } ?: "—"
        listOf(
            ModuleDiagnostic(
                id = "cognitive",
                name = "Cognitivo",
                role = "Gemini via Firebase AI Logic",
                statusLabel = "Ativo • $latency",
                isActive = core.status != AssistantStatus.ERROR
            ),
            ModuleDiagnostic(
                id = "memory",
                name = "Memória",
                role = "Banco Room persistente local",
                statusLabel = "${mems.size} registros",
                isActive = true
            ),
            ModuleDiagnostic(
                id = "security",
                name = "Segurança",
                role = "Protocolo Humano + App Check",
                statusLabel = "Imutável • Ativo",
                isActive = true
            ),
            ModuleDiagnostic(
                id = "developer",
                name = "Evolução",
                role = "Versionamento e propostas IA",
                statusLabel = "$applied aplicadas",
                isActive = true
            ),
            ModuleDiagnostic(
                id = "evaluator",
                name = "Avaliador",
                role = "Autotestes determinísticos locais",
                statusLabel = "${skillCatalog.size} skills",
                isActive = true
            ),
            ModuleDiagnostic(
                id = "research",
                name = "Pesquisa",
                role = "Google Search Grounding + Ferramentas Web",
                statusLabel = "Ativa • Automática",
                isActive = true
            ),
            ModuleDiagnostic(
                id = "interface",
                name = "Interface",
                role = if (settings.reducedMotion) "Canvas 2D • Reduzido" else "Canvas 2D • Holograma",
                statusLabel = if (core.recognitionAvailable) "Voz OK" else "Texto",
                isActive = true
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    private val conversationHistory = mutableListOf<Content>()
    private var activeGenerationJob: Job? = null
    private var lastUserCommand: String? = null

    init {
        viewModelScope.launch {
            if (evolutionDao.count() == 0) {
                evolutionDao.insert(
                    SkillEvolutionEntity(
                        skillId = "identity_intro",
                        version = "2.0",
                        title = "Migração Institucional GEME 2.0",
                        summary = "Identidade atualizada para postura respeitosa, técnica, transparente e sujeita ao Protocolo de Segurança da Humanidade.",
                        justification = "Alinhamento estrutural ao Prompt Mestre GEME 2.0 com proteção imutável de segurança.",
                        safetyCheckPassed = true,
                        testStatus = EvolutionTestStatus.PASSED.name,
                        approvalStatus = EvolutionApprovalStatus.APPLIED.name,
                        riskLevel = EvolutionRiskLevel.LOW.name,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
            }
        }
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
                        current.status == AssistantStatus.EXECUTING -> AssistantStatus.EXECUTING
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

    // ---- Memory Bank CRUD (Real Room Persistence) ----

    fun addMemory(type: MemoryType, title: String, content: String) {
        val cleanTitle = title.trim().take(120)
        val cleanContent = content.trim().take(1200)
        if (cleanTitle.isEmpty() || cleanContent.isEmpty()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            memoryDao.insert(
                MemoryEntryEntity(
                    type = type.name,
                    title = cleanTitle,
                    content = cleanContent,
                    source = "Usuário",
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
        }
    }

    fun updateMemory(existing: MemoryItem, type: MemoryType, title: String, content: String) {
        val cleanTitle = title.trim().take(120)
        val cleanContent = content.trim().take(1200)
        if (cleanTitle.isEmpty() || cleanContent.isEmpty()) return
        viewModelScope.launch {
            memoryDao.update(
                MemoryEntryEntity(
                    id = existing.id,
                    type = type.name,
                    title = cleanTitle,
                    content = cleanContent,
                    source = existing.source,
                    createdAtMs = existing.createdAtMs,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            memoryDao.deleteById(id)
        }
    }

    // ---- Evolution Engine (Real AI Proposals + Self-Tests + Explicit Authorization) ----

    fun generateSkillProposal(skill: SkillDefinition, goalHint: String) {
        if (_isGeneratingProposal.value) return
        _isGeneratingProposal.value = true
        _proposalFeedback.value = null
        viewModelScope.launch {
            try {
                val draft = aiRepository.generateEvolutionProposal(skill, goalHint)
                evolutionDao.insert(
                    SkillEvolutionEntity(
                        skillId = skill.id,
                        version = draft.version,
                        title = draft.title,
                        summary = draft.summary,
                        justification = draft.justification,
                        safetyCheckPassed = draft.safetyCheckPassed,
                        testStatus = EvolutionTestStatus.PENDING.name,
                        approvalStatus = EvolutionApprovalStatus.PROPOSED.name,
                        riskLevel = draft.riskLevel.name,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
                _proposalFeedback.value = "Proposta v${draft.version} registrada. ${draft.safetyNote}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate skill proposal", e)
                _proposalFeedback.value = e.localizedMessage ?: "Não foi possível gerar proposta agora."
            } finally {
                _isGeneratingProposal.value = false
            }
        }
    }

    fun runEvolutionSelfTest(evolutionId: Long) {
        viewModelScope.launch {
            val row = evolutionDao.getById(evolutionId) ?: return@launch
            val (passed, detail) = skillsEngine.runSkillSelfTest(row.skillId)
            val status = if (passed && row.safetyCheckPassed) EvolutionTestStatus.PASSED else EvolutionTestStatus.FAILED
            evolutionDao.updateTestResult(evolutionId, status.name, row.safetyCheckPassed)
            _proposalFeedback.value = "Teste de ${row.skillId}: $detail"
        }
    }

    fun authorizeAndApplyEvolution(evolutionId: Long) {
        viewModelScope.launch {
            val row = evolutionDao.getById(evolutionId) ?: return@launch
            if (!row.safetyCheckPassed || row.testStatus != EvolutionTestStatus.PASSED.name) {
                _proposalFeedback.value = "A evolução precisa passar na checagem de segurança e no teste antes da autorização."
                return@launch
            }
            evolutionDao.updateApprovalStatus(evolutionId, EvolutionApprovalStatus.APPLIED.name)
            val now = System.currentTimeMillis()
            memoryDao.insert(
                MemoryEntryEntity(
                    type = MemoryType.EVOLUTIVE.name,
                    title = "Evolução aplicada: ${row.skillId} v${row.version}",
                    content = "${row.title} — ${row.summary}",
                    source = "Evolução",
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
            _proposalFeedback.value = "Versão ${row.version} autorizada e registrada no histórico evolutivo."
        }
    }

    fun rollbackEvolution(evolutionId: Long) {
        viewModelScope.launch {
            val row = evolutionDao.getById(evolutionId) ?: return@launch
            evolutionDao.updateApprovalStatus(evolutionId, EvolutionApprovalStatus.ROLLED_BACK.name)
            val now = System.currentTimeMillis()
            memoryDao.insert(
                MemoryEntryEntity(
                    type = MemoryType.EVOLUTIVE.name,
                    title = "Reversão: ${row.skillId} v${row.version}",
                    content = "Versão revertida pelo usuário com segurança.",
                    source = "Evolução",
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
            _proposalFeedback.value = "Versão ${row.version} revertida."
        }
    }

    // ---- Dynamic Self-Adjusting UI (Safe, Validated, Logged & Reversible) ----

    fun setThemePreset(preset: UiThemePreset, source: String = "Usuário", reason: String = "Preferência visual selecionada") {
        applyUiPatch(UiAdjustmentPatch(themePreset = preset, reason = reason), source)
    }

    fun setHoloScale(scale: HoloScaleOption, source: String = "Usuário", reason: String = "Ajuste de escala do holograma") {
        applyUiPatch(UiAdjustmentPatch(holoScale = scale, reason = reason), source)
    }

    fun setUiDensity(density: UiDensityOption, source: String = "Usuário", reason: String = "Ajuste de densidade da interface") {
        applyUiPatch(UiAdjustmentPatch(density = density, reason = reason), source)
    }

    fun setShowOrbitalRings(enabled: Boolean) {
        applyUiPatch(
            UiAdjustmentPatch(
                showOrbitalRings = enabled,
                reason = if (enabled) "Anéis orbitais ativados" else "Anéis orbitais ocultos"
            ),
            source = "Usuário"
        )
    }

    fun setShowScanline(enabled: Boolean) {
        applyUiPatch(
            UiAdjustmentPatch(
                showScanline = enabled,
                reason = if (enabled) "Linha de escaneamento ativada" else "Linha de escaneamento oculta"
            ),
            source = "Usuário"
        )
    }

    fun setAutoApplyUiAdjustments(enabled: Boolean) {
        viewModelScope.launch {
            val updated = uiConfig.value.copy(
                autoApplyUiAdjustments = enabled,
                lastAdjustedBy = "Usuário",
                lastAdjustmentReason = if (enabled) {
                    "Auto-ajustes visuais autorizados"
                } else {
                    "Auto-ajustes exigem aprovação prévia"
                },
                lastAdjustedAtMs = System.currentTimeMillis()
            )
            personaPreferences.saveUiConfig(updated, storePrevious = false)
            _maintenanceFeedback.value = if (enabled) {
                "Auto-ajustes visuais da GEME ativados (com reversão de 1 toque)."
            } else {
                "Alterações visuais da GEME agora aguardam sua aprovação."
            }
        }
    }

    fun applyPendingUiAdjustment() {
        val patch = _pendingUiAdjustment.value ?: return
        _pendingUiAdjustment.value = null
        applyUiPatch(patch, source = "GEME (aprovado)")
    }

    fun dismissPendingUiAdjustment() {
        _pendingUiAdjustment.value = null
        _maintenanceFeedback.value = "Sugestão visual descartada."
    }

    fun rollbackUiConfig() {
        viewModelScope.launch {
            val restored = personaPreferences.rollbackUiConfig()
            if (restored != null) {
                val now = System.currentTimeMillis()
                memoryDao.insert(
                    MemoryEntryEntity(
                        type = MemoryType.EVOLUTIVE.name,
                        title = "Interface revertida",
                        content = "Restaurado para: ${restored.summaryLine()}",
                        source = "Interface",
                        createdAtMs = now,
                        updatedAtMs = now
                    )
                )
                val msg = "Interface restaurada: ${restored.summaryLine()}."
                _maintenanceFeedback.value = msg
                _coreState.update { it.copy(bannerMessage = msg) }
            } else {
                _maintenanceFeedback.value = "Não há alteração anterior salva para reverter."
            }
        }
    }

    fun resetUiConfigToDefault() {
        viewModelScope.launch {
            val defaults = personaPreferences.resetUiConfig(keepAutoApply = uiConfig.value.autoApplyUiAdjustments)
            logUiEvolution("Restauração de interface padrão", defaults.summaryLine(), "Usuário")
            val msg = "Interface restaurada ao padrão de fábrica."
            _maintenanceFeedback.value = msg
            _coreState.update { it.copy(bannerMessage = msg) }
        }
    }

    private fun applyUiPatch(patch: UiAdjustmentPatch, source: String) {
        if (!patch.hasChanges()) return
        viewModelScope.launch {
            val current = personaPreferences.uiConfigFlow.first()
            val updated = patch.applyTo(current, source)
            personaPreferences.saveUiConfig(updated, storePrevious = true)
            val description = patch.describeChanges()
            logUiEvolution("Ajuste de interface: $description", patch.reason, source)
            val msg = if (source.startsWith("GEME")) {
                "Interface ajustada pela GEME ($description). Reversível na aba Manutenção."
            } else {
                "Interface atualizada: $description."
            }
            _maintenanceFeedback.value = msg
            if (source.startsWith("GEME")) {
                _coreState.update { it.copy(bannerMessage = msg) }
            }
        }
    }

    private suspend fun logUiEvolution(title: String, reason: String, source: String) {
        val now = System.currentTimeMillis()
        evolutionDao.insert(
            SkillEvolutionEntity(
                skillId = "ui_adaptive",
                version = "2.0",
                title = title.take(120),
                summary = "Ajuste dinâmico de parâmetros visuais aplicado por $source (reversível).",
                justification = reason.take(260),
                safetyCheckPassed = true,
                testStatus = EvolutionTestStatus.PASSED.name,
                approvalStatus = EvolutionApprovalStatus.APPLIED.name,
                riskLevel = EvolutionRiskLevel.LOW.name,
                createdAtMs = now
            )
        )
    }

    // ---- Real On-Device Diagnostics & Safe Auto-Maintenance ----

    fun runSystemDiagnostics(showBanner: Boolean = false) {
        if (_isRunningMaintenance.value) return
        _isRunningMaintenance.value = true
        viewModelScope.launch {
            try {
                val isCorrupt = runCatching { personaPreferences.isUiConfigCorruptFlow.first() }.getOrDefault(false)
                val report = maintenanceEngine.runDiagnostics(
                    currentUiConfig = uiConfig.value,
                    isConfigCorrupt = isCorrupt,
                    isCloudLinked = cloudAccount.value.isSignedIn
                )
                _maintenanceReport.value = report
                _maintenanceFeedback.value = report.summary
                if (showBanner) {
                    _coreState.update { it.copy(bannerMessage = "Diagnóstico: ${report.summary}") }
                }
            } finally {
                _isRunningMaintenance.value = false
            }
        }
    }

    fun cleanSafeCache(showBanner: Boolean = false) {
        if (_isRunningMaintenance.value) return
        _isRunningMaintenance.value = true
        viewModelScope.launch {
            try {
                val (_, freed) = maintenanceEngine.cleanSafeCache()
                val isCorrupt = runCatching { personaPreferences.isUiConfigCorruptFlow.first() }.getOrDefault(false)
                val refreshed = maintenanceEngine.runDiagnostics(
                    currentUiConfig = uiConfig.value,
                    isConfigCorrupt = isCorrupt,
                    isCloudLinked = cloudAccount.value.isSignedIn
                ).copy(cacheBytesFreed = freed)
                _maintenanceReport.value = refreshed
                val msg = "Cache temporário limpo: ${SystemMaintenanceEngine.formatBytes(freed)} liberados."
                _maintenanceFeedback.value = msg
                if (showBanner) {
                    _coreState.update { it.copy(bannerMessage = msg) }
                }
            } finally {
                _isRunningMaintenance.value = false
            }
        }
    }

    fun runSafeAutoMaintenance() {
        if (_isRunningMaintenance.value) return
        _isRunningMaintenance.value = true
        viewModelScope.launch {
            try {
                var repaired = 0
                val isCorrupt = runCatching { personaPreferences.isUiConfigCorruptFlow.first() }.getOrDefault(false)
                if (isCorrupt) {
                    personaPreferences.resetUiConfig(keepAutoApply = true)
                    repaired++
                }
                val (before, freed) = maintenanceEngine.cleanSafeCache()
                val report = maintenanceEngine.runDiagnostics(
                    currentUiConfig = personaPreferences.uiConfigFlow.first(),
                    isConfigCorrupt = false,
                    isCloudLinked = cloudAccount.value.isSignedIn
                ).copy(
                    cacheBytesBefore = before,
                    cacheBytesFreed = freed,
                    repairedItemsCount = repaired
                )
                _maintenanceReport.value = report

                val now = System.currentTimeMillis()
                evolutionDao.insert(
                    SkillEvolutionEntity(
                        skillId = "system_maintenance",
                        version = "2.0",
                        title = "Auto-manutenção segura concluída",
                        summary = "Cache liberado: ${SystemMaintenanceEngine.formatBytes(freed)} • Reparos: $repaired • ${report.summary}",
                        justification = "Manutenção preventiva local sem apagar memórias nem alterar código executável.",
                        safetyCheckPassed = true,
                        testStatus = EvolutionTestStatus.PASSED.name,
                        approvalStatus = EvolutionApprovalStatus.APPLIED.name,
                        riskLevel = EvolutionRiskLevel.LOW.name,
                        createdAtMs = now
                    )
                )
                val msg = "Manutenção concluída: ${SystemMaintenanceEngine.formatBytes(freed)} liberados" +
                    if (repaired > 0) ", $repaired reparo(s) aplicado(s)." else ". Sistema íntegro."
                _maintenanceFeedback.value = msg
                checkForUpdates()
            } finally {
                _isRunningMaintenance.value = false
            }
        }
    }

    // ---- Cloud Sync (Optional Google Account) ----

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
                "Sincronizado ($count registros e configurações salvos)."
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
            onFeedback("Conta Google desvinculada. O app continua operando localmente.")
        }
    }

    // ---- Core Command & Voice Controls ----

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
                updateImagePrompt("Centro de comando futurista holográfico em azul elétrico, ciano e violeta")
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

    fun selectRecentImage(item: GeneratedImageItem) {
        _imageStudioState.update { it.copy(uiState = ImageGenUiState.Success(item), prompt = item.prompt, aspect = item.aspect) }
    }

    fun generateImage(customPrompt: String? = null) {
        val current = _imageStudioState.value
        val prompt = (customPrompt ?: current.prompt).trim()
        if (prompt.isEmpty()) return

        activeImageJob?.cancel()
        val startedAt = System.currentTimeMillis()
        _imageStudioState.update {
            it.copy(
                prompt = prompt,
                uiState = ImageGenUiState.Loading(prompt = prompt, startedAtMs = startedAt)
            )
        }

        activeImageJob = viewModelScope.launch {
            try {
                val result = freeImageRepository.generateImage(
                    prompt = prompt,
                    aspect = current.aspect
                )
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
                _imageStudioState.update {
                    it.copy(
                        uiState = ImageGenUiState.Error(
                            message = "Tempo esgotado ao gerar a imagem gratuita. Tente novamente.",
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
            generateImage(imagePrompt)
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

        val immediateReaction = detectHologramReaction(cleaned)
        _coreState.update {
            it.copy(
                inputText = "",
                partialTranscript = "",
                status = if (skillResult != null) AssistantStatus.EXECUTING else AssistantStatus.THINKING,
                currentReaction = if (immediateReaction != HologramReaction.NEUTRAL) {
                    immediateReaction
                } else {
                    it.currentReaction
                },
                latestExchange = placeholder,
                bannerMessage = null,
                searchStatusLabel = null,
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
                val relevantMemories = runCatching {
                    memoryDao.getRecentForContext().map { row ->
                        MemoryItem(
                            id = row.id,
                            type = MemoryType.entries.find { it.name == row.type } ?: MemoryType.ADAPTIVE,
                            title = row.title,
                            content = row.content,
                            source = row.source,
                            createdAtMs = row.createdAtMs,
                            updatedAtMs = row.updatedAtMs
                        )
                    }
                }.getOrDefault(emptyList())

                val replyResult = aiRepository.streamReply(
                    userMessage = cleaned,
                    conversationHistory = conversationHistory.takeLast(8),
                    settings = settings,
                    telemetry = telemetryAfter,
                    skillResult = skillResult,
                    memoryContext = relevantMemories,
                    uiConfig = uiConfig.value,
                    onReactionDetected = { aiReaction ->
                        _coreState.update { state ->
                            state.copy(currentReaction = aiReaction)
                        }
                    },
                    onSearchActivity = { activityLabel ->
                        _coreState.update { state ->
                            state.copy(searchStatusLabel = activityLabel)
                        }
                    },
                    onPartialText = { partial ->
                        _coreState.update { state ->
                            val current = state.latestExchange ?: placeholder
                            state.copy(
                                status = if (skillResult != null) AssistantStatus.EXECUTING else AssistantStatus.THINKING,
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
                            searchStatusLabel = null,
                            latestExchange = placeholder.copy(
                                aiText = "O núcleo retornou uma resposta vazia. Tente novamente.",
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
                val chosenReaction = replyResult.reaction ?: detectHologramReaction(cleaned, reply)
                val effectiveSkillLabel = skillResult?.title
                    ?: replyResult.searchEngineLabel?.takeIf { replyResult.webSources.isNotEmpty() }
                _coreState.update { state ->
                    state.copy(
                        status = if (canSpeak) AssistantStatus.SPEAKING else AssistantStatus.IDLE,
                        searchStatusLabel = null,
                        currentReaction = chosenReaction,
                        latestExchange = placeholder.copy(
                            id = savedId,
                            aiText = reply,
                            skillLabel = effectiveSkillLabel,
                            isStreaming = false,
                            isError = false,
                            firstTokenMs = replyResult.firstTokenMs,
                            totalResponseMs = replyResult.totalMs,
                            modelUsed = replyResult.modelUsed,
                            webSources = replyResult.webSources,
                            webSearchQueries = replyResult.webSearchQueries,
                            groundedAtLabel = replyResult.groundedAtLabel,
                            searchEngineLabel = replyResult.searchEngineLabel
                        )
                    )
                }

                if (settings.autoSpeak) {
                    voiceController.speak(reply, settings.voicePitch, settings.voiceRate)
                }

                // Execute validated live UI adjustment or queue for user approval
                replyResult.uiAdjustment?.let { patch ->
                    if (uiConfig.value.autoApplyUiAdjustments) {
                        applyUiPatch(patch, source = "GEME (auto)")
                    } else {
                        _pendingUiAdjustment.value = patch
                        _coreState.update {
                            it.copy(bannerMessage = "Sugestão visual da GEME: ${patch.describeChanges()}. Aprove ou descarte abaixo.")
                        }
                    }
                }

                // Execute real safe on-device maintenance action if requested
                when (replyResult.maintenanceAction) {
                    MaintenanceActionType.DIAGNOSTIC -> runSystemDiagnostics(showBanner = true)
                    MaintenanceActionType.CLEAN_CACHE -> cleanSafeCache(showBanner = true)
                    MaintenanceActionType.CHECK_UPDATES -> checkForUpdates { msg ->
                        _coreState.update { it.copy(bannerMessage = msg) }
                    }
                    null -> Unit
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                _coreState.update { state ->
                    state.copy(
                        status = AssistantStatus.ERROR,
                        searchStatusLabel = null,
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
                        searchStatusLabel = null,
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

    fun selectReaction(reaction: HologramReaction) {
        _coreState.update { it.copy(currentReaction = reaction) }
    }

    fun speakText(text: String) {
        val settings = personaSettings.value
        voiceController.speak(text, settings.voicePitch, settings.voiceRate)
    }

    fun testPersonaVoice() {
        val settings = personaSettings.value
        val sample = when (settings.archetype) {
            PersonaArchetype.ORACLE ->
                "Olá. Eu sou GEME, desenvolvida pela empresa GEME. Meu módulo de planejamento e memória autorizada está pronto para auxiliar você."
            PersonaArchetype.EXECUTIVE ->
                "GEME versão 2.0 operacional. Indique seu objetivo e entregarei uma análise clara, técnica e objetiva."
            PersonaArchetype.GOTHIC ->
                "Olá. Eu sou GEME, inteligência artificial particular da GEME. Como posso colaborar com você hoje?"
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

    fun setReducedMotion(enabled: Boolean) {
        viewModelScope.launch {
            personaPreferences.setReducedMotion(enabled)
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
