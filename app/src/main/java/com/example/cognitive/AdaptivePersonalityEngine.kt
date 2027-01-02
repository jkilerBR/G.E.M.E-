package com.example.cognitive

import com.example.model.AdaptivePersonalityProfile
import java.text.Normalizer
import java.util.Locale

/**
 * Adaptive Personality Engine (APE) + Continuous Adaptive Learning (CALE).
 * Applies gradual, clamped deltas (<= 0.08 per interaction) so personality never
 * swings abruptly, ignores memory management commands, and logs transparent notes.
 */
object AdaptivePersonalityEngine {

    private const val MAX_DELTA = 0.08f

    fun adaptFromUserInteraction(
        current: AdaptivePersonalityProfile,
        userText: String,
        nowMs: Long = System.currentTimeMillis()
    ): AdaptivePersonalityProfile? {
        // Never mutate personality traits on memory query/delete/reset commands.
        if (CognitiveMemoryEngine.parseMemoryManagementCommand(userText) != null) {
            return null
        }

        val norm = Normalizer.normalize(userText, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
            .trim()
        if (norm.length < 4) return null

        var depth = current.depth
        var objectivity = current.objectivity
        var technicalStyle = current.technicalStyle
        var formality = current.formality
        var humor = current.humor
        var creativity = current.creativity
        var presentation = current.presentationStyle
        val notes = mutableListOf<String>()

        if (norm.contains("respostas curtas") || norm.contains("seja breve") ||
            norm.contains("seja mais direto") || norm.contains("resumo rapido") ||
            (norm.contains("curtas") && norm.contains("diretas"))
        ) {
            depth = nudge(depth, -MAX_DELTA)
            objectivity = nudge(objectivity, +MAX_DELTA)
            presentation = "Tópicos diretos"
            notes.add("reduziu profundidade e elevou objetividade")
        }

        if (norm.contains("explicacoes detalhadas") || norm.contains("explique em detalhes") ||
            norm.contains("passo a passo") || norm.contains("aprofund") ||
            norm.contains("detalhada") || norm.contains("detalhado")
        ) {
            depth = nudge(depth, +MAX_DELTA)
            presentation = "Passo a passo"
            notes.add("aumentou profundidade das explicações")
        }

        if (norm.contains("kotlin") || norm.contains("python") || norm.contains("javascript") ||
            norm.contains("typescript") || norm.contains("sql") || norm.contains("codigo") ||
            norm.contains("programacao") || norm.contains("tecnic") ||
            norm.contains("refator") || norm.contains("bug") || norm.contains("compil")
        ) {
            technicalStyle = nudge(technicalStyle, +0.05f)
            notes.add("ajustou estilo técnico para programação")
        }

        if (norm.contains("mais formal") || norm.contains("tom profissional")) {
            formality = nudge(formality, +MAX_DELTA)
            humor = nudge(humor, -0.05f)
            notes.add("elevou formalidade")
        } else if (norm.contains("mais casual") || norm.contains("mais descontraido") || norm.contains("fale simples")) {
            formality = nudge(formality, -MAX_DELTA)
            notes.add("tornou o tom mais natural e acessível")
        }

        if (norm.contains("criativ") || norm.contains("ideias") || norm.contains("brainstorm")) {
            creativity = nudge(creativity, +0.06f)
            notes.add("elevou criatividade")
        }

        if (norm.contains("piada") || norm.contains("brinc") || norm.contains("engrac")) {
            humor = nudge(humor, +0.06f)
            notes.add("elevou humor sutil")
        }

        if (notes.isEmpty()) return null

        return current.copy(
            formality = formality,
            humor = humor,
            depth = depth,
            creativity = creativity,
            objectivity = objectivity,
            technicalStyle = technicalStyle,
            presentationStyle = presentation,
            evolutionCount = current.evolutionCount + 1,
            lastEvolvedAtMs = nowMs,
            lastEvolutionNote = "Adaptação gradual: ${notes.joinToString("; ")}."
        )
    }

    fun buildSystemPromptAddendum(profile: AdaptivePersonalityProfile): String {
        val tone = when {
            profile.formality >= 0.7f -> "formal e respeitoso"
            profile.formality <= 0.3f -> "casual e próximo"
            else -> "equilibrado e claro"
        }
        val depthText = when {
            profile.depth >= 0.7f -> "aprofundado com detalhes"
            profile.depth <= 0.3f -> "direto e resumido"
            else -> "objetivo com contexto suficiente"
        }
        val humorText = if (profile.humor >= 0.6f) "humor leve quando oportuno" else "sem brincadeiras desnecessárias"
        val techText = if (profile.technicalStyle >= 0.6f) "linguagem técnica precisa" else "explicações acessíveis"
        return "Você é o ASSISTENTE rodando localmente em português brasileiro (pt-BR). " +
            "Estilo: $tone, $depthText, $humorText, $techText. " +
            "Não invente memórias nem afirme ter executado ferramentas não confirmadas."
    }

    private fun nudge(value: Float, delta: Float): Float =
        (value + delta.coerceIn(-MAX_DELTA, MAX_DELTA)).coerceIn(0f, 1f)
}
