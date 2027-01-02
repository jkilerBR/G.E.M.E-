package com.example.cognitive

import com.example.data.AppDatabase
import com.example.data.MemoryCompression
import com.example.data.WebKnowledgeEntity
import com.example.model.WebKnowledgeItem
import com.example.model.WebSourceLink
import java.util.Locale

/**
 * Web Knowledge Consolidation Engine (WKCE).
 * Saves compact, verified, source-linked summaries from live web lookups so they
 * can be retrieved offline with explicit freshness/staleness indicators.
 */
class WebKnowledgeEngine(private val db: AppDatabase) {

    suspend fun consolidateSources(
        query: String,
        sources: List<WebSourceLink>,
        responseExcerpt: String,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        if (sources.isEmpty()) return 0
        val cleanQuery = query.trim().take(200)
        val compactExcerpt = responseExcerpt
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(420)
        val ttlMs = estimateTtlMs(cleanQuery)
        var savedCount = 0

        for (source in sources.take(5)) {
            if (!WebSourceLink.isSafeWebUrl(source.uri)) continue
            val domain = source.displayHost()
            val hash = MemoryCompression.sha256Hex("${source.uri}|${source.title}").take(32)
            val entity = WebKnowledgeEntity(
                query = cleanQuery,
                title = source.title.trim().ifBlank { domain }.take(140),
                summary = compactExcerpt,
                url = source.uri.trim(),
                domain = domain,
                sourceName = source.publishedAt?.takeIf { it.isNotBlank() }
                    ?.let { "$domain • $it" } ?: domain,
                consultedAtMs = nowMs,
                contentHash = hash,
                isVerified = true,
                expiresAtMs = nowMs + ttlMs,
                tags = CognitiveMemoryEngine.extractKeywords(cleanQuery).take(5).joinToString(",")
            )
            db.webKnowledgeDao().upsert(entity)
            savedCount++
        }
        return savedCount
    }

    suspend fun findRelevantOffline(query: String, limit: Int = 5): List<WebKnowledgeItem> {
        val tokens = CognitiveMemoryEngine.extractKeywords(query)
        val seen = LinkedHashMap<Long, WebKnowledgeItem>()
        for (token in tokens.take(4)) {
            val matches = db.webKnowledgeDao().searchByKeyword(token, limit = limit)
            for (row in matches) {
                seen.putIfAbsent(row.id, row.toDomain())
            }
        }
        return seen.values
            .sortedByDescending { it.consultedAtMs }
            .take(limit)
    }

    suspend fun deleteById(id: Long) {
        db.webKnowledgeDao().deleteById(id)
    }

    suspend fun clearAll() {
        db.webKnowledgeDao().clearAll()
    }

    companion object {
        private const val HOUR_MS = 3_600_000L
        private const val DAY_MS = 86_400_000L

        fun estimateTtlMs(query: String): Long {
            val q = query.lowercase(Locale.ROOT)
            return when {
                q.contains("tempo") || q.contains("clima") || q.contains("chuva") -> 3L * HOUR_MS
                q.contains("dolar") || q.contains("euro") || q.contains("bitcoin") || q.contains("cotac") -> 2L * HOUR_MS
                q.contains("noticia") || q.contains("placar") || q.contains("loteria") || q.contains("mega") -> 12L * HOUR_MS
                else -> 14L * DAY_MS
            }
        }
    }
}
