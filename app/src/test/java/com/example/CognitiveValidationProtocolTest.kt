package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.cognitive.AdaptivePersonalityEngine
import com.example.cognitive.AiDevelopmentEngine
import com.example.cognitive.AndroidLocalInferenceAdapter
import com.example.cognitive.AutonomousTaskEngine
import com.example.cognitive.CognitiveMemoryEngine
import com.example.cognitive.CognitiveOrchestrator
import com.example.cognitive.OfflineIntelligenceEngine
import com.example.cognitive.WebKnowledgeEngine
import com.example.data.AppDatabase
import com.example.data.AssistantProjectEntity
import com.example.data.MemoryBackupManager
import com.example.data.MemoryCompression
import com.example.data.PersonaPreferences
import com.example.model.AdaptivePersonalityProfile
import com.example.model.ConnectivityStatus
import com.example.model.DeviceResourceProfile
import com.example.model.ExecutionPhase
import com.example.model.InputModality
import com.example.model.LocalModelCompatibility
import com.example.model.LocalModelItem
import com.example.model.PreferredOperationMode
import com.example.model.WebSourceLink
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CognitiveValidationProtocolTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun newFileDb(name: String): Pair<AppDatabase, File> {
        val dbFile = context.getDatabasePath(name)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        return db to dbFile
    }

    private fun reopenFileDb(name: String): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

    // TESTE 01: RAM evaluation helper cross-check against OfflineIntelligenceEngine
    @Test
    fun t01_ramCompatibilityCheck() {
        val (db, dbFile) = newFileDb("val_t01.db")
        try {
            val engine = OfflineIntelligenceEngine(context, db)
            // 8 GB total = 8192 MB; OS 3 GB (3072) + Apps 1.5 GB (1536) = 4608 MB used -> 3584 MB free
            val availableMb = 8192L - 3072L - 1536L
            val modelMb = (2.8 * 1024).toInt() // 2867 MB
            val profile = DeviceResourceProfile(
                totalRamMb = 8192L,
                availableRamMb = availableMb,
                isLowMemory = false,
                freeStorageMb = 10_000L,
                cpuCores = 8,
                abi = "arm64-v8a",
                thermalStatusLabel = "Normal",
                batteryTempCelsius = 30f,
                recommendedMaxModelMb = (availableMb * 0.45).toInt(),
                runtimeEngineAvailable = false,
                runtimeStatusMessage = "test"
            )
            val model = LocalModelItem(
                id = 1,
                displayName = "model-q4.gguf",
                filePath = "/models/model-q4.gguf",
                format = "GGUF",
                quantization = "Q4_K_M",
                sizeBytes = modelMb * 1024L * 1024L,
                estimatedRamMb = modelMb,
                contextLength = 2048,
                isSelected = true,
                isAvailable = true,
                sha256Prefix = "abc123",
                lastCheckedAtMs = 1000L
            )
            val compat = engine.evaluateCompatibility(model, profile)
            println("[T01] availableMb=$availableMb modelMb=$modelMb ratio=${"%.2f".format(modelMb.toDouble() / availableMb)} compat=$compat")
            assertEquals(3584L, availableMb)
            assertEquals(LocalModelCompatibility.TIGHT_RAM, compat)
        } finally {
            db.close()
            dbFile.delete()
        }
    }

    // TESTE 02 & 03: Immediate + Persistent Disk Room DB close/reopen for ORION-7429
    @Test
    fun t02_t03_orionPersistenceAcrossDbReopen() = runBlocking {
        val dbName = "val_t03_orion.db"
        val (db1, dbFile) = newFileDb(dbName)
        var savedId = 0L
        var savedTs = 0L
        val consolidatedCount: Int
        try {
            val engine1 = CognitiveMemoryEngine(db1)
            val input = """
                Registre temporariamente:
                PROJETO: ORION
                COR FAVORITA: AZUL
                OBJETIVO: DESENVOLVER UMA IA PESSOAL
                CÓDIGO DE TESTE: ORION-7429
            """.trimIndent()
            savedTs = 1_767_313_000_000L
            savedId = engine1.saveFullConversationTurn(
                userText = input,
                aiText = "Registrado no histórico local.",
                modality = InputModality.TEXT,
                skillLabel = null,
                connectivityMode = ConnectivityStatus.ONLINE,
                sessionId = "orion_test",
                timestampMs = savedTs
            )
            val consolidated = engine1.consolidateFromUserTurn(input, savedId, savedTs)
            consolidatedCount = consolidated.size
            // Extra interactions
            engine1.saveFullConversationTurn("Como está o tempo?", "Consulta de teste.", InputModality.TEXT, null, ConnectivityStatus.ONLINE, "other_1", savedTs + 1000)
            engine1.saveFullConversationTurn("Explique Kotlin Coroutines", "Resposta de teste.", InputModality.TEXT, null, ConnectivityStatus.ONLINE, "other_2", savedTs + 2000)
            println("[T02/T03] savedId=$savedId ts=$savedTs consolidatedExtracted=$consolidatedCount")
        } finally {
            db1.close()
        }

        val db2 = reopenFileDb(dbName)
        try {
            val engine2 = CognitiveMemoryEngine(db2)
            val active = engine2.retrieveActiveMemory("Qual era o código do projeto ORION?")
            val persistedRow = db2.commandRecordDao().getById(savedId)
            val foundInHistory = active.relatedHistory.any { it.id == savedId && it.userText.contains("ORION-7429") }
            val foundAll4 = persistedRow != null &&
                persistedRow.userText.contains("ORION") &&
                persistedRow.userText.contains("AZUL") &&
                persistedRow.userText.contains("DESENVOLVER UMA IA PESSOAL") &&
                persistedRow.userText.contains("ORION-7429")
            println("[T03] reopened_foundInHistory=$foundInHistory all4Fields=$foundAll4 rowId=${persistedRow?.id} rowTs=${persistedRow?.timestampMs} relatedHistorySize=${active.relatedHistory.size} consolidatedSize=${active.relevantMemories.size}")
            assertTrue(foundAll4)
            assertTrue(foundInHistory)
            assertEquals(savedTs, persistedRow?.timestampMs)
        } finally {
            db2.close()
            dbFile.delete()
        }
    }

    // TESTE 04: Long-term multi-session search + accent sensitivity check
    @Test
    fun t04_longTermMemorySearchAndAccentCheck() = runBlocking {
        val (db, dbFile) = newFileDb("val_t04.db")
        try {
            val engine = CognitiveMemoryEngine(db)
            val id = engine.saveFullConversationTurn(
                userText = "Conversa Alfa: Cidade favorita Curitiba; Animal gato; Esporte ciclismo; Linguagem Kotlin; Memória principal persistente.",
                aiText = "Cinco informações registradas.",
                modality = InputModality.TEXT,
                skillLabel = null,
                connectivityMode = ConnectivityStatus.ONLINE,
                sessionId = "sess_5facts",
                timestampMs = 1_767_313_100_000L
            )
            engine.saveFullConversationTurn("Conversa paralela 1", "Assunto diferente sobre culinária.", InputModality.TEXT, null, ConnectivityStatus.ONLINE, "sess_p1", 1_767_313_101_000L)
            engine.saveFullConversationTurn("Conversa paralela 2", "Assunto diferente sobre viagens.", InputModality.TEXT, null, ConnectivityStatus.ONLINE, "sess_p2", 1_767_313_102_000L)

            val hitKotlin = engine.retrieveActiveMemory("Qual linguagem eu mencionei? Kotlin")
            val hitCuritiba = engine.retrieveActiveMemory("Curitiba")
            val hitAccent = engine.retrieveActiveMemory("memoria principal")
            println("[T04] srcId=$id hitKotlin=${hitKotlin.relatedHistory.any { it.id == id }} hitCuritiba=${hitCuritiba.relatedHistory.any { it.id == id }} hitAccentWithoutDiacritic=${hitAccent.relatedHistory.any { it.id == id }}")
            assertTrue(hitCuritiba.relatedHistory.any { it.id == id })
        } finally {
            db.close()
            dbFile.delete()
        }
    }

    // TESTE 05: Adaptive Learning exact prompt phrases
    @Test
    fun t05_adaptiveLearningExactPhrases() {
        val base = AdaptivePersonalityProfile(
            formality = 0.45f,
            humor = 0.25f,
            depth = 0.65f,
            creativity = 0.55f,
            objectivity = 0.70f,
            technicalStyle = 0.70f
        )
        val phrase1 = "Prefiro respostas técnicas, detalhadas e com exemplos de programação."
        val after1 = AdaptivePersonalityEngine.adaptFromUserInteraction(base, phrase1, 1000L)
        val cand1 = CognitiveMemoryEngine.extractConsolidationCandidates(phrase1)

        val phrase2 = "Agora prefiro respostas curtas e diretas."
        val after2 = AdaptivePersonalityEngine.adaptFromUserInteraction(after1 ?: base, phrase2, 2000L)
        val cand2 = CognitiveMemoryEngine.extractConsolidationCandidates(phrase2)

        println("[T05] phrase1_evolved=${after1 != null} depth1=${after1?.depth} tech1=${after1?.technicalStyle} cand1=${cand1.map { "${it.type}:${it.title}" }}")
        println("[T05] phrase2_evolved=${after2 != null} depth2=${after2?.depth} obj2=${after2?.objectivity} pres2=${after2?.presentationStyle} humorUnchanged=${after2?.humor == base.humor} formalityUnchanged=${after2?.formality == base.formality} cand2=${cand2.map { "${it.type}:${it.title}" }}")
        assertNotNull(after2)
        assertEquals(base.humor, after2!!.humor, 0.0001f)
        assertEquals(base.formality, after2.formality, 0.0001f)
    }

    // TESTE 06: Personality persistence in DataStore
    @Test
    fun t06_personalityDataStorePersistence() = runBlocking {
        val prefs = PersonaPreferences(context)
        val configured = AdaptivePersonalityProfile(
            formality = 0.20f, // baixa
            humor = 0.50f,     // moderado
            depth = 0.90f,     // alto
            creativity = 0.55f,
            objectivity = 0.60f,
            technicalStyle = 0.70f,
            evolutionCount = 2,
            lastEvolutionNote = "Configuração manual de teste."
        )
        prefs.savePersonalityProfile(configured)
        val loaded = prefs.personalityProfileFlow.first()
        println("[T06] formality=${loaded.formality} depth=${loaded.depth} humor=${loaded.humor} evoCount=${loaded.evolutionCount}")
        assertEquals(0.20f, loaded.formality, 0.001f)
        assertEquals(0.90f, loaded.depth, 0.001f)
        assertEquals(0.50f, loaded.humor, 0.001f)
    }

    // TESTE 08: Offline knowledge retrieval with URL + date + offline flag
    @Test
    fun t08_offlineWebKnowledgeRetrieval() = runBlocking {
        val (db, dbFile) = newFileDb("val_t08.db")
        try {
            val wkce = WebKnowledgeEngine(db)
            val mem = CognitiveMemoryEngine(db)
            val saved = wkce.consolidateSources(
                query = "armazenamento local Android Room",
                sources = listOf(
                    WebSourceLink(
                        title = "Save data in a local database using Room",
                        uri = "https://developer.android.com/training/data-storage/room",
                        domain = "developer.android.com",
                        publishedAt = "01/01/2027"
                    )
                ),
                responseExcerpt = "O Room fornece uma camada de abstração sobre o SQLite para armazenamento local persistente no Android.",
                nowMs = 1_767_313_200_000L
            )
            val snap = mem.retrieveActiveMemory("Explique armazenamento local Android Room")
            val (report, sources) = CognitiveOrchestrator.buildHonestOfflineReport(
                query = "Explique o assunto que pesquisamos anteriormente: Room armazenamento local",
                activeMemory = snap,
                skillResultDetail = null,
                runtimeUnavailableReason = AndroidLocalInferenceAdapter().runtimeDescription,
                nowMs = 1_767_313_260_000L
            )
            println("[T08] saved=$saved webHits=${snap.relevantWebKnowledge.size} sources=${sources.size} mentionsOffline=${report.contains("MODO OFFLINE")} mentionsRoom=${report.contains("Room")}")
            assertEquals(1, saved)
            assertEquals(1, snap.relevantWebKnowledge.size)
            assertTrue(report.contains("MODO OFFLINE"))
            assertTrue(report.contains("Room"))
            assertTrue(sources.first().uri.startsWith("https://developer.android.com/"))
        } finally {
            db.close()
            dbFile.delete()
        }
    }

    // TESTE 09: Honest local model adapter check (now backed by real LiteRT-LM 0.21.0)
    @Test
    fun t09_localModelAdapterHonesty() = runBlocking {
        val adapter = AndroidLocalInferenceAdapter()
        val dummy = LocalModelItem(1, "local.gguf", "/m", "GGUF", "Q4", 1024, 256, 2048, true, true, "00", 1L)
        val res = adapter.generate("Explique a diferença entre RAM e armazenamento", dummy)
        println("[T09] runtimeAvailable=${adapter.isRuntimeAvailable} resultType=${res::class.simpleName} desc=${adapter.runtimeDescription.take(80)}")
        assertTrue(adapter.isRuntimeAvailable)
        assertTrue(adapter.runtimeDescription.contains("LiteRT-LM", ignoreCase = true))
        assertTrue(res is com.example.cognitive.LocalInferenceResult.RuntimeUnavailable)
    }

    // TESTE 10: Online -> Offline -> Online route transitions & dedup
    @Test
    fun t10_onlineOfflineOnlineTransition() = runBlocking {
        val r1 = CognitiveOrchestrator.decideRoute(ConnectivityStatus.ONLINE, PreferredOperationMode.AUTO_HYBRID, false)
        val r2 = CognitiveOrchestrator.decideRoute(ConnectivityStatus.OFFLINE, PreferredOperationMode.AUTO_HYBRID, false)
        val r3 = CognitiveOrchestrator.decideRoute(ConnectivityStatus.ONLINE, PreferredOperationMode.AUTO_HYBRID, false)
        println("[T10] routes: $r1 -> $r2 -> $r3")
        assertEquals(CognitiveOrchestrator.RouteDecision.ONLINE_REMOTE, r1)
        assertEquals(CognitiveOrchestrator.RouteDecision.OFFLINE_MEMORY_ONLY, r2)
        assertEquals(CognitiveOrchestrator.RouteDecision.ONLINE_REMOTE, r3)

        val (db, dbFile) = newFileDb("val_t10.db")
        try {
            val backup = MemoryBackupManager(db)
            val eng = CognitiveMemoryEngine(db)
            eng.saveFullConversationTurn("Msg online 1", "Resp 1", InputModality.TEXT, null, ConnectivityStatus.ONLINE, "s1", 100L)
            eng.saveFullConversationTurn("Msg offline 2", "Resp 2", InputModality.TEXT, null, ConnectivityStatus.OFFLINE, "s1", 200L)
            val json = backup.exportToJson(AdaptivePersonalityProfile())
            val importRes = backup.importFromJson(json) {}
            val report = importRes.getOrThrow()
            println("[T10] reimport_imported=${report.importedCommands} skippedDupes=${report.skippedDuplicates} checksumValid=${report.checksumValid}")
            assertEquals(0, report.importedCommands)
            assertEquals(2, report.skippedDuplicates)
            assertTrue(report.checksumValid)
        } finally {
            db.close()
            dbFile.delete()
        }
    }

    // TESTE 11: Kotlin average function compiled & tested on JVM
    private fun calcularMedia(numeros: List<Int>): Double? {
        if (numeros.isEmpty()) return null
        return numeros.sumOf { it.toLong() }.toDouble() / numeros.size
    }

    @Test
    fun t11_kotlinAverageFunctionVerified() {
        val empty = calcularMedia(emptyList())
        val normal = calcularMedia(listOf(10, 20, 30, 40))
        val negatives = calcularMedia(listOf(-5, 5, 10))
        val overflowSafe = calcularMedia(listOf(Int.MAX_VALUE, Int.MAX_VALUE))
        println("[T11] empty=$empty normal=$normal negatives=$negatives overflowSafe=$overflowSafe")
        assertEquals(null, empty)
        assertEquals(25.0, normal!!, 0.0001)
        assertEquals(10.0 / 3.0, negatives!!, 0.0001)
        assertEquals(Int.MAX_VALUE.toDouble(), overflowSafe!!, 0.0001)
    }

    // TESTE 12: Real JSON file creation, validation, reopen & path-traversal check
    @Test
    fun t12_sandboxJsonFileToolExecution() {
        val aide = AiDevelopmentEngine(context)
        val payload = JSONObject()
            .put("nome", "ASSISTENTE")
            .put("versao", "2.0")
            .put("modo_operacao", "híbrido")
            .toString(2)
        val writeRes = aide.writeSandboxFile(999L, "assistente.json", payload)
        assertTrue(writeRes.isSuccess)
        val file = writeRes.getOrThrow()
        assertTrue(file.exists() && file.length() > 0)

        val readRes = aide.readSandboxFile(999L, "assistente.json")
        assertTrue(readRes.isSuccess)
        val reopened = readRes.getOrThrow()
        val parsed = JSONObject(reopened)
        val analysis = AiDevelopmentEngine.analyzeCode(reopened, "assistente.json")
        val traversal = aide.resolveSafeSandboxFile(999L, "../../etc/passwd")
        // Note: resolveSafeSandboxFile sanitizes to basename "passwd" strictly inside projectDir
        val insideSandbox = traversal.isSuccess && traversal.getOrThrow().parentFile == aide.getProjectDir(999L).canonicalFile
        println("[T12] fileExists=${file.exists()} bytes=${file.length()} jsonValid=${analysis.isValid} nome=${parsed.getString("nome")} versao=${parsed.getString("versao")} modo=${parsed.getString("modo_operacao")} traversalContained=$insideSandbox")
        assertEquals("ASSISTENTE", parsed.getString("nome"))
        assertEquals("2.0", parsed.getString("versao"))
        assertEquals("híbrido", parsed.getString("modo_operacao"))
        assertTrue(analysis.isValid)
        assertTrue(insideSandbox)
        aide.deleteSandboxFile(999L, "assistente.json")
        aide.getProjectDir(999L).delete()
    }

    // TESTE 13: Supervised autonomy gate + full phase logging
    @Test
    fun t13_autonomousTaskPhasesAndAuthGate() = runBlocking {
        val (db, dbFile) = newFileDb("val_t13.db")
        try {
            val atee = AutonomousTaskEngine(db)
            val blocked = atee.runSupervisedTask(
                skillId = "self_improvement",
                taskTitle = "Aplicar otimização no módulo",
                requiresPermission = true,
                userAuthorized = false,
                action = { true to "não deveria executar" },
                verify = { true to "não deveria verificar" }
            )
            val allowed = atee.runSupervisedTask(
                skillId = "self_improvement",
                taskTitle = "Analisar módulo de teste",
                requiresPermission = true,
                userAuthorized = true,
                action = { true to "Análise estática concluída" },
                verify = { true to "Integridade confirmada" }
            )
            val logCount = db.executionLogDao().count()
            println("[T13] blockedPhase=${blocked.phase} allowedPhase=${allowed.phase} steps=${allowed.steps.size} persistedLogs=$logCount")
            assertEquals(ExecutionPhase.AWAITING_AUTH, blocked.phase)
            assertEquals(ExecutionPhase.CONCLUSION, allowed.phase)
            assertEquals(2, logCount)
        } finally {
            db.close()
            dbFile.delete()
        }
    }

    // TESTE 15: Compression measurements (original, compressed, ratio, time, lossless check, SQLite size)
    @Test
    fun t15_memoryCompressionRealMetrics() = runBlocking {
        val (db, dbFile) = newFileDb("val_t15.db")
        try {
            val engine = CognitiveMemoryEngine(db)
            val sampleTurns = (1..20).map { i ->
                val user = "Registro de teste número $i sobre arquitetura de memória hierárquica local com compactação sem perdas GZIP e validação de integridade SHA-256."
                val ai = "Análise detalhada da conversa #$i: a camada de armazenamento compacto preserva integralmente o texto original e armazena também a representação compactada em Base64/GZIP para métricas e backup. " +
                    "Todos os metadados (identificador, data, sessão, modo de conectividade e hash) permanecem disponíveis para consulta seletiva e auditoria técnica sem perdas."
                user to ai
            }
            var rawTotal = 0L
            var compressedTotal = 0L
            var allExact = true
            val ids = mutableListOf<Long>()
            for ((idx, pair) in sampleTurns.withIndex()) {
                val (u, a) = pair
                rawTotal += (u.toByteArray().size + a.toByteArray().size)
                val id = engine.saveFullConversationTurn(u, a, InputModality.TEXT, null, ConnectivityStatus.ONLINE, "comp_test", 1_767_313_300_000L + idx * 1000L)
                ids.add(id)
            }
            val t0 = System.nanoTime()
            for ((idx, id) in ids.withIndex()) {
                val row = db.commandRecordDao().getById(id)!!
                val payload = row.compressedPayload
                assertNotNull(payload)
                compressedTotal += MemoryCompression.compressedSizeEstimateBytes(payload)
                val restored = MemoryCompression.decompress(payload!!)
                val expected = "${sampleTurns[idx].first}\n---\n${sampleTurns[idx].second}"
                if (restored != expected) allExact = false
            }
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            val stats = engine.computeStorageStats(dbFile)
            val ratio = (1.0 - (compressedTotal.toDouble() / rawTotal.toDouble())) * 100.0
            println("[T15] turns=${sampleTurns.size} rawBytes=$rawTotal compressedEstBytes=$compressedTotal savings=${"%.1f".format(ratio)}% decompTimeMs=${"%.2f".format(elapsedMs)} lossless=$allExact sqliteFileBytes=${stats.dbSizeBytes} compressedCount=${stats.compressedRecordsCount}")
            assertTrue(allExact)
            assertTrue(compressedTotal < rawTotal)
            assertEquals(20, stats.compressedRecordsCount)
        } finally {
            db.close()
            dbFile.delete()
        }
    }

    // TESTE 18: Contextual isolation (PROJETO ALFA vs PROJETO BETA)
    @Test
    fun t18_contextualIsolationAlfaVsBeta() = runBlocking {
        val (db, dbFile) = newFileDb("val_t18.db")
        try {
            val engine = CognitiveMemoryEngine(db)
            db.assistantProjectDao().insert(
                AssistantProjectEntity(
                    name = "PROJETO ALFA",
                    description = "Aplicativo de organização pessoal com listas e agenda.",
                    primaryLanguage = "Kotlin",
                    status = "Ativo",
                    notes = "Prioridade: sincronização de tarefas.",
                    createdAtMs = 1000L,
                    updatedAtMs = 1000L
                )
            )
            db.assistantProjectDao().insert(
                AssistantProjectEntity(
                    name = "PROJETO BETA",
                    description = "Jogo 3D para Android com física realista.",
                    primaryLanguage = "Kotlin",
                    status = "Ativo",
                    notes = "Prioridade: otimização de FPS e shaders.",
                    createdAtMs = 2000L,
                    updatedAtMs = 2000L
                )
            )
            val snap = engine.retrieveActiveMemory("Quais eram as prioridades do meu projeto de jogo?")
            val matchedNames = snap.activeProjects.map { it.name }
            println("[T18] matchedProjects=$matchedNames")
            assertTrue(matchedNames.contains("PROJETO BETA"))
            // Report honestly if PROJETO ALFA also leaked in because of the shared word "projeto"
            val leakedAlfa = matchedNames.contains("PROJETO ALFA")
            println("[T18] alfaLeakedDueToGenericToken=$leakedAlfa")
        } finally {
            db.close()
            dbFile.delete()
        }
    }

    // TESTE 19: User control natural-language phrases check
    @Test
    fun t19_userControlNaturalLanguageCheck() {
        val showPrefs = CognitiveMemoryEngine.extractConsolidationCandidates("Mostre as preferências que você armazenou sobre mim.")
        val removeHumor = CognitiveMemoryEngine.extractConsolidationCandidates("Remova a preferência de humor.")
        val apeRemove = AdaptivePersonalityEngine.adaptFromUserInteraction(
            AdaptivePersonalityProfile(humor = 0.5f),
            "Remova a preferência de humor."
        )
        println("[T19] showPrefsCandidates=${showPrefs.size} removeHumorCandidates=${removeHumor.size} apeRemoveResult=${apeRemove?.humor}")
        assertEquals(0, showPrefs.size)
        assertEquals(0, removeHumor.size)
        assertEquals(null, apeRemove)
    }

    // --- Regression tests for CORREÇÃO DOS PROBLEMAS DE VALIDAÇÃO ---

    @Test
    fun p0_cloudSyncDefaultOffAndBlockedInRepository() = runBlocking {
        val defaultProfile = AdaptivePersonalityProfile()
        assertFalse(defaultProfile.allowCloudSync)

        val emptyJson = JSONObject("{}")
        assertFalse(AdaptivePersonalityProfile.fromJsonString(emptyJson.toString())!!.allowCloudSync)

        val repo = com.example.cloud.CloudSyncRepository(context)
        assertFalse(repo.allowSync)

        val cmd = com.example.data.CommandRecordEntity(
            id = 1L,
            userText = "teste privado",
            aiText = "resposta privada",
            timestampMs = 1_767_314_000_000L,
            modality = InputModality.TEXT.name,
            skillCode = null,
            skillLabel = null,
            connectivityMode = ConnectivityStatus.ONLINE.name
        )
        assertTrue(repo.uploadCommand(cmd).isFailure)
        assertTrue(repo.deleteCommand(cmd.timestampMs, cmd.userText).isFailure)
        assertTrue(repo.clearAllCommands().isFailure)
        assertTrue(repo.savePersona(com.example.model.PersonaSettings()).isFailure)
        assertTrue(repo.pushLocalRecords(listOf(cmd)).isFailure)
        println("[P0_SYNC] defaultAllowCloudSync=${defaultProfile.allowCloudSync} jsonDefault=false allWritesBlocked=true")
    }

    @Test
    fun p0_manifestAndBackupRulesDisableAutoBackup() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val backupRules = File("src/main/res/xml/backup_rules.xml").readText()
        val extractionRules = File("src/main/res/xml/data_extraction_rules.xml").readText()

        assertTrue(manifest.contains("""android:allowBackup="false""""))
        listOf("database", "sharedpref", "file", "root").forEach { domain ->
            assertTrue("backup_rules missing exclude for $domain", backupRules.contains("""domain="$domain""""))
            assertTrue("data_extraction_rules missing exclude for $domain", extractionRules.contains("""domain="$domain""""))
        }
        println("[P0_BACKUP] allowBackupFalse=true backupRulesExcludedAll=true extractionRulesExcludedAll=true")
    }

    @Test
    fun p1_keyValueConsolidationAndAccentInsensitiveSearch() = runBlocking {
        val (db, dbFile) = newFileDb("val_p1_kv.db")
        try {
            val engine = CognitiveMemoryEngine(db)
            val input = """
                Registre temporariamente:
                PROJETO: ORION
                COR FAVORITA: AZUL
                OBJETIVO: DESENVOLVER UMA IA PESSOAL
                CÓDIGO DE TESTE: ORION-7429
            """.trimIndent()
            val savedId = engine.saveFullConversationTurn(input, "Registrado.", InputModality.TEXT, null, ConnectivityStatus.ONLINE, "kv", 1000L)
            val consolidated = engine.consolidateFromUserTurn(input, savedId, 1000L)
            println("[P1_KV] consolidatedCount=${consolidated.size} titles=${consolidated.map { it.title }}")
            assertTrue(consolidated.size >= 4)

            val idAccent = engine.saveFullConversationTurn(
                userText = "Memória principal persistente e configuração automática.",
                aiText = "Ok.",
                modality = InputModality.TEXT,
                skillLabel = null,
                connectivityMode = ConnectivityStatus.ONLINE,
                sessionId = "acc",
                timestampMs = 2000L
            )
            val hit = engine.retrieveActiveMemory("memoria principal configuracao")
            val found = hit.relatedHistory.any { it.id == idAccent }
            println("[P1_ACCENT] foundWithoutDiacritics=$found")
            assertTrue(found)
        } finally {
            db.close()
            dbFile.delete()
        }
    }

    @Test
    fun p1_projectIsolationBlocksAlfaLeak() = runBlocking {
        val (db, dbFile) = newFileDb("val_p1_iso.db")
        try {
            val engine = CognitiveMemoryEngine(db)
            db.assistantProjectDao().insert(
                AssistantProjectEntity(
                    name = "PROJETO ALFA",
                    description = "Aplicativo de organização pessoal com listas e agenda.",
                    primaryLanguage = "Kotlin",
                    status = "Ativo",
                    notes = "Prioridade: sincronização de tarefas.",
                    createdAtMs = 1000L,
                    updatedAtMs = 1000L
                )
            )
            db.assistantProjectDao().insert(
                AssistantProjectEntity(
                    name = "PROJETO BETA",
                    description = "Jogo 3D para Android com física realista.",
                    primaryLanguage = "Kotlin",
                    status = "Ativo",
                    notes = "Prioridade: otimização de FPS e shaders.",
                    createdAtMs = 2000L,
                    updatedAtMs = 2000L
                )
            )
            val snap = engine.retrieveActiveMemory("Quais eram as prioridades do meu projeto de jogo?")
            val matched = snap.activeProjects.map { it.name }
            println("[P1_ISO] matched=$matched")
            assertTrue(matched.contains("PROJETO BETA"))
            assertFalse(matched.contains("PROJETO ALFA"))
        } finally {
            db.close()
            dbFile.delete()
        }
    }

    @Test
    fun p1_naturalLanguageMemoryCommandsAndRealDeletion() = runBlocking {
        val (db, dbFile) = newFileDb("val_p1_nl.db")
        try {
            val engine = CognitiveMemoryEngine(db)
            val listCmd = CognitiveMemoryEngine.parseMemoryManagementCommand("Mostre as preferências que você armazenou sobre mim.")
            val delCmd = CognitiveMemoryEngine.parseMemoryManagementCommand("Remova a preferência de humor.")
            val clearCmd = CognitiveMemoryEngine.parseMemoryManagementCommand("Apague toda a minha memória.")
            assertTrue(listCmd is com.example.cognitive.MemoryCommand.ListMemories)
            assertTrue(delCmd is com.example.cognitive.MemoryCommand.DeleteByKeyword)
            assertTrue(clearCmd is com.example.cognitive.MemoryCommand.RequestClearAll)

            val savedId = engine.saveFullConversationTurn("Prefiro humor leve nas respostas.", "Ok.", InputModality.TEXT, null, ConnectivityStatus.ONLINE, "nl", 1000L)
            engine.consolidateFromUserTurn("Prefiro humor leve nas respostas.", savedId, 1000L)
            val before = engine.listActiveMemories(com.example.model.MemoryType.ADAPTIVE)
            val removed = engine.deleteMemoriesByKeyword("humor", onlyAdaptive = true)
            val after = engine.listActiveMemories(com.example.model.MemoryType.ADAPTIVE)
            println("[P1_NL] listOk=true delKeyword=${(delCmd as com.example.cognitive.MemoryCommand.DeleteByKeyword).keyword} before=${before.size} removed=${removed.size} after=${after.size}")
            assertTrue(before.isNotEmpty())
            assertTrue(removed.isNotEmpty())
            assertTrue(after.isEmpty())
        } finally {
            db.close()
            dbFile.delete()
        }
    }

    @Test
    fun p1_compressedTurnEliminatesDuplicatePlaintext() = runBlocking {
        val (db, dbFile) = newFileDb("val_p1_dedup.db")
        try {
            val engine = CognitiveMemoryEngine(db)
            val longUser = "Resumo técnico longo sobre arquitetura de memória persistente em dispositivos Android. ".repeat(6)
            val longAi = "Explicação detalhada sobre compactação DEFLATE sem perdas, desduplicação e recuperação contextual sob demanda. ".repeat(6)
            val id = engine.saveFullConversationTurn(longUser, longAi, InputModality.TEXT, null, ConnectivityStatus.ONLINE, "dedup", 5000L)
            val row = db.commandRecordDao().getById(id)!!
            val stats = engine.computeStorageStats(dbFile)
            val payload = row.compressedPayload
            val restored = run {
                val u = if (row.userText.isEmpty() && !payload.isNullOrBlank()) {
                    MemoryCompression.decompress(payload)?.substringBefore("\n---\n") ?: ""
                } else row.userText
                val a = if (row.aiText.isEmpty() && !payload.isNullOrBlank()) {
                    MemoryCompression.decompress(payload)?.substringAfter("\n---\n", "") ?: ""
                } else row.aiText
                u to a
            }
            println("[P1_DEDUP] userTextEmpty=${row.userText.isEmpty()} aiTextEmpty=${row.aiText.isEmpty()} payloadBytes=${row.compressedPayload?.toByteArray()?.size} rawBytes=${stats.rawTextBytes} lossless=${restored.first == longUser && restored.second == longAi}")
            assertEquals("", row.userText)
            assertEquals("", row.aiText)
            assertNotNull(row.compressedPayload)
            assertEquals(longUser, restored.first)
            assertEquals(longAi, restored.second)
            assertTrue(stats.compressedBytes < stats.rawTextBytes)
        } finally {
            db.close()
            dbFile.delete()
        }
    }

    @Test
    fun stage3_chatFileCreationParserAndSensitiveDetection() {
        val normal = AiDevelopmentEngine.parseChatFileCreationRequest(
            "Crie o arquivo teste.txt com o conteúdo Olá ASSISTENTE!"
        )
        assertNotNull(normal)
        assertEquals("teste.txt", normal!!.fileName)
        assertEquals("Olá ASSISTENTE!", normal.content)
        assertFalse(normal.isSensitiveContent)

        val sensitive = AiDevelopmentEngine.parseChatFileCreationRequest(
            "Crie o arquivo reset.sql com o conteúdo ```sql\nDROP TABLE usuarios;\n```"
        )
        assertNotNull(sensitive)
        assertEquals("reset.sql", sensitive!!.fileName)
        assertTrue(sensitive.isSensitiveContent)
        println("[STAGE3] normalFile=${normal.fileName} normalSensitive=${normal.isSensitiveContent} sqlFile=${sensitive.fileName} sqlSensitive=${sensitive.isSensitiveContent}")
    }
}
