package com.example.agent

/**
 * Unified 10-stage operational pipeline for ASSISTENTE AI 3.1.
 * Every user request (text or voice) updates this real, non-simulated trace
 * displayed in the discreet Core execution panel.
 */
enum class PipelineStage(val label: String) {
    IDLE("Pronto"),
    INPUT("Entrada"),
    INTENT("Identificação da intenção"),
    MEMORY_RETRIEVAL("Recuperação de memória"),
    PLANNING("Planejamento"),
    MODEL_SELECTION("Seleção de modelo"),
    TOOL_SELECTION("Seleção de ferramentas"),
    EXECUTION("Execução"),
    VERIFICATION("Verificação"),
    RESPONSE("Resposta"),
    MEMORY_UPDATE("Atualização da memória"),
    ERROR("Erro")
}

data class OperationalTrace(
    val stage: PipelineStage = PipelineStage.IDLE,
    val intentLabel: String = "",
    val modelLabel: String = "",
    val isOffline: Boolean = false,
    val activeTool: String? = null,
    val memoryCitations: List<String> = emptyList(),
    val resultSummary: String? = null,
    val errorMessage: String? = null,
    val timestampMs: Long = 0L
)
