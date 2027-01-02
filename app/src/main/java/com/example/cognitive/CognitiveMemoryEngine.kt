package com.example.cognitive

import com.example.data.AppDatabase
import com.example.data.CommandRecordEntity
import com.example.data.MemoryCompression
import com.example.data.MemoryEntryEntity
import com.example.model.ActiveMemorySnapshot
import com.example.model.AssistantProjectItem
import com.example.model.ChatEntry
import com.example.model.ConnectivityStatus
import com.example.model.InputModality
import com.example.model.MemoryConfidence
import com.example.model.MemoryItem
import com.example.model.MemoryLayer
import com.example.model.MemoryStorageStats
import com.example.model.MemoryType
import com.example.model.WebKnowledgeItem
import org.json.JSONArray
import java.io.File
import java.text.Normalizer
import java.util.Locale
import kotlin.math.min

/**
 * Natural-language memory management commands recognized directly by HCMS.
 */
sealed interface MemoryCommand {
    data class ListMemories(val filterType: MemoryType? = null) : MemoryCommand
    data class DeleteByKeyword(val keyword: String, val isPreference: Boolean = false) : MemoryCommand
    data object RequestClearAll : MemoryCommand
}

/**
 * Hierarchical Cognitive Memory System (HCMS):
 * - Layer 1: Memória Completa (lossless compact conversation archive in Room, zero duplicate bloat)
 * - Layer 2: Memória Consolidada (structured CHAVE: VALOR facts, preferences, corrections, deduplicated)
 * - Layer 3: Memória Ativa (accent-insensitive, project-isolated selective retrieval)
 */
class CognitiveMemoryEngine(private val db: AppDatabase) {

    data class ConsolidationCandidate(
        val type: MemoryType,
        val title: String,
        val content: String,
        val confidence: MemoryConfidence,
        val importance: Int,
        val isCorrection: Boolean = false
    )

    suspend fun saveFullConversationTurn(
        userText: String,
        aiText: String,
        modality: InputModality,
        skillLabel: String?,
        connectivityMode: ConnectivityStatus,
        sessionId: String = "default",
        timestampMs: Long = System.currentTimeMillis()
    ): Long {
        val fullCombined = "$userText\n---\n$aiText"
        val dedupHash = MemoryCompression.dedupKey("cmd", "$timestampMs|$userText")
        val candidateCompressed = MemoryCompression.compressIfBeneficial(fullCombined)
        // Verify lossless round-trip before eliminating plaintext duplication.
        val verifiedCompressed = candidateCompressed?.takeIf { encoded ->
            MemoryCompression.decompress(encoded) == fullCombined
        }

        val entity = if (verifiedCompressed != null) {
            // Compact storage: full lossless text lives ONLY inside compressedPayload (no duplicate bloat).
            CommandRecordEntity(
                userText = "",
                aiText = "",
                timestampMs = timestampMs,
                modality = modality.name,
                skillCode = null,
                skillLabel = skillLabel,
                sessionId = sessionId,
                connectivityMode = connectivityMode.name,
                compressedPayload = verifiedCompressed,
                dedupHash = dedupHash
            )
        } else {
            CommandRecordEntity(
                userText = userText,
                aiText = aiText,
                timestampMs = timestampMs,
                modality = modality.name,
                skillCode = null,
                skillLabel = skillLabel,
                sessionId = sessionId,
                connectivityMode = connectivityMode.name,
                compressedPayload = null,
                dedupHash = dedupHash
            )
        }
        return db.commandRecordDao().insert(entity)
    }

    /**
     * Layer 3 Active Memory: accent-insensitive selective retrieval with strict
     * project context isolation so generic words like "projeto" never mix ALFA and BETA.
     */
    suspend fun retrieveActiveMemory(
        query: String,
        maxMemories: Int = 6,
        maxHistory: Int = 4,
        maxWeb: Int = 3
    ): ActiveMemorySnapshot {
        val tokens = extractKeywords(query)
        val allActiveMemories = db.memoryEntryDao().getAllOnce().filter { it.supersededById == null }
        val scoredMemories = allActiveMemories
            .map { entity ->
                val item = entity.toDomain()
                val text = "${item.title} ${item.content}"
                val score = scoreRelevance(text, tokens, item.importance, item.confidence, item.updatedAtMs)
                item to score
            }
            .filter { (item, score) ->
                if (tokens.isEmpty()) item.importance >= 4 else score > 0.5
            }
            .sortedByDescending { it.second }
            .take(maxMemories)
            .map { it.first }

        // Accent-insensitive search across Layer 1 full history (resolves compressed payloads transparently)
        val allHistoryRows = db.commandRecordDao().getAllForBackup()
        val rankedHistory = if (tokens.isEmpty()) {
            allHistoryRows.take(maxHistory).map { it.toChatEntry() }
        } else {
            allHistoryRows
                .mapNotNull { row ->
                    val (u, a) = row.resolvedTexts()
                    val score = scoreRelevance(
                        "$u $a",
                        tokens,
                        importance = 3,
                        confidence = MemoryConfidence.CONFIRMED,
                        updatedAtMs = row.timestampMs
                    )
                    if (score > 0.0) row to score else null
                }
                .sortedByDescending { it.second }
                .take(maxHistory)
                .map { (row, _) -> row.toChatEntry() }
        }

        // Accent-insensitive search across WKCE web knowledge
        val rankedWeb = if (tokens.isEmpty()) {
            emptyList()
        } else {
            db.webKnowledgeDao().getAllOnce()
                .mapNotNull { row ->
                    val normText = normalizeText("${row.title} ${row.summary} ${row.query} ${row.tags}")
                    val hits = tokens.count { normText.contains(it) }
                    if (hits > 0) row.toDomain() to hits else null
                }
                .sortedWith(compareByDescending<Pair<WebKnowledgeItem, Int>> { it.second }.thenByDescending { it.first.consultedAtMs })
                .take(maxWeb)
                .map { it.first }
        }

        // Context-isolated project retrieval: requires matching at least one discriminative token
        // (ignoring generic words like "projeto", "prioridades", "meu", "ativo") when present.
        val allProjects = db.assistantProjectDao().getAllOnce()
        val specificProjectTokens = tokens.filter { it !in PROJECT_GENERIC_TOKENS }
        val projects = if (tokens.isEmpty()) {
            allProjects.take(3).map { it.toDomain() }
        } else {
            val activeTokens = if (specificProjectTokens.isNotEmpty()) specificProjectTokens else tokens
            allProjects
                .mapNotNull { p ->
                    val normName = normalizeText(p.name)
                    val normBody = normalizeText("${p.description} ${p.primaryLanguage} ${p.notes}")
                    val nameHits = activeTokens.count { normName.contains(it) }
                    val bodyHits = activeTokens.count { normBody.contains(it) }
                    val totalScore = nameHits * 3.0 + bodyHits * 1.5
                    if (totalScore > 0.0) p.toDomain() to totalScore else null
                }
                .sortedByDescending { it.second }
                .take(3)
                .map { it.first }
        }

        return ActiveMemorySnapshot(
            relevantMemories = scoredMemories,
            relatedHistory = rankedHistory,
            relevantWebKnowledge = rankedWeb,
            activeProjects = projects
        )
    }

    /**
     * Layer 2 Automatic Consolidation (CALE): extracts explicit preferences, CHAVE: VALOR facts,
     * corrections, goals, and projects from a user message, linking back to [sourceRecordId].
     */
    suspend fun consolidateFromUserTurn(
        userText: String,
        sourceRecordId: Long,
        nowMs: Long = System.currentTimeMillis()
    ): List<MemoryItem> {
        val candidates = extractConsolidationCandidates(userText)
        val saved = mutableListOf<MemoryItem>()

        for (candidate in candidates) {
            val dedupKey = MemoryCompression.dedupKey("mem", "${candidate.type.name}|${candidate.title}|${candidate.content}")
            val existingExact = db.memoryEntryDao().findByDedupKey(dedupKey)
            if (existingExact != null) {
                val refs = parseIds(existingExact.sourceRecordIds).toMutableSet()
                refs.add(sourceRecordId)
                val updated = existingExact.copy(
                    sourceRecordIds = refs.joinToString(","),
                    updatedAtMs = nowMs,
                    importance = maxOf(existingExact.importance, candidate.importance)
                )
                db.memoryEntryDao().update(updated)
                saved.add(updated.toDomain())
                continue
            }

            val prior = db.memoryEntryDao().findLatestByTypeAndTitle(
                type = candidate.type.name,
                titlePrefix = candidate.title.take(28)
            )
            val newId = db.memoryEntryDao().insert(
                MemoryEntryEntity(
                    type = candidate.type.name,
                    title = candidate.title.take(120),
                    content = candidate.content.take(1200),
                    source = if (candidate.isCorrection) "Correção do usuário" else "Consolidação HCMS",
                    createdAtMs = nowMs,
                    updatedAtMs = nowMs,
                    layer = MemoryLayer.CONSOLIDATED.name,
                    confidence = candidate.confidence.name,
                    importance = candidate.importance.coerceIn(1, 5),
                    sourceRecordIds = sourceRecordId.toString(),
                    dedupKey = dedupKey
                )
            )
            if (prior != null && prior.id != newId &&
                (candidate.isCorrection || prior.title.equals(candidate.title, ignoreCase = true))
            ) {
                db.memoryEntryDao().markSuperseded(oldId = prior.id, newId = newId)
            }
            val row = db.memoryEntryDao().getAllOnce().firstOrNull { it.id == newId }
            if (row != null) saved.add(row.toDomain())
        }
        return saved
    }

    /**
     * Deletes active memories matching [keyword] accent-insensitively. Returns the removed entries.
     */
    suspend fun deleteMemoriesByKeyword(keyword: String, onlyAdaptive: Boolean = false): List<MemoryItem> {
        val normKey = normalizeText(keyword).trim()
        if (normKey.isEmpty()) return emptyList()
        val matches = db.memoryEntryDao().getAllOnce()
            .filter { entity ->
                val typeMatch = !onlyAdaptive || entity.type == MemoryType.ADAPTIVE.name
                val textNorm = normalizeText("${entity.title} ${entity.content}")
                typeMatch && textNorm.contains(normKey)
            }
        for (item in matches) {
            db.memoryEntryDao().deleteById(item.id)
        }
        return matches.map { it.toDomain() }
    }

    suspend fun listActiveMemories(filterType: MemoryType? = null): List<MemoryItem> {
        return db.memoryEntryDao().getAllOnce()
            .filter { it.supersededById == null && (filterType == null || it.type == filterType.name) }
            .map { it.toDomain() }
    }

    suspend fun computeStorageStats(dbFile: File?): MemoryStorageStats {
        val allCmds = db.commandRecordDao().getAllForBackup()
        var rawBytes = 0L
        var compressedBytes = 0L
        var compressedCount = 0
        for (c in allCmds) {
            val (u, a) = c.resolvedTexts()
            rawBytes += (u.toByteArray(Charsets.UTF_8).size + a.toByteArray(Charsets.UTF_8).size)
            if (!c.compressedPayload.isNullOrBlank()) {
                compressedCount++
                compressedBytes += c.compressedPayload.toByteArray(Charsets.UTF_8).size
            }
        }
        return MemoryStorageStats(
            fullHistoryCount = allCmds.size,
            consolidatedMemoryCount = db.memoryEntryDao().count(),
            webKnowledgeCount = db.webKnowledgeDao().count(),
            projectCount = db.assistantProjectDao().count(),
            executionLogCount = db.executionLogDao().count(),
            compressedRecordsCount = compressedCount,
            dbSizeBytes = dbFile?.takeIf { it.exists() }?.length() ?: 0L,
            rawTextBytes = rawBytes,
            compressedBytes = compressedBytes
        )
    }

    companion object {
        private val PT_STOPWORDS = setOf(
            "a", "o", "as", "os", "um", "uma", "uns", "umas", "de", "do", "da", "dos", "das",
            "em", "no", "na", "nos", "nas", "por", "para", "com", "sem", "sob", "sobre",
            "e", "ou", "mas", "que", "se", "como", "qual", "quais", "quem", "onde", "quando",
            "meu", "minha", "meus", "minhas", "seu", "sua", "esse", "essa", "isso", "isto",
            "foi", "era", "eram", "sao", "ser", "esta", "este", "voce", "nao", "sim", "mais",
            "muito", "tem", "ter", "pode", "quero", "favor", "diga", "fale", "agora", "hoje"
        )

        // Generic nouns/attributes that appear across multiple projects and must NOT cause cross-project leakage.
        private val PROJECT_GENERIC_TOKENS = setOf(
            "projeto", "projetos", "prioridade", "prioridades", "status", "nota", "notas",
            "detalhe", "detalhes", "informacao", "informacoes", "objetivo", "objetivos",
            "atual", "ativo", "descricao", "linguagem", "arquivo", "arquivos", "plano", "planos"
        )

        private val KEY_VALUE_IGNORE_KEYS = setOf(
            "http", "https", "ftp", "mailto", "registre temporariamente", "aviso", "nota", "obs", "exemplo"
        )

        fun normalizeText(input: String): String {
            return Normalizer.normalize(input, Normalizer.Form.NFD)
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .lowercase(Locale.ROOT)
        }

        fun extractKeywords(text: String): List<String> {
            val normalized = normalizeText(text)
            return normalized
                .split(Regex("[^a-z0-9_]+"))
                .filter { it.length >= 3 && it !in PT_STOPWORDS }
                .distinct()
        }

        /**
         * Parses natural-language commands to inspect, delete, or request clearing stored memories/preferences.
         */
        fun parseMemoryManagementCommand(rawText: String): MemoryCommand? {
            val norm = normalizeText(rawText).trim()
            if (norm.length < 6) return null

            // Clear all (requires confirmation — never executed destructively without asking!)
            if (Regex("(?:limp|apag|exclu|delet)\\w*\\s+(?:(?:todas?\\s+as?|toda\\s+a)\\s+)?(?:minhas?\\s+|minha\\s+|meu\\s+|meus\\s+)?memori\\w*").containsMatchIn(norm)) {
                return MemoryCommand.RequestClearAll
            }

            // Show / list stored preferences or memories
            if (Regex("(?:mostr|list|exib|quais)\\w*.*(?:preferenci\\w*|memori\\w*\\s+(?:armazenad|salv|guardad)|voce\\s+(?:armazenou|lembra|salvou)\\s+sobre\\s+mim)").containsMatchIn(norm)) {
                val filter = when {
                    norm.contains("preferenci") -> MemoryType.ADAPTIVE
                    norm.contains("projeto") -> MemoryType.PROJECT
                    else -> null
                }
                return MemoryCommand.ListMemories(filterType = filter)
            }

            // Remove preference by trait or keyword (e.g., "Remova a preferência de humor.")
            val removePrefMatch = Regex("(?:remov|apag|exclu|delet|esquec)\\w*\\s+(?:a\\s+|o\\s+|minha\\s+)?preferencia\\s+(?:de\\s+|sobre\\s+|do\\s+|da\\s+)?([a-z0-9_\\s-]+)").find(norm)
            if (removePrefMatch != null) {
                val kw = removePrefMatch.groupValues[1].trim().trimEnd('.', '!', '?')
                if (kw.length >= 3) {
                    return MemoryCommand.DeleteByKeyword(keyword = kw, isPreference = true)
                }
            }

            // Remove general memory by keyword (e.g., "Esqueça a memória sobre ORION")
            val removeMemMatch = Regex("(?:remov|apag|exclu|delet|esquec)\\w*\\s+(?:a\\s+|o\\s+)?(?:memoria|registro|fato)\\s+(?:sobre\\s+|de\\s+|do\\s+|da\\s+)?([a-z0-9_\\s-]+)").find(norm)
            if (removeMemMatch != null) {
                val kw = removeMemMatch.groupValues[1].trim().trimEnd('.', '!', '?')
                if (kw.length >= 3) {
                    return MemoryCommand.DeleteByKeyword(keyword = kw, isPreference = false)
                }
            }

            return null
        }

        fun extractConsolidationCandidates(rawText: String): List<ConsolidationCandidate> {
            val clean = rawText.trim()
            if (clean.length < 6) return emptyList()
            // Do NOT consolidate memory query/removal commands into new memories!
            if (parseMemoryManagementCommand(clean) != null) return emptyList()

            val norm = normalizeText(clean)
            val results = mutableListOf<ConsolidationCandidate>()

            // 1. Structured CHAVE: VALOR lines (e.g., "PROJETO: ORION", "CÓDIGO DE TESTE: ORION-7429")
            val kvRegex = Regex("^\\s*([A-Za-zÀ-ÿ0-9_ ]{2,36})\\s*:\\s*(.{1,200})\\s*$")
            clean.lines().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.contains("://") || trimmed.startsWith("{") || trimmed.startsWith("\"")) return@forEach
                val match = kvRegex.find(trimmed) ?: return@forEach
                val rawKey = match.groupValues[1].trim()
                val rawVal = match.groupValues[2].trim().trimEnd('.', ';')
                val keyNorm = normalizeText(rawKey)
                if (rawVal.isEmpty() || keyNorm in KEY_VALUE_IGNORE_KEYS || keyNorm.startsWith("http")) return@forEach
                // Require key to be concise (<= 4 words) to avoid catching normal prose sentences.
                if (rawKey.split(Regex("\\s+")).size > 4) return@forEach

                val type = when {
                    keyNorm.contains("projeto") -> MemoryType.PROJECT
                    keyNorm.contains("objetivo") || keyNorm.contains("meta") -> MemoryType.CONTEXTUAL
                    keyNorm.contains("preferencia") || keyNorm.contains("estilo") || keyNorm.contains("tom") -> MemoryType.ADAPTIVE
                    else -> MemoryType.SEMANTIC
                }
                val importance = if (keyNorm.contains("codigo") || keyNorm.contains("projeto") || keyNorm.contains("objetivo")) 5 else 4
                results.add(
                    ConsolidationCandidate(
                        type = type,
                        title = rawKey,
                        content = rawVal,
                        confidence = MemoryConfidence.CONFIRMED,
                        importance = importance
                    )
                )
            }

            // 2. Explicit remember requests
            val rememberRegex = Regex("(?i)(?:lembre(?:-se)?(?:\\s+que|\\s+de)?|guarde(?:\\s+que)?|salve\\s+(?:na\\s+mem[oó]ria|que)|anote\\s+que)\\s+(.+)")
            rememberRegex.find(clean)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.length >= 4 }?.let { fact ->
                results.add(
                    ConsolidationCandidate(
                        type = MemoryType.SEMANTIC,
                        title = "Fato salvo: ${fact.take(48)}",
                        content = fact,
                        confidence = MemoryConfidence.CONFIRMED,
                        importance = 5
                    )
                )
            }

            // 3. Explicit corrections
            val correctionRegex = Regex("(?i)(?:corrigindo|na\\s+verdade|corre[cç][aã]o\\s*:?)\\s+(.+)")
            correctionRegex.find(clean)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.length >= 4 }?.let { correction ->
                results.add(
                    ConsolidationCandidate(
                        type = MemoryType.CORRECTION,
                        title = "Correção do usuário",
                        content = correction,
                        confidence = MemoryConfidence.CONFIRMED,
                        importance = 5,
                        isCorrection = true
                    )
                )
            }

            // 4. Communication preferences
            when {
                norm.contains("respostas curtas") || norm.contains("seja mais direto") ||
                    norm.contains("seja breve") || norm.contains("menos texto") -> {
                    results.add(
                        ConsolidationCandidate(
                            type = MemoryType.ADAPTIVE,
                            title = "Preferência de resposta",
                            content = "Usuário prefere respostas curtas, objetivas e diretas.",
                            confidence = MemoryConfidence.CONFIRMED,
                            importance = 4
                        )
                    )
                }
                norm.contains("explicacoes detalhadas") || norm.contains("respostas tecnicas") ||
                    norm.contains("seja mais detalhado") || norm.contains("explique em detalhes") ||
                    norm.contains("mais aprofundado") || norm.contains("detalhadas") -> {
                    results.add(
                        ConsolidationCandidate(
                            type = MemoryType.ADAPTIVE,
                            title = "Preferência de resposta",
                            content = "Usuário prefere respostas técnicas, detalhadas e aprofundadas.",
                            confidence = MemoryConfidence.CONFIRMED,
                            importance = 4
                        )
                    )
                }
            }

            // 5. Programming / work / goal preferences
            val prefRegex = Regex("(?i)(?:eu\\s+prefiro|agora\\s+prefiro|prefiro|trabalho\\s+com|estou\\s+estudando|meu\\s+objetivo\\s+[eé])\\s+(.+)")
            prefRegex.find(clean)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.length >= 4 }?.let { detail ->
                val isGoal = norm.contains("meu objetivo")
                val isWork = norm.contains("trabalho com")
                results.add(
                    ConsolidationCandidate(
                        type = if (isGoal) MemoryType.CONTEXTUAL else if (isWork) MemoryType.PROJECT else MemoryType.ADAPTIVE,
                        title = when {
                            isGoal -> "Objetivo declarado"
                            isWork -> "Área / Stack de trabalho"
                            else -> "Preferência declarada"
                        },
                        content = detail.take(300),
                        confidence = MemoryConfidence.CONFIRMED,
                        importance = 4
                    )
                )
            }

            // 6. Project declaration
            val projectRegex = Regex("(?i)(?:estou\\s+(?:criando|desenvolvendo|fazendo)\\s+(?:um|uma)\\s+(?:app|projeto|sistema|site))\\s*(.+)?")
            projectRegex.find(clean)?.let {
                results.add(
                    ConsolidationCandidate(
                        type = MemoryType.PROJECT,
                        title = "Projeto em andamento",
                        content = clean.take(320),
                        confidence = MemoryConfidence.CONFIRMED,
                        importance = 4
                    )
                )
            }

            return results.distinctBy { "${it.type.name}|${normalizeText(it.title)}|${normalizeText(it.content)}" }
        }

        private fun scoreRelevance(
            text: String,
            tokens: List<String>,
            importance: Int,
            confidence: MemoryConfidence,
            updatedAtMs: Long
        ): Double {
            if (tokens.isEmpty()) return importance * 0.5
            val normText = normalizeText(text)
            val hits = tokens.count { tok -> normText.contains(tok) }
            if (hits == 0) return 0.0
            val overlap = hits.toDouble() / min(tokens.size, 6).coerceAtLeast(1)
            val confidenceBoost = when (confidence) {
                MemoryConfidence.CONFIRMED, MemoryConfidence.PERMANENT -> 1.25
                MemoryConfidence.INFERRED -> 0.85
                MemoryConfidence.TEMPORARY -> 0.70
                MemoryConfidence.CONTRADICTORY -> 0.25
            }
            val ageDays = ((System.currentTimeMillis() - updatedAtMs).coerceAtLeast(0L)) / 86_400_000.0
            val recencyBoost = 1.0 / (1.0 + ageDays / 90.0)
            return (hits * 2.0 + overlap * 1.5 + importance * 0.35) * confidenceBoost * (0.65 + 0.35 * recencyBoost)
        }

        private fun parseIds(csv: String): List<Long> =
            csv.split(",").mapNotNull { it.trim().toLongOrNull() }
    }
}

/**
 * Lossless resolver for [CommandRecordEntity]: transparently decompresses `compressedPayload`
 * when plaintext fields were compacted away to prevent duplicate SQLite storage.
 */
fun CommandRecordEntity.resolvedTexts(): Pair<String, String> {
    if (!compressedPayload.isNullOrBlank()) {
        val restored = MemoryCompression.decompress(compressedPayload)
        if (restored != null) {
            val sep = restored.indexOf("\n---\n")
            if (sep >= 0) {
                return restored.substring(0, sep) to restored.substring(sep + 5)
            }
        }
    }
    return userText to aiText
}

fun MemoryEntryEntity.toDomain(): MemoryItem = MemoryItem(
    id = id,
    type = MemoryType.entries.find { it.name == type } ?: MemoryType.ADAPTIVE,
    title = title,
    content = content,
    source = source,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
    layer = MemoryLayer.entries.find { it.name == layer } ?: MemoryLayer.CONSOLIDATED,
    confidence = MemoryConfidence.entries.find { it.name == confidence } ?: MemoryConfidence.CONFIRMED,
    importance = importance.coerceIn(1, 5),
    sourceRecordIds = sourceRecordIds.split(",").mapNotNull { it.trim().toLongOrNull() },
    supersededById = supersededById
)

fun CommandRecordEntity.toChatEntry(): ChatEntry {
    val (resolvedUser, resolvedAi) = resolvedTexts()
    return ChatEntry(
        id = id,
        userText = resolvedUser,
        aiText = resolvedAi,
        timestampMs = timestampMs,
        modality = InputModality.entries.find { it.name == modality } ?: InputModality.TEXT,
        skillCode = null,
        skillLabel = skillLabel,
        connectivityMode = ConnectivityStatus.entries.find { it.name == connectivityMode },
        isOfflineResponse = connectivityMode.startsWith("OFFLINE")
    )
}

fun com.example.data.WebKnowledgeEntity.toDomain(): WebKnowledgeItem = WebKnowledgeItem(
    id = id,
    query = query,
    title = title,
    summary = summary,
    url = url,
    domain = domain,
    sourceName = sourceName,
    consultedAtMs = consultedAtMs,
    isVerified = isVerified,
    expiresAtMs = expiresAtMs,
    tags = tags
)

fun com.example.data.AssistantProjectEntity.toDomain(): AssistantProjectItem {
    val files = runCatching {
        val arr = JSONArray(fileNamesJson)
        (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())
    return AssistantProjectItem(
        id = id,
        name = name,
        description = description,
        primaryLanguage = primaryLanguage,
        status = status,
        notes = notes,
        fileNames = files,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs
    )
}
