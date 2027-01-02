package com.example.voice

import java.text.Normalizer
import java.util.Locale
import kotlin.math.min

sealed interface WakeWordMatchResult {
    data class Detected(
        val matchedToken: String,
        val extractedCommand: String?,
        val confidence: Float,
        val isExactMatch: Boolean
    ) : WakeWordMatchResult

    data class Rejected(
        val reason: String,
        val normalizedText: String
    ) : WakeWordMatchResult
}

/**
 * Wake Word Detection Engine (WWDE) for the official wake phrase "ASSISTENTE".
 *
 * Evaluates local speech recognizer hypotheses strictly on-device with:
 * - Accent and punctuation normalization (pt-BR)
 * - Explicit lookalike / false-positive blocklist (e.g. "assistência", "resistente", "presidente")
 * - Conversational context gating so casual mid-sentence mentions do not falsely activate
 * - Optional command extraction when spoken in one breath ("Assistente, que horas são?")
 */
object WakeWordDetectionEngine {

    const val OFFICIAL_WAKE_WORD = "assistente"

    private val GREETING_PREFIXES = setOf(
        "oi", "ola", "ei", "ok", "okey", "hey", "ei,", "opa", "fala", "escuta"
    )

    private val NOISE_ONLY_TOKENS = setOf(
        "a", "e", "o", "hm", "hmm", "uh", "um", "ah", "oh", "eh", "shh", "psiu"
    )

    // Words phonetically or orthographically close to "assistente" that must never trigger it.
    private val FALSE_POSITIVE_BLOCKLIST = setOf(
        "assistencia", "assistencial", "assistenciais", "assistir", "assistiu", "assistindo",
        "assistido", "assistida", "assistimos", "assistentez", "sistema", "sistemas",
        "persistente", "insistente", "consistente", "inconsistente", "existente",
        "inexistente", "resistente", "presidente", "residente", "acidente", "incidente",
        "estudante", "ajudante", "ambiente", "paciente", "consciente", "suficiente",
        "eficiente", "deficiente", "assento", "assentamento", "assustante", "atendente",
        "assistentes" // plural usually refers to other people in casual conversation
    )

    // Words immediately after "assistente" that usually indicate casual third-party talk.
    private val CASUAL_FOLLOWING_NOUNS = setOf(
        "administrativo", "administrativa", "social", "tecnico", "tecnica",
        "financeiro", "financeira", "juridico", "juridica", "virtual", "pessoal",
        "comercial", "de", "do", "da"
    )

    // Words that turn the phrase into an explicit imperative command even if following token looks broad.
    private val COMMAND_HINTS = setOf(
        "que", "qual", "quais", "quando", "onde", "como", "abra", "abre", "abrir",
        "pesquise", "pesquisa", "busque", "busca", "lembre", "lembra", "anote", "anota",
        "crie", "cria", "mostre", "mostra", "diga", "fale", "pare", "para", "silencio",
        "ajuda", "verifique", "verifique", "acenda", "apague", "toque", "marque", "defina",
        "gere", "gera", "salve", "apague", "limpe", "resuma"
    )

    fun evaluateHypotheses(
        hypotheses: List<String>,
        sensitivity: VoiceSensitivity = VoiceSensitivity.BALANCED
    ): WakeWordMatchResult {
        if (hypotheses.isEmpty()) {
            return WakeWordMatchResult.Rejected("empty_input", "")
        }

        var lastRejection = WakeWordMatchResult.Rejected("no_wake_word", "")
        for (raw in hypotheses) {
            val result = evaluate(raw, sensitivity)
            if (result is WakeWordMatchResult.Detected) {
                return result
            }
            lastRejection = result as WakeWordMatchResult.Rejected
        }
        return lastRejection
    }

    fun evaluate(
        rawTranscript: String,
        sensitivity: VoiceSensitivity = VoiceSensitivity.BALANCED
    ): WakeWordMatchResult {
        val cleanedRaw = rawTranscript.trim()
        if (cleanedRaw.isEmpty()) {
            return WakeWordMatchResult.Rejected("empty_input", "")
        }

        val normalized = normalize(cleanedRaw)
        if (normalized.isEmpty()) {
            return WakeWordMatchResult.Rejected("noise_only", normalized)
        }

        val tokens = normalized.split(" ").filter { it.isNotBlank() }
        if (tokens.isEmpty() || tokens.all { it in NOISE_ONLY_TOKENS }) {
            return WakeWordMatchResult.Rejected("noise_only", normalized)
        }

        val rawWordsPreserveAccents = cleanedRaw
            .replace(Regex("[,.!?;:\"'()\\[\\]]+"), " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        // Check combined adjacent two-token split artifacts (e.g. "a sistente" -> "assistente")
        val candidates = mutableListOf<Triple<Int, Int, String>>() // (startIdx, endIdxExclusive, word)
        for (i in tokens.indices) {
            candidates.add(Triple(i, i + 1, tokens[i]))
            if (i + 1 < tokens.size && tokens[i].length <= 3 && tokens[i + 1].length >= 6) {
                candidates.add(Triple(i, i + 2, tokens[i] + tokens[i + 1]))
            }
        }

        var blockedLookalike = false
        for ((startIdx, endIdx, word) in candidates) {
            if (word in FALSE_POSITIVE_BLOCKLIST) {
                blockedLookalike = true
                continue
            }

            // Allow wake word at start, right after a greeting ("oi assistente"), or mid-sentence if HIGH sensitivity.
            val precededByGreetingOnly = startIdx == 1 && tokens[0] in GREETING_PREFIXES
            val isLeading = startIdx == 0 || precededByGreetingOnly
            if (!isLeading && !sensitivity.allowMidSentence) {
                continue
            }

            val distance = levenshtein(word, OFFICIAL_WAKE_WORD)
            val isExact = distance == 0
            val maxAllowedDistance = when {
                word.length < 8 -> 0 // short words risk matching unrelated terms
                else -> sensitivity.maxEditDistance
            }

            if (distance > maxAllowedDistance) continue

            // Guard against obvious false-positive stems even if edit distance is small.
            if (!isExact && !word.startsWith("ass") && !word.startsWith("asist")) {
                blockedLookalike = true
                continue
            }

            val score = if (isExact) {
                if (isLeading) 1.0f else 0.86f
            } else {
                val len = maxOf(word.length, OFFICIAL_WAKE_WORD.length).toFloat()
                val base = (1f - (distance.toFloat() / len)).coerceIn(0f, 1f)
                if (isLeading) base else base * 0.90f
            }

            if (score < sensitivity.minScore) continue

            // Reject casual phrases like "assistente administrativo" or "assistente de vendas"
            // unless followed by an explicit command verb/pronoun.
            val nextToken = tokens.getOrNull(endIdx)
            val secondNext = tokens.getOrNull(endIdx + 1)
            val looksCasualRole = nextToken != null &&
                nextToken in CASUAL_FOLLOWING_NOUNS &&
                secondNext !in COMMAND_HINTS &&
                !cleanedRaw.contains(",") &&
                !precededByGreetingOnly
            if (looksCasualRole) {
                return WakeWordMatchResult.Rejected("casual_conversation_phrase", normalized)
            }

            // Also reject standalone greetingless mid-sentence occurrences with lots of preceding chatter.
            if (!isLeading && startIdx > 3 && !cleanedRaw.contains(",")) {
                return WakeWordMatchResult.Rejected("mid_sentence_chatter", normalized)
            }

            // Extract any command spoken immediately after the wake word.
            val commandTokens = if (endIdx < rawWordsPreserveAccents.size) {
                rawWordsPreserveAccents.subList(endIdx, rawWordsPreserveAccents.size)
            } else {
                emptyList()
            }
            val extractedCommand = commandTokens
                .joinToString(" ")
                .trim(' ', ',', '.', '!', '?', ':', ';', '-', '—')
                .takeIf { it.length >= 2 }

            return WakeWordMatchResult.Detected(
                matchedToken = word,
                extractedCommand = extractedCommand,
                confidence = score,
                isExactMatch = isExact
            )
        }

        val reason = if (blockedLookalike) "lookalike_rejected" else "no_wake_word"
        return WakeWordMatchResult.Rejected(reason, normalized)
    }

    internal fun normalize(input: String): String {
        val decomposed = Normalizer.normalize(input.lowercase(Locale.forLanguageTag("pt-BR")), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    internal fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            for (j in 0..b.length) {
                prev[j] = curr[j]
            }
        }
        return prev[b.length]
    }
}
