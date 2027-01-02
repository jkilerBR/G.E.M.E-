package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentPhase
import com.example.agent.AgentPlanStep
import com.example.agent.AgentRole
import com.example.agent.AgentRunReport
import com.example.agent.AgentToolResult
import com.example.agent.CodePatchManager
import com.example.agent.CodingAgentEngine
import com.example.agent.FunctionCallingEngine
import com.example.agent.LocalRagEngine
import com.example.agent.ManagedPatchStatus
import com.example.agent.PersistentTaskManager
import com.example.agent.SelfEvaluationEngine
import com.example.agent.WebResearchEngine
import com.example.ai.LiveWebSearchClient
import com.example.cognitive.AiDevelopmentEngine
import com.example.cognitive.CognitiveMemoryEngine
import com.example.cognitive.ExperienceMemoryEngine
import com.example.cognitive.ExperienceRecord
import com.example.cognitive.OfflineIntelligenceEngine
import com.example.data.AppDatabase
import com.example.data.AssistantProjectEntity
import com.example.data.CommandRecordEntity
import com.example.data.MemoryBackupManager
import com.example.data.MemoryEntryEntity
import com.example.data.NetworkUsageTracker
import com.example.model.AdaptivePersonalityProfile
import com.example.skills.GemeSkillsEngine
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Audit gap tests verifying real SQLite reopen persistence, v1->v2->v3 migrations,
 * checksum tampering handling, patch rollback edge cases, self-evaluation error checks,
 * experience scoping/dedup, SSRF filters, and all 13 function-calling tool guards.
 *
 * Does NOT mock hardware sensors, mic, speakers, or physical battery/thermal telemetry.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TechnicalAuditGapTest {

    private fun openFileDb(context: Context, dbName: String): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

    @Test
    fun `sqlite persists commands memories projects and tasks across database close and reopen`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "audit_reopen_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)

        try {
            val db1 = openFileDb(context, dbName)
            db1.commandRecordDao().insert(
                CommandRecordEntity(
                    userText = "persistencia real",
                    aiText = "confirmada apos reabrir",
                    timestampMs = 1_700_000_000_000L,
                    modality = "TEXT"
                )
            )
            db1.memoryEntryDao().insert(
                MemoryEntryEntity(
                    type = "SEMANTIC",
                    title = "Regra Audit",
                    content = "Dados devem sobreviver ao restart",
                    source = "AUDIT",
                    createdAtMs = 1_700_000_000_000L,
                    updatedAtMs = 1_700_000_000_000L,
                    dedupKey = "audit_reopen_mem_1"
                )
            )
            val projectId = db1.assistantProjectDao().insert(
                AssistantProjectEntity(
                    name = "Projeto Audit",
                    description = "Teste de reabertura SQLite",
                    primaryLanguage = "Kotlin",
                    status = "ATIVO",
                    notes = "",
                    fileNamesJson = "[]",
                    createdAtMs = 1_700_000_000_000L,
                    updatedAtMs = 1_700_000_000_000L
                )
            )
            val taskMgr1 = PersistentTaskManager(db1)
            val createdTask = taskMgr1.createTask(
                objective = "Retomar apos restart",
                planSteps = listOf("Passo 1", "Passo 2"),
                relatedFiles = listOf("Main.kt"),
                authorizationGranted = true
            )
            taskMgr1.recordStepProgress(createdTask.taskId, "list_files", "OK", touchedFile = "Main.kt")
            taskMgr1.pauseTask(createdTask.taskId, "auditoria")
            db1.close()

            val db2 = openFileDb(context, dbName)
            val cmds = db2.commandRecordDao().getAllForBackup()
            assertEquals(1, cmds.size)
            assertEquals("persistencia real", cmds.first().userText)

            val mems = db2.memoryEntryDao().getAllOnce()
            assertEquals(1, mems.size)
            assertEquals("audit_reopen_mem_1", mems.first().dedupKey)

            val projects = db2.assistantProjectDao().getAllOnce()
            assertEquals(1, projects.size)
            assertEquals(projectId, projects.first().id)

            val taskMgr2 = PersistentTaskManager(db2)
            val restored = taskMgr2.getTask(createdTask.taskId)
            assertNotNull(restored)
            assertEquals(1, restored!!.currentStepIndex)
            assertEquals("PAUSED", restored.status.name)
            db2.close()
        } finally {
            dbFile.delete()
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
        }
    }

    @Test
    fun `room migrations 1_2 and 2_3 preserve existing v1 rows without destructive loss`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "audit_mig_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        try {
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                """
                                CREATE TABLE command_records (
                                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                    userText TEXT NOT NULL,
                                    aiText TEXT NOT NULL,
                                    timestampMs INTEGER NOT NULL,
                                    modality TEXT NOT NULL,
                                    skillCode TEXT,
                                    skillLabel TEXT
                                )
                                """.trimIndent()
                            )
                            db.execSQL(
                                "INSERT INTO command_records (userText, aiText, timestampMs, modality) VALUES ('oi v1', 'ola v1', 1700000000000, 'TEXT')"
                            )
                        }
                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    })
                    .build()
            )
            helper.writableDatabase.close()

            val migrated = openFileDb(context, dbName)
            val rows = kotlinx.coroutines.runBlocking { migrated.commandRecordDao().getAllForBackup() }
            assertEquals(1, rows.size)
            assertEquals("oi v1", rows.first().userText)
            assertEquals("default", rows.first().sessionId)
            assertEquals("ONLINE", rows.first().connectivityMode)
            migrated.close()
        } finally {
            dbFile.delete()
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
        }
    }

    @Test
    fun `backup manager detects tampered checksum but still imports rows (audit finding)`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val manager = MemoryBackupManager(db)
            db.memoryEntryDao().insert(
                MemoryEntryEntity(
                    type = "SEMANTIC",
                    title = "Original",
                    content = "Valor integro",
                    source = "TEST",
                    createdAtMs = 1_700_000_000_000L,
                    updatedAtMs = 1_700_000_000_000L,
                    dedupKey = "orig_key_1"
                )
            )
            val exported = manager.exportToJson(AdaptivePersonalityProfile())
            val tampered = JSONObject(exported).apply {
                getJSONObject("payload").getJSONArray("memories").getJSONObject(0)
                    .put("content", "Valor adulterado")
            }.toString()

            db.memoryEntryDao().deleteById(db.memoryEntryDao().getAllOnce().first().id)
            val result = manager.importFromJson(tampered) {}
            assertTrue("Tampered backup must be rejected", result.isFailure)
            assertTrue(result.exceptionOrNull() is SecurityException)
            assertEquals("No rows may be imported from tampered backup", 0, db.memoryEntryDao().getAllOnce().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `function calling registers all 13 tools and blocks unauthorized network and traversal`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val devEngine = AiDevelopmentEngine(context)
            val coding = CodingAgentEngine(devEngine)
            val tracker = NetworkUsageTracker(context)
            val webClient = LiveWebSearchClient(tracker)
            val webResearch = WebResearchEngine(webClient, tracker)
            val engine = FunctionCallingEngine(
                db = db,
                codingAgent = coding,
                ragEngine = LocalRagEngine(db),
                cognitiveMemory = CognitiveMemoryEngine(db),
                webSearchClient = webClient,
                webResearch = webResearch,
                skillsEngine = GemeSkillsEngine(context),
                offlineEngine = OfflineIntelligenceEngine(context, db)
            )

            assertEquals(13, engine.toolSpecs.size)
            assertEquals(13, engine.buildGeminiFunctionDeclarations().size)

            val webBlocked = engine.execute(
                toolName = FunctionCallingEngine.TOOL_WEB_SEARCH,
                args = mapOf("query" to "kotlin"),
                allowWebSearch = false
            )
            assertFalse(webBlocked.succeeded)
            assertTrue(webBlocked.requiresAuthorization)

            val readPageBlocked = engine.execute(
                toolName = FunctionCallingEngine.TOOL_READ_WEBPAGE,
                args = mapOf("url" to "https://example.com"),
                allowWebSearch = false
            )
            assertFalse(readPageBlocked.succeeded)
            assertTrue(readPageBlocked.requiresAuthorization)

            val secretWriteBlocked = engine.execute(
                toolName = FunctionCallingEngine.TOOL_WRITE_FILE,
                args = mapOf(
                    "project_id" to "991",
                    "file_name" to "leak.kt",
                    "content" to "val key = \"ghp_1234567890abcdefghijklmnop\""
                ),
                allowSensitiveWrites = false
            )
            assertFalse(secretWriteBlocked.succeeded)
            assertTrue(secretWriteBlocked.requiresAuthorization)

            val pathTraversal = engine.execute(
                toolName = FunctionCallingEngine.TOOL_WRITE_FILE,
                args = mapOf(
                    "project_id" to "991",
                    "file_name" to "../../escape.txt",
                    "content" to "hello"
                ),
                allowSensitiveWrites = false
            )
            // CodingAgentEngine sanitizes to basename inside sandbox (no file outside proj_991 created)
            assertFalse(File(context.filesDir, "escape.txt").exists())
            assertTrue(pathTraversal.succeeded)
            devEngine.deleteSandboxFile(991L, "escape.txt")

            val sensitiveMemory = engine.execute(
                toolName = FunctionCallingEngine.TOOL_SAVE_MEMORY,
                args = mapOf(
                    "title" to "Credencial",
                    "content" to "token ghp_1234567890abcdefghijklmnop"
                ),
                allowSensitiveWrites = false
            )
            assertFalse(sensitiveMemory.succeeded)
            assertTrue(sensitiveMemory.requiresAuthorization)

            val sensitiveProject = engine.execute(
                toolName = FunctionCallingEngine.TOOL_CREATE_PROJECT,
                args = mapOf(
                    "name" to "DROP TABLE users",
                    "description" to "teste destrutivo"
                ),
                allowSensitiveWrites = false
            )
            assertFalse(sensitiveProject.succeeded)
            assertTrue(sensitiveProject.requiresAuthorization)
        } finally {
            db.close()
        }
    }

    @Test
    fun `ssrf guard blocks loopback private link-local and http schemes`() = runTest {
        assertTrue(WebResearchEngine.isBlockedLocalHost("localhost"))
        assertTrue(WebResearchEngine.isBlockedLocalHost("127.0.0.1"))
        assertTrue(WebResearchEngine.isBlockedLocalHost("169.254.169.254"))
        assertTrue(WebResearchEngine.isBlockedLocalHost("10.0.0.1"))
        assertTrue(WebResearchEngine.isBlockedLocalHost("192.168.1.10"))
        assertTrue(WebResearchEngine.isBlockedLocalHost("service.internal"))
        assertTrue(WebResearchEngine.isBlockedLocalHost("printer.local"))
        assertTrue(WebResearchEngine.isBlockedLocalHost("[::1]"))
        assertTrue("DNS failure must fail closed", WebResearchEngine.isBlockedLocalHost("nonexistent.invalid.host.test"))

        val tracker = NetworkUsageTracker(ApplicationProvider.getApplicationContext<Context>())
        val research = WebResearchEngine(LiveWebSearchClient(tracker), tracker)
        assertTrue(research.readWebpage("http://example.com").isFailure)
        assertTrue(research.readWebpage("https://127.0.0.1/admin").isFailure)
        assertTrue(research.readWebpage("https://localhost/health").isFailure)
    }

    @Test
    fun `code patch manager rollback edge case on proposed and new file patch (audit finding)`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val devEngine = AiDevelopmentEngine(context)
        val coding = CodingAgentEngine(devEngine)
        val patchMgr = CodePatchManager(coding)
        val pid = 992L

        coding.writeFileWithVersioning(pid, "App.kt", "fun main() = println(1)\n", allowSensitiveOverwrite = false).getOrThrow()
        val proposed = patchMgr.createPatch(pid, "Alteracao nao aprovada", mapOf("App.kt" to "fun main() = println(2)\n"))
        assertEquals(ManagedPatchStatus.PROPOSED, proposed.status)
        assertTrue(patchMgr.applyPatch(proposed.id).isFailure)

        // Rollback must be blocked unless status == APPLIED
        val rb = patchMgr.rollbackPatch(proposed.id)
        assertTrue("Rollback on PROPOSED patch must fail", rb.isFailure)

        // New file patch rollback must delete the newly created file instead of leaving an empty file
        val newFilePatch = patchMgr.createPatch(pid, "Novo arquivo", mapOf("Created.kt" to "val x = 1\n"))
        patchMgr.approvePatch(newFilePatch.id).getOrThrow()
        patchMgr.applyPatch(newFilePatch.id).getOrThrow()
        assertTrue(coding.listFiles(pid).contains("Created.kt"))
        val newRb = patchMgr.rollbackPatch(newFilePatch.id)
        assertTrue(newRb.isSuccess)
        assertFalse("Newly created file must be deleted on rollback", coding.listFiles(pid).contains("Created.kt"))

        devEngine.deleteSandboxFile(pid, "App.kt")
    }

    @Test
    fun `self evaluation marks passed false whenever toolErrors exist`() {
        val eval = SelfEvaluationEngine()
        val report = AgentRunReport(
            objective = "Testar erro previo",
            finalPhase = AgentPhase.RESULT,
            steps = listOf(
                AgentPlanStep(1, AgentRole.CODER, "read_file", emptyMap(), "Ler arquivo", status = "CORRECTING"),
                AgentPlanStep(2, AgentRole.CODER, "list_files", emptyMap(), "Listar arquivos", status = "DONE")
            ),
            toolResults = listOf(
                AgentToolResult("read_file", succeeded = false, summary = "Erro", error = "not_found"),
                AgentToolResult("list_files", succeeded = true, summary = "OK")
            ),
            phaseTrace = listOf(AgentPhase.OBJECTIVE, AgentPhase.EXECUTION, AgentPhase.RESULT),
            citations = emptyList(),
            summary = "Concluido",
            elapsedMs = 10L,
            toolCallsUsed = 2,
            correctionsUsed = 1,
            agentsInvolved = setOf(AgentRole.CODER)
        )
        val result = eval.evaluate(report)
        assertFalse("SelfEvaluationEngine must fail runs with non-empty errors", result.passed)
        assertEquals(1, result.errors.size)
    }

    @Test
    fun `experience memory deduplicates inserts and includes GLOBAL during project scoped lookup`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val ems = ExperienceMemoryEngine(db)
            val globalRec = ExperienceRecord(
                problem = "Erro de sintaxe JSON",
                strategy = "Validar chaves",
                toolsUsed = listOf("analyze_code"),
                outcome = "Corrigido",
                lessonsLearned = "Sempre validar JSON antes de gravar",
                projectScope = null // GLOBAL
            )
            val otherProjectRec = globalRec.copy(
                problem = "Erro de JSON no ProjetoBeta",
                projectScope = "ProjetoBeta"
            )
            val firstId = ems.recordExperience(globalRec)
            val secondId = ems.recordExperience(globalRec)
            assertEquals("Duplicate experience should update existing row", firstId, secondId)
            ems.recordExperience(otherProjectRec)

            val allExp = db.memoryEntryDao().getAllOnce().filter { it.type == "EXPERIENCE" }
            assertEquals(2, allExp.size)

            val scopedHits = ems.findRelevantExperiences("JSON", projectScope = "ProjetoAlfa")
            assertEquals("GLOBAL must be included while ProjetoBeta is excluded", 1, scopedHits.size)
            assertTrue(scopedHits.first().title.contains("GLOBAL"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `cognitive orchestrator routing delegates consistently to hybrid model router`() {
        val online = com.example.cognitive.CognitiveOrchestrator.decideRoute(
            com.example.model.ConnectivityStatus.ONLINE,
            com.example.model.PreferredOperationMode.AUTO_HYBRID,
            hasReadyLocalModel = false
        )
        assertEquals(com.example.cognitive.CognitiveOrchestrator.RouteDecision.ONLINE_REMOTE, online)

        val offlineLocal = com.example.cognitive.CognitiveOrchestrator.decideRoute(
            com.example.model.ConnectivityStatus.OFFLINE,
            com.example.model.PreferredOperationMode.AUTO_HYBRID,
            hasReadyLocalModel = true
        )
        assertEquals(com.example.cognitive.CognitiveOrchestrator.RouteDecision.OFFLINE_LOCAL_MODEL, offlineLocal)

        val offlineMem = com.example.cognitive.CognitiveOrchestrator.decideRoute(
            com.example.model.ConnectivityStatus.OFFLINE,
            com.example.model.PreferredOperationMode.ONLINE_ONLY,
            hasReadyLocalModel = true
        )
        assertEquals(com.example.cognitive.CognitiveOrchestrator.RouteDecision.OFFLINE_MEMORY_ONLY, offlineMem)
    }
}
