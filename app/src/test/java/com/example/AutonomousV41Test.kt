package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentExecutionLimits
import com.example.agent.AgentPhase
import com.example.agent.AgentPlanStep
import com.example.agent.AgentRole
import com.example.agent.AgentRunReport
import com.example.agent.AgenticReasoningEngine
import com.example.agent.CodingAgentEngine
import com.example.agent.FunctionCallingEngine
import com.example.agent.LocalRagEngine
import com.example.agent.McpConnectorRegistry
import com.example.agent.McpConnectorSpec
import com.example.agent.McpConnectorStatus
import com.example.agent.McpToolDescriptor
import com.example.agent.McpValidationResult
import com.example.agent.PersistentTaskManager
import com.example.agent.PersistentTaskStatus
import com.example.agent.SelfEvaluationEngine
import com.example.agent.WebResearchEngine
import com.example.ai.LiveWebSearchClient
import com.example.cognitive.AiDevelopmentEngine
import com.example.cognitive.CognitiveMemoryEngine
import com.example.cognitive.OfflineIntelligenceEngine
import com.example.data.AppDatabase
import com.example.data.AssistantProjectEntity
import com.example.skills.GemeSkillsEngine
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutonomousV41Test {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var devEngine: AiDevelopmentEngine
    private lateinit var codingAgent: CodingAgentEngine
    private lateinit var functionCalling: FunctionCallingEngine
    private lateinit var reasoningEngine: AgenticReasoningEngine
    private lateinit var selfEvaluator: SelfEvaluationEngine
    private lateinit var mcpRegistry: McpConnectorRegistry
    private var projectId: Long = 1L

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        devEngine = AiDevelopmentEngine(context)
        codingAgent = CodingAgentEngine(devEngine)
        val rag = LocalRagEngine(db)
        val mem = CognitiveMemoryEngine(db)
        val web = LiveWebSearchClient()
        val research = WebResearchEngine(web)
        val skills = GemeSkillsEngine(context)
        val offline = OfflineIntelligenceEngine(context, db)
        functionCalling = FunctionCallingEngine(
            db = db,
            codingAgent = codingAgent,
            ragEngine = rag,
            cognitiveMemory = mem,
            webSearchClient = web,
            webResearch = research,
            skillsEngine = skills,
            offlineEngine = offline
        )
        reasoningEngine = AgenticReasoningEngine(functionCalling)
        selfEvaluator = SelfEvaluationEngine()
        mcpRegistry = McpConnectorRegistry()

        devEngine.getProjectDir(projectId).deleteRecursively()
        projectId = db.assistantProjectDao().insert(
            AssistantProjectEntity(
                name = "Projeto v4.1",
                description = "Sandbox de validação autônoma",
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
        db.close()
        devEngine.getProjectDir(projectId).deleteRecursively()
    }

    @Test
    fun `1 function calling exposes all 13 real tools including search_files`() {
        assertEquals(13, functionCalling.toolSpecs.size)
        assertEquals(13, functionCalling.buildGeminiFunctionDeclarations().size)
        assertTrue(functionCalling.isRegisteredTool(FunctionCallingEngine.TOOL_SEARCH_FILES))
    }

    @Test
    fun `2 search_files locates matching lines inside project sandbox and rejects blank query`() = runBlocking {
        codingAgent.writeFileWithVersioning(
            projectId,
            "Engine.kt",
            "class Engine {\n    fun igniteReactor() = \"OK\"\n}\n"
        )
        codingAgent.writeFileWithVersioning(
            projectId,
            "Notes.md",
            "# Plano\nNada relacionado aqui.\n"
        )

        val found = functionCalling.execute(
            toolName = FunctionCallingEngine.TOOL_SEARCH_FILES,
            args = mapOf("project_id" to projectId.toString(), "query" to "igniteReactor")
        )
        assertTrue(found.succeeded)
        assertEquals(1, found.data.optInt("total_hits"))
        val hit = found.data.getJSONArray("hits").getJSONObject(0)
        assertEquals("Engine.kt", hit.optString("file"))
        assertEquals(2, hit.optInt("line"))

        val blank = functionCalling.execute(
            toolName = FunctionCallingEngine.TOOL_SEARCH_FILES,
            args = mapOf("project_id" to projectId.toString(), "query" to "   ")
        )
        assertFalse(blank.succeeded)
    }

    @Test
    fun `3 persistent task manager survives real room db close and reopen`() = runBlocking {
        val dbFile = File(context.cacheDir, "v41_persistent_tasks_${System.nanoTime()}.db")
        try {
            val db1 = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
                .allowMainThreadQueries()
                .build()
            val mgr1 = PersistentTaskManager(db1)

            val created = mgr1.createTask(
                objective = "Refatorar módulo Engine",
                planSteps = listOf("Listar arquivos", "Analisar código", "Executar testes"),
                relatedFiles = listOf("Engine.kt"),
                authorizationGranted = true
            )
            assertEquals(PersistentTaskStatus.RUNNING, created.status)
            assertEquals(0, created.currentStepIndex)

            val progressed = mgr1.recordStepProgress(
                taskId = created.taskId,
                toolName = FunctionCallingEngine.TOOL_LIST_FILES,
                stepResult = "1 arquivo encontrado"
            )
            assertNotNull(progressed)
            assertEquals(1, progressed!!.currentStepIndex)

            val paused = mgr1.pauseTask(created.taskId, reason = "Aguardando revisão")
            assertEquals(PersistentTaskStatus.PAUSED, paused?.status)
            db1.close()

            // Reopen a brand new Room instance against the same SQLite file
            val db2 = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
                .allowMainThreadQueries()
                .build()
            try {
                val mgr2 = PersistentTaskManager(db2)
                val resumable = mgr2.listResumableTasks()
                assertEquals(1, resumable.size)
                val loaded = resumable.first()
                assertEquals(created.taskId, loaded.taskId)
                assertEquals(PersistentTaskStatus.PAUSED, loaded.status)
                assertEquals(1, loaded.currentStepIndex)
                assertEquals(listOf("Engine.kt"), loaded.relatedFiles)
                assertEquals(listOf(FunctionCallingEngine.TOOL_LIST_FILES), loaded.toolsUsed)

                val resumed = mgr2.resumeTask(loaded.taskId)
                assertEquals(PersistentTaskStatus.RUNNING, resumed?.status)

                val cancelled = mgr2.cancelTask(loaded.taskId, reason = "Usuário interrompeu")
                assertEquals(PersistentTaskStatus.CANCELLED, cancelled?.status)
                assertTrue(mgr2.listResumableTasks().isEmpty())
            } finally {
                db2.close()
            }
        } finally {
            dbFile.delete()
            File(dbFile.absolutePath + "-wal").delete()
            File(dbFile.absolutePath + "-shm").delete()
        }
    }

    @Test
    fun `4 self evaluation requires concrete evidence and rejects unverified or incomplete runs`() = runBlocking {
        codingAgent.writeFileWithVersioning(projectId, "App.kt", "fun ok() = true\n")
        val plan = listOf(
            AgentPlanStep(1, AgentRole.CODER, FunctionCallingEngine.TOOL_LIST_FILES, mapOf("project_id" to projectId.toString()), "Listar"),
            AgentPlanStep(2, AgentRole.REVIEWER, FunctionCallingEngine.TOOL_RUN_TESTS, mapOf("project_id" to projectId.toString()), "Testar", dependsOnStep = 1)
        )
        val okRun = reasoningEngine.executePlan("Validar projeto", plan)
        val evalOk = selfEvaluator.evaluate(
            report = okRun,
            expectedTools = setOf(FunctionCallingEngine.TOOL_LIST_FILES, FunctionCallingEngine.TOOL_RUN_TESTS),
            expectedFilesExist = listOf("App.kt"),
            fileExistsCheck = { name -> codingAgent.listFiles(projectId).contains(name) }
        )
        assertTrue(evalOk.passed)
        assertEquals(2, evalOk.verifiedEvidence.size)
        assertTrue(evalOk.limitations.any { it.contains("Gradle/kotlinc") })

        // Never mark a run with zero tool evidence as passed
        val emptyReport = AgentRunReport(
            objective = "Sem evidência",
            finalPhase = AgentPhase.RESULT,
            steps = emptyList(),
            toolResults = emptyList(),
            phaseTrace = listOf(AgentPhase.OBJECTIVE, AgentPhase.RESULT),
            citations = emptyList(),
            summary = "Concluído sem ferramentas.",
            elapsedMs = 1L,
            toolCallsUsed = 0,
            correctionsUsed = 0,
            agentsInvolved = setOf(AgentRole.PLANNER)
        )
        val evalEmpty = selfEvaluator.evaluate(emptyReport)
        assertFalse(evalEmpty.passed)

        // Missing expected file must fail evaluation
        val evalMissingFile = selfEvaluator.evaluate(
            report = okRun,
            expectedFilesExist = listOf("Inexistente.kt"),
            fileExistsCheck = { name -> codingAgent.listFiles(projectId).contains(name) }
        )
        assertFalse(evalMissingFile.passed)
        assertTrue(evalMissingFile.errors.any { it.contains("Inexistente.kt") })
    }

    @Test
    fun `5 mcp registry enforces authorization https ssrf checks validates params and disconnects`() {
        val tool = McpToolDescriptor(
            name = "get_issue",
            description = "Consulta issue por ID",
            requiredParams = listOf("issue_id")
        )
        val spec = McpConnectorSpec(
            id = "tracker",
            name = "Issue Tracker",
            endpointUrl = "https://mcp.example.com/v1",
            description = "Conector de exemplo",
            declaredTools = listOf(tool)
        )

        // Unapproved connector must fail
        val unapproved = mcpRegistry.registerConnector(spec, userAuthorized = false)
        assertTrue(unapproved.isFailure)
        assertTrue(mcpRegistry.discoverTools("tracker").isEmpty())

        // Non-HTTPS and SSRF loopback/private hosts must fail even when authorized
        assertTrue(
            mcpRegistry.registerConnector(
                spec.copy(id = "http_bad", endpointUrl = "http://mcp.example.com/v1"),
                userAuthorized = true
            ).isFailure
        )
        assertTrue(
            mcpRegistry.registerConnector(
                spec.copy(id = "local_ssrf", endpointUrl = "https://127.0.0.1/mcp"),
                userAuthorized = true
            ).isFailure
        )

        // Authorized public HTTPS connector registers, discovers, validates, and disconnects
        val ok = mcpRegistry.registerConnector(spec, userAuthorized = true).getOrThrow()
        assertEquals(McpConnectorStatus.REGISTERED, ok.status)
        assertEquals(1, mcpRegistry.discoverTools("tracker").size)

        val missingParam = mcpRegistry.validateToolCall("tracker", "get_issue", emptyMap())
        assertTrue(missingParam is McpValidationResult.Denied)

        val validCall = mcpRegistry.validateToolCall("tracker", "get_issue", mapOf("issue_id" to "42"))
        assertTrue(validCall is McpValidationResult.Valid)

        assertTrue(mcpRegistry.disconnect("tracker"))
        assertTrue(mcpRegistry.discoverTools("tracker").isEmpty())
        val afterDisconnect = mcpRegistry.validateToolCall("tracker", "get_issue", mapOf("issue_id" to "42"))
        assertTrue(afterDisconnect is McpValidationResult.Denied)
    }

    @Test
    fun `6 bounded self correction recovers from missing file once and respects maxCorrections`() = runBlocking {
        codingAgent.writeFileWithVersioning(projectId, "Fallback.kt", "fun recovered() = 1\n")

        val plan = listOf(
            AgentPlanStep(
                index = 1,
                role = AgentRole.CODER,
                toolName = FunctionCallingEngine.TOOL_READ_FILE,
                args = mapOf("project_id" to projectId.toString(), "file_name" to "Missing.kt"),
                description = "Ler arquivo ausente"
            )
        )

        val recovered = reasoningEngine.executePlan(
            objective = "Recuperar leitura",
            plannedSteps = plan,
            limits = AgentExecutionLimits(maxSteps = 5, maxCorrections = 1, maxToolCalls = 5),
            correctionPlanner = { failedStep, _ ->
                if (failedStep.args["file_name"] == "Missing.kt") {
                    failedStep.copy(
                        index = 99,
                        args = mapOf("project_id" to projectId.toString(), "file_name" to "Fallback.kt"),
                        description = "Ler Fallback.kt"
                    )
                } else null
            }
        )
        assertEquals(AgentPhase.RESULT, recovered.finalPhase)
        assertEquals(1, recovered.correctionsUsed)
        assertTrue(recovered.phaseTrace.contains(AgentPhase.CORRECTION))
        assertTrue(recovered.toolResults.last().succeeded)

        // When maxCorrections = 0, no retry happens
        val noRetry = reasoningEngine.executePlan(
            objective = "Sem retry",
            plannedSteps = plan,
            limits = AgentExecutionLimits(maxSteps = 5, maxCorrections = 0, maxToolCalls = 5),
            correctionPlanner = { failedStep, _ ->
                failedStep.copy(
                    index = 99,
                    args = mapOf("project_id" to projectId.toString(), "file_name" to "Fallback.kt")
                )
            }
        )
        assertEquals(AgentPhase.FAILED, noRetry.finalPhase)
        assertEquals(0, noRetry.correctionsUsed)
    }
}
