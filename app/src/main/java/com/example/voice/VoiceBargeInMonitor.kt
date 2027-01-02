package com.example.voice

import android.media.audiofx.AcousticEchoCanceler

data class BargeInCapabilityReport(
    val hardwareAecAvailable: Boolean,
    val simultaneousBargeInReliable: Boolean,
    val recommendation: String
)

/**
 * Inspects real device hardware acoustic echo cancellation capability before
 * permitting simultaneous microphone capture during TTS playback.
 * When hardware AEC is absent/unreliable, directs the UI to offer safe tap-to-interrupt.
 */
object VoiceBargeInMonitor {

    fun inspectHardwareCapability(): BargeInCapabilityReport {
        val aecAvailable = runCatching { AcousticEchoCanceler.isAvailable() }.getOrDefault(false)
        return if (aecAvailable) {
            BargeInCapabilityReport(
                hardwareAecAvailable = true,
                simultaneousBargeInReliable = true,
                recommendation = "Cancelamento de eco por hardware (AEC) detectado. Interrupção por voz e toque disponíveis."
            )
        } else {
            BargeInCapabilityReport(
                hardwareAecAvailable = false,
                simultaneousBargeInReliable = false,
                recommendation = "AEC por hardware não detectado neste aparelho. Use interrupção por toque enquanto o assistente fala para evitar eco."
            )
        }
    }

    /**
     * Guards against the assistant triggering barge-in from its own synthesized speech.
     */
    fun isLikelyUserBargeIn(
        transcript: String,
        lastSpokenAssistantText: String,
        sensitivity: VoiceSensitivity
    ): Boolean {
        val cleanUser = WakeWordDetectionEngine.normalize(transcript)
        if (cleanUser.length < 3) return false
        val cleanAssistant = WakeWordDetectionEngine.normalize(lastSpokenAssistantText)
        if (cleanAssistant.isNotBlank() && cleanAssistant.contains(cleanUser)) {
            return false
        }
        val explicitInterrupt = cleanUser in setOf("pare", "para", "silencio", "espera", "escute", "cancela", "cancelar")
        if (explicitInterrupt) return true
        val wake = WakeWordDetectionEngine.evaluate(transcript, sensitivity)
        return wake is WakeWordMatchResult.Detected
    }
}
