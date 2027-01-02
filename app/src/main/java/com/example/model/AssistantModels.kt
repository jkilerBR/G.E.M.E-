package com.example.model

enum class AssistantStatus {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    EXECUTING,
    ERROR
}

enum class SarcasmLevel(val label: String, val shortDesc: String, val promptHint: String) {
    MODERATE(
        label = "Cordial",
        shortDesc = "Respeitosa, clara e acolhedora",
        promptHint = "Adote tom cordial, respeitoso, natural e claro, explicando conceitos com simplicidade sem perder precisão."
    ),
    SHARP(
        label = "Analítico",
        shortDesc = "Técnica, objetiva e proativa",
        promptHint = "Adote tom analítico, objetivo, técnico e proativo. Estruture conclusões com lógica clara e sugira próximos passos úteis."
    ),
    SUPREME(
        label = "Estratégico",
        shortDesc = "Máxima profundidade e síntese executiva",
        promptHint = "Adote tom estratégico de engenharia e arquitetura de sistemas: rigor técnico, análise de riscos, trade-offs e plano de ação verificável."
    )
}

enum class PersonaArchetype(
    val title: String,
    val subtitle: String,
    val voiceHint: String,
    val promptFlavor: String
) {
    ORACLE(
        title = "Arquiteta Cognitiva",
        subtitle = "Visão sistêmica, memória e planejamento",
        voiceHint = "Cadência calma e estruturada",
        promptFlavor = "Atue como arquiteta cognitiva do ASSISTENTE, priorizando planejamento estruturado, correlação entre memórias autorizadas e clareza técnica."
    ),
    EXECUTIVE(
        title = "Consultora Executiva",
        subtitle = "Objetiva, precisa e orientada a resultado",
        voiceHint = "Tom firme e objetivo",
        promptFlavor = "Atue como consultora técnica executiva do ASSISTENTE, sendo concisa, confiável e focada em decisões práticas e mensuráveis."
    ),
    GOTHIC(
        title = "Assistente Adaptativo",
        subtitle = "Natural, equilibrado e proativo",
        voiceHint = "Voz fluida e natural",
        promptFlavor = "Atue como ASSISTENTE pessoal adaptativo: educado, inteligente, transparente sobre limitações e natural para conversa por texto e voz."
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
    val voicePitch: Float = 0.96f,
    val voiceRate: Float = 1.00f,
    val reducedMotion: Boolean = false
)

enum class SkillCategory(val label: String) {
    DEVICE("Sistema & Hardware"),
    GOOGLE("Pesquisa & Criação"),
    PERSONA("Estratégia & Cognição")
}

data class SkillDefinition(
    val id: String,
    val title: String,
    val description: String,
    val exampleCommand: String,
    val category: SkillCategory,
    val code: String,
    val version: String = "2.0"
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

data class WebSourceLink(
    val title: String,
    val uri: String,
    val domain: String? = null,
    val publishedAt: String? = null
) {
    fun displayHost(): String {
        val explicit = domain?.trim().orEmpty()
        if (explicit.isNotEmpty()) return explicit
        return extractHost(uri) ?: "web"
    }

    companion object {
        fun isSafeWebUrl(raw: String?): Boolean {
            if (raw.isNullOrBlank()) return false
            val trimmed = raw.trim()
            return try {
                val parsed = java.net.URI(trimmed)
                val scheme = parsed.scheme?.lowercase()
                (scheme == "https" || scheme == "http") && !parsed.host.isNullOrBlank()
            } catch (_: Exception) {
                false
            }
        }

        fun extractHost(raw: String): String? {
            return try {
                java.net.URI(raw.trim()).host?.removePrefix("www.")?.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }
        }
    }
}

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
    val modelUsed: String? = null,
    val webSources: List<WebSourceLink> = emptyList(),
    val webSearchQueries: List<String> = emptyList(),
    val groundedAtLabel: String? = null,
    val searchEngineLabel: String? = null,
    val connectivityMode: ConnectivityStatus? = null,
    val isOfflineResponse: Boolean = false
)

enum class ImageAspectOption(val label: String) {
    SQUARE("1:1"),
    LANDSCAPE("16:9"),
    PORTRAIT("9:16")
}

enum class MemoryType(val label: String, val description: String) {
    CONTEXTUAL("Contextual", "Fatos e objetivos da conversa atual"),
    EPISODIC("Episódica", "Experiências e tarefas anteriores"),
    SEMANTIC("Semântica", "Conhecimentos consolidados"),
    PROCEDURAL("Procedural", "Métodos e fluxos eficientes"),
    ADAPTIVE("Adaptativa", "Preferências do usuário"),
    EVOLUTIVE("Evolutiva", "Histórico de melhorias nas skills"),
    PROJECT("Projeto", "Projetos e decisões técnicas"),
    CORRECTION("Correção", "Informações corrigidas pelo usuário")
}

data class MemoryItem(
    val id: Long,
    val type: MemoryType,
    val title: String,
    val content: String,
    val source: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val layer: MemoryLayer = MemoryLayer.CONSOLIDATED,
    val confidence: MemoryConfidence = MemoryConfidence.CONFIRMED,
    val importance: Int = 3,
    val sourceRecordIds: List<Long> = emptyList(),
    val supersededById: Long? = null
)

enum class EvolutionRiskLevel(val label: String) {
    LOW("Baixo risco"),
    MEDIUM("Risco moderado"),
    HIGH("Requer autorização")
}

enum class EvolutionApprovalStatus(val label: String) {
    PROPOSED("Proposta"),
    APPROVED("Aprovada"),
    APPLIED("Aplicada"),
    ROLLED_BACK("Revertida"),
    REJECTED("Rejeitada")
}

enum class EvolutionTestStatus(val label: String) {
    PENDING("Pendente"),
    PASSED("Aprovado"),
    FAILED("Falhou")
}

data class SkillEvolutionItem(
    val id: Long,
    val skillId: String,
    val version: String,
    val title: String,
    val summary: String,
    val justification: String,
    val safetyCheckPassed: Boolean,
    val testStatus: EvolutionTestStatus,
    val approvalStatus: EvolutionApprovalStatus,
    val riskLevel: EvolutionRiskLevel,
    val createdAtMs: Long
)

data class ModuleDiagnostic(
    val id: String,
    val name: String,
    val role: String,
    val statusLabel: String,
    val isActive: Boolean
)
