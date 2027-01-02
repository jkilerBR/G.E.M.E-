package com.example.model

enum class ConnectivityStatus(val label: String) {
    ONLINE("MODO ONLINE"),
    LIMITED("CONEXÃO LIMITADA"),
    RECONNECTING("RECONECTANDO"),
    OFFLINE("MODO OFFLINE")
}

enum class PreferredOperationMode(val label: String, val description: String) {
    AUTO_HYBRID("Híbrido Automático", "Usa internet quando disponível e alterna para memória/modelo local offline"),
    ONLINE_ONLY("Prioridade Online", "Exige conexão com internet e ferramentas web"),
    OFFLINE_ONLY("Somente Offline", "Bloqueia chamadas externas e opera apenas localmente")
}

enum class AutonomyLevel(val label: String, val description: String) {
    MANUAL("Manual", "Solicita confirmação antes de qualquer ação"),
    SUPERVISED("Supervisionada", "Executa consultas locais e pede permissão para ações sensíveis"),
    ASSISTED("Assistida", "Automatiza etapas reversíveis e valida alterações antes de aplicar")
}

enum class MemoryLayer(val label: String) {
    FULL("Memória Completa"),
    CONSOLIDATED("Consolidada"),
    ACTIVE("Ativa")
}

enum class MemoryConfidence(val label: String) {
    CONFIRMED("Confirmada"),
    INFERRED("Inferida"),
    TEMPORARY("Temporária"),
    PERMANENT("Permanente"),
    CONTRADICTORY("Revisão pendente")
}

enum class ExecutionPhase(val label: String) {
    PLANNING("Planejamento"),
    EXECUTION("Execução"),
    VERIFICATION("Verificação"),
    CORRECTION("Correção"),
    CONCLUSION("Conclusão"),
    AWAITING_AUTH("Aguardando autorização"),
    FAILED("Falhou")
}

enum class LocalModelCompatibility(val label: String) {
    COMPATIBLE("Compatível"),
    TIGHT_RAM("RAM justa"),
    INSUFFICIENT_RAM("RAM insuficiente"),
    INVALID_FILE("Arquivo inválido")
}

data class ConnectivitySnapshot(
    val status: ConnectivityStatus = ConnectivityStatus.ONLINE,
    val isMetered: Boolean = false,
    val isValidated: Boolean = true,
    val downstreamKbps: Int = 0,
    val lastTransitionAtMs: Long = System.currentTimeMillis(),
    val pendingSyncCount: Int = 0
)

data class AdaptivePersonalityProfile(
    val languageStyle: String = "Natural",
    val formality: Float = 0.45f,       // 0 = casual, 1 = formal
    val humor: Float = 0.25f,           // 0 = sério, 1 = bem-humorado
    val depth: Float = 0.60f,           // 0 = curto/direto, 1 = aprofundado
    val creativity: Float = 0.55f,      // 0 = estrito, 1 = criativo
    val objectivity: Float = 0.72f,     // 0 = conversacional, 1 = objetivo
    val technicalStyle: Float = 0.60f,  // 0 = simples, 1 = técnico
    val presentationStyle: String = "Equilibrado",
    val autonomyLevel: AutonomyLevel = AutonomyLevel.SUPERVISED,
    val preferredMode: PreferredOperationMode = PreferredOperationMode.AUTO_HYBRID,
    val allowAutoWebSearch: Boolean = true,
    val allowCloudSync: Boolean = false,
    val maxStorageMb: Int = 128,
    val evolutionCount: Int = 0,
    val lastEvolvedAtMs: Long = 0L,
    val lastEvolutionNote: String = "Perfil inicial configurado."
) {
    fun toPromptSummary(): String {
        val formalityLabel = when {
            formality < 0.35f -> "informal e próximo"
            formality > 0.68f -> "formal e estruturado"
            else -> "equilibrado"
        }
        val depthLabel = when {
            depth < 0.35f -> "respostas curtas e diretas"
            depth > 0.68f -> "explicações aprofundadas e detalhadas"
            else -> "profundidade balanceada"
        }
        val humorLabel = when {
            humor < 0.20f -> "sem humor excessivo"
            humor > 0.65f -> "toque leve de humor quando adequado"
            else -> "humor sutil"
        }
        val techLabel = when {
            technicalStyle < 0.35f -> "linguagem acessível sem jargões"
            technicalStyle > 0.68f -> "rigor técnico com exemplos práticos e código"
            else -> "nível técnico moderado"
        }
        return "Estilo=$languageStyle, Formalidade=$formalityLabel, Profundidade=$depthLabel, " +
            "Humor=$humorLabel, Objetividade=${(objectivity * 100).toInt()}%, " +
            "Criatividade=${(creativity * 100).toInt()}%, Técnica=$techLabel, " +
            "Apresentação=$presentationStyle, Autonomia=${autonomyLevel.label}."
    }

    fun toJsonString(): String {
        return org.json.JSONObject()
            .put("languageStyle", languageStyle)
            .put("formality", formality.toDouble())
            .put("humor", humor.toDouble())
            .put("depth", depth.toDouble())
            .put("creativity", creativity.toDouble())
            .put("objectivity", objectivity.toDouble())
            .put("technicalStyle", technicalStyle.toDouble())
            .put("presentationStyle", presentationStyle)
            .put("autonomyLevel", autonomyLevel.name)
            .put("preferredMode", preferredMode.name)
            .put("allowAutoWebSearch", allowAutoWebSearch)
            .put("allowCloudSync", allowCloudSync)
            .put("maxStorageMb", maxStorageMb)
            .put("evolutionCount", evolutionCount)
            .put("lastEvolvedAtMs", lastEvolvedAtMs)
            .put("lastEvolutionNote", lastEvolutionNote)
            .toString()
    }

    companion object {
        fun fromJsonString(raw: String?): AdaptivePersonalityProfile? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val j = org.json.JSONObject(raw)
                AdaptivePersonalityProfile(
                    languageStyle = j.optString("languageStyle", "Natural").ifBlank { "Natural" },
                    formality = j.optDouble("formality", 0.45).toFloat().coerceIn(0f, 1f),
                    humor = j.optDouble("humor", 0.25).toFloat().coerceIn(0f, 1f),
                    depth = j.optDouble("depth", 0.60).toFloat().coerceIn(0f, 1f),
                    creativity = j.optDouble("creativity", 0.55).toFloat().coerceIn(0f, 1f),
                    objectivity = j.optDouble("objectivity", 0.72).toFloat().coerceIn(0f, 1f),
                    technicalStyle = j.optDouble("technicalStyle", 0.60).toFloat().coerceIn(0f, 1f),
                    presentationStyle = j.optString("presentationStyle", "Equilibrado").ifBlank { "Equilibrado" },
                    autonomyLevel = AutonomyLevel.entries.find { it.name == j.optString("autonomyLevel") }
                        ?: AutonomyLevel.SUPERVISED,
                    preferredMode = PreferredOperationMode.entries.find { it.name == j.optString("preferredMode") }
                        ?: PreferredOperationMode.AUTO_HYBRID,
                    allowAutoWebSearch = j.optBoolean("allowAutoWebSearch", true),
                    allowCloudSync = j.optBoolean("allowCloudSync", false),
                    maxStorageMb = j.optInt("maxStorageMb", 128).coerceIn(16, 2048),
                    evolutionCount = j.optInt("evolutionCount", 0).coerceAtLeast(0),
                    lastEvolvedAtMs = j.optLong("lastEvolvedAtMs", 0L).coerceAtLeast(0L),
                    lastEvolutionNote = j.optString("lastEvolutionNote", "Perfil inicial configurado.")
                )
            }.getOrNull()
        }
    }
}

data class WebKnowledgeItem(
    val id: Long,
    val query: String,
    val title: String,
    val summary: String,
    val url: String,
    val domain: String,
    val sourceName: String,
    val consultedAtMs: Long,
    val isVerified: Boolean,
    val expiresAtMs: Long,
    val tags: String
) {
    fun isStale(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs > expiresAtMs
}

data class AssistantProjectItem(
    val id: Long,
    val name: String,
    val description: String,
    val primaryLanguage: String,
    val status: String,
    val notes: String,
    val fileNames: List<String>,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

data class ExecutionLogItem(
    val id: Long,
    val skillId: String,
    val taskTitle: String,
    val phase: ExecutionPhase,
    val steps: List<String>,
    val permissionRequired: Boolean,
    val userAuthorized: Boolean,
    val resultSummary: String,
    val errorDetail: String?,
    val timestampMs: Long
)

data class LocalModelItem(
    val id: Long,
    val displayName: String,
    val filePath: String,
    val format: String,
    val quantization: String,
    val sizeBytes: Long,
    val estimatedRamMb: Int,
    val contextLength: Int,
    val isSelected: Boolean,
    val isAvailable: Boolean,
    val sha256Prefix: String,
    val lastCheckedAtMs: Long
)

data class DeviceResourceProfile(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val isLowMemory: Boolean,
    val freeStorageMb: Long,
    val cpuCores: Int,
    val abi: String,
    val thermalStatusLabel: String,
    val batteryTempCelsius: Float,
    val recommendedMaxModelMb: Int,
    val runtimeEngineAvailable: Boolean,
    val runtimeStatusMessage: String
)

data class CodeAnalysisIssue(
    val line: Int,
    val severity: String, // "ERRO", "ALERTA", "INFO"
    val message: String
)

data class CodeAnalysisResult(
    val language: String,
    val lineCount: Int,
    val charCount: Int,
    val isValid: Boolean,
    val summary: String,
    val issues: List<CodeAnalysisIssue>
)

data class DynamicSkillModule(
    val id: String,
    val codeName: String,
    val title: String,
    val description: String,
    val capabilities: List<String>,
    val tools: List<String>,
    val requiredPermissions: List<String>,
    val enabled: Boolean = true,
    val executionCount: Int = 0
)

data class ActiveMemorySnapshot(
    val relevantMemories: List<MemoryItem> = emptyList(),
    val relatedHistory: List<ChatEntry> = emptyList(),
    val relevantWebKnowledge: List<WebKnowledgeItem> = emptyList(),
    val activeProjects: List<AssistantProjectItem> = emptyList()
) {
    val totalMatched: Int
        get() = relevantMemories.size + relatedHistory.size + relevantWebKnowledge.size + activeProjects.size
}

data class MemoryStorageStats(
    val fullHistoryCount: Int,
    val consolidatedMemoryCount: Int,
    val webKnowledgeCount: Int,
    val projectCount: Int,
    val executionLogCount: Int,
    val compressedRecordsCount: Int,
    val dbSizeBytes: Long,
    val rawTextBytes: Long,
    val compressedBytes: Long
) {
    val compressionSavingsPercent: Int
        get() = if (rawTextBytes > 0L && compressedBytes in 1L until rawTextBytes) {
            (((rawTextBytes - compressedBytes) * 100L) / rawTextBytes).toInt().coerceIn(0, 99)
        } else 0
}
