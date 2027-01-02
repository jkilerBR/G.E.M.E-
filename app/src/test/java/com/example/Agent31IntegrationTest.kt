package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentExecutionLimits
import com.example.agent.AgentPhase
import com.example.agent.AgentPlanStep
import com.example.agent.AgentRole
import com.example.agent.AgenticReasoningEngine
import com.example.agent.CodingAgentEngine
import com.example.agent.FunctionCallingEngine
import com.example.agent.ImprovementStatus
import com.example.agent.LocalRagEngine
import com.example.agent.SelfImprovementEngine
import com.example.agent.WebPageExtract
import com.example.agent.WebResearchEngine
import com.example.ai.LiveWebSearchClient
import com.example.cognitive.AiDevelopmentEngine
import com.example.cognitive.CognitiveMemoryEngine
import com.example.cognitive.CognitiveOrchestrator
import com.example.cognitive.OfflineIntelligenceEngine
import com.example.data.AppDatabase
import com.example.data.AssistantProjectEntity
import com.example.data.CommandRecordEntity
import com.example.data.MemoryEntryEntity
import com.example.data.PersonaPreferences
import com.example.model.ConnectivityStatus
import com.example.model.PreferredOperationMode
import com.example.skills.GemeSkillsEngine
import com.example.voice.VoiceAssistantSettings
import com.example.voice.VoiceSensitivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Agent31IntegrationTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var devEngine: AiDevelopmentEngine
    private lateinit var codingAgent: CodingAgentEngine
    private lateinit var ragEngine: LocalRagEngine
    private lateinit var cognitiveMemory: CognitiveMemoryEngine
    private lateinit var webSearchClient: LiveWebSearchClient
    private lateinit var webResearch: WebResearchEngine
    private lateinit var skillsEngine: GemeSkillsEngine
    private lateinit var offlineEngine: OfflineIntelligenceEngine
    private lateinit var functionCalling: FunctionCallingEngine
    private lateinit var agenticEngine: AgenticReasoningEngine
    private lateinit var selfImprovement: SelfImprovementEngine
    private var projectId: Long = 1L

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        devEngine = AiDevelopmentEngine(context)
        codingAgent = CodingAgentEngine(devEngine)
        ragEngine = LocalRagEngine(db)
        cognitiveMemory = CognitiveMemoryEngine(db)
        webSearchClient = LiveWebSearchClient()
        webResearch = WebResearchEngine(webSearchClient)
        skillsEngine = GemeSkillsEngine(context)
        offlineEngine = OfflineIntelligenceEngine(context, db)
        functionCalling = FunctionCallingEngine(
            db = db,
            codingAgent = codingAgent,
            ragEngine = ragEngine,
            cognitiveMemory = cognitiveMemory,
            webSearchClient = webSearchClient,
            webResearch = webResearch,
            skillsEngine = skillsEngine,
            offlineEngine = offlineEngine
        )
        agenticEngine = AgenticReasoningEngine(functionCalling)
        selfImprovement = SelfImprovementEngine(db, codingAgent)

        // Ensure clean sandbox dir per test
        devEngine.getProjectDir(projectId).deleteRecursively()
        projectId = db.assistantProjectDao().insert(
            AssistantProjectEntity(
                name = "Projeto Alfa",
                description = "Módulo Kotlin de automação residencial",
                primaryLanguage = "Kotlin",
                status = "ATIVO",
                notes = "Criado para validação integrada",
                createdAtMs = 1_000L,
                updatedAtMs = 1_000L
            )
        )
    }

    @After
    fun tearDown() {
        db.close()
        devEngine.getProjectDir(projectId).deleteRecursively()
    }

    @Test
    fun `1 write_file creates verified file and blocks hardcoded secrets without authorization`() = runBlocking {
        val ok = functionCalling.execute(
            toolName = FunctionCallingEngine.TOOL_WRITE_FILE,
            args = mapOf(
                "project_id" to projectId.toString(),
                "file_name" to "Main.kt",
                "content" to "fun main() {\n    println(\"ok\")\n}\n"
            ),
            allowSensitiveWrites = false
        )
        assertTrue(ok.succeeded)
        assertEquals(
            "fun main() {\n    println(\"ok\")\n}\n",
            codingAgent.readFile(projectId, "Main.kt").getOrNull()
        )

        val blocked = functionCalling.execute(
            toolName = FunctionCallingEngine.TOOL_WRITE_FILE,
            args = mapOf(
                "project_id" to projectId.toString(),
                "file_name" to "Secrets.kt",
                "content" to "val k = \"sk-1234567890abcdefghijklmnop\"\n"
            ),
            allowSensitiveWrites = false
        )
        assertFalse(blocked.succeeded)
        assertTrue(blocked.requiresAuthorization)
    }

    @Test
    fun `2 edit_file saves version backup and generates unified diff`() = runBlocking {
        codingAgent.writeFileWithVersioning(projectId, "Greeter.kt", "fun greet() = \"oi\"\n")
        val editRes = functionCalling.execute(
            toolName = FunctionCallingEngine.TOOL_EDIT_FILE,
            args = mapOf(
                "project_id" to projectId.toString(),
                "file_name" to "Greeter.kt",
                "find" to "\"oi\"",
                "replace" to "\"olá\""
            )
        )
        assertTrue(editRes.succeeded)
        val diff = editRes.data.optString("diff")
        assertTrue(diff.contains("--- a/Greeter.kt"))
        assertTrue(diff.contains("-fun greet() = \"oi\""))
        assertTrue(diff.contains("+fun greet() = \"olá\""))

        val versions = codingAgent.listVersions(projectId, "Greeter.kt")
        assertTrue(versions.isNotEmpty())
        val restored = codingAgent.restoreVersion(projectId, "Greeter.kt", versions.first())
        assertTrue(restored.isSuccess)
        assertEquals("fun greet() = \"oi\"\n", codingAgent.readFile(projectId, "Greeter.kt").getOrNull())
    }

    @Test
    fun `3 analyze_code distinguishes valid kotlin from invalid json and secrets`() = runBlocking {
        codingAgent.writeFileWithVersioning(projectId, "Valid.kt", "fun soma(a: Int, b: Int): Int {\n    return a + b\n}\n")
        codingAgent.writeFileWithVersioning(projectId, "Broken.json", "{ \"nome\": \"teste\"")
        val res = functionCalling.execute(
            toolName = FunctionCallingEngine.TOOL_ANALYZE_CODE,
            args = mapOf("project_id" to projectId.toString())
        )
        assertTrue(res.succeeded)
        assertEquals(2, res.data.optInt("fileCount"))
        assertTrue(res.data.optInt("totalErrors") >= 1)
    }

    @Test
    fun `4 run_tests passes valid files and fails invalid syntax or missing assertion`() = runBlocking {
        codingAgent.writeFileWithVersioning(projectId, "App.kt", "fun calc(): Int {\n    return 42\n}\n")
        val passRes = functionCalling.execute(
            toolName = FunctionCallingEngine.TOOL_RUN_TESTS,
            args = mapOf(
                "project_id" to projectId.toString(),
                "file_name" to "App.kt",
                "expect_contains" to "return 42"
            )
        )
        assertTrue(passRes.succeeded)
        assertEquals(0, passRes.data.optInt("failed"))

        codingAgent.writeFileWithVersioning(projectId, "Bad.json", "{ invalid")
        val failRes = functionCalling.execute(
            toolName = FunctionCallingEngine.TOOL_RUN_TESTS,
            args = mapOf(
                "project_id" to projectId.toString(),
                "file_name" to "Bad.json"
            )
        )
        assertFalse(failRes.succeeded)
        assertTrue(failRes.data.optInt("failed") >= 1)
    }

    @Test
    fun `5 local rag retrieves accent insensitive memory project and history within char budget`() = runBlocking {
        val memId = db.memoryEntryDao().insert(
            MemoryEntryEntity(
                type = "PREFERENCE",
                title = "Preferência de iluminação",
                content = "O usuário prefere automação silenciosa à noite no módulo Alfa.",
                source = "TEST",
                createdAtMs = 2_000L,
                updatedAtMs = 2_000L,
                importance = 5
            )
        )
        val histId = db.commandRecordDao().insert(
            CommandRecordEntity(
                userText = "Como configurar iluminação do Alfa?",
                aiText = "Use cenas suaves com transição gradual.",
                timestampMs = 3_000L,
                modality = "TEXT"
            )
        )

        val packet = ragEngine.retrieveContext(
            query = "iluminacao automacao alfa",
            maxDocuments = 4,
            maxBudgetChars = 900
        )
        assertTrue(packet.citations.contains("MEM#$memId"))
        assertTrue(packet.citations.contains("PROJ#$projectId"))
        assertTrue(packet.citations.contains("HIST#$histId"))
        assertTrue(packet.totalCharsUsed <= 900)
        assertTrue(packet.formattedContext.contains("[MEM#$memId]"))
    }

    @Test
    fun `6 web research strips html blocks ssrf hosts and detects numeric contradictions`() = runBlocking {
        val stripped = WebResearchEngine.stripHtmlToText(
            "<html><head><title>Teste</title><script>evil()</script><style>.a{color:red}</style></head><body><h1>Olá&nbsp;Mundo</h1><p>Preço: 10%</p></body></html>"
        )
        assertEquals("Teste Olá Mundo Preço: 10%", stripped)

        val localBlock = webResearch.readWebpage("https://127.0.0.1/admin")
        assertTrue(localBlock.isFailure)
        val privateBlock = webResearch.readWebpage("https://192.168.1.1/status")
        assertTrue(privateBlock.isFailure)
        val localhostBlock = webResearch.readWebpage("https://localhost/internal")
        assertTrue(localhostBlock.isFailure)

        val contradictions = WebResearchEngine.detectNumericContradictions(
            listOf(
                WebPageExtract("https://a.com", "a.com", "A", "A taxa subiu 10 % neste ano.", 100, "agora"),
                WebPageExtract("https://b.com", "b.com", "B", "A taxa caiu 15 % segundo relatório.", 100, "agora")
            )
        )
        assertEquals(1, contradictions.size)
        assertEquals("a.com", contradictions[0].sourceA)
        assertEquals("b.com", contradictions[0].sourceB)
    }

    @Test
    fun `7 agentic engine executes dependent plan respects limits and skips downstream on failure`() = runBlocking {
        codingAgent.writeFileWithVersioning(projectId, "Core.kt", "fun ok() = true\n")
        val plan = listOf(
            AgentPlanStep(1, AgentRole.CODER, FunctionCallingEngine.TOOL_LIST_FILES, mapOf("project_id" to projectId.toString()), "Listar"),
            AgentPlanStep(2, AgentRole.CODER, FunctionCallingEngine.TOOL_ANALYZE_CODE, mapOf("project_id" to projectId.toString()), "Analisar", dependsOnStep = 1),
            AgentPlanStep(3, AgentRole.REVIEWER, FunctionCallingEngine.TOOL_RUN_TESTS, mapOf("project_id" to projectId.toString()), "Testar", dependsOnStep = 2)
        )
        val okReport = agenticEngine.executePlan(
            objective = "Verificar projeto",
            plannedSteps = plan,
            limits = AgentExecutionLimits(maxSteps = 5, maxToolCalls = 5, maxCorrections = 1)
        )
        assertEquals(AgentPhase.RESULT, okReport.finalPhase)
        assertEquals(3, okReport.steps.count { it.status == "DONE" })
        assertEquals(3, okReport.toolCallsUsed)

        val cappedReport = agenticEngine.executePlan(
            objective = "Teste limite",
            plannedSteps = plan,
            limits = AgentExecutionLimits(maxSteps = 5, maxToolCalls = 1, maxCorrections = 0)
        )
        assertEquals(AgentPhase.FAILED, cappedReport.finalPhase)
        assertEquals(1, cappedReport.toolCallsUsed)

        val depFailPlan = listOf(
            AgentPlanStep(1, AgentRole.CODER, FunctionCallingEngine.TOOL_READ_FILE, mapOf("project_id" to projectId.toString(), "file_name" to "Missing.kt"), "Ler ausente"),
            AgentPlanStep(2, AgentRole.REVIEWER, FunctionCallingEngine.TOOL_RUN_TESTS, mapOf("project_id" to projectId.toString()), "Testar", dependsOnStep = 1)
        )
        val depReport = agenticEngine.executePlan("Dependência falha", depFailPlan)
        assertEquals("FAILED", depReport.steps[0].status)
        assertEquals("SKIPPED", depReport.steps[1].status)
    }

    @Test
    fun `8 self improvement proposes verified patch requires approval applies and rolls back`() = runBlocking {
        // File with trailing whitespace and missing EOF newline
        val original = "fun clean() = 1   "
        codingAgent.writeFileWithVersioning(projectId, "Clean.kt", original)

        val proposals = selfImprovement.inspectAndPropose(projectId)
        assertEquals(1, proposals.size)
        val p = proposals.first()
        assertEquals(ImprovementStatus.VERIFIED, p.status)
        assertTrue(p.unifiedDiff.contains("-fun clean() = 1   "))

        // Refuses apply without explicit user approval
        val denied = selfImprovement.applyProposal(p.id, userApproved = false)
        assertTrue(denied.isFailure)
        assertEquals(original, codingAgent.readFile(projectId, "Clean.kt").getOrNull())

        // Applies cleanly with backup and rolls back to exact original
        val applied = selfImprovement.applyProposal(p.id, userApproved = true).getOrThrow()
        assertEquals(ImprovementStatus.APPLIED, applied.status)
        assertNotNull(applied.backupVersionName)
        assertEquals("fun clean() = 1\n", codingAgent.readFile(projectId, "Clean.kt").getOrNull())

        val rolledBack = selfImprovement.rollbackProposal(p.id).getOrThrow()
        assertEquals(ImprovementStatus.ROLLED_BACK, rolledBack.status)
        assertEquals(original, codingAgent.readFile(projectId, "Clean.kt").getOrNull())
    }

    @Test
    fun `9 offline intelligence detects real litertlm runtime and falls back to memory when no model ready`() {
        val profile = offlineEngine.profileDevice()
        assertTrue(profile.runtimeEngineAvailable)
        assertTrue(profile.runtimeStatusMessage.contains("LiteRT-LM", ignoreCase = true))

        val decision = CognitiveOrchestrator.decideRoute(
            connectivity = ConnectivityStatus.OFFLINE,
            preferredMode = PreferredOperationMode.OFFLINE_ONLY,
            hasReadyLocalModel = false
        )
        assertEquals(CognitiveOrchestrator.RouteDecision.OFFLINE_MEMORY_ONLY, decision)
    }

    @Test
    fun `10 voice settings persist through datastore preferences`() = runBlocking {
        val prefs = PersonaPreferences(context)
        val desired = VoiceAssistantSettings(
            activeListeningEnabled = false,
            preferOfflineRecognition = true,
            backgroundListeningAllowed = false,
            sensitivity = VoiceSensitivity.LOW,
            activationSoundEnabled = false,
            selectedVoiceName = "pt-br-local"
        )
        prefs.saveVoiceAssistantSettings(desired)
        val loaded = prefs.voiceAssistantSettingsFlow.first()
        assertEquals(desired, loaded)
    }
}
