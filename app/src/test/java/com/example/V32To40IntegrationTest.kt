package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentPhase
import com.example.agent.AgentRole
import com.example.agent.AgenticReasoningEngine
import com.example.agent.AutonomousDebuggingEngine
import com.example.agent.CodePatchManager
import com.example.agent.CodingAgentEngine
import com.example.agent.FunctionCallingEngine
import com.example.agent.LocalRagEngine
import com.example.agent.ManagedPatchStatus
import com.example.agent.MultiAgentAutonomyMode
import com.example.agent.MultiAgentOrchestrationEngine
import com.example.agent.ProjectContextIndexer
import com.example.agent.WebResearchEngine
import com.example.ai.LiveWebSearchClient
import com.example.cognitive.AiDevelopmentEngine
import com.example.cognitive.CognitiveMemoryEngine
import com.example.cognitive.ExperienceMemoryEngine
import com.example.cognitive.ExperienceRecord
import com.example.cognitive.OfflineIntelligenceEngine
import com.example.data.AppDatabase
import com.example.data.AssistantProjectEntity
import com.example.localai.HybridModelRouter
import com.example.localai.HybridRouterState
import com.example.localai.LocalInferenceResourceManager
import com.example.localai.LocalLanguageModelEngine
import com.example.localai.LocalModelManager
import com.example.model.ConnectivityStatus
import com.example.model.LocalModelItem
import com.example.model.PreferredOperationMode
import com.example.skills.GemeSkillsEngine
import com.example.voice.NaturalVoiceConversationEngine
import com.example.voice.VoiceBargeInMonitor
import com.example.voice.VoiceSensitivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class V32To40IntegrationTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var devEngine: AiDevelopmentEngine
    private lateinit var codingAgent: CodingAgentEngine
    private lateinit var patchManager: CodePatchManager
    private lateinit var debugger: AutonomousDebuggingEngine
    private lateinit var indexer: ProjectContextIndexer
    private lateinit var experienceMemory: ExperienceMemoryEngine
    private lateinit var resourceManager: LocalInferenceResourceManager
    private lateinit var modelManager: LocalModelManager
    private lateinit var llmEngine: LocalLanguageModelEngine
    private lateinit var multiAgent: MultiAgentOrchestrationEngine
    private var projectId: Long = 1L

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        devEngine = AiDevelopmentEngine(context)
        codingAgent = CodingAgentEngine(devEngine)
        patchManager = CodePatchManager(codingAgent)
        debugger = AutonomousDebuggingEngine(codingAgent, patchManager)
        indexer = ProjectContextIndexer(codingAgent)
        experienceMemory = ExperienceMemoryEngine(db)
        resourceManager = LocalInferenceResourceManager(context)
        modelManager = LocalModelManager(context, db)
        llmEngine = LocalLanguageModelEngine(context, resourceManager)

        val rag = LocalRagEngine(db)
        val mem = CognitiveMemoryEngine(db)
        val web = LiveWebSearchClient()
        val research = WebResearchEngine(web)
        val skills = GemeSkillsEngine(context)
        val offline = OfflineIntelligenceEngine(context, db)
        val fc = FunctionCallingEngine(db, codingAgent, rag, mem, web, research, skills, offline)
        multiAgent = MultiAgentOrchestrationEngine(AgenticReasoningEngine(fc), fc)

        devEngine.getProjectDir(projectId).deleteRecursively()
        projectId = db.assistantProjectDao().insert(
            AssistantProjectEntity(
                name = "Jogo Espacial",
                description = "Motor Kotlin 2D",
                primaryLanguage = "Kotlin",
                status = "ATIVO",
                notes = "",
                createdAtMs = 1_000L,
                updatedAtMs = 1_000L
            )
        )
    }

    @After
    fun tearDown() {
        llmEngine.shutdown()
        db.close()
        devEngine.getProjectDir(projectId).deleteRecursively()
    }

    @Test
    fun `v32 litertlm runtime is linked and router blocks remote calls offline`() {
        assertTrue(llmEngine.isRuntimeLinked)

        val offlineLocal = HybridModelRouter.route(
            connectivity = ConnectivityStatus.OFFLINE,
            preferredMode = PreferredOperationMode.AUTO_HYBRID,
            runtimeAvailable = true,
            hasCompatibleLocalModel = true,
            resourceLoadAllowed = true
        )
        assertEquals(HybridRouterState.OFFLINE_LOCAL, offlineLocal.state)
        assertFalse(offlineLocal.allowsRemoteNetwork)

        val offlineNoModel = HybridModelRouter.route(
            connectivity = ConnectivityStatus.OFFLINE,
            preferredMode = PreferredOperationMode.AUTO_HYBRID,
            runtimeAvailable = true,
            hasCompatibleLocalModel = false
        )
        assertEquals(HybridRouterState.OFFLINE_MEMORY_ONLY, offlineNoModel.state)
        assertFalse(offlineNoModel.allowsRemoteNetwork)

        val onlineBack = HybridModelRouter.route(
            connectivity = ConnectivityStatus.ONLINE,
            preferredMode = PreferredOperationMode.AUTO_HYBRID,
            runtimeAvailable = true,
            hasCompatibleLocalModel = true
        )
        assertEquals(HybridRouterState.ONLINE_REMOTE, onlineBack.state)
        assertTrue(onlineBack.allowsRemoteNetwork)
    }

    @Test
    fun `v32 model manager requires explicit authorization and verifies catalog`() = runBlocking<Unit> {
        assertTrue(modelManager.verifiedCatalog.size >= 3)
        val entry = modelManager.verifiedCatalog.first()
        val denied = modelManager.downloadCatalogModel(entry, userAuthorized = false)
        assertTrue(denied.isFailure)
        assertTrue(denied.exceptionOrNull() is SecurityException)

        val fakeModelFile = File(modelManager.modelsDir, "bad.gguf").apply { writeText("test") }
        val unsupportedItem = LocalModelItem(
            id = 99L,
            displayName = "bad.gguf",
            filePath = fakeModelFile.absolutePath,
            format = "GGUF",
            quantization = "Q4",
            sizeBytes = 100L,
            estimatedRamMb = 500,
            contextLength = 1024,
            isSelected = true,
            isAvailable = true,
            sha256Prefix = "",
            lastCheckedAtMs = 0L
        )
        val check = resourceManager.evaluateModelLoad(unsupportedItem)
        assertFalse(check.allowed)
        fakeModelFile.delete()
    }

    @Test
    fun `v33 natural voice conversation preserves follow up context and expires on timeout`() {
        var clock = 10_000L
        val nvce = NaturalVoiceConversationEngine(inactivityTimeoutMs = 5_000L, nowMs = { clock })
        nvce.recordTurn("Assistente, abra meus projetos", "Encontrei o projeto Jogo Espacial. Qual deseja abrir?")
        assertTrue(nvce.isSessionActive())
        val ctxPrompt = nvce.buildContextualizedPrompt("O projeto do jogo")
        assertTrue(ctxPrompt.contains("Jogo"))
        assertTrue(ctxPrompt.contains("O projeto do jogo"))

        clock += 6_000L
        assertFalse(nvce.isSessionActive())
        assertEquals("O projeto do jogo", nvce.buildContextualizedPrompt("O projeto do jogo"))
    }

    @Test
    fun `v33 barge in monitor blocks tts self echo and detects explicit stop`() {
        assertFalse(
            VoiceBargeInMonitor.isLikelyUserBargeIn(
                transcript = "pronto por aqui",
                lastSpokenAssistantText = "Tudo pronto por aqui como posso ajudar",
                sensitivity = VoiceSensitivity.BALANCED
            )
        )
        assertTrue(
            VoiceBargeInMonitor.isLikelyUserBargeIn(
                transcript = "pare",
                lastSpokenAssistantText = "Tudo pronto por aqui",
                sensitivity = VoiceSensitivity.BALANCED
            )
        )
    }

    @Test
    fun `v34 project indexer patch manager and autonomous debugger fix intentional error cleanly`() {
        val originalBroken = "{\n  \"titulo\": \"Nave\"\n"
        codingAgent.writeFileWithVersioning(projectId, "config.json", originalBroken)
        codingAgent.writeFileWithVersioning(projectId, "unrelated.kt", "fun keep() = 1\n")

        val index = indexer.indexProject(projectId)
        assertEquals(2, index.files.size)
        val hits = indexer.searchInProject(projectId, "Nave")
        assertEquals(1, hits.size)
        assertEquals("config.json", hits.first().fileName)

        val debugReport = debugger.diagnoseAndPropose(projectId, userAuthorizedApply = false)
        assertNotNull(debugReport.generatedPatchId)
        val patch = patchManager.getPatch(debugReport.generatedPatchId!!)!!
        assertEquals(ManagedPatchStatus.PROPOSED, patch.status)

        // Cannot apply without approval
        assertTrue(patchManager.applyPatch(patch.id).isFailure)

        // Approve, apply, verify fixed, preserve unrelated file, then rollback
        assertTrue(patchManager.approvePatch(patch.id).isSuccess)
        val applied = patchManager.applyPatch(patch.id).getOrThrow()
        assertEquals(ManagedPatchStatus.APPLIED, applied.status)
        assertEquals("fun keep() = 1\n", codingAgent.readFile(projectId, "unrelated.kt").getOrNull())
        assertTrue(codingAgent.runSandboxTests(projectId, "config.json").failedChecks == 0)

        val rolledBack = patchManager.rollbackPatch(patch.id).getOrThrow()
        assertEquals(ManagedPatchStatus.ROLLED_BACK, rolledBack.status)
        assertEquals(originalBroken, codingAgent.readFile(projectId, "config.json").getOrNull())
    }

    @Test
    fun `v35 experience memory scopes records per project without cross contamination`() = runBlocking {
        experienceMemory.recordExperience(
            ExperienceRecord(
                problem = "Erro de colisão no jogador",
                strategy = "Ajustar hitbox retangular",
                toolsUsed = listOf("analyze_code", "edit_file"),
                outcome = "Resolvido",
                lessonsLearned = "Validar limites antes da física",
                projectScope = "Alfa"
            )
        )
        experienceMemory.recordExperience(
            ExperienceRecord(
                problem = "Erro de rede no login",
                strategy = "Adicionar backoff",
                toolsUsed = listOf("web_search"),
                outcome = "Resolvido",
                lessonsLearned = "Evitar retry agressivo",
                projectScope = "Beta"
            )
        )
        val alfaHits = experienceMemory.findRelevantExperiences("erro", projectScope = "Alfa")
        assertEquals(1, alfaHits.size)
        assertTrue(alfaHits.first().title.contains("Alfa"))

        val betaHits = experienceMemory.findRelevantExperiences("erro", projectScope = "Beta")
        assertEquals(1, betaHits.size)
        assertTrue(betaHits.first().title.contains("Beta"))
    }

    @Test
    fun `v40 multi agent orchestrates manual vs supervised modes cleanly`() = runBlocking {
        codingAgent.writeFileWithVersioning(projectId, "Ship.kt", "fun fly() = true\n")
        assertEquals(7, multiAgent.state.value.agents.size)

        val manualReport = multiAgent.orchestrate(
            objective = "Analisar projeto e status do dispositivo",
            projectId = projectId,
            isOnline = false,
            allowWebSearch = false,
            mode = MultiAgentAutonomyMode.MANUAL
        )
        assertEquals(AgentPhase.BLOCKED_PERMISSION, manualReport.finalPhase)
        assertEquals(0, manualReport.toolCallsUsed)

        val supervisedReport = multiAgent.orchestrate(
            objective = "Analisar projeto e status do dispositivo",
            projectId = projectId,
            isOnline = false,
            allowWebSearch = false,
            mode = MultiAgentAutonomyMode.SUPERVISED
        )
        assertEquals(AgentPhase.RESULT, supervisedReport.finalPhase)
        assertTrue(supervisedReport.toolCallsUsed >= 2)
        assertTrue(supervisedReport.agentsInvolved.contains(AgentRole.REVIEWER))
        assertNull(multiAgent.state.value.activeRole)
    }
}
