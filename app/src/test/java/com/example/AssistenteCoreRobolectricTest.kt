package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.cognitive.AdaptivePersonalityEngine
import com.example.cognitive.AiDevelopmentEngine
import com.example.cognitive.AutonomousTaskEngine
import com.example.cognitive.CognitiveMemoryEngine
import com.example.cognitive.CognitiveOrchestrator
import com.example.cognitive.DynamicSkillSystem
import com.example.cognitive.WebKnowledgeEngine
import com.example.data.AppDatabase
import com.example.data.AssistantProjectEntity
import com.example.data.MemoryBackupManager
import com.example.data.MemoryCompression
import com.example.model.ActiveMemorySnapshot
import com.example.model.AdaptivePersonalityProfile
import com.example.model.ConnectivityStatus
import com.example.model.ExecutionPhase
import com.example.model.InputModality
import com.example.model.MemoryType
import com.example.model.PreferredOperationMode
import com.example.model.WebSourceLink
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
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AssistenteCoreRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name is ASSISTENTE`() {
        assertEquals("ASSISTENTE", context.getString(R.string.app_name))
    }

    @Test
    fun `memory compression is lossless and sha256 dedup is deterministic`() {
        val original = "ASSISTENTE 2.0 memória persistente ".repeat(20)
        val compressed = MemoryCompression.compressIfBeneficial(original)
        assertNotNull(compressed)
        assertEquals(original, MemoryCompression.decompress(compressed!!))

        val k1 = MemoryCompression.dedupKey("mem", "Kotlin | Compose")
        val k2 = MemoryCompression.dedupKey("mem", "  kotlin | compose  ")
        val k3 = MemoryCompression.dedupKey("mem", "Python | FastAPI")
        assertEquals(k1, k2)
        assertTrue(k1 != k3)
    }

    @Test
    fun `hcms saves full history, consolidates with source link, deduplicates, and marks contradiction`() = runBlocking {
        val memoryEngine = CognitiveMemoryEngine(db)

        val id1 = memoryEngine.saveFullConversationTurn(
            userText = "Prefiro respostas curtas e diretas sempre.",
            aiText = "Entendido, serei mais direto.",
            modality = InputModality.TEXT,
            skillLabel = null,
            connectivityMode = ConnectivityStatus.ONLINE
        )
        val c1 = memoryEngine.consolidateFromUserTurn("Prefiro respostas curtas e diretas sempre.", id1)
        assertTrue(c1.isNotEmpty())
        assertTrue(c1.first().sourceRecordIds.contains(id1))

        // Duplicate same preference must reuse entry and append source ID
        val id2 = memoryEngine.saveFullConversationTurn(
            userText = "Prefiro respostas curtas e diretas sempre.",
            aiText = "Certo.",
            modality = InputModality.TEXT,
            skillLabel = null,
            connectivityMode = ConnectivityStatus.ONLINE
        )
        memoryEngine.consolidateFromUserTurn("Prefiro respostas curtas e diretas sempre.", id2)
        val afterDedup = db.memoryEntryDao().getAllOnce().filter { it.title == "Preferência de resposta" }
        assertEquals(1, afterDedup.size)
        assertTrue(afterDedup.first().sourceRecordIds.contains(id1.toString()))
        assertTrue(afterDedup.first().sourceRecordIds.contains(id2.toString()))

        // Contradiction preserves old record and marks supersededById
        val id3 = memoryEngine.saveFullConversationTurn(
            userText = "Na verdade prefiro explicações detalhadas passo a passo.",
            aiText = "Atualizado.",
            modality = InputModality.TEXT,
            skillLabel = null,
            connectivityMode = ConnectivityStatus.ONLINE
        )
        memoryEngine.consolidateFromUserTurn("Na verdade prefiro explicações detalhadas passo a passo.", id3)
        val allMem = db.memoryEntryDao().getAllOnce()
        val oldEntry = allMem.firstOrNull { it.content.contains("curtas") }
        assertNotNull(oldEntry)
        assertNotNull(oldEntry?.supersededById)

        // Layer 3 active memory retrieves selectively without dumping full archive
        val snapshot = memoryEngine.retrieveActiveMemory("explicações detalhadas")
        assertTrue(snapshot.relevantMemories.any { it.content.contains("detalhadas") })
        assertTrue(snapshot.relatedHistory.isNotEmpty())
    }

    @Test
    fun `cognitive orchestrator routes accurately and builds honest offline report`() {
        assertEquals(
            CognitiveOrchestrator.RouteDecision.ONLINE_REMOTE,
            CognitiveOrchestrator.decideRoute(ConnectivityStatus.ONLINE, PreferredOperationMode.AUTO_HYBRID, hasReadyLocalModel = false)
        )
        assertEquals(
            CognitiveOrchestrator.RouteDecision.OFFLINE_LOCAL_MODEL,
            CognitiveOrchestrator.decideRoute(ConnectivityStatus.OFFLINE, PreferredOperationMode.AUTO_HYBRID, hasReadyLocalModel = true)
        )
        assertEquals(
            CognitiveOrchestrator.RouteDecision.OFFLINE_MEMORY_ONLY,
            CognitiveOrchestrator.decideRoute(ConnectivityStatus.OFFLINE, PreferredOperationMode.AUTO_HYBRID, hasReadyLocalModel = false)
        )
        assertEquals(
            CognitiveOrchestrator.RouteDecision.OFFLINE_MEMORY_ONLY,
            CognitiveOrchestrator.decideRoute(ConnectivityStatus.ONLINE, PreferredOperationMode.OFFLINE_ONLY, hasReadyLocalModel = false)
        )

        val (report, _) = CognitiveOrchestrator.buildHonestOfflineReport(
            query = "Qual a cotação do dólar hoje?",
            activeMemory = ActiveMemorySnapshot(),
            skillResultDetail = null,
            runtimeUnavailableReason = "Sem motor nativo empacotado."
        )
        assertTrue(report.contains("MODO OFFLINE"))
        assertTrue(report.contains("tempo real"))
        assertTrue(report.contains("Sem motor nativo empacotado."))
    }

    @Test
    fun `backup manager exports and reimports json with checksum and deduplication`() = runBlocking {
        val memEngine = CognitiveMemoryEngine(db)
        val cmdId = memEngine.saveFullConversationTurn(
            userText = "Lembre que meu projeto usa Room v3",
            aiText = "Anotado.",
            modality = InputModality.TEXT,
            skillLabel = null,
            connectivityMode = ConnectivityStatus.ONLINE
        )
        memEngine.consolidateFromUserTurn("Lembre que meu projeto usa Room v3", cmdId)
        db.assistantProjectDao().insert(
            AssistantProjectEntity(
                name = "Assistente Core",
                description = "App híbrido Android",
                primaryLanguage = "Kotlin",
                status = "Ativo",
                notes = "Usar SAF",
                fileNamesJson = "[]",
                createdAtMs = 1_700_000_000_000L,
                updatedAtMs = 1_700_000_000_000L
            )
        )
        val backupMgr = MemoryBackupManager(db)
        val profile = AdaptivePersonalityProfile(formality = 0.72f, depth = 0.81f, evolutionCount = 3)
        val json = backupMgr.exportToJson(profile)

        // Importing into same DB skips duplicates cleanly and checksum passes
        val sameDbReport = backupMgr.importFromJson(json) {}.getOrThrow()
        assertTrue(sameDbReport.checksumValid)
        assertEquals(0, sameDbReport.importedCommands)
        assertTrue(sameDbReport.skippedDuplicates >= 1)

        // Importing into fresh DB restores all data and personality profile
        val freshDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            var restoredProfile: AdaptivePersonalityProfile? = null
            val freshReport = MemoryBackupManager(freshDb).importFromJson(json) { restoredProfile = it }.getOrThrow()
            assertTrue(freshReport.checksumValid)
            assertEquals(1, freshReport.importedCommands)
            assertTrue(freshReport.importedMemories >= 1)
            assertEquals(1, freshReport.importedProjects)
            assertTrue(freshReport.personalityRestored)
            assertEquals(0.72f, restoredProfile?.formality ?: 0f, 0.001f)
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun `adaptive personality engine applies gradual clamped deltas`() {
        val initial = AdaptivePersonalityProfile(depth = 0.50f, objectivity = 0.50f, evolutionCount = 0)
        val updated = AdaptivePersonalityEngine.adaptFromUserInteraction(
            current = initial,
            userText = "Por favor, respostas curtas e mais objetivas com código Kotlin."
        )
        assertNotNull(updated)
        assertTrue(abs(updated!!.depth - initial.depth) <= 0.0801f)
        assertTrue(abs(updated.objectivity - initial.objectivity) <= 0.0801f)
        assertTrue(updated.technicalStyle > initial.technicalStyle)
        assertEquals(1, updated.evolutionCount)
    }

    @Test
    fun `web knowledge engine consolidates verified sources and detects staleness`() = runBlocking {
        val wkce = WebKnowledgeEngine(db)
        val past = System.currentTimeMillis() - 10L * 3_600_000L
        val saved = wkce.consolidateSources(
            query = "previsao do tempo sao paulo",
            sources = listOf(WebSourceLink(title = "Clima SP", uri = "https://example.org/clima", domain = "example.org")),
            responseExcerpt = "Sol com nuvens em São Paulo.",
            nowMs = past
        )
        assertEquals(1, saved)
        val found = wkce.findRelevantOffline("tempo sao paulo")
        assertEquals(1, found.size)
        assertTrue(found.first().isStale())
    }

    @Test
    fun `aide static analyzer validates json, delimiters, sql, secrets, and blocks path traversal`() {
        val validJson = AiDevelopmentEngine.analyzeCode("""{"ok": true, "items": [1, 2]}""", "data.json")
        assertTrue(validJson.isValid)

        val badJson = AiDevelopmentEngine.analyzeCode("""{"ok": }""", "broken.json")
        assertFalse(badJson.isValid)

        val unbalancedKt = AiDevelopmentEngine.analyzeCode("fun test() { val x = (1 + 2", "Test.kt")
        assertFalse(unbalancedKt.isValid)

        val sqlRisk = AiDevelopmentEngine.analyzeCode("DROP TABLE users;\nDELETE FROM logs;", "migrate.sql")
        assertTrue(sqlRisk.issues.any { it.severity == "ALERTA" })

        val secretRisk = AiDevelopmentEngine.analyzeCode("val k = \"ghp_1234567890abcdefghij123456\"", "Key.kt")
        assertFalse(secretRisk.isValid)

        val engine = AiDevelopmentEngine(context)
        val traversal = engine.resolveSafeSandboxFile(1L, "../../AndroidManifest.xml")
        assertTrue(traversal.isFailure || traversal.getOrNull()?.parentFile == engine.getProjectDir(1L).canonicalFile)
    }

    @Test
    fun `dynamic skill system exposes all 10 required modules`() {
        val codes = DynamicSkillSystem.initialModules.map { it.codeName }.toSet()
        assertEquals(10, DynamicSkillSystem.initialModules.size)
        val required = setOf(
            "CONVERSATION", "MEMORY", "PERSONALITY", "WEB_SEARCH", "OFFLINE_KNOWLEDGE",
            "PROGRAMMING", "FILE_ANALYSIS", "TASK_PLANNING", "PROJECT_MANAGEMENT", "SELF_IMPROVEMENT"
        )
        assertEquals(required, codes)
    }

    @Test
    fun `autonomous task engine enforces authorization gate and logs verified conclusion`() = runBlocking {
        val atee = AutonomousTaskEngine(db)
        val blocked = atee.runSupervisedTask(
            skillId = "file_analysis",
            taskTitle = "Excluir arquivos",
            requiresPermission = true,
            userAuthorized = false,
            action = { true to "Não deveria rodar" },
            verify = { true to "Não deveria verificar" }
        )
        assertEquals(ExecutionPhase.AWAITING_AUTH, blocked.phase)

        val allowed = atee.runSupervisedTask(
            skillId = "programming",
            taskTitle = "Validar módulo",
            requiresPermission = true,
            userAuthorized = true,
            action = { true to "Analisado" },
            verify = { true to "Integridade OK" }
        )
        assertEquals(ExecutionPhase.CONCLUSION, allowed.phase)
        assertTrue(db.executionLogDao().count() >= 2)
    }
}
