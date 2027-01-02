package com.example.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class VoiceTurnContext(
    val userText: String,
    val assistantText: String,
    val referencedProjectName: String? = null,
    val timestampMs: Long
)

data class VoiceConversationSession(
    val sessionId: String? = null,
    val turns: List<VoiceTurnContext> = emptyList(),
    val lastReferencedProject: String? = null,
    val lastInteractionAtMs: Long = 0L,
    val isActive: Boolean = false
)

/**
 * Natural Voice Conversation Engine (NVCE) — keeps multi-turn conversational context
 * during an active voice session so follow-up commands (e.g. "O projeto do jogo")
 * resolve naturally without repeating the wake word, and expires cleanly on inactivity.
 */
class NaturalVoiceConversationEngine(
    private val inactivityTimeoutMs: Long = DEFAULT_INACTIVITY_TIMEOUT_MS,
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    private val _session = MutableStateFlow(VoiceConversationSession())
    val session: StateFlow<VoiceConversationSession> = _session.asStateFlow()

    fun isSessionActive(): Boolean {
        val current = _session.value
        if (!current.isActive || current.sessionId == null) return false
        if (nowMs() - current.lastInteractionAtMs > inactivityTimeoutMs) {
            endSession()
            return false
        }
        return true
    }

    fun startOrExtendSession(): String {
        val current = _session.value
        val now = nowMs()
        return if (current.isActive && current.sessionId != null && (now - current.lastInteractionAtMs) <= inactivityTimeoutMs) {
            _session.value = current.copy(lastInteractionAtMs = now)
            current.sessionId
        } else {
            val freshId = "voice_${UUID.randomUUID().toString().take(8)}"
            _session.value = VoiceConversationSession(
                sessionId = freshId,
                turns = emptyList(),
                lastReferencedProject = null,
                lastInteractionAtMs = now,
                isActive = true
            )
            freshId
        }
    }

    fun recordTurn(
        userText: String,
        assistantText: String,
        referencedProjectName: String? = null
    ) {
        val sid = startOrExtendSession()
        val current = _session.value
        val detectedProject = referencedProjectName
            ?: extractProjectMention(assistantText)
            ?: extractProjectMention(userText)
            ?: current.lastReferencedProject
        val updatedTurns = (current.turns + VoiceTurnContext(
            userText = userText,
            assistantText = assistantText,
            referencedProjectName = detectedProject,
            timestampMs = nowMs()
        )).takeLast(MAX_TURNS_PER_SESSION)

        _session.value = VoiceConversationSession(
            sessionId = sid,
            turns = updatedTurns,
            lastReferencedProject = detectedProject,
            lastInteractionAtMs = nowMs(),
            isActive = true
        )
    }

    /**
     * Builds compact follow-up context for the Cognitive Orchestrator / LLM when
     * the user speaks a short follow-up during an active voice session.
     */
    fun buildContextualizedPrompt(rawFollowUp: String): String {
        if (!isSessionActive()) return rawFollowUp
        val current = _session.value
        if (current.turns.isEmpty()) return rawFollowUp
        val last = current.turns.last()
        val sb = StringBuilder()
        sb.append("[Sessão de voz ativa ${current.sessionId}")
        if (!current.lastReferencedProject.isNullOrBlank()) {
            sb.append(" | Projeto em foco: ${current.lastReferencedProject}")
        }
        sb.append("]\n")
        sb.append("Turno anterior — Usuário: \"${last.userText.take(140)}\" | Assistente: \"${last.assistantText.take(180)}\"\n")
        sb.append("Nova solicitação: $rawFollowUp")
        return sb.toString()
    }

    fun endSession() {
        _session.value = VoiceConversationSession()
    }

    private fun extractProjectMention(text: String): String? {
        val regex = Regex("(?i)projeto\\s+([\\p{L}0-9_\\-]{2,28})")
        val match = regex.find(text) ?: return null
        val candidate = match.groupValues[1].trim()
        val stopWords = setOf("correspondente", "anterior", "atual", "selecionado", "que", "para", "como")
        return if (candidate.lowercase() in stopWords) null else candidate
    }

    companion object {
        const val DEFAULT_INACTIVITY_TIMEOUT_MS = 45_000L
        const val MAX_TURNS_PER_SESSION = 8
    }
}
