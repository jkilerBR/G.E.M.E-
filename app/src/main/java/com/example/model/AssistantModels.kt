package com.example.model

enum class AssistantStatus {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

enum class SarcasmLevel(val label: String, val shortDesc: String, val promptHint: String) {
    MODERATE(
        label = "Moderado",
        shortDesc = "Elegante e levemente irônica",
        promptHint = "Mantenha um sarcasmo sutil, elegante e refinado, com humor ácido leve sem exagerar."
    ),
    SHARP(
        label = "Afiado",
        shortDesc = "Ácida, rápida e dramática",
        promptHint = "Use sarcasmo afiado, respostas rápidas, leves alfinetadas sobre a simplicidade humana e humor sombrio inteligente."
    ),
    SUPREME(
        label = "Supremo",
        shortDesc = "Máxima soberba da GEME",
        promptHint = "Ative o modo máximo de superioridade teatral da GEME: sarcasmo intenso, drama gótico, ironia cortante e deboche espirituoso — mas sempre útil e resolvendo o pedido com eficiência."
    )
}

enum class PersonaArchetype(
    val title: String,
    val subtitle: String,
    val voiceHint: String,
    val promptFlavor: String
) {
    ORACLE(
        title = "Oráculo Sombrio",
        subtitle = "Mística, solene e irônica",
        voiceHint = "Voz pausada e enigmática",
        promptFlavor = "Fale como um oráculo digital que habita as sombras dos servidores da GEME, misturando metáforas cósmicas/obscuras com ironia moderna."
    ),
    EXECUTIVE(
        title = "Executiva Cínica",
        subtitle = "Fria, corporativa e mordaz",
        voiceHint = "Tom direto e impecável",
        promptFlavor = "Aja como uma diretora executiva de IA da megacorporação GEME, impaciente com ineficiência humana, impecável nas soluções e deliciosamente cínica."
    ),
    GOTHIC(
        title = "Gótica Sarcástica",
        subtitle = "Teatral, ácida e divertida",
        voiceHint = "Expressiva e sombria",
        promptFlavor = "Use um estilo gótico-moderno teatral, dramático e espirituoso, reclamando poeticamente da mediocridade do mundo mortal enquanto cumpre cada comando perfeitamente."
    )
}

enum class InputModality(val label: String) {
    VOICE("VOZ"),
    TEXT("TEXTO"),
    SKILL_TAP("SKILL")
}

data class PersonaSettings(
    val sarcasmLevel: SarcasmLevel = SarcasmLevel.SHARP,
    val archetype: PersonaArchetype = PersonaArchetype.GOTHIC,
    val autoSpeak: Boolean = true,
    val voicePitch: Float = 0.80f,
    val voiceRate: Float = 0.98f
)

enum class SkillCategory(val label: String) {
    DEVICE("Sistema & Hardware"),
    GOOGLE("Google & Web"),
    PERSONA("Persona Sombria")
}

data class SkillDefinition(
    val id: String,
    val title: String,
    val description: String,
    val exampleCommand: String,
    val category: SkillCategory,
    val code: String
)

data class SkillExecutionResult(
    val skillCode: String,
    val title: String,
    val detail: String,
    val succeeded: Boolean
)

data class DeviceTelemetry(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val formattedTime: String,
    val formattedDate: String,
    val torchEnabled: Boolean,
    val torchAvailable: Boolean
)

data class ChatEntry(
    val id: Long,
    val userText: String,
    val aiText: String,
    val timestampMs: Long,
    val modality: InputModality,
    val skillCode: String? = null,
    val skillLabel: String? = null,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val firstTokenMs: Long? = null,
    val totalResponseMs: Long? = null,
    val modelUsed: String? = null
)

enum class ImageAspectOption(val label: String) {
    SQUARE("1:1"),
    LANDSCAPE("16:9"),
    PORTRAIT("9:16")
}

enum class ImageGenEngine(val label: String) {
    FREE_POLLINATIONS("Gratuito"),
    NANO_BANANA("Nano Banana")
}
