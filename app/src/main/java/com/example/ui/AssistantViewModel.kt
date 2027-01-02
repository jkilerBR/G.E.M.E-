package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.agent.AgentRunReport
import com.example.browser.BrowserChatCommand
import com.example.browser.BrowserManager
import com.example.browser.BrowserRepository
import com.example.browser.BrowserSecurityPolicy
import com.example.browser.BrowserUiState
import com.example.agent.AgenticReasoningEngine
import com.example.agent.AutonomousDebuggingEngine
import com.example.agent.CodePatchManager
import com.example.agent.CodingAgentEngine
import com.example.agent.DebugReport
import com.example.agent.FunctionCallingEngine
import com.example.agent.ImprovementProposal
import com.example.agent.LocalRagEngine
import com.example.agent.ManagedCodePatch
import com.example.agent.McpConnectorRegistry
import com.example.agent.MultiAgentAutonomyMode
import com.example.agent.MultiAgentOrchestrationEngine
import com.example.agent.MultiAgentRunState
import com.example.agent.OperationalTrace
import com.example.agent.PersistentTaskManager
import com.example.agent.PersistentTaskState
import com.example.agent.PipelineStage
import com.example.agent.ProjectContextIndexer
import com.example.agent.ProjectIndexSummary
import com.example.agent.ProjectSearchHit
import com.example.agent.SelfEvaluationEngine
import com.example.agent.SelfImprovementEngine
import com.example.agent.WebResearchEngine
import com.example.cognitive.ExperienceMemoryEngine
import com.example.cognitive.ExperienceRecord
import com.example.localai.HybridModelRouter
import com.example.localai.HybridRouterState
import com.example.localai.LocalEngineStatus
import com.example.localai.LocalInferenceResourceManager
import com.example.localai.LocalLanguageModelEngine
import com.example.localai.LocalModelManager
import com.example.localai.LocalResourceSnapshot
import com.example.localai.LocalStreamResult
import com.example.localai.ModelCatalogEntry
import com.example.localai.ModelDownloadProgress
import com.example.voice.NaturalVoiceConversationEngine
import com.example.voice.VoiceBargeInMonitor
import com.example.ai.DarkAiRepository
import com.example.ai.FreeImageRateLimitException
import com.example.ai.FreeImageRepository
import com.example.ai.LiveWebSearchClient
import com.example.cloud.AppUpdateUiState
import com.example.cloud.CloudAccountState
import com.example.cloud.CloudSyncRepository
import com.example.cloud.GitHubUpdateChecker
import com.example.cloud.GoogleAuthManager
import com.example.cloud.GoogleSignInCancelledException
import com.example.cognitive.AdaptivePersonalityEngine
import com.example.cognitive.AiDevelopmentEngine
import com.example.cognitive.AutonomousTaskEngine
import com.example.cognitive.CognitiveMemoryEngine
import com.example.cognitive.CognitiveOrchestrator
import com.example.cognitive.ConnectivityOrchestrator
import com.example.cognitive.DynamicSkillSystem
import com.example.cognitive.LocalInferenceResult
import com.example.cognitive.MemoryCommand
import com.example.cognitive.OfflineIntelligenceEngine
import com.example.cognitive.WebKnowledgeEngine
import com.example.cognitive.resolvedTexts
import com.example.cognitive.toChatEntry
import com.example.cognitive.toDomain
import com.example.data.AppDatabase
import com.example.data.AssistantProjectEntity
import com.example.data.BackupImportReport
import com.example.data.CommandRecordEntity
import com.example.data.MemoryBackupManager
import com.example.data.MemoryCompression
import com.example.data.MemoryEntryEntity
import com.example.data.NetworkUsageSnapshot
import com.example.data.NetworkUsageTracker
import com.example.data.PersonaPreferences
import com.example.data.SkillEvolutionEntity
import com.example.model.AdaptivePersonalityProfile
import com.example.model.AdaptiveUiConfig
import com.example.model.AssistantProjectItem
import com.example.model.AssistantStatus
import com.example.model.AutonomyLevel
import com.example.model.ChatEntry
import com.example.model.CodeAnalysisResult
import com.example.model.ConnectivitySnapshot
import com.example.model.ConnectivityStatus
import com.example.model.DeviceResourceProfile
import com.example.model.DeviceTelemetry
import com.example.model.DynamicSkillModule
import com.example.model.EvolutionApprovalStatus
import com.example.model.EvolutionRiskLevel
import com.example.model.EvolutionTestStatus
import com.example.model.ExecutionLogItem
import com.example.model.HoloScaleOption
import com.example.model.HologramReaction
import com.example.model.ImageAspectOption
import com.example.model.InputModality
import com.example.model.LocalModelItem
import com.example.model.MaintenanceActionType
import com.example.model.MaintenanceReport
import com.example.model.MemoryConfidence
import com.example.model.MemoryItem
import com.example.model.MemoryLayer
import com.example.model.MemoryStorageStats
import com.example.model.MemoryType
import com.example.model.ModuleDiagnostic
import com.example.model.PersonaArchetype
import com.example.model.PersonaSettings
import com.example.model.PreferredOperationMode
import com.example.model.SarcasmLevel
import com.example.model.SkillDefinition
import com.example.model.SkillEvolutionItem
import com.example.model.UiAdjustmentPatch
import com.example.model.UiDensityOption
import com.example.model.UiThemePreset
import com.example.model.WebKnowledgeItem
import com.example.model.detectHologramReaction
import com.example.skills.GemeSkillsEngine
import com.example.skills.SystemMaintenanceEngine
import com.example.voice.AvailableVoiceOption
import com.example.voice.VoiceAssistantSettings
import com.example.voice.VoiceAssistantTelemetry
import com.example.voice.VoiceCommandRouter
import com.example.voice.VoiceController
import com.example.voice.VoiceIntent
import com.example.voice.VoiceSensitivity
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import org.json.JSONArray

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
    val connectivityStatus: ConnectivityStatus = ConnectivityStatus.ONLINE,
    val activeMemoryHits: Int = 0,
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

    private val networkUsageTracker = NetworkUsageTracker(application)
    private val freeImageRepository = FreeImageRepository(networkTracker = networkUsageTracker)
    private val skillsEngine = GemeSkillsEngine(application)
    private val db = AppDatabase.getInstance(application)
    private val dao = db.commandRecordDao()
    private val memoryDao = db.memoryEntryDao()
    private val evolutionDao = db.skillEvolutionDao()
    private val webKnowledgeDao = db.webKnowledgeDao()
    private val projectDao = db.assistantProjectDao()
    private val executionLogDao = db.executionLogDao()
    private val localModelDao = db.localModelDao()
    private val pendingSyncDao = db.pendingSyncDao()
    private val personaPreferences = PersonaPreferences(application)
    private val authManager = GoogleAuthManager(application)
    private val cloudSync = CloudSyncRepository(application, networkTracker = networkUsageTracker)
    private val updateChecker = GitHubUpdateChecker(networkTracker = networkUsageTracker)
    private val maintenanceEngine = SystemMaintenanceEngine(application, db)

    // Integrated Cognitive Architecture (COE / HCMS / WKCE / OIM / ACO / AIDE / ATEE / CLMD)
    private val connectivityOrchestrator = ConnectivityOrchestrator(application)
    private val cognitiveMemory = CognitiveMemoryEngine(db)
    private val webKnowledgeEngine = WebKnowledgeEngine(db)
    private val offlineEngine = OfflineIntelligenceEngine(application, db)
    private val developmentEngine = AiDevelopmentEngine(application)
    private val taskEngine = AutonomousTaskEngine(db)
    private val backupManager = MemoryBackupManager(db)

    // ASSISTENTE AI 3.0–4.2 Agentic Engines (reusing shared core services — zero duplicate models)
    private val liveWebSearchClient = LiveWebSearchClient(networkUsageTracker)
    private val codingAgent = CodingAgentEngine(developmentEngine)
    private val ragEngine = LocalRagEngine(db)
    private val webResearchEngine = WebResearchEngine(liveWebSearchClient, networkUsageTracker)
    val functionCallingEngine = FunctionCallingEngine(
        db = db,
        codingAgent = codingAgent,
        ragEngine = ragEngine,
        cognitiveMemory = cognitiveMemory,
        webSearchClient = liveWebSearchClient,
        webResearch = webResearchEngine,
        skillsEngine = skillsEngine,
        offlineEngine = offlineEngine
    )
    private val aiRepository = DarkAiRepository(
        networkTracker = networkUsageTracker,
        webSearchClient = liveWebSearchClient,
        functionCallingEngine = functionCallingEngine
    )
    private val reasoningEngine = AgenticReasoningEngine(functionCallingEngine)
    private val selfImprovementEngine = SelfImprovementEngine(db, codingAgent)

    // ASSISTENTE AI 3.2 Real Local Intelligence Engine (LiteRT-LM 0.21.0)
    val localResourceManager = LocalInferenceResourceManager(application)
    val localLlmEngine = LocalLanguageModelEngine(application, localResourceManager)
    val localModelManager = LocalModelManager(application, db, networkUsageTracker)

    val localResourceSnapshot: StateFlow<LocalResourceSnapshot> = localResourceManager.snapshot
    val localEngineStatus: StateFlow<LocalEngineStatus> = localLlmEngine.status
    val localLoadedModelName: StateFlow<String?> = localLlmEngine.loadedModelName
    val localEngineLastError: StateFlow<String?> = localLlmEngine.lastError
    val modelDownloadProgress: StateFlow<ModelDownloadProgress> = localModelManager.downloadProgress

    // ASSISTENTE AI 3.3 / 3.4 / 3.5 / 4.0 / 4.1 / 4.2 Consolidated Engines
    val voiceConversationEngine = NaturalVoiceConversationEngine()
    val codePatchManager = CodePatchManager(codingAgent)
    val debuggingEngine = AutonomousDebuggingEngine(codingAgent, codePatchManager)
    val projectIndexer = ProjectContextIndexer(codingAgent)
    val experienceMemoryEngine = ExperienceMemoryEngine(db)
    val persistentTaskManager = PersistentTaskManager(db)
    val selfEvaluationEngine = SelfEvaluationEngine()
    val mcpConnectorRegistry = McpConnectorRegistry()
    val multiAgentEngine = MultiAgentOrchestrationEngine(
        reasoningEngine = reasoningEngine,
        functionCalling = functionCallingEngine,
        persistentTaskManager = persistentTaskManager,
        selfEvaluator = selfEvaluationEngine,
        defaultCorrectionPlanner = MultiAgentOrchestrationEngine.buildSafeCorrectionPlanner(1L)
    )
    val multiAgentState: StateFlow<MultiAgentRunState> = multiAgentEngine.state

    private val _persistentTasks = MutableStateFlow<List<PersistentTaskState>>(emptyList())
    val persistentTasks: StateFlow<List<PersistentTaskState>> = _persistentTasks.asStateFlow()

    private val _projectIndexSummary = MutableStateFlow<ProjectIndexSummary?>(null)
    val projectIndexSummary: StateFlow<ProjectIndexSummary?> = _projectIndexSummary.asStateFlow()

    private val _projectSearchHits = MutableStateFlow<List<ProjectSearchHit>>(emptyList())
    val projectSearchHits: StateFlow<List<ProjectSearchHit>> = _projectSearchHits.asStateFlow()

    private val _lastDebugReport = MutableStateFlow<DebugReport?>(null)
    val lastDebugReport: StateFlow<DebugReport?> = _lastDebugReport.asStateFlow()

    private val _managedPatches = MutableStateFlow<List<ManagedCodePatch>>(emptyList())
    val managedPatches: StateFlow<List<ManagedCodePatch>> = _managedPatches.asStateFlow()

    private val _hybridRouterState = MutableStateFlow(HybridRouterState.ONLINE_REMOTE)
    val hybridRouterState: StateFlow<HybridRouterState> = _hybridRouterState.asStateFlow()

    private val _operationalTrace = MutableStateFlow(OperationalTrace())
    val operationalTrace: StateFlow<OperationalTrace> = _operationalTrace.asStateFlow()

    private val _agentLastReport = MutableStateFlow<AgentRunReport?>(null)
    val agentLastReport: StateFlow<AgentRunReport?> = _agentLastReport.asStateFlow()

    private val _improvementProposals = MutableStateFlow<List<ImprovementProposal>>(emptyList())
    val improvementProposals: StateFlow<List<ImprovementProposal>> = _improvementProposals.asStateFlow()

    private val _voiceNavEvent = MutableStateFlow<String?>(null)
    val voiceNavEvent: StateFlow<String?> = _voiceNavEvent.asStateFlow()

    val voiceSettings: StateFlow<VoiceAssistantSettings> = personaPreferences.voiceAssistantSettingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, VoiceAssistantSettings())

    val connectivitySnapshot: StateFlow<ConnectivitySnapshot> = connectivityOrchestrator.snapshot
    val networkUsage: StateFlow<NetworkUsageSnapshot> = networkUsageTracker.snapshot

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

    private val _deviceResourceProfile = MutableStateFlow(offlineEngine.profileDevice())
    val deviceResourceProfile: StateFlow<DeviceResourceProfile> = _deviceResourceProfile.asStateFlow()

    private val _storageStats = MutableStateFlow<MemoryStorageStats?>(null)
    val storageStats: StateFlow<MemoryStorageStats?> = _storageStats.asStateFlow()

    private val _lastCodeAnalysis = MutableStateFlow<CodeAnalysisResult?>(null)
    val lastCodeAnalysis: StateFlow<CodeAnalysisResult?> = _lastCodeAnalysis.asStateFlow()

    private val _projectFeedback = MutableStateFlow<String?>(null)
    val projectFeedback: StateFlow<String?> = _projectFeedback.asStateFlow()

    private var cloudCommandsJob: Job? = null
    private var cloudPersonaJob: Job? = null

    private val voiceController: VoiceController = VoiceController(
        context = application,
        onFinalSpeech = { transcript ->
            handleSpokenCommand(transcript)
        },
        onSpeechError = { errorMessage ->
            _coreState.update {
                val keepThinking = activeGenerationJob?.isActive == true
                it.copy(
                    status = if (keepThinking) AssistantStatus.THINKING else AssistantStatus.IDLE,
                    bannerMessage = errorMessage
                )
            }
        },
        onWakeStateStatusMessage = { msg ->
            _coreState.update { it.copy(bannerMessage = msg) }
        }
    )

    val voiceTelemetry: StateFlow<VoiceAssistantTelemetry> = voiceController.voiceTelemetry
    val availableVoices: StateFlow<List<AvailableVoiceOption>> = voiceController.availableVoices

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

    private val _pendingBrowserNavigation = MutableStateFlow(false)
    val pendingBrowserNavigation: StateFlow<Boolean> = _pendingBrowserNavigation.asStateFlow()

    private val browserRepository by lazy { BrowserRepository(application) }
    val browserManager: BrowserManager by lazy {
        BrowserManager(
            context = application,
            repository = browserRepository,
            webResearchEngine = webResearchEngine,
            aiRepository = aiRepository,
            webKnowledgeEngine = webKnowledgeEngine,
            onSaveMemory = { title, content, _ ->
                addMemory(MemoryType.SEMANTIC, title, content)
            },
            allowWebSearchProvider = { personalityProfile.value.allowAutoWebSearch },
            isOnlineProvider = { connectivitySnapshot.value.status == ConnectivityStatus.ONLINE },
            scope = viewModelScope
        )
    }
    val browserUiState: StateFlow<BrowserUiState> by lazy { browserManager.uiState }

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

    val personalityProfile: StateFlow<AdaptivePersonalityProfile> = personaPreferences.personalityProfileFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = AdaptivePersonalityProfile()
        )

    val historyEntries: StateFlow<List<ChatEntry>> = dao.observeAll()
        .map { rows -> rows.map { it.toChatEntry() } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val memoryEntries: StateFlow<List<MemoryItem>> = memoryDao.observeAll()
        .map { rows -> rows.map { it.toDomain() } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val webKnowledgeEntries: StateFlow<List<WebKnowledgeItem>> = webKnowledgeDao.observeAll()
        .map { rows -> rows.map { it.toDomain() } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val projects: StateFlow<List<AssistantProjectItem>> = projectDao.observeAll()
        .map { rows -> rows.map { it.toDomain() } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val executionLogs: StateFlow<List<ExecutionLogItem>> = executionLogDao.observeAll()
        .map { rows -> rows.map { it.toDomain() } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val localModels: StateFlow<List<LocalModelItem>> = localModelDao.observeAll()
        .map { rows -> rows.map { it.toDomain() } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val dynamicSkills: StateFlow<List<DynamicSkillModule>> = combine(
        personaPreferences.disabledSkillsFlow,
        executionLogs
    ) { disabled, logs ->
        val counts = logs.groupingBy { it.skillId }.eachCount()
        DynamicSkillSystem.initialModules.map { mod ->
            mod.copy(
                enabled = mod.id !in disabled,
                executionCount = counts[mod.id] ?: 0
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DynamicSkillSystem.initialModules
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
        webKnowledgeEntries,
        connectivitySnapshot,
        personalityProfile
    ) { core, mems, webs, conn, profile ->
        val latency = core.latestExchange?.totalResponseMs?.let { DarkAiRepository.formatLatency(it) } ?: "—"
        val modelReady = localModels.value.any { it.isSelected && it.isAvailable }
        val runtimeOk = offlineEngine.inferenceEngine.isRuntimeAvailable
        listOf(
            ModuleDiagnostic(
                id = "hie",
                name = "HIE • Inteligência Híbrida",
                role = "Gemini online + adaptador offline honesto",
                statusLabel = "${conn.status.label} • $latency",
                isActive = true
            ),
            ModuleDiagnostic(
                id = "hcms",
                name = "HCMS • Memória Cognitiva",
                role = "Camadas 1/2/3 em Room v3 com GZIP",
                statusLabel = "${mems.count { it.supersededById == null }} consolidadas",
                isActive = true
            ),
            ModuleDiagnostic(
                id = "wkce",
                name = "WKCE • Conhecimento Web",
                role = "Fontes verificadas salvas para uso offline",
                statusLabel = "${webs.size} registros",
                isActive = true
            ),
            ModuleDiagnostic(
                id = "oim",
                name = "OIM • Inteligência Offline",
                role = if (runtimeOk) "Runtime nativo ativo" else "Metadados e memória offline (sem runtime LLM)",
                statusLabel = if (modelReady) "Modelo selecionado" else "Sem modelo",
                isActive = runtimeOk || modelReady
            ),
            ModuleDiagnostic(
                id = "ape",
                name = "APE • Personalidade",
                role = "Evolução gradual persistente",
                statusLabel = "${profile.evolutionCount} adaptações",
                isActive = true
            ),
            ModuleDiagnostic(
                id = "aide",
                name = "AIDE • Desenvolvimento",
                role = "Análise estática e sandbox isolado",
                statusLabel = "${projects.value.size} projetos",
                isActive = true
            ),
            ModuleDiagnostic(
                id = "atee",
                name = "ATEE • Execução Supervisionada",
                role = "Planejamento, execução, verificação e log",
                statusLabel = profile.autonomyLevel.label,
                isActive = true
            ),
            ModuleDiagnostic(
                id = "aco",
                name = "ACO • Conectividade",
                role = "Transição automática online/offline",
                statusLabel = if (conn.pendingSyncCount > 0) "${conn.pendingSyncCount} na fila" else conn.status.label,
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
        connectivityOrchestrator.start()
        viewModelScope.launch {
            connectivitySnapshot.collect { snap ->
                _coreState.update { it.copy(connectivityStatus = snap.status) }
                if (snap.status == ConnectivityStatus.ONLINE &&
                    personalityProfile.value.allowCloudSync &&
                    cloudAccount.value.isSignedIn &&
                    snap.pendingSyncCount > 0
                ) {
                    flushPendingSyncQueue()
                }
            }
        }
        viewModelScope.launch {
            pendingSyncDao.observeCount().collect { count ->
                connectivityOrchestrator.updatePendingSyncCount(count)
            }
        }
        viewModelScope.launch {
            if (evolutionDao.count() == 0) {
                evolutionDao.insert(
                    SkillEvolutionEntity(
                        skillId = "identity_intro",
                        version = "2.0",
                        title = "Reestruturação ASSISTENTE 2.0",
                        summary = "Arquitetura cognitiva híbrida integrada: HCMS, CLMD, WKCE, OIM, ACO, APE, DSS, AIDE e ATEE.",
                        justification = "Evolução estrutural para IA pessoal adaptativa, persistente, transparente e supervisionada.",
                        safetyCheckPassed = true,
                        testStatus = EvolutionTestStatus.PASSED.name,
                        approvalStatus = EvolutionApprovalStatus.APPLIED.name,
                        riskLevel = EvolutionRiskLevel.LOW.name,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
            }
            refreshStorageStats()
            _improvementProposals.value = runCatching { selfImprovementEngine.loadPersistedProposals() }.getOrDefault(emptyList())
            _persistentTasks.value = runCatching { persistentTaskManager.listTasks() }.getOrDefault(emptyList())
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
        viewModelScope.launch {
            personaPreferences.voiceAssistantSettingsFlow.collect { vSettings ->
                voiceController.applyVoiceSettings(vSettings)
            }
        }
        viewModelScope.launch {
            personaPreferences.personalityProfileFlow.collect { profile ->
                cloudSync.allowSync = profile.allowCloudSync
                if (!profile.allowCloudSync) {
                    stopCloudListeners()
                }
            }
        }
        viewModelScope.launch {
            val allowSyncNow = personaPreferences.personalityProfileFlow.first().allowCloudSync
            cloudSync.allowSync = allowSyncNow
            val existingAccount = authManager.refreshAccountState()
            if (allowSyncNow && existingAccount.isSignedIn && !existingAccount.uid.isNullOrBlank()) {
                startCloudListeners(existingAccount.uid)
            }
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
                "Auto-ajustes visuais do ASSISTENTE ativados (com reversão de 1 toque)."
            } else {
                "Alterações visuais do ASSISTENTE agora aguardam sua aprovação."
            }
        }
    }

    fun applyPendingUiAdjustment() {
        val patch = _pendingUiAdjustment.value ?: return
        _pendingUiAdjustment.value = null
        applyUiPatch(patch, source = "ASSISTENTE (aprovado)")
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
            val msg = if (source.startsWith("ASSISTENTE")) {
                "Interface ajustada pelo ASSISTENTE ($description). Reversível na aba Manutenção."
            } else {
                "Interface atualizada: $description."
            }
            _maintenanceFeedback.value = msg
            if (source.startsWith("ASSISTENTE")) {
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
        if (!cloudSync.allowSync) {
            stopCloudListeners()
            return
        }
        stopCloudListeners()
        cloudCommandsJob = viewModelScope.launch {
            cloudSync.observeCommands(userId).collect { cloudRecords ->
                if (!cloudSync.allowSync) return@collect
                for (record in cloudRecords) {
                    val (resolvedUser, _) = record.resolvedTexts()
                    val exists = dao.countByTimestampAndUserText(record.timestampMs, resolvedUser) +
                        if (record.userText != resolvedUser) {
                            dao.countByTimestampAndUserText(record.timestampMs, record.userText)
                        } else {
                            0
                        }
                    if (exists == 0) {
                        dao.insert(record)
                    }
                }
            }
        }
        cloudPersonaJob = viewModelScope.launch {
            cloudSync.observePersona(userId).collect { remoteSettings ->
                if (!cloudSync.allowSync) return@collect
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
                    val syncAllowed = personaPreferences.personalityProfileFlow.first().allowCloudSync
                    cloudSync.allowSync = syncAllowed
                    if (syncAllowed) {
                        startCloudListeners(uid)
                        syncCloudNowInternal(onFeedback = { onFeedback("Conta Google vinculada. $it") })
                    } else {
                        val msg = "Conta Google vinculada. Sincronização em nuvem desativada por privacidade; ative em Sistema → Privacidade para enviar dados."
                        _cloudStatusMessage.value = msg
                        onFeedback(msg)
                    }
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
        val syncAllowed = personaPreferences.personalityProfileFlow.first().allowCloudSync
        cloudSync.allowSync = syncAllowed
        if (!syncAllowed) {
            stopCloudListeners()
            val msg = "Sincronização em nuvem bloqueada: ative a autorização explícita em Sistema → Privacidade."
            _cloudStatusMessage.value = msg
            onFeedback(msg)
            return
        }
        val account = authManager.refreshAccountState()
        if (!account.isSignedIn) {
            onFeedback("Vincule uma conta Google para sincronizar na nuvem.")
            return
        }
        _isSyncingCloud.value = true
        try {
            val localRecords = dao.getAllOnce().map { record ->
                val (u, a) = record.resolvedTexts()
                if (record.userText == u && record.aiText == a) record
                else record.copy(userText = u, aiText = a)
            }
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

    fun onAppForegrounded() {
        voiceController.onAppForegrounded()
    }

    fun onAppBackgrounded() {
        voiceController.onAppBackgrounded()
        browserManager.suspendAllTabsForBackground()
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

    fun consumeVoiceNavEvent() {
        _voiceNavEvent.value = null
    }

    fun onMicPermissionRevoked() {
        voiceController.onPermissionRevoked()
        viewModelScope.launch {
            val current = personaPreferences.voiceAssistantSettingsFlow.first()
            if (current.activeListeningEnabled) {
                personaPreferences.saveVoiceAssistantSettings(current.copy(activeListeningEnabled = false))
            }
        }
    }

    fun setWakeWordListeningEnabled(enabled: Boolean, onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch {
            val current = personaPreferences.voiceAssistantSettingsFlow.first()
            val updated = current.copy(activeListeningEnabled = enabled)
            personaPreferences.saveVoiceAssistantSettings(updated)
            val started = voiceController.setActiveListeningEnabled(enabled)
            if (enabled && !started) {
                personaPreferences.saveVoiceAssistantSettings(current.copy(activeListeningEnabled = false))
                val reason = voiceController.voiceTelemetry.value.lastErrorMessage
                    ?: "Não foi possível ativar a escuta local neste dispositivo."
                onFeedback(reason)
            } else if (enabled) {
                onFeedback("Escuta ativa iniciada: diga \"ASSISTENTE\".")
            } else {
                onFeedback("Escuta ativa desativada.")
            }
        }
    }

    fun updateVoiceAssistantSettings(transform: (VoiceAssistantSettings) -> VoiceAssistantSettings) {
        viewModelScope.launch {
            val current = personaPreferences.voiceAssistantSettingsFlow.first()
            val next = transform(current)
            personaPreferences.saveVoiceAssistantSettings(next)
            voiceController.applyVoiceSettings(next)
        }
    }

    fun interruptVoiceResponse() {
        voiceController.interruptResponse()
    }

    private fun handleSpokenCommand(transcript: String) {
        when (val intent = VoiceCommandRouter.route(transcript)) {
            VoiceIntent.StopSpeakingOrListening -> {
                stopVoiceOrSpeech()
                voiceController.interruptResponse()
            }
            VoiceIntent.QueryTime -> {
                val tel = skillsEngine.readTelemetry()
                val reply = "Agora são ${tel.formattedTime}, ${tel.formattedDate}."
                respondLocally(transcript, reply, "Consulta local de horário")
            }
            VoiceIntent.QueryLastConversation -> {
                viewModelScope.launch {
                    val last = runCatching { dao.getAllOnce().firstOrNull() }.getOrNull()
                    val reply = if (last != null) {
                        val (u, a) = last.resolvedTexts()
                        "Sua última conversa foi: \"${u.take(100)}\". Eu respondi: \"${a.take(160)}\"."
                    } else {
                        "Ainda não há conversas salvas no histórico local."
                    }
                    respondLocally(transcript, reply, "Histórico local")
                }
            }
            VoiceIntent.OpenProjects -> {
                _voiceNavEvent.value = "projects"
                respondLocally(transcript, "Abrindo seus projetos.", "Navegação por voz")
            }
            VoiceIntent.OpenSettings -> {
                _voiceNavEvent.value = "persona"
                respondLocally(transcript, "Abrindo as configurações do sistema.", "Navegação por voz")
            }
            VoiceIntent.OpenMemory -> {
                _voiceNavEvent.value = "memory"
                respondLocally(transcript, "Abrindo sua memória persistente.", "Navegação por voz")
            }
            VoiceIntent.OpenHistory -> {
                _voiceNavEvent.value = "history"
                respondLocally(transcript, "Abrindo o histórico de conversas.", "Navegação por voz")
            }
            VoiceIntent.OpenBrowser -> {
                _voiceNavEvent.value = "browser"
                respondLocally(transcript, "Abrindo o navegador integrado.", "Navegação por voz")
            }
            is VoiceIntent.ForwardToOrchestrator -> {
                sendCommand(intent.commandText, InputModality.VOICE)
            }
        }
    }

    private fun respondLocally(userText: String, replyText: String, label: String) {
        val now = System.currentTimeMillis()
        val settings = personaSettings.value
        _operationalTrace.value = OperationalTrace(
            stage = PipelineStage.RESPONSE,
            intentLabel = label,
            modelLabel = "Local (sem rede)",
            isOffline = true,
            activeTool = label,
            resultSummary = replyText.take(120),
            timestampMs = now
        )
        _coreState.update {
            it.copy(
                status = if (settings.autoSpeak) AssistantStatus.SPEAKING else AssistantStatus.IDLE,
                latestExchange = ChatEntry(
                    id = now,
                    userText = userText,
                    aiText = replyText,
                    timestampMs = now,
                    modality = InputModality.VOICE,
                    skillLabel = label,
                    isOfflineResponse = true
                )
            )
        }
        if (settings.autoSpeak) {
            voiceController.speak(replyText, settings.voicePitch, settings.voiceRate)
        } else {
            voiceController.notifyResponseFinishedIfNotSpeaking()
        }
    }

    fun runAgentDiagnosticPlan(objective: String = "Analisar projeto e status do dispositivo") {
        viewModelScope.launch {
            val profile = personaPreferences.personalityProfileFlow.first()
            val defaultProjectId = runCatching { db.assistantProjectDao().getAllOnce().firstOrNull()?.id }.getOrNull() ?: 1L
            _operationalTrace.value = OperationalTrace(
                stage = PipelineStage.PLANNING,
                intentLabel = "Plano multiagente",
                modelLabel = "Agente Local 4.2",
                isOffline = !profile.allowAutoWebSearch,
                timestampMs = System.currentTimeMillis()
            )
            val steps = reasoningEngine.planForObjective(
                objective = objective,
                defaultProjectId = defaultProjectId,
                allowWebSearch = profile.allowAutoWebSearch
            )
            val task = runCatching {
                persistentTaskManager.createTask(
                    objective = objective,
                    planSteps = steps.map { it.description },
                    authorizationGranted = true
                )
            }.getOrNull()
            val report = reasoningEngine.executePlan(
                objective = objective,
                plannedSteps = steps,
                allowWebSearch = profile.allowAutoWebSearch,
                allowSensitiveWrites = false,
                correctionPlanner = MultiAgentOrchestrationEngine.buildSafeCorrectionPlanner(defaultProjectId)
            )
            val evaluation = selfEvaluationEngine.evaluate(report)
            if (task != null) {
                if (report.finalPhase == com.example.agent.AgentPhase.FAILED) {
                    persistentTaskManager.failTask(task.taskId, evaluation.summary)
                } else if (report.finalPhase == com.example.agent.AgentPhase.BLOCKED_PERMISSION) {
                    persistentTaskManager.pauseTask(task.taskId, "Aguardando autorização explícita")
                } else {
                    persistentTaskManager.completeTask(task.taskId, evaluation.summary)
                }
            }
            refreshPersistentTasks()
            _agentLastReport.value = report
            _operationalTrace.value = OperationalTrace(
                stage = if (report.finalPhase == com.example.agent.AgentPhase.FAILED) PipelineStage.ERROR else PipelineStage.RESPONSE,
                intentLabel = "Plano multiagente",
                modelLabel = "Agente Local 4.2",
                isOffline = !profile.allowAutoWebSearch,
                activeTool = report.steps.lastOrNull()?.toolName,
                memoryCitations = report.citations,
                resultSummary = evaluation.summary,
                timestampMs = System.currentTimeMillis()
            )
        }
    }

    fun inspectSelfImprovements(onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch {
            val defaultProjectId = runCatching { db.assistantProjectDao().getAllOnce().firstOrNull()?.id }.getOrNull() ?: 1L
            val found = selfImprovementEngine.inspectAndPropose(defaultProjectId)
            _improvementProposals.value = selfImprovementEngine.listProposals()
            onFeedback(
                if (found.isEmpty()) "Nenhuma correção pendente encontrada no sandbox."
                else "${found.size} proposta(s) de patch gerada(s) e salva(s) no banco local."
            )
        }
    }

    fun applyImprovementProposal(proposalId: String, onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch {
            val res = selfImprovementEngine.applyProposalPersistent(proposalId, userApproved = true)
            _improvementProposals.value = selfImprovementEngine.listProposals()
            res.fold(
                onSuccess = { onFeedback("Patch aplicado em '${it.targetFileName}' com backup para reversão.") },
                onFailure = { onFeedback(it.localizedMessage ?: "Falha ao aplicar patch.") }
            )
        }
    }

    fun rollbackImprovementProposal(proposalId: String, onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch {
            val res = selfImprovementEngine.rollbackProposalPersistent(proposalId)
            _improvementProposals.value = selfImprovementEngine.listProposals()
            res.fold(
                onSuccess = { onFeedback("Alteração revertida em '${it.targetFileName}'.") },
                onFailure = { onFeedback(it.localizedMessage ?: "Falha ao reverter patch.") }
            )
        }
    }

    // ---- v4.2 Coding Agent UI Integration (Indexer, Search, Autonomous Debug, CodePatchManager) ----

    fun indexSelectedProject(projectId: Long, onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val summary = projectIndexer.indexProject(projectId)
            _projectIndexSummary.value = summary
            val msg = "Projeto indexado: ${summary.files.size} arquivo(s), ${summary.totalLines} linha(s)."
            _projectFeedback.value = msg
            withContext(Dispatchers.Main) { onFeedback(msg) }
        }
    }

    fun searchInSelectedProject(projectId: Long, query: String, onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val hits = projectIndexer.searchInProject(projectId, query)
            _projectSearchHits.value = hits
            val msg = "${hits.size} ocorrência(s) encontrada(s) para \"$query\"."
            _projectFeedback.value = msg
            withContext(Dispatchers.Main) { onFeedback(msg) }
        }
    }

    fun runAutonomousDebug(projectId: Long, onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val report = debuggingEngine.diagnoseAndPropose(
                projectId = projectId,
                userAuthorizedApply = false
            )
            _lastDebugReport.value = report
            _managedPatches.value = codePatchManager.listPatches()
            _projectFeedback.value = report.summary
            withContext(Dispatchers.Main) { onFeedback(report.summary) }
        }
    }

    fun approveAndApplyPatch(patchId: String, onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val approved = codePatchManager.approvePatch(patchId)
            val result = approved.mapCatching { codePatchManager.applyPatch(patchId).getOrThrow() }
            _managedPatches.value = codePatchManager.listPatches()
            val msg = result.fold(
                onSuccess = { "Patch aplicado (${it.affectedFiles.joinToString()}): ${it.testSummary}" },
                onFailure = { it.localizedMessage ?: "Falha ao aplicar patch." }
            )
            _projectFeedback.value = msg
            withContext(Dispatchers.Main) { onFeedback(msg) }
        }
    }

    fun rollbackManagedPatch(patchId: String, onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = codePatchManager.rollbackPatch(patchId)
            _managedPatches.value = codePatchManager.listPatches()
            val msg = result.fold(
                onSuccess = { "Patch revertido com segurança (${it.affectedFiles.joinToString()})." },
                onFailure = { it.localizedMessage ?: "Falha ao reverter patch." }
            )
            _projectFeedback.value = msg
            withContext(Dispatchers.Main) { onFeedback(msg) }
        }
    }

    fun refreshPersistentTasks() {
        viewModelScope.launch {
            _persistentTasks.value = runCatching { persistentTaskManager.listTasks() }.getOrDefault(emptyList())
        }
    }

    fun resumePersistentTask(taskId: Long, onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch {
            val task = persistentTaskManager.getTask(taskId) ?: return@launch
            val defaultProjectId = runCatching { db.assistantProjectDao().getAllOnce().firstOrNull()?.id }.getOrNull() ?: 1L
            val isOnline = connectivitySnapshot.value.status == ConnectivityStatus.ONLINE
            val profile = personaPreferences.personalityProfileFlow.first()
            val report = multiAgentEngine.orchestrate(
                objective = task.objective,
                projectId = defaultProjectId,
                isOnline = isOnline,
                allowWebSearch = profile.allowAutoWebSearch,
                resumeFromTaskId = taskId
            )
            _agentLastReport.value = report
            refreshPersistentTasks()
            onFeedback(report.summary)
        }
    }

    fun cancelPersistentTask(taskId: Long, onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch {
            persistentTaskManager.cancelTask(taskId)
            refreshPersistentTasks()
            onFeedback("Tarefa #$taskId cancelada.")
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

    fun consumeBrowserNavigation() {
        _pendingBrowserNavigation.value = false
    }

    fun openUrlInIntegratedBrowser(url: String, requireConfirmation: Boolean = false) {
        val ok = browserManager.requestAiNavigation(
            rawTarget = url,
            reason = "Link aberto a partir da conversa",
            requireConfirmation = requireConfirmation
        )
        if (ok) {
            _pendingBrowserNavigation.value = true
        }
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

        val browserCmd = BrowserSecurityPolicy.parseBrowserCommand(cleaned)
        if (browserCmd != null) {
            _coreState.update { it.copy(inputText = "", partialTranscript = "") }
            when (browserCmd) {
                BrowserChatCommand.OpenBrowser -> {
                    _pendingBrowserNavigation.value = true
                    respondLocally(cleaned, "Abrindo o navegador integrado.", "Navegador")
                }
                is BrowserChatCommand.NavigateTo -> {
                    val requireAuth = personalityProfile.value.autonomyLevel != AutonomyLevel.ASSISTED
                    val ok = browserManager.requestAiNavigation(
                        rawTarget = browserCmd.rawTarget,
                        reason = "Solicitação por chat/voz",
                        requireConfirmation = requireAuth
                    )
                    if (ok) {
                        _pendingBrowserNavigation.value = true
                        respondLocally(
                            cleaned,
                            if (requireAuth) "Navegador aberto. Confirme a navegação solicitada." else "Abrindo ${browserCmd.rawTarget} no navegador.",
                            "Navegador supervisionado"
                        )
                    } else {
                        respondLocally(cleaned, "Endereço bloqueado pela política de segurança do navegador.", "Segurança web")
                    }
                }
                is BrowserChatCommand.SearchInBrowser -> {
                    val ok = browserManager.submitAddressOrSearch(browserCmd.query)
                    if (ok) {
                        _pendingBrowserNavigation.value = true
                        respondLocally(cleaned, "Pesquisando \"${browserCmd.query}\" no navegador integrado.", "Pesquisa web")
                    } else {
                        respondLocally(cleaned, "Pesquisa web desativada nas configurações.", "Privacidade web")
                    }
                }
                BrowserChatCommand.SummarizeCurrent -> {
                    _pendingBrowserNavigation.value = true
                    browserManager.requestExtractAndSummarize()
                    respondLocally(cleaned, "Lendo e resumindo a página atual no navegador.", "Leitura segura")
                }
                BrowserChatCommand.AnalyzeCurrent -> {
                    _pendingBrowserNavigation.value = true
                    browserManager.requestExtractAndAnalyze()
                    respondLocally(cleaned, "Analisando o conteúdo da página atual com isolamento de segurança.", "Análise web")
                }
                BrowserChatCommand.CompareSourcesCurrent -> {
                    _pendingBrowserNavigation.value = true
                    browserManager.compareSources()
                    respondLocally(cleaned, "Comparando fontes no ASSISTENTE BROWSER.", "Verificação de fontes")
                }
                BrowserChatCommand.ExtractLinksCurrent -> {
                    _pendingBrowserNavigation.value = true
                    browserManager.showLinksFromCurrentPage()
                    respondLocally(cleaned, "Extraindo links seguros da página atual.", "Extração web")
                }
                BrowserChatCommand.SaveCurrentToMemory -> {
                    _pendingBrowserNavigation.value = true
                    browserManager.requestSaveCurrentToMemory()
                    respondLocally(cleaned, "Confirme no navegador para salvar o resumo na memória.", "Memória supervisionada")
                }
            }
            return
        }

        val fileCreationReq = AiDevelopmentEngine.parseChatFileCreationRequest(cleaned)
        if (fileCreationReq != null) {
            handleChatFileCreation(fileCreationReq, cleaned, modality)
            return
        }

        val memoryCommand = CognitiveMemoryEngine.parseMemoryManagementCommand(cleaned)
        if (memoryCommand != null) {
            handleMemoryManagementCommand(memoryCommand, cleaned, modality)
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
            voiceController.notifyProcessingStarted()
            _operationalTrace.value = OperationalTrace(
                stage = PipelineStage.INPUT,
                intentLabel = "Processando entrada",
                timestampMs = System.currentTimeMillis()
            )
            val connSnapshot = connectivityOrchestrator.refresh()
            val profile = personaPreferences.personalityProfileFlow.first()
            _operationalTrace.value = _operationalTrace.value.copy(stage = PipelineStage.MEMORY_RETRIEVAL)
            val activeMemory = runCatching { cognitiveMemory.retrieveActiveMemory(cleaned) }
                .getOrNull()
            val ragPacket = runCatching { ragEngine.retrieveContext(cleaned, maxDocuments = 5, maxBudgetChars = 2_000) }
                .getOrNull()
            val activeProjectName = activeMemory?.activeProjects?.firstOrNull()?.name
            val relevantExperiences = runCatching {
                experienceMemoryEngine.findRelevantExperiences(cleaned, projectScope = activeProjectName, maxResults = 3)
            }.getOrDefault(emptyList())
            val experienceAddendum = if (relevantExperiences.isNotEmpty()) {
                "\n\n[Experiências Anteriores Relevantes]\n" +
                    relevantExperiences.joinToString("\n") { "- ${it.title}: ${it.content.take(180)}" }
            } else {
                ""
            }
            val contextualizedInput = voiceConversationEngine.buildContextualizedPrompt(cleaned) + experienceAddendum
            val selectedModel = runCatching {
                localModelDao.getAllOnce().firstOrNull { it.isSelected && it.isAvailable }?.toDomain()
            }.getOrNull()
            val hasReadyLocalModel = selectedModel != null && offlineEngine.inferenceEngine.isRuntimeAvailable
            val route = CognitiveOrchestrator.decideRoute(
                connectivity = connSnapshot.status,
                preferredMode = profile.preferredMode,
                hasReadyLocalModel = hasReadyLocalModel
            )
            val isOfflineRoute = route != CognitiveOrchestrator.RouteDecision.ONLINE_REMOTE
            _operationalTrace.value = OperationalTrace(
                stage = PipelineStage.MODEL_SELECTION,
                intentLabel = ragPacket?.intentLabel ?: "consulta_geral",
                modelLabel = when (route) {
                    CognitiveOrchestrator.RouteDecision.ONLINE_REMOTE -> "Gemini Online"
                    CognitiveOrchestrator.RouteDecision.OFFLINE_LOCAL_MODEL -> selectedModel?.displayName ?: "Modelo Local"
                    CognitiveOrchestrator.RouteDecision.OFFLINE_MEMORY_ONLY -> "Memória Local (sem LLM)"
                },
                isOffline = isOfflineRoute,
                activeTool = skillResult?.title,
                memoryCitations = ragPacket?.citations.orEmpty(),
                timestampMs = System.currentTimeMillis()
            )

            _coreState.update { it.copy(activeMemoryHits = activeMemory?.totalMatched ?: 0) }

            suspend fun persistAndAdapt(
                replyText: String,
                effectiveConn: ConnectivityStatus,
                isOffline: Boolean,
                modelUsed: String?,
                firstTokenMs: Long? = null,
                totalMs: Long? = null,
                webSources: List<com.example.model.WebSourceLink> = emptyList(),
                webSearchQueries: List<String> = emptyList(),
                groundedAtLabel: String? = null,
                searchEngineLabel: String? = null,
                reaction: HologramReaction? = null
            ) {
                conversationHistory.add(content("user") { text(cleaned) })
                conversationHistory.add(content("model") { text(replyText) })
                if (conversationHistory.size > 12) {
                    repeat(2) { conversationHistory.removeAt(0) }
                }

                val recordTimestamp = System.currentTimeMillis()
                val saveAttempt = runCatching {
                    cognitiveMemory.saveFullConversationTurn(
                        userText = cleaned,
                        aiText = replyText,
                        modality = modality,
                        skillLabel = skillResult?.title,
                        connectivityMode = effectiveConn,
                        timestampMs = recordTimestamp
                    )
                }
                val savedId = saveAttempt.getOrDefault(-1L)
                val persistenceWarning = saveAttempt.exceptionOrNull()?.let { err ->
                    Log.e(TAG, "Failed to persist conversation turn in SQLite", err)
                    "Resposta exibida, mas houve falha ao salvar no banco local (${err.localizedMessage ?: "erro de persistência"})."
                }

                // Layer 2 CALE consolidation + experience memory + voice conversation turn + gradual APE adaptation
                voiceConversationEngine.recordTurn(cleaned, replyText)
                if (savedId > 0L) {
                    runCatching { cognitiveMemory.consolidateFromUserTurn(cleaned, savedId, recordTimestamp) }
                    if (skillResult != null || !activeProjectName.isNullOrBlank()) {
                        runCatching {
                            experienceMemoryEngine.recordExperience(
                                ExperienceRecord(
                                    problem = cleaned.take(180),
                                    strategy = skillResult?.title ?: "Consulta contextual online/offline",
                                    toolsUsed = listOfNotNull(skillResult?.title, modelUsed),
                                    outcome = if (skillResult?.succeeded != false) "Concluído" else "Falhou",
                                    lessonsLearned = replyText.take(160),
                                    projectScope = activeProjectName
                                )
                            )
                        }
                    }
                }
                runCatching {
                    val evolved = AdaptivePersonalityEngine.adaptFromUserInteraction(profile, cleaned, recordTimestamp)
                    if (evolved != null) personaPreferences.savePersonalityProfile(evolved)
                }
                if (webSources.isNotEmpty()) {
                    runCatching { webKnowledgeEngine.consolidateSources(cleaned, webSources, replyText, recordTimestamp) }
                }
                runCatching { refreshStorageStats() }

                // Authorized cloud sync or offline queue (re-read latest consent to avoid in-flight races)
                val syncAllowedNow = runCatching {
                    personaPreferences.personalityProfileFlow.first().allowCloudSync
                }.getOrDefault(false)
                if (savedId > 0L && syncAllowedNow && cloudSync.allowSync && cloudAccount.value.isSignedIn) {
                    val entity = CommandRecordEntity(
                        id = savedId,
                        userText = cleaned,
                        aiText = replyText,
                        timestampMs = recordTimestamp,
                        modality = modality.name,
                        skillCode = null,
                        skillLabel = skillResult?.title,
                        connectivityMode = effectiveConn.name
                    )
                    if (effectiveConn == ConnectivityStatus.ONLINE) {
                        viewModelScope.launch {
                            val stillAllowed = runCatching {
                                personaPreferences.personalityProfileFlow.first().allowCloudSync
                            }.getOrDefault(false)
                            if (stillAllowed && cloudSync.allowSync) {
                                cloudSync.uploadCommand(entity)
                            }
                        }
                    } else {
                        runCatching {
                            pendingSyncDao.enqueue(
                                com.example.data.PendingSyncEntity(
                                    entityType = "command",
                                    entityId = savedId,
                                    payloadHash = MemoryCompression.dedupKey("sync", "$savedId|$recordTimestamp"),
                                    createdAtMs = recordTimestamp,
                                    authorizedByUser = true
                                )
                            )
                        }
                    }
                }

                val canSpeak = settings.autoSpeak && voiceController.ttsUnavailableMessage.value == null
                val chosenReaction = reaction ?: detectHologramReaction(cleaned, replyText)
                val effectiveSkillLabel = skillResult?.title
                    ?: if (isOffline) "Memória Local (Offline)" else searchEngineLabel?.takeIf { webSources.isNotEmpty() }

                _coreState.update { state ->
                    state.copy(
                        status = if (canSpeak) AssistantStatus.SPEAKING else AssistantStatus.IDLE,
                        searchStatusLabel = null,
                        currentReaction = chosenReaction,
                        connectivityStatus = effectiveConn,
                        bannerMessage = persistenceWarning ?: state.bannerMessage,
                        latestExchange = placeholder.copy(
                            id = if (savedId > 0L) savedId else placeholderId,
                            aiText = replyText,
                            skillLabel = effectiveSkillLabel,
                            isStreaming = false,
                            isError = false,
                            firstTokenMs = firstTokenMs,
                            totalResponseMs = totalMs,
                            modelUsed = modelUsed,
                            webSources = webSources,
                            webSearchQueries = webSearchQueries,
                            groundedAtLabel = groundedAtLabel,
                            searchEngineLabel = searchEngineLabel,
                            connectivityMode = effectiveConn,
                            isOfflineResponse = isOffline
                        )
                    )
                }
                _operationalTrace.value = _operationalTrace.value.copy(
                    stage = PipelineStage.MEMORY_UPDATE,
                    modelLabel = modelUsed ?: _operationalTrace.value.modelLabel,
                    isOffline = isOffline,
                    activeTool = effectiveSkillLabel,
                    resultSummary = if (savedId > 0L) "Resposta verificada e salva (#$savedId)" else "Resposta exibida (aviso de persistência)",
                    errorMessage = persistenceWarning,
                    timestampMs = recordTimestamp
                )
                if (settings.autoSpeak) {
                    voiceController.speak(replyText, settings.voicePitch, settings.voiceRate)
                } else {
                    voiceController.notifyResponseFinishedIfNotSpeaking()
                }
            }

            if (route == CognitiveOrchestrator.RouteDecision.OFFLINE_LOCAL_MODEL && selectedModel != null) {
                val startedMs = System.currentTimeMillis()
                _hybridRouterState.value = HybridRouterState.OFFLINE_LOCAL
                val systemPrompt = buildString {
                    append(AdaptivePersonalityEngine.buildSystemPromptAddendum(profile))
                    if (ragPacket != null && ragPacket.formattedContext.isNotBlank()) {
                        append("\n\n").append(ragPacket.formattedContext)
                    }
                    if (experienceAddendum.isNotBlank()) {
                        append(experienceAddendum)
                    }
                    if (skillResult != null && skillResult.detail.isNotBlank()) {
                        append("\n\nResultado da ferramenta local: ").append(skillResult.detail)
                    }
                }.trim()
                val localPrompt = voiceConversationEngine.buildContextualizedPrompt(cleaned)
                val streamResult = localLlmEngine.generateStreaming(
                    model = selectedModel,
                    systemInstruction = systemPrompt,
                    userPrompt = localPrompt,
                    temperature = if (profile.creativity >= 0.7f) 0.8 else 0.55,
                    onTokenChunk = { partial ->
                        _coreState.update { state ->
                            state.copy(
                                latestExchange = placeholder.copy(
                                    aiText = partial,
                                    isStreaming = true,
                                    modelUsed = selectedModel.displayName,
                                    connectivityMode = ConnectivityStatus.OFFLINE,
                                    isOfflineResponse = true
                                )
                            )
                        }
                    }
                )
                when (streamResult) {
                    is LocalStreamResult.Success -> {
                        persistAndAdapt(
                            replyText = streamResult.fullText,
                            effectiveConn = ConnectivityStatus.OFFLINE,
                            isOffline = true,
                            modelUsed = "${streamResult.modelName} (LiteRT-LM)",
                            firstTokenMs = streamResult.firstTokenMs,
                            totalMs = streamResult.totalMs
                        )
                    }
                    is LocalStreamResult.Cancelled -> {
                        persistAndAdapt(
                            replyText = streamResult.partialText.ifBlank { "Geração local cancelada." },
                            effectiveConn = ConnectivityStatus.OFFLINE,
                            isOffline = true,
                            modelUsed = "${selectedModel.displayName} (cancelado)",
                            totalMs = System.currentTimeMillis() - startedMs
                        )
                    }
                    is LocalStreamResult.Unavailable -> {
                        _hybridRouterState.value = HybridRouterState.MODEL_UNAVAILABLE
                        val (report, offlineSources) = CognitiveOrchestrator.buildHonestOfflineReport(
                            query = cleaned,
                            activeMemory = activeMemory ?: com.example.model.ActiveMemorySnapshot(),
                            skillResultDetail = skillResult?.detail,
                            runtimeUnavailableReason = streamResult.reason
                        )
                        persistAndAdapt(
                            replyText = report,
                            effectiveConn = ConnectivityStatus.OFFLINE,
                            isOffline = true,
                            modelUsed = "HCMS Offline",
                            totalMs = System.currentTimeMillis() - startedMs,
                            webSources = offlineSources,
                            searchEngineLabel = if (offlineSources.isNotEmpty()) "WKCE Offline" else null
                        )
                    }
                    is LocalStreamResult.Failure -> {
                        _hybridRouterState.value = HybridRouterState.OFFLINE_MEMORY_ONLY
                        val (report, offlineSources) = CognitiveOrchestrator.buildHonestOfflineReport(
                            query = cleaned,
                            activeMemory = activeMemory ?: com.example.model.ActiveMemorySnapshot(),
                            skillResultDetail = skillResult?.detail,
                            runtimeUnavailableReason = streamResult.message
                        )
                        persistAndAdapt(
                            replyText = report,
                            effectiveConn = ConnectivityStatus.OFFLINE,
                            isOffline = true,
                            modelUsed = "HCMS Offline",
                            totalMs = System.currentTimeMillis() - startedMs,
                            webSources = offlineSources
                        )
                    }
                }
                return@launch
            }

            if (route == CognitiveOrchestrator.RouteDecision.OFFLINE_MEMORY_ONLY) {
                val (report, offlineSources) = CognitiveOrchestrator.buildHonestOfflineReport(
                    query = cleaned,
                    activeMemory = activeMemory ?: com.example.model.ActiveMemorySnapshot(),
                    skillResultDetail = skillResult?.detail,
                    runtimeUnavailableReason = offlineEngine.inferenceEngine.runtimeDescription
                )
                persistAndAdapt(
                    replyText = report,
                    effectiveConn = ConnectivityStatus.OFFLINE,
                    isOffline = true,
                    modelUsed = "HCMS Offline",
                    totalMs = 0L,
                    webSources = offlineSources,
                    searchEngineLabel = if (offlineSources.isNotEmpty()) "WKCE Offline" else null
                )
                return@launch
            }

            try {
                val replyResult = aiRepository.streamReply(
                    userMessage = contextualizedInput,
                    conversationHistory = conversationHistory.takeLast(8),
                    settings = settings,
                    telemetry = telemetryAfter,
                    skillResult = skillResult,
                    memoryContext = activeMemory?.relevantMemories.orEmpty(),
                    uiConfig = uiConfig.value,
                    personalityProfile = profile,
                    activeMemory = activeMemory,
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

                persistAndAdapt(
                    replyText = reply,
                    effectiveConn = ConnectivityStatus.ONLINE,
                    isOffline = false,
                    modelUsed = replyResult.modelUsed,
                    firstTokenMs = replyResult.firstTokenMs,
                    totalMs = replyResult.totalMs,
                    webSources = replyResult.webSources,
                    webSearchQueries = replyResult.webSearchQueries,
                    groundedAtLabel = replyResult.groundedAtLabel,
                    searchEngineLabel = replyResult.searchEngineLabel,
                    reaction = replyResult.reaction
                )

                // Execute validated live UI adjustment or queue for user approval
                replyResult.uiAdjustment?.let { patch ->
                    if (uiConfig.value.autoApplyUiAdjustments) {
                        applyUiPatch(patch, source = "ASSISTENTE (auto)")
                    } else {
                        _pendingUiAdjustment.value = patch
                        _coreState.update {
                            it.copy(bannerMessage = "Sugestão visual do ASSISTENTE: ${patch.describeChanges()}. Aprove ou descarte abaixo.")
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
                val (report, offlineSources) = CognitiveOrchestrator.buildHonestOfflineReport(
                    query = cleaned,
                    activeMemory = activeMemory ?: com.example.model.ActiveMemorySnapshot(),
                    skillResultDetail = skillResult?.detail,
                    runtimeUnavailableReason = "Tempo esgotado ao contatar o serviço online. Mantive o contexto e busquei na memória local."
                )
                persistAndAdapt(
                    replyText = report,
                    effectiveConn = ConnectivityStatus.LIMITED,
                    isOffline = true,
                    modelUsed = "HCMS Fallback",
                    webSources = offlineSources
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                val raw = e.localizedMessage.orEmpty()
                val lower = raw.lowercase()
                val isNetworkError = "unable to resolve host" in lower || "unknownhost" in lower ||
                    "network" in lower || "failed to connect" in lower || "no address" in lower
                if (isNetworkError) {
                    val (report, offlineSources) = CognitiveOrchestrator.buildHonestOfflineReport(
                        query = cleaned,
                        activeMemory = activeMemory ?: com.example.model.ActiveMemorySnapshot(),
                        skillResultDetail = skillResult?.detail,
                        runtimeUnavailableReason = "Conexão perdida durante a chamada online. ${offlineEngine.inferenceEngine.runtimeDescription}"
                    )
                    persistAndAdapt(
                        replyText = report,
                        effectiveConn = ConnectivityStatus.OFFLINE,
                        isOffline = true,
                        modelUsed = "HCMS Fallback",
                        webSources = offlineSources
                    )
                } else {
                    val msg = raw.ifBlank { "Falha ao se comunicar com o serviço Firebase AI Logic." }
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
                "Olá. Eu sou o ASSISTENTE, sua inteligência artificial pessoal híbrida. Minha memória persistente está pronta para apoiar você."
            PersonaArchetype.EXECUTIVE ->
                "ASSISTENTE versão 2.0 operacional. Indique seu objetivo e entregarei uma análise clara, estruturada e objetiva."
            PersonaArchetype.GOTHIC ->
                "Olá. Eu sou o ASSISTENTE. Opero online e offline com personalidade adaptável ao seu estilo. Como posso ajudar hoje?"
        }
        voiceController.speak(sample, settings.voicePitch, settings.voiceRate)
    }

    // ---- CLMD Storage, Backup, WKCE, OIM, APE, DSS, AIDE, ATEE Controls ----

    fun refreshStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            val dbFile = getApplication<Application>().getDatabasePath(AppDatabase.DATABASE_NAME)
            _storageStats.value = cognitiveMemory.computeStorageStats(dbFile)
        }
    }

    fun refreshDeviceProfile() {
        _deviceResourceProfile.value = offlineEngine.profileDevice()
    }

    fun registerLocalModel(uri: Uri, onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            val result = localModelManager.importModelToInternalStorage(uri)
            result.onSuccess { model ->
                localResourceManager.captureSnapshot()
                val compat = offlineEngine.evaluateCompatibility(model, _deviceResourceProfile.value)
                onFeedback("Modelo importado para uso offline: ${model.displayName} (${model.format}, ${compat.label}).")
            }.onFailure { err ->
                onFeedback("Falha ao importar modelo: ${err.localizedMessage ?: "arquivo inválido"}.")
            }
        }
    }

    fun installCatalogModel(entry: ModelCatalogEntry, onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            val res = localModelManager.downloadCatalogModel(entry, userAuthorized = true)
            res.onSuccess { model ->
                localResourceManager.captureSnapshot()
                onFeedback("Modelo '${model.displayName}' instalado e pronto para uso offline.")
            }.onFailure { err ->
                onFeedback("Falha ao instalar '${entry.displayName}': ${err.localizedMessage ?: "erro de rede"}.")
            }
        }
    }

    fun cancelModelDownload() {
        localModelManager.cancelDownload()
    }

    fun unloadLocalModel(onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch {
            localLlmEngine.unload()
            localResourceManager.captureSnapshot()
            onFeedback("Modelo local descarregado da memória RAM.")
        }
    }

    fun testLocalInference(onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            val selected = runCatching {
                localModelDao.getAllOnce().firstOrNull { it.isSelected && it.isAvailable }?.toDomain()
            }.getOrNull()
            if (selected == null) {
                onFeedback("Instale ou importe um modelo .litertlm antes de testar a inferência.")
                return@launch
            }
            val result = localLlmEngine.generateStreaming(
                model = selected,
                systemInstruction = "Responda de forma breve em português brasileiro.",
                userPrompt = "Diga uma frase curta confirmando que está rodando localmente sem internet."
            )
            when (result) {
                is LocalStreamResult.Success -> onFeedback("Inferência OK (${result.totalMs} ms): ${result.fullText.take(120)}")
                is LocalStreamResult.Cancelled -> onFeedback("Teste cancelado.")
                is LocalStreamResult.Unavailable -> onFeedback("Indisponível: ${result.reason}")
                is LocalStreamResult.Failure -> onFeedback("Falha na inferência: ${result.message}")
            }
        }
    }

    fun selectLocalModel(modelId: Long) {
        viewModelScope.launch {
            localModelDao.selectModel(modelId)
        }
    }

    fun deleteLocalModel(modelId: Long) {
        viewModelScope.launch {
            localModelDao.deleteById(modelId)
        }
    }

    fun deleteLocalModelAndStorage(model: LocalModelItem, onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            if (localLoadedModelName.value == model.displayName) {
                localLlmEngine.unload()
            }
            val freed = localModelManager.deleteModelAndFreeStorage(model)
            localResourceManager.captureSnapshot()
            val freedMb = freed / (1024L * 1024L)
            onFeedback("Modelo '${model.displayName}' removido (${freedMb} MB liberados).")
        }
    }

    fun setMultiAgentMode(mode: MultiAgentAutonomyMode) {
        multiAgentEngine.setAutonomyMode(mode)
    }

    fun runMultiAgentDiagnostic(onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch {
            val defaultProjectId = runCatching { db.assistantProjectDao().getAllOnce().firstOrNull()?.id }.getOrNull() ?: 1L
            val isOnline = connectivitySnapshot.value.status == ConnectivityStatus.ONLINE
            val profile = personaPreferences.personalityProfileFlow.first()
            val report = multiAgentEngine.orchestrate(
                objective = "Analisar projeto atual, memória e status do dispositivo",
                projectId = defaultProjectId,
                isOnline = isOnline,
                allowWebSearch = profile.allowAutoWebSearch
            )
            _agentLastReport.value = report
            refreshPersistentTasks()
            onFeedback(report.summary)
        }
    }

    fun cancelMultiAgentRun() {
        multiAgentEngine.cancelCurrentRun()
    }

    fun scanLocalModels(onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            val count = offlineEngine.scanBundledModelsDirectory()
            refreshDeviceProfile()
            localResourceManager.captureSnapshot()
            onFeedback(if (count > 0) "$count modelo(s) encontrado(s) no diretório interno." else "Nenhum modelo local encontrado em files/models/.")
        }
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val profile = personaPreferences.personalityProfileFlow.first()
        backupManager.exportToJson(profile, getApplication())
    }

    fun importBackupJson(rawJson: String, onDone: (String) -> Unit) {
        viewModelScope.launch {
            val result = backupManager.importFromJson(rawJson) { restored ->
                personaPreferences.savePersonalityProfile(restored)
            }
            result.onSuccess { report ->
                refreshStorageStats()
                val integrity = if (report.checksumValid) "integridade OK" else "checksum divergente"
                onDone(
                    "Backup importado ($integrity): ${report.importedCommands} conversas, " +
                        "${report.importedMemories} memórias, ${report.importedWebKnowledge} web, " +
                        "${report.importedProjects} projetos (${report.skippedDuplicates} duplicados ignorados)."
                )
            }.onFailure { err ->
                onDone("Falha ao importar backup: ${err.localizedMessage ?: "JSON inválido"}.")
            }
        }
    }

    fun deleteWebKnowledge(id: Long) {
        viewModelScope.launch {
            webKnowledgeEngine.deleteById(id)
            refreshStorageStats()
        }
    }

    fun clearWebKnowledge() {
        viewModelScope.launch {
            webKnowledgeEngine.clearAll()
            refreshStorageStats()
        }
    }

    fun updatePersonalityProfile(updated: AdaptivePersonalityProfile) {
        viewModelScope.launch {
            personaPreferences.savePersonalityProfile(updated)
        }
    }

    fun resetPersonalityProfile(onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch {
            personaPreferences.resetPersonalityProfile()
            onFeedback("Perfil de personalidade redefinido para o padrão.")
        }
    }

    fun setPreferredOperationMode(mode: PreferredOperationMode) {
        viewModelScope.launch {
            val current = personaPreferences.personalityProfileFlow.first()
            personaPreferences.savePersonalityProfile(current.copy(preferredMode = mode))
        }
    }

    fun setAutonomyLevel(level: AutonomyLevel) {
        viewModelScope.launch {
            val current = personaPreferences.personalityProfileFlow.first()
            personaPreferences.savePersonalityProfile(current.copy(autonomyLevel = level))
        }
    }

    fun setAutoWebSearch(enabled: Boolean) {
        viewModelScope.launch {
            val current = personaPreferences.personalityProfileFlow.first()
            personaPreferences.savePersonalityProfile(current.copy(allowAutoWebSearch = enabled))
        }
    }

    fun setAllowCloudSync(enabled: Boolean) {
        cloudSync.allowSync = enabled
        if (!enabled) {
            stopCloudListeners()
        }
        viewModelScope.launch {
            val current = personaPreferences.personalityProfileFlow.first()
            personaPreferences.savePersonalityProfile(current.copy(allowCloudSync = enabled))
            if (!enabled) {
                runCatching { pendingSyncDao.clearAll() }
                _cloudStatusMessage.value = "Sincronização em nuvem desativada. Listeners encerrados."
            } else {
                val account = authManager.refreshAccountState()
                if (account.isSignedIn && !account.uid.isNullOrBlank()) {
                    startCloudListeners(account.uid)
                    _cloudStatusMessage.value = "Sincronização em nuvem autorizada."
                }
            }
        }
    }

    fun setSkillEnabled(skillId: String, enabled: Boolean) {
        viewModelScope.launch {
            personaPreferences.setSkillEnabled(skillId, enabled)
        }
    }

    private suspend fun flushPendingSyncQueue() {
        val syncAllowed = personaPreferences.personalityProfileFlow.first().allowCloudSync
        cloudSync.allowSync = syncAllowed
        if (!syncAllowed) {
            return
        }
        val pending = pendingSyncDao.getAll()
        if (pending.isEmpty()) return
        for (item in pending) {
            if (item.entityType == "command" && item.authorizedByUser) {
                val record = dao.getById(item.entityId) ?: run {
                    pendingSyncDao.deleteById(item.id)
                    continue
                }
                val (u, a) = record.resolvedTexts()
                val hydrated = if (record.userText == u && record.aiText == a) {
                    record
                } else {
                    record.copy(userText = u, aiText = a)
                }
                val res = cloudSync.uploadCommand(hydrated)
                if (res.isSuccess) {
                    pendingSyncDao.deleteById(item.id)
                }
            }
        }
    }

    private fun handleChatFileCreation(
        req: AiDevelopmentEngine.Companion.ChatFileCreationRequest,
        rawUserCommand: String,
        modality: InputModality
    ) {
        val ts = System.currentTimeMillis()
        _coreState.update {
            it.copy(
                inputText = "",
                partialTranscript = "",
                status = AssistantStatus.EXECUTING,
                bannerMessage = null,
                latestExchange = ChatEntry(
                    id = ts,
                    userText = rawUserCommand,
                    aiText = "",
                    timestampMs = ts,
                    modality = modality,
                    skillLabel = "Arquivos do Chat (Sandbox)",
                    isStreaming = true
                )
            )
        }
        viewModelScope.launch {
            val defaultProjectName = "Arquivos do Chat"
            val projectId = runCatching {
                val existing = projectDao.getAllOnce().firstOrNull { it.name.equals(defaultProjectName, ignoreCase = true) }
                if (existing != null) {
                    existing.id
                } else {
                    projectDao.insert(
                        AssistantProjectEntity(
                            name = defaultProjectName,
                            description = "Arquivos criados e auditados a partir do chat no sandbox isolado.",
                            primaryLanguage = "Texto",
                            status = "Ativo",
                            notes = "Criado automaticamente pela integração de ferramentas.",
                            fileNamesJson = "[]",
                            createdAtMs = ts,
                            updatedAtMs = ts
                        )
                    )
                }
            }.getOrElse { err ->
                val reply = "Não foi possível preparar o projeto sandbox para criar \"${req.fileName}\": ${err.localizedMessage ?: "erro de banco local"}."
                _coreState.update {
                    it.copy(
                        status = AssistantStatus.ERROR,
                        latestExchange = ChatEntry(
                            id = ts,
                            userText = rawUserCommand,
                            aiText = reply,
                            timestampMs = ts,
                            modality = modality,
                            skillLabel = "Arquivos do Chat (Sandbox)",
                            isError = true
                        )
                    )
                }
                return@launch
            }

            val existingFiles = developmentEngine.listSandboxFiles(projectId)
            val alreadyExists = existingFiles.any { it == req.fileName }
            val needsAuth = alreadyExists || req.isSensitiveContent
            val analysis = AiDevelopmentEngine.analyzeCode(req.content, req.fileName, null)

            val outcome = taskEngine.runSupervisedTask(
                skillId = "file_analysis",
                taskTitle = "Criar arquivo \"${req.fileName}\" via chat",
                requiresPermission = needsAuth,
                userAuthorized = !needsAuth,
                action = {
                    val writeRes = developmentEngine.writeSandboxFile(projectId, req.fileName, req.content)
                    if (writeRes.isSuccess) {
                        val updatedFiles = developmentEngine.listSandboxFiles(projectId)
                        projectDao.getById(projectId)?.let { proj ->
                            projectDao.update(
                                proj.copy(
                                    fileNamesJson = JSONArray(updatedFiles).toString(),
                                    updatedAtMs = System.currentTimeMillis()
                                )
                            )
                        }
                        true to "Gravado em $defaultProjectName/${req.fileName} (${req.content.toByteArray(Charsets.UTF_8).size} bytes)."
                    } else {
                        false to (writeRes.exceptionOrNull()?.localizedMessage ?: "Falha ao gravar arquivo no sandbox.")
                    }
                },
                verify = {
                    val readBack = developmentEngine.readSandboxFile(projectId, req.fileName)
                    val ok = readBack.isSuccess && readBack.getOrNull() == req.content
                    ok to if (ok) {
                        "Leitura de confirmação idêntica ao conteúdo solicitado. ${analysis.summary}"
                    } else {
                        "Conteúdo lido do disco diverge do conteúdo solicitado."
                    }
                }
            )

            val reply = when {
                outcome.phase == com.example.model.ExecutionPhase.AWAITING_AUTH -> buildString {
                    appendLine("Autorização necessária antes de gravar \"${req.fileName}\".")
                    if (alreadyExists) appendLine("- O arquivo já existe no sandbox (sobrescrita requer confirmação).")
                    if (req.isSensitiveContent) appendLine("- Conteúdo sensível detectado (segredos ou SQL destrutivo).")
                    append("Para prosseguir com segurança, abra Projetos → \"$defaultProjectName\" e salve manualmente. Operação registrada no log de execução.")
                }
                outcome.phase == com.example.model.ExecutionPhase.CONCLUSION -> buildString {
                    appendLine("Arquivo criado e verificado no sandbox: $defaultProjectName/${req.fileName}")
                    appendLine("- Tamanho gravado: ${req.content.toByteArray(Charsets.UTF_8).size} bytes")
                    appendLine("- Verificação de disco: conteúdo confirmado sem divergências")
                    append("- Análise estática: ${analysis.summary}")
                }
                else -> "Falha ao criar/verificar \"${req.fileName}\": ${outcome.summary}"
            }

            val saveAttempt = runCatching {
                cognitiveMemory.saveFullConversationTurn(
                    userText = rawUserCommand,
                    aiText = reply,
                    modality = modality,
                    skillLabel = "Arquivos do Chat (Sandbox)",
                    connectivityMode = connectivityOrchestrator.snapshot.value.status,
                    timestampMs = ts
                )
            }
            val savedId = saveAttempt.getOrDefault(-1L)
            val persistenceWarning = saveAttempt.exceptionOrNull()?.let { err ->
                Log.e(TAG, "Failed to persist chat file creation turn in SQLite", err)
                "Resposta exibida, mas houve falha ao salvar no banco local (${err.localizedMessage ?: "erro de persistência"})."
            }
            runCatching { refreshStorageStats() }
            _projectFeedback.value = outcome.summary

            _coreState.update {
                it.copy(
                    status = AssistantStatus.IDLE,
                    bannerMessage = persistenceWarning ?: it.bannerMessage,
                    latestExchange = ChatEntry(
                        id = if (savedId > 0L) savedId else ts,
                        userText = rawUserCommand,
                        aiText = reply,
                        timestampMs = ts,
                        modality = modality,
                        skillLabel = "Arquivos do Chat (Sandbox)",
                        isError = outcome.phase == com.example.model.ExecutionPhase.FAILED
                    )
                )
            }
        }
    }

    private fun handleMemoryManagementCommand(
        cmd: MemoryCommand,
        rawUserCommand: String,
        modality: InputModality
    ) {
        val ts = System.currentTimeMillis()
        _coreState.update {
            it.copy(
                inputText = "",
                partialTranscript = "",
                status = AssistantStatus.EXECUTING,
                bannerMessage = null,
                latestExchange = ChatEntry(
                    id = ts,
                    userText = rawUserCommand,
                    aiText = "",
                    timestampMs = ts,
                    modality = modality,
                    skillLabel = "Controle de Memória",
                    isStreaming = true
                )
            )
        }
        viewModelScope.launch {
            val reply = when (cmd) {
                is MemoryCommand.ListMemories -> {
                    val items = cognitiveMemory.listActiveMemories(cmd.filterType)
                    val profile = personaPreferences.personalityProfileFlow.first()
                    val header = if (cmd.filterType == MemoryType.ADAPTIVE) {
                        "Preferências e memórias adaptativas ativas (${items.size}):"
                    } else {
                        "Memórias consolidadas ativas (${items.size}):"
                    }
                    val body = if (items.isEmpty()) {
                        "- Nenhum registro salvo nesta categoria."
                    } else {
                        items.take(20).joinToString("\n") { "- [${it.type.label}] ${it.title}: ${it.content}" }
                    }
                    val profileLine = "\nPerfil adaptativo atual: estilo=${profile.languageStyle}, apresentação=${profile.presentationStyle}, profundidade=${"%.2f".format(profile.depth)}, humor=${"%.2f".format(profile.humor)}, formalidade=${"%.2f".format(profile.formality)}, criatividade=${"%.2f".format(profile.creativity)}, objetividade=${"%.2f".format(profile.objectivity)}, foco técnico=${"%.2f".format(profile.technicalStyle)}."
                    taskEngine.runSupervisedTask(
                        skillId = "memory_management",
                        taskTitle = "Consultar memórias armazenadas",
                        requiresPermission = false,
                        userAuthorized = true,
                        action = { true to "${items.size} registros listados." },
                        verify = { true to "Consulta local verificada sem alterações." }
                    )
                    "$header\n$body$profileLine"
                }
                is MemoryCommand.DeleteByKeyword -> {
                    var removedCount = 0
                    var resetTraitLabel: String? = null
                    val outcome = taskEngine.runSupervisedTask(
                        skillId = "memory_management",
                        taskTitle = "Remover memória/preferência \"${cmd.keyword}\"",
                        requiresPermission = false,
                        userAuthorized = true,
                        action = {
                            removedCount = cognitiveMemory.deleteMemoriesByKeyword(cmd.keyword, cmd.isPreference).size
                            if (cmd.isPreference) {
                                val norm = CognitiveMemoryEngine.normalizeText(cmd.keyword)
                                val current = personaPreferences.personalityProfileFlow.first()
                                val defaults = AdaptivePersonalityProfile()
                                val updated = when {
                                    "humor" in norm -> { resetTraitLabel = "humor"; current.copy(humor = defaults.humor) }
                                    "formal" in norm -> { resetTraitLabel = "formalidade"; current.copy(formality = defaults.formality) }
                                    "criativ" in norm -> { resetTraitLabel = "criatividade"; current.copy(creativity = defaults.creativity) }
                                    "tecnic" in norm -> { resetTraitLabel = "foco técnico"; current.copy(technicalStyle = defaults.technicalStyle) }
                                    "objetiv" in norm -> { resetTraitLabel = "objetividade"; current.copy(objectivity = defaults.objectivity) }
                                    "profund" in norm || "detalh" in norm -> { resetTraitLabel = "profundidade"; current.copy(depth = defaults.depth) }
                                    else -> null
                                }
                                if (updated != null) {
                                    personaPreferences.savePersonalityProfile(updated)
                                }
                            }
                            true to "Removidos=$removedCount, traçoRedefinido=${resetTraitLabel ?: "nenhum"}."
                        },
                        verify = {
                            val remaining = cognitiveMemory.listActiveMemories(
                                if (cmd.isPreference) MemoryType.ADAPTIVE else null
                            ).count {
                                val norm = CognitiveMemoryEngine.normalizeText("${it.title} ${it.content}")
                                CognitiveMemoryEngine.normalizeText(cmd.keyword) in norm
                            }
                            (remaining == 0) to "Verificação concluída: $remaining registros restantes correspondentes."
                        }
                    )
                    buildString {
                        if (removedCount > 0 || resetTraitLabel != null) {
                            appendLine("Controle de memória executado (${outcome.summary}):")
                            if (removedCount > 0) appendLine("- $removedCount registro(s) de memória removido(s) para \"${cmd.keyword}\".")
                            if (resetTraitLabel != null) appendLine("- Preferência \"$resetTraitLabel\" redefinida para o valor padrão.")
                        } else {
                            append("Nenhuma memória ativa ou preferência específica encontrada para \"${cmd.keyword}\".")
                        }
                    }
                }
                is MemoryCommand.RequestClearAll -> {
                    taskEngine.runSupervisedTask(
                        skillId = "memory_management",
                        taskTitle = "Solicitação de limpeza total da memória",
                        requiresPermission = true,
                        userAuthorized = false,
                        action = { false to "Aguardando confirmação explícita do usuário." },
                        verify = { false to "Nenhum dado foi excluído." }
                    )
                    "Limpeza total requer confirmação explícita e não foi executada automaticamente. Nenhum dado foi excluído. Use as opções de exclusão em Memória ou Sistema para confirmar."
                }
            }

            val saveAttempt = runCatching {
                cognitiveMemory.saveFullConversationTurn(
                    userText = rawUserCommand,
                    aiText = reply,
                    modality = modality,
                    skillLabel = "Controle de Memória",
                    connectivityMode = connectivityOrchestrator.snapshot.value.status,
                    timestampMs = ts
                )
            }
            val savedId = saveAttempt.getOrDefault(-1L)
            val persistenceWarning = saveAttempt.exceptionOrNull()?.let { err ->
                Log.e(TAG, "Failed to persist memory management turn in SQLite", err)
                "Resposta exibida, mas houve falha ao salvar no banco local (${err.localizedMessage ?: "erro de persistência"})."
            }
            runCatching { refreshStorageStats() }
            _coreState.update {
                it.copy(
                    status = AssistantStatus.IDLE,
                    bannerMessage = persistenceWarning ?: it.bannerMessage,
                    latestExchange = ChatEntry(
                        id = if (savedId > 0L) savedId else ts,
                        userText = rawUserCommand,
                        aiText = reply,
                        timestampMs = ts,
                        modality = modality,
                        skillLabel = "Controle de Memória"
                    )
                )
            }
        }
    }

    // ---- AIDE Project CRUD, Sandbox Files & Static Analysis ----

    fun createProject(name: String, description: String, primaryLanguage: String, notes: String = "") {
        val cleanName = name.trim().take(80)
        if (cleanName.isEmpty()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val outcome = taskEngine.runSupervisedTask(
                skillId = "project_management",
                taskTitle = "Criar projeto \"$cleanName\"",
                requiresPermission = false,
                userAuthorized = true,
                action = {
                    val id = projectDao.insert(
                        AssistantProjectEntity(
                            name = cleanName,
                            description = description.trim().take(500),
                            primaryLanguage = primaryLanguage.ifBlank { "Kotlin" },
                            status = "Ativo",
                            notes = notes.trim().take(1200),
                            fileNamesJson = "[]",
                            createdAtMs = now,
                            updatedAtMs = now
                        )
                    )
                    developmentEngine.getProjectDir(id)
                    (id > 0L) to "Projeto #$id criado no Room com sandbox isolado."
                },
                verify = {
                    val exists = projectDao.getAllOnce().any { it.name == cleanName }
                    exists to if (exists) "Registro confirmado no banco local." else "Projeto não localizado após gravação."
                }
            )
            refreshStorageStats()
            _projectFeedback.value = outcome.summary
        }
    }

    fun updateProject(project: AssistantProjectItem) {
        viewModelScope.launch {
            projectDao.update(
                AssistantProjectEntity(
                    id = project.id,
                    name = project.name.trim().take(80),
                    description = project.description.trim().take(500),
                    primaryLanguage = project.primaryLanguage,
                    status = project.status,
                    notes = project.notes.trim().take(1200),
                    fileNamesJson = JSONArray(project.fileNames).toString(),
                    createdAtMs = project.createdAtMs,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            _projectFeedback.value = "Projeto \"${project.name}\" atualizado."
        }
    }

    fun deleteProject(projectId: Long) {
        viewModelScope.launch {
            projectDao.deleteById(projectId)
            refreshStorageStats()
            _projectFeedback.value = "Projeto removido."
        }
    }

    fun saveProjectFile(projectId: Long, fileName: String, content: String, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            val outcome = taskEngine.runSupervisedTask(
                skillId = "file_analysis",
                taskTitle = "Salvar arquivo \"$fileName\"",
                requiresPermission = false,
                userAuthorized = true,
                action = {
                    val res = developmentEngine.writeSandboxFile(projectId, fileName, content)
                    if (res.isSuccess) {
                        val files = developmentEngine.listSandboxFiles(projectId)
                        projectDao.getById(projectId)?.let { existing ->
                            projectDao.update(
                                existing.copy(
                                    fileNamesJson = JSONArray(files).toString(),
                                    updatedAtMs = System.currentTimeMillis()
                                )
                            )
                        }
                        true to "Arquivo gravado em ${res.getOrNull()?.name}."
                    } else {
                        false to (res.exceptionOrNull()?.localizedMessage ?: "Falha ao gravar arquivo.")
                    }
                },
                verify = {
                    val readBack = developmentEngine.readSandboxFile(projectId, fileName)
                    val ok = readBack.isSuccess && readBack.getOrNull() == content
                    ok to if (ok) "Conteúdo verificado no sandbox." else "Conteúdo diverge após gravação."
                }
            )
            _projectFeedback.value = outcome.summary
            onDone(outcome.summary)
        }
    }

    fun readProjectFile(projectId: Long, fileName: String, onLoaded: (String?) -> Unit) {
        viewModelScope.launch {
            val content = developmentEngine.readSandboxFile(projectId, fileName).getOrNull()
            onLoaded(content)
        }
    }

    fun deleteProjectFile(projectId: Long, fileName: String) {
        viewModelScope.launch {
            val deleted = developmentEngine.deleteSandboxFile(projectId, fileName).getOrDefault(false)
            if (deleted) {
                val files = developmentEngine.listSandboxFiles(projectId)
                projectDao.getById(projectId)?.let { existing ->
                    projectDao.update(
                        existing.copy(
                            fileNamesJson = JSONArray(files).toString(),
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                }
                _projectFeedback.value = "Arquivo \"$fileName\" excluído do sandbox."
            }
        }
    }

    fun analyzeProjectCode(code: String, fileName: String?, explicitLanguage: String?) {
        val result = AiDevelopmentEngine.analyzeCode(code, fileName, explicitLanguage)
        _lastCodeAnalysis.value = result
        viewModelScope.launch {
            taskEngine.runSupervisedTask(
                skillId = "programming",
                taskTitle = "Analisar código (${result.language})",
                requiresPermission = false,
                userAuthorized = true,
                action = { true to result.summary },
                verify = { result.isValid to if (result.isValid) "Sem erros estruturais." else "Erros encontrados para correção." }
            )
        }
    }

    fun setSarcasmLevel(level: SarcasmLevel) {
        viewModelScope.launch {
            personaPreferences.setSarcasmLevel(level)
            val syncAllowed = personaPreferences.personalityProfileFlow.first().allowCloudSync
            if (syncAllowed && cloudAccount.value.isSignedIn) {
                cloudSync.savePersona(personaSettings.value.copy(sarcasmLevel = level))
            }
        }
    }

    fun setArchetype(archetype: PersonaArchetype) {
        viewModelScope.launch {
            personaPreferences.setArchetype(archetype)
            val syncAllowed = personaPreferences.personalityProfileFlow.first().allowCloudSync
            if (syncAllowed && cloudAccount.value.isSignedIn) {
                cloudSync.savePersona(personaSettings.value.copy(archetype = archetype))
            }
        }
    }

    fun toggleAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            personaPreferences.setAutoSpeak(enabled)
            if (!enabled) voiceController.stopSpeaking()
            val syncAllowed = personaPreferences.personalityProfileFlow.first().allowCloudSync
            if (syncAllowed && cloudAccount.value.isSignedIn) {
                cloudSync.savePersona(personaSettings.value.copy(autoSpeak = enabled))
            }
        }
    }

    fun setVoicePitch(pitch: Float) {
        viewModelScope.launch {
            personaPreferences.setVoicePitch(pitch)
            val syncAllowed = personaPreferences.personalityProfileFlow.first().allowCloudSync
            if (syncAllowed && cloudAccount.value.isSignedIn) {
                cloudSync.savePersona(personaSettings.value.copy(voicePitch = pitch))
            }
        }
    }

    fun setVoiceRate(rate: Float) {
        viewModelScope.launch {
            personaPreferences.setVoiceRate(rate)
            val syncAllowed = personaPreferences.personalityProfileFlow.first().allowCloudSync
            if (syncAllowed && cloudAccount.value.isSignedIn) {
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
            val syncAllowed = personaPreferences.personalityProfileFlow.first().allowCloudSync
            if (target != null && syncAllowed && cloudAccount.value.isSignedIn) {
                val (resolvedUser, _) = target.resolvedTexts()
                cloudSync.deleteCommand(target.timestampMs, resolvedUser)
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

    fun clearNetworkUsageLog() {
        networkUsageTracker.clear()
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            dao.clearAll()
            conversationHistory.clear()
            val syncAllowed = personaPreferences.personalityProfileFlow.first().allowCloudSync
            if (syncAllowed && cloudAccount.value.isSignedIn) {
                cloudSync.clearAllCommands()
            }
        }
    }

    override fun onCleared() {
        connectivityOrchestrator.stop()
        stopCloudListeners()
        voiceController.release()
        localLlmEngine.shutdown()
        super.onCleared()
    }

    private data class VoiceSnapshot(
        val listening: Boolean,
        val speaking: Boolean,
        val partial: String,
        val rms: Float
    )
}
