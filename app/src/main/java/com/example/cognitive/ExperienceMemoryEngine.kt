package com.example.cognitive

import com.example.data.AppDatabase
import com.example.data.MemoryCompression
import com.example.data.MemoryEntryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 7-layer cognitive memory taxonomy requested by ASSISTENTE AI 3.5.
 * Note: adaptive memory stores structured records in SQLite — it does NOT
 * fine-tune neural network weights inside the local LLM.
 */
enum class CognitiveMemoryDomain(val label: String, val description: String) {
    IMMEDIATE("Imediata", "Contexto temporário da conversa/sessão ativa em RAM."),
    EPISODIC("Episódica", "Conversas e eventos datados do histórico original."),
    SEMANTIC("Semântica", "Fatos, conceitos e conhecimentos estruturados."),
    PROJECT("Projetos", "Decisões, arquitetura e arquivos vinculados a cada projeto."),
    PREFERENCE("Preferências", "Preferências explícitas ou inferidas do usuário."),
    CONSOLIDATED("Consolidada", "Registros deduplicados com origem e confiança."),
    LONG_TERM("Longo prazo", "Experiências, lições e objetivos duradouros.")
}

data class ExperienceRecord(
    val id: Long = 0L,
    val problem: String,
    val strategy: String,
    val toolsUsed: List<String>,
    val outcome: String,
    val errors: String? = null,
    val corrections: String? = null,
    val lessonsLearned: String,
    val projectScope: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Experience Memory System (EMS) storing real task outcomes, errors, corrections,
 * and lessons safely inside the existing `memory_entries` table (zero destructive migration).
 */
class ExperienceMemoryEngine(private val db: AppDatabase) {

    suspend fun recordExperience(record: ExperienceRecord): Long = withContext(Dispatchers.IO) {
        val scopeTag = record.projectScope?.trim().takeUnless { it.isNullOrBlank() } ?: "GLOBAL"
        val content = buildString {
            append("Estratégia: ${record.strategy}")
            if (record.toolsUsed.isNotEmpty()) append(" | Ferramentas: ${record.toolsUsed.joinToString(", ")}")
            append(" | Resultado: ${record.outcome}")
            if (!record.errors.isNullOrBlank()) append(" | Erros: ${record.errors}")
            if (!record.corrections.isNullOrBlank()) append(" | Correção: ${record.corrections}")
            append(" | Lição: ${record.lessonsLearned}")
            append(" | Escopo: $scopeTag")
        }
        val title = "Experiência [$scopeTag]: ${record.problem.take(64)}"
        val key = MemoryCompression.dedupKey("EXPERIENCE", "$scopeTag|${record.problem}")
        val dao = db.memoryEntryDao()
        val existing = dao.findByDedupKey(key)
        val confidence = if (!record.errors.isNullOrBlank()) "VERIFIED" else "CONFIRMED"
        if (existing != null) {
            dao.update(
                existing.copy(
                    title = title,
                    content = content,
                    confidence = confidence,
                    updatedAtMs = record.timestampMs
                )
            )
            existing.id
        } else {
            dao.insert(
                MemoryEntryEntity(
                    type = "EXPERIENCE",
                    title = title,
                    content = content,
                    source = "EMS",
                    createdAtMs = record.timestampMs,
                    updatedAtMs = record.timestampMs,
                    layer = "LONG_TERM",
                    confidence = confidence,
                    importance = 4,
                    dedupKey = key
                )
            )
        }
    }

    suspend fun findRelevantExperiences(
        query: String,
        projectScope: String? = null,
        maxResults: Int = 4
    ): List<MemoryEntryEntity> = withContext(Dispatchers.IO) {
        val normQuery = normalizeQuery(query)
        val tokens = normQuery.split(" ").filter { it.length >= 3 }
        val all = runCatching {
            db.memoryEntryDao().getAllOnce().filter { it.type == "EXPERIENCE" && it.supersededById == null }
        }.getOrDefault(emptyList())

        val targetScope = projectScope?.trim()?.takeIf { it.isNotBlank() }?.let { normalizeQuery(it) }
        all.mapNotNull { entry ->
            val normText = normalizeQuery("${entry.title} ${entry.content}")
            // Prevent cross-project bleed while still including GLOBAL experiences.
            if (targetScope != null) {
                val isGlobal = normText.contains("escopo: global")
                val matchesScope = normText.contains("escopo: $targetScope")
                if (normText.contains("escopo:") && !isGlobal && !matchesScope) {
                    return@mapNotNull null
                }
            }
            val hits = if (tokens.isEmpty()) 1 else tokens.count { normText.contains(it) }
            if (hits > 0) entry to hits else null
        }
            .sortedWith(compareByDescending<Pair<MemoryEntryEntity, Int>> { it.second }.thenByDescending { it.first.updatedAtMs })
            .take(maxResults)
            .map { it.first }
    }

    private fun normalizeQuery(raw: String): String =
        java.text.Normalizer.normalize(raw.lowercase(java.util.Locale.forLanguageTag("pt-BR")), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
