package com.example.agent

import com.example.cognitive.resolvedTexts
import com.example.data.AppDatabase
import java.text.Normalizer
import java.util.Locale
import kotlin.math.ln

/**
 * Local Retrieval-Augmented Generation (RAG) engine.
 *
 * Flow:
 * 1. Normalize query and classify intent
 * 2. Search persistent SQLite memory, projects, cached web knowledge, and recent history
 * 3. Score documents via accent-insensitive lexical/BM25-inspired overlap + recency + importance
 * 4. Select only top-K items within [maxBudgetChars] (never loads the entire history)
 * 5. Emit explicit reference citations ([MEM#id], [PROJ#id], [WEB#id], [HIST#id])
 */
class LocalRagEngine(private val db: AppDatabase) {

    suspend fun retrieveContext(
        query: String,
        maxDocuments: Int = 6,
        maxBudgetChars: Int = 2_400
    ): RagContextPacket {
        val normQuery = normalize(query)
        val queryTokens = tokenize(normQuery)
        val intent = classifyIntent(normQuery)

        if (queryTokens.isEmpty()) {
            return RagContextPacket(
                query = query,
                intentLabel = intent,
                documents = emptyList(),
                formattedContext = "",
                citations = emptyList(),
                totalCharsUsed = 0,
                budgetChars = maxBudgetChars
            )
        }

        val candidates = mutableListOf<RagDocument>()

        // 1. Consolidated memories (Layer 2)
        val memories = runCatching {
            db.memoryEntryDao().getAllOnce().filter { it.supersededById == null }
        }.getOrDefault(emptyList())
        for (m in memories) {
            val text = "${m.title} ${m.content}"
            val score = scoreText(queryTokens, normalize(text)) * (1.0 + (m.importance * 0.12))
            if (score > 0.0) {
                candidates.add(
                    RagDocument(
                        refId = "MEM#${m.id}",
                        sourceType = "Memória (${m.type})",
                        title = m.title,
                        content = m.content.take(360),
                        score = score,
                        timestampMs = m.updatedAtMs,
                        originRecordId = m.id
                    )
                )
            }
        }

        // 2. Projects
        val projects = runCatching { db.assistantProjectDao().getAllOnce() }.getOrDefault(emptyList())
        for (p in projects) {
            val text = "${p.name} ${p.primaryLanguage} ${p.description} ${p.status}"
            val score = scoreText(queryTokens, normalize(text)) * if (intent == "codigo_projeto") 1.35 else 1.0
            if (score > 0.0) {
                candidates.add(
                    RagDocument(
                        refId = "PROJ#${p.id}",
                        sourceType = "Projeto (${p.primaryLanguage})",
                        title = p.name,
                        content = p.description.take(260),
                        score = score,
                        timestampMs = p.updatedAtMs,
                        originRecordId = p.id
                    )
                )
            }
        }

        // 3. Cached web knowledge
        val webEntries = runCatching { db.webKnowledgeDao().getAllOnce().take(80) }.getOrDefault(emptyList())
        for (w in webEntries) {
            val text = "${w.title} ${w.summary} ${w.domain}"
            val score = scoreText(queryTokens, normalize(text))
            if (score > 0.0) {
                candidates.add(
                    RagDocument(
                        refId = "WEB#${w.id}",
                        sourceType = "Web (${w.domain})",
                        title = w.title,
                        content = w.summary.take(260),
                        score = score,
                        timestampMs = w.consultedAtMs,
                        originRecordId = w.id
                    )
                )
            }
        }

        // 4. Bounded recent history (never loads entire table)
        val history = runCatching { db.commandRecordDao().getAllOnce().take(80) }.getOrDefault(emptyList())
        for (h in history) {
            val (userTxt, aiTxt) = h.resolvedTexts()
            val text = "$userTxt $aiTxt"
            val score = scoreText(queryTokens, normalize(text)) * 0.85
            if (score > 0.0) {
                candidates.add(
                    RagDocument(
                        refId = "HIST#${h.id}",
                        sourceType = "Histórico",
                        title = userTxt.take(90),
                        content = aiTxt.take(220),
                        score = score,
                        timestampMs = h.timestampMs,
                        originRecordId = h.id
                    )
                )
            }
        }

        // Enforce character budget while taking top-scoring items
        val selected = mutableListOf<RagDocument>()
        val sb = StringBuilder()
        var charsUsed = 0
        for (doc in candidates.sortedWith(compareByDescending<RagDocument> { it.score }.thenByDescending { it.timestampMs })) {
            if (selected.size >= maxDocuments) break
            val block = "[${doc.refId}] ${doc.sourceType} — ${doc.title}: ${doc.content}"
            if (charsUsed + block.length > maxBudgetChars && selected.isNotEmpty()) break
            if (selected.isEmpty()) {
                sb.appendLine("CONTEXTO RAG LOCAL (apenas registros relevantes):")
            }
            sb.appendLine("• $block")
            charsUsed += block.length
            selected.add(doc)
        }

        return RagContextPacket(
            query = query,
            intentLabel = intent,
            documents = selected,
            formattedContext = sb.toString().trim(),
            citations = selected.map { it.refId },
            totalCharsUsed = charsUsed,
            budgetChars = maxBudgetChars
        )
    }

    companion object {
        private val STOPWORDS = setOf(
            "a", "o", "as", "os", "de", "do", "da", "dos", "das", "em", "no", "na", "nos", "nas",
            "um", "uma", "e", "ou", "que", "qual", "quais", "como", "para", "por", "com", "sem",
            "se", "meu", "minha", "seu", "sua", "sobre", "isso", "isto", "foi", "sao", "ser",
            "esta", "este", "ter", "voce", "me", "te", "nos"
        )

        internal fun classifyIntent(normQuery: String): String = when {
            normQuery.contains("codigo") || normQuery.contains("arquivo") || normQuery.contains("projeto") || normQuery.contains("bug") -> "codigo_projeto"
            normQuery.contains("pesquis") || normQuery.contains("noticia") || normQuery.contains("fonte") || normQuery.contains("site") -> "pesquisa_web"
            normQuery.contains("lembr") || normQuery.contains("memoria") || normQuery.contains("preferencia") -> "memoria"
            normQuery.contains("ultima conversa") || normQuery.contains("historico") -> "historico"
            else -> "consulta_geral"
        }

        internal fun normalize(raw: String): String =
            Normalizer.normalize(raw.lowercase(Locale.forLanguageTag("pt-BR")), Normalizer.Form.NFD)
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        internal fun tokenize(norm: String): List<String> =
            norm.split(" ").filter { it.length >= 2 && it !in STOPWORDS }

        internal fun scoreText(queryTokens: List<String>, normDoc: String): Double {
            if (queryTokens.isEmpty() || normDoc.isEmpty()) return 0.0
            val docTokens = normDoc.split(" ")
            val freqMap = HashMap<String, Int>()
            for (t in docTokens) {
                freqMap[t] = (freqMap[t] ?: 0) + 1
            }
            var score = 0.0
            var matchedUnique = 0
            for (qt in queryTokens.distinct()) {
                val exactCount = freqMap[qt] ?: 0
                val partialCount = if (exactCount == 0 && qt.length >= 4) {
                    docTokens.count { it.startsWith(qt) || (it.length >= 4 && qt.startsWith(it)) }
                } else 0
                val tf = exactCount * 1.0 + partialCount * 0.6
                if (tf > 0.0) {
                    matchedUnique++
                    score += ln(1.0 + tf)
                }
            }
            if (matchedUnique == 0) return 0.0
            val coverageBonus = matchedUnique.toDouble() / queryTokens.distinct().size.toDouble()
            return score * (0.6 + coverageBonus)
        }
    }
}
