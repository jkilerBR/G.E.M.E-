package com.example.voice

import java.text.Normalizer
import java.util.Locale

sealed interface VoiceIntent {
    data object QueryTime : VoiceIntent
    data object QueryLastConversation : VoiceIntent
    data object OpenProjects : VoiceIntent
    data object OpenSettings : VoiceIntent
    data object OpenMemory : VoiceIntent
    data object OpenHistory : VoiceIntent
    data object OpenBrowser : VoiceIntent
    data object StopSpeakingOrListening : VoiceIntent
    data class ForwardToOrchestrator(val commandText: String) : VoiceIntent
}

/**
 * Deterministic router for fast local voice commands (works online and offline).
 * Complex queries (search, reminders, reasoning, files, skills) are routed directly
 * to the existing Cognitive Orchestration Engine / ViewModel pipeline.
 */
object VoiceCommandRouter {

    fun route(rawCommand: String): VoiceIntent {
        val cleaned = rawCommand.trim()
        if (cleaned.isEmpty()) return VoiceIntent.StopSpeakingOrListening
        val norm = normalize(cleaned)

        return when {
            isStopCommand(norm) -> VoiceIntent.StopSpeakingOrListening
            isTimeQuery(norm) -> VoiceIntent.QueryTime
            isLastConversationQuery(norm) -> VoiceIntent.QueryLastConversation
            isOpenProjects(norm) -> VoiceIntent.OpenProjects
            isOpenSettings(norm) -> VoiceIntent.OpenSettings
            isOpenMemory(norm) -> VoiceIntent.OpenMemory
            isOpenHistory(norm) -> VoiceIntent.OpenHistory
            isOpenBrowser(norm) -> VoiceIntent.OpenBrowser
            else -> VoiceIntent.ForwardToOrchestrator(cleaned)
        }
    }

    private fun isStopCommand(norm: String): Boolean =
        norm in setOf("pare", "para", "parar", "silencio", "cala", "cancelar", "cancela", "chega")

    private fun isTimeQuery(norm: String): Boolean =
        norm.contains("que horas sao") ||
            norm.contains("que hora e") ||
            norm.contains("que horas e") ||
            norm == "horas" ||
            norm.contains("qual e a hora") ||
            norm.contains("qual a hora") ||
            norm.contains("me diga as horas") ||
            norm.contains("diga as horas")

    private fun isLastConversationQuery(norm: String): Boolean =
        norm.contains("ultima conversa") ||
            norm.contains("ultimo assunto") ||
            norm.contains("o que conversamos por ultimo") ||
            norm.contains("qual foi nossa ultima")

    private fun isOpenProjects(norm: String): Boolean =
        (norm.contains("abr") || norm.contains("mostr") || norm.contains("va para") || norm.contains("ir para")) &&
            norm.contains("projeto")

    private fun isOpenSettings(norm: String): Boolean =
        (norm.contains("abr") || norm.contains("mostr") || norm.contains("va para") || norm.contains("ir para")) &&
            (norm.contains("configurac") || norm.contains("sistema") || norm.contains("preferencia"))

    private fun isOpenMemory(norm: String): Boolean =
        (norm.contains("abr") || norm.contains("mostr") || norm.contains("va para") || norm.contains("ir para")) &&
            norm.contains("memoria") &&
            !norm.contains("lembr")

    private fun isOpenHistory(norm: String): Boolean =
        (norm.contains("abr") || norm.contains("mostr") || norm.contains("va para") || norm.contains("ir para")) &&
            norm.contains("historico")

    private fun isOpenBrowser(norm: String): Boolean =
        (norm.contains("abr") || norm.contains("mostr") || norm.contains("va para") || norm.contains("ir para")) &&
            (norm.contains("navegador") || norm.contains("browser"))

    private fun normalize(input: String): String {
        val decomposed = Normalizer.normalize(input.lowercase(Locale.forLanguageTag("pt-BR")), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
