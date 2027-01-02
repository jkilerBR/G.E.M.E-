package com.example.voice

import org.json.JSONObject

enum class ActiveListeningState(val label: String) {
    DISABLED("Desativado"),
    WAITING_FOR_WAKE_WORD("Aguardando ativação"),
    WAKE_WORD_DETECTED("Palavra detectada"),
    LISTENING_COMMAND("Ouvindo comando"),
    PROCESSING("Processando"),
    RESPONDING("Respondendo"),
    RETURNING_TO_STANDBY("Retornando ao repouso"),
    ERROR("Erro")
}

enum class VoiceSensitivity(
    val label: String,
    val description: String,
    val maxEditDistance: Int,
    val minScore: Float,
    val allowMidSentence: Boolean
) {
    LOW(
        label = "Baixa",
        description = "Mais rigorosa contra ativações falsas",
        maxEditDistance = 0,
        minScore = 0.94f,
        allowMidSentence = false
    ),
    BALANCED(
        label = "Equilibrada",
        description = "Boa precisão para uso diário",
        maxEditDistance = 1,
        minScore = 0.80f,
        allowMidSentence = false
    ),
    HIGH(
        label = "Alta",
        description = "Aceita pequenas variações de pronúncia",
        maxEditDistance = 2,
        minScore = 0.68f,
        allowMidSentence = true
    )
}

data class VoiceAssistantSettings(
    val activeListeningEnabled: Boolean = false,
    val preferOfflineRecognition: Boolean = true,
    val backgroundListeningAllowed: Boolean = false,
    val sensitivity: VoiceSensitivity = VoiceSensitivity.BALANCED,
    val activationSoundEnabled: Boolean = true,
    val selectedVoiceName: String? = null
) {
    fun toJsonString(): String = JSONObject()
        .put("activeListeningEnabled", activeListeningEnabled)
        .put("preferOfflineRecognition", preferOfflineRecognition)
        .put("backgroundListeningAllowed", backgroundListeningAllowed)
        .put("sensitivity", sensitivity.name)
        .put("activationSoundEnabled", activationSoundEnabled)
        .put("selectedVoiceName", selectedVoiceName.orEmpty())
        .toString()

    companion object {
        fun fromJsonString(raw: String?): VoiceAssistantSettings? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val sensName = obj.optString("sensitivity", VoiceSensitivity.BALANCED.name)
                val sens = VoiceSensitivity.entries.find { it.name == sensName }
                    ?: VoiceSensitivity.BALANCED
                val voice = obj.optString("selectedVoiceName").takeIf { it.isNotBlank() }
                VoiceAssistantSettings(
                    activeListeningEnabled = obj.optBoolean("activeListeningEnabled", false),
                    preferOfflineRecognition = obj.optBoolean("preferOfflineRecognition", true),
                    backgroundListeningAllowed = obj.optBoolean("backgroundListeningAllowed", false),
                    sensitivity = sens,
                    activationSoundEnabled = obj.optBoolean("activationSoundEnabled", true),
                    selectedVoiceName = voice
                )
            }.getOrNull()
        }
    }
}

data class AvailableVoiceOption(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
    val requiresNetwork: Boolean
)

data class WakeWordCapabilityReport(
    val onDeviceRecognizerAvailable: Boolean = false,
    val standardRecognizerAvailable: Boolean = false,
    val hasMicPermission: Boolean = false,
    val hasNotificationPermission: Boolean = false,
    val supportsForegroundMicService: Boolean = true,
    val hardwareDspHotwordAvailable: Boolean = false,
    val summaryNote: String = ""
)

data class VoiceAssistantTelemetry(
    val state: ActiveListeningState = ActiveListeningState.DISABLED,
    val isMicActive: Boolean = false,
    val isForegroundServiceRunning: Boolean = false,
    val usingOfflineEngine: Boolean = false,
    val lastDetectedPhrase: String? = null,
    val lastErrorMessage: String? = null,
    val wakeDetectionCount: Int = 0,
    val falseRejectionCount: Int = 0,
    val capabilityReport: WakeWordCapabilityReport = WakeWordCapabilityReport()
)
