package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentExecutionLimits
import com.example.agent.AgentPhase
import com.example.agent.AgenticReasoningEngine
import com.example.agent.CodingAgentEngine
import com.example.agent.FunctionCallingEngine
import com.example.agent.ImprovementStatus
import com.example.agent.LocalRagEngine
import com.example.agent.MultiAgentAutonomyMode
import com.example.agent.MultiAgentOrchestrationEngine
import com.example.agent.PersistentTaskManager
import com.example.agent.PersistentTaskStatus
import com.example.agent.SelfEvaluationEngine
import com.example.agent.SelfImprovementEngine
import com.example.agent.WebResearchEngine
import com.example.ai.DarkAiRepository
import com.example.ai.LiveWebSearchClient
import com.example.cognitive.AiDevelopmentEngine
import com.example.cognitive.CognitiveMemoryEngine
import com.example.cognitive.OfflineIntelligenceEngine
import com.example.data.AppDatabase
import com.example.data.AssistantProjectEntity
import com.example.skills.GemeSkillsEngine
import com.example.voice.VoiceBargeInMonitor
import com.example.voice.VoiceSensitivity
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
class ConsolidationV42Test {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var devEngine: AiDevelopmentEngine
    private lateinit var codingAgent: CodingAgentEngine
    private lateinit var functionCalling: FunctionCallingEngine
    private lateinit var reasoningEngine: AgenticReasoningEngine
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

        devEngine.getProjectDir(projectId).deleteRecursively()
        projectId = db.assistantProjectDao().insert(
            AssistantProjectEntity(
                name = "Projeto v4.2",
                description = "Consolidação v4.2",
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
    fun `1 dark ai repository detects agent tool prompts and leaves casual chat low latency`() {
        val repo = DarkAiRepository(functionCallingEngine = functionCalling)

        assertTrue(repo.likelyNeedsAgentTools("Liste os arquivos do sandbox"))
        assertTrue(repo.likelyNeedsAgentTools("Leia o arquivo Engine.kt"))
        assertTrue(repo.likelyNeedsAgentTools("Analise o código do projeto"))
        assertTrue(repo.likelyNeedsAgentTools("Executar testes no projeto"))
        assertTrue(repo.likelyNeedsAgentTools("Buscar no código por ignite"))
        assertTrue(repo.likelyNeedsAgentTools("Salve na memória que prefiro Kotlin"))
        assertTrue(repo.likelyNeedsAgentTools("Verifique o status do dispositivo e RAM livre"))
        assertTrue(repo.likelyNeedsAgentTools("Leia https://example.com/docs"))
        assertTrue(repo.likelyNeedsAgentTools("Escreva no arquivo App.kt um log"))
        assertTrue(repo.likelyNeedsAgentTools("Pesquisar na memória sobre arquitetura"))
        assertTrue(repo.likelyNeedsAgentTools("Depurar falha no projeto"))

        assertFalse(repo.likelyNeedsAgentTools("Oi, tudo bem com você?"))
        assertFalse(repo.likelyNeedsAgentTools("Me conte uma piada curta"))
        assertFalse(repo.likelyNeedsAgentTools("Explique o que é entropia"))
    }

    @Test
    fun `2 self improvement proposals persist across real room db close and reopen`() = runBlocking {
        val dbFile = File(context.cacheDir, "v42_self_imp_${System.nanoTime()}.db")
        try {
            codingAgent.writeFileWithVersioning(
                projectId,
                "Dirty.kt",
                "fun hello() = \"hi\"   \n\n"
            )
            val db1 = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
                .allowMainThreadQueries()
                .build()
            val imp1 = SelfImprovementEngine(db1, codingAgent)
            val generated = imp1.inspectAndPropose(projectId)
            assertEquals(1, generated.size)
            val proposalId = generated.first().id

            // Apply persistently (with explicit user approval)
            val applied = imp1.applyProposalPersistent(proposalId, userApproved = true).getOrThrow()
            assertEquals(ImprovementStatus.APPLIED, applied.status)
            assertNotNull(applied.backupVersionName)
            db1.close()

            // Reopen a brand new Room DB instance and confirm persisted proposal & status
            val db2 = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
                .allowMainThreadQueries()
                .build()
            try {
                val imp2 = SelfImprovementEngine(db2, codingAgent)
                val restored = imp2.loadPersistedProposals()
                assertEquals(1, restored.size)
                val loaded = restored.first()
                assertEquals(proposalId, loaded.id)
                assertEquals("Dirty.kt", loaded.targetFileName)
                assertEquals(ImprovementStatus.APPLIED, loaded.status)
                assertTrue(loaded.unifiedDiff.contains("Dirty.kt"))

                // Rollback persistently
                val rolledBack = imp2.rollbackProposalPersistent(proposalId).getOrThrow()
                assertEquals(ImprovementStatus.ROLLED_BACK, rolledBack.status)
            } finally {
                db2.close()
            }

            // Reopen a third time to verify ROLLED_BACK persisted
            val db3 = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
                .allowMainThreadQueries()
                .build()
            try {
                val imp3 = SelfImprovementEngine(db3, codingAgent)
                val finalState = imp3.loadPersistedProposals().first()
                assertEquals(ImprovementStatus.ROLLED_BACK, finalState.status)
            } finally {
                db3.close()
            }
        } finally {
            dbFile.delete()
            File(dbFile.absolutePath + "-wal").delete()
            File(dbFile.absolutePath + "-shm").delete()
        }
    }

    @Test
    fun `3 multi agent engine integrates persistent task manager self correction and self evaluation`() = runBlocking {
        codingAgent.writeFileWithVersioning(projectId, "App.kt", "fun main() = println(\"OK\")\n")
        val taskMgr = PersistentTaskManager(db)
        val evaluator = SelfEvaluationEngine()
        val multiAgent = MultiAgentOrchestrationEngine(
            reasoningEngine = reasoningEngine,
            functionCalling = functionCalling,
            persistentTaskManager = taskMgr,
            selfEvaluator = evaluator,
            defaultCorrectionPlanner = MultiAgentOrchestrationEngine.buildSafeCorrectionPlanner(projectId)
        )

        // Manual mode should NOT create persistent side-effect tasks, and should attach evaluation
        val manualReport = multiAgent.orchestrate(
            objective = "Listar arquivos e rodar testes do projeto",
            projectId = projectId,
            mode = MultiAgentAutonomyMode.MANUAL
        )
        assertEquals(AgentPhase.BLOCKED_PERMISSION, manualReport.finalPhase)
        assertTrue(taskMgr.listTasks().isEmpty())
        assertNotNull(multiAgent.state.value.lastEvaluation)
        assertFalse(multiAgent.state.value.lastEvaluation!!.passed)

        // Assisted/Supervised run persists task completion and records passing evaluation
        val runReport = multiAgent.orchestrate(
            objective = "Listar arquivos e rodar testes do projeto",
            projectId = projectId,
            mode = MultiAgentAutonomyMode.SUPERVISED,
            limits = AgentExecutionLimits(maxSteps = 6, maxCorrections = 2, maxToolCalls = 6)
        )
        assertEquals(AgentPhase.RESULT, runReport.finalPhase)
        val tasks = taskMgr.listTasks()
        assertEquals(1, tasks.size)
        assertEquals(PersistentTaskStatus.COMPLETED, tasks.first().status)
        val evaluation = multiAgent.state.value.lastEvaluation
        assertNotNull(evaluation)
        assertTrue(evaluation!!.passed)
        assertTrue(evaluation.verifiedEvidence.isNotEmpty())

        // Verify safe correction planner redirects missing read_file to list_files
        val safePlanner = MultiAgentOrchestrationEngine.buildSafeCorrectionPlanner(projectId)
        val failedRead = functionCalling.execute(
            toolName = FunctionCallingEngine.TOOL_READ_FILE,
            args = mapOf("project_id" to projectId.toString(), "file_name" to "Missing.kt")
        )
        val retryStep = safePlanner(
            com.example.agent.AgentPlanStep(
                index = 1,
                role = com.example.agent.AgentRole.CODER,
                toolName = FunctionCallingEngine.TOOL_READ_FILE,
                args = mapOf("project_id" to projectId.toString(), "file_name" to "Missing.kt"),
                description = "Ler Missing.kt"
            ),
            failedRead
        )
        assertNotNull(retryStep)
        assertEquals(FunctionCallingEngine.TOOL_LIST_FILES, retryStep!!.toolName)

        // Resume a paused persistent task through MultiAgentOrchestrationEngine
        val pausedTask = taskMgr.createTask(
            objective = "Verificar status do dispositivo",
            planSteps = listOf("Consultar telemetria"),
            authorizationGranted = true
        )
        taskMgr.pauseTask(pausedTask.taskId, "Pausado pelo usuário")
        multiAgent.orchestrate(
            objective = "Verificar status do dispositivo",
            projectId = projectId,
            mode = MultiAgentAutonomyMode.SUPERVISED,
            resumeFromTaskId = pausedTask.taskId
        )
        val resumedAfterRun = taskMgr.getTask(pausedTask.taskId)
        assertNotNull(resumedAfterRun)
        assertEquals(PersistentTaskStatus.COMPLETED, resumedAfterRun!!.status)
    }

    @Test
    fun `4 barge in monitor suppresses tts echo and detects explicit stop commands`() {
        val lastSpoken = "A previsão do tempo para amanhã em São Paulo é de sol com poucas nuvens."

        // Echo of assistant's own spoken output must NOT trigger barge-in
        assertFalse(
            VoiceBargeInMonitor.isLikelyUserBargeIn(
                transcript = "previsão do tempo",
                lastSpokenAssistantText = lastSpoken,
                sensitivity = VoiceSensitivity.BALANCED
            )
        )

        // Explicit user interrupt commands MUST trigger barge-in
        assertTrue(
            VoiceBargeInMonitor.isLikelyUserBargeIn(
                transcript = "pare",
                lastSpokenAssistantText = lastSpoken,
                sensitivity = VoiceSensitivity.BALANCED
            )
        )
        assertTrue(
            VoiceBargeInMonitor.isLikelyUserBargeIn(
                transcript = "cancelar",
                lastSpokenAssistantText = lastSpoken,
                sensitivity = VoiceSensitivity.BALANCED
            )
        )

        // Very short noise must NOT trigger barge-in
        assertFalse(
            VoiceBargeInMonitor.isLikelyUserBargeIn(
                transcript = "ah",
                lastSpokenAssistantText = lastSpoken,
                sensitivity = VoiceSensitivity.HIGH
            )
        )
    }
}
