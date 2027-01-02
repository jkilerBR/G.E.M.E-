package com.example.agent

import org.json.JSONObject

enum class AgentRole(val label: String, val responsibility: String) {
    PLANNER("Planejador", "Decomposição de objetivos e dependências"),
    CODER("Programador", "Leitura, edição, diff, análise e verificação de código"),
    RESEARCHER("Pesquisador", "Pesquisa web real e comparação de fontes"),
    MEMORY("Memória", "Recuperação contextual RAG e persistência"),
    REVIEWER("Revisor", "Verificação de resultados e controle de qualidade"),
    VOICE("Voz", "Wake word, STT, TTS e roteamento de comandos"),
    SYSTEM("Sistema", "Diagnóstico de hardware, recursos, privacidade e runtime local")
}

enum class AgentPhase(val label: String) {
    OBJECTIVE("Objetivo"),
    PLANNING("Planejamento"),
    EXECUTION("Execução"),
    OBSERVATION("Observação"),
    VERIFICATION("Verificação"),
    CORRECTION("Correção"),
    RESULT("Resultado"),
    BLOCKED_PERMISSION("Aguardando autorização"),
    FAILED("Falha")
}

enum class ToolPermission(val label: String) {
    SAFE_LOCAL("Local seguro"),
    NETWORK_READ("Leitura de rede"),
    FILE_WRITE("Escrita em sandbox"),
    DESTRUCTIVE("Sensível / requer autorização")
}

data class AgentToolSpec(
    val name: String,
    val description: String,
    val parameters: Map<String, String>,
    val requiredParams: List<String>,
    val permission: ToolPermission
)

data class AgentToolResult(
    val toolName: String,
    val succeeded: Boolean,
    val summary: String,
    val data: JSONObject = JSONObject(),
    val requiresAuthorization: Boolean = false,
    val error: String? = null,
    val durationMs: Long = 0L
)

data class AgentExecutionLimits(
    val maxSteps: Int = 8,
    val maxCorrections: Int = 2,
    val maxToolCalls: Int = 12,
    val maxWallTimeMs: Long = 60_000L
)

data class AgentPlanStep(
    val index: Int,
    val role: AgentRole,
    val toolName: String,
    val args: Map<String, String>,
    val description: String,
    val dependsOnStep: Int? = null,
    val status: String = "PENDING",
    val observation: String? = null
)

data class AgentRunReport(
    val objective: String,
    val finalPhase: AgentPhase,
    val steps: List<AgentPlanStep>,
    val toolResults: List<AgentToolResult>,
    val phaseTrace: List<AgentPhase>,
    val citations: List<String>,
    val summary: String,
    val elapsedMs: Long,
    val toolCallsUsed: Int,
    val correctionsUsed: Int,
    val agentsInvolved: Set<AgentRole>
)

data class FilePatch(
    val fileName: String,
    val beforeContent: String,
    val afterContent: String,
    val unifiedDiff: String,
    val versionBackupName: String?
)

data class SandboxTestCaseResult(
    val fileName: String,
    val checkName: String,
    val passed: Boolean,
    val detail: String
)

data class SandboxTestSuiteReport(
    val projectId: Long,
    val totalChecks: Int,
    val passedChecks: Int,
    val failedChecks: Int,
    val results: List<SandboxTestCaseResult>,
    val summary: String
) {
    val allPassed: Boolean get() = failedChecks == 0 && totalChecks > 0
}

data class RagDocument(
    val refId: String,
    val sourceType: String,
    val title: String,
    val content: String,
    val score: Double,
    val timestampMs: Long,
    val originRecordId: Long? = null
)

data class RagContextPacket(
    val query: String,
    val intentLabel: String,
    val documents: List<RagDocument>,
    val formattedContext: String,
    val citations: List<String>,
    val totalCharsUsed: Int,
    val budgetChars: Int
)

data class WebContradiction(
    val topicKey: String,
    val sourceA: String,
    val claimA: String,
    val sourceB: String,
    val claimB: String
)

data class WebPageExtract(
    val url: String,
    val domain: String,
    val title: String,
    val textExcerpt: String,
    val bytesDownloaded: Long,
    val consultedAtLabel: String
)

data class WebResearchReport(
    val query: String,
    val sources: List<WebPageExtract>,
    val contradictions: List<WebContradiction>,
    val summary: String,
    val consultedAtLabel: String
)

enum class ImprovementStatus(val label: String) {
    PROPOSED("Proposta"),
    VERIFIED("Verificada"),
    APPLIED("Aplicada"),
    ROLLED_BACK("Revertida"),
    REJECTED("Rejeitada")
}

data class ImprovementProposal(
    val id: String,
    val projectId: Long,
    val targetFileName: String,
    val title: String,
    val logEvidence: String,
    val beforeContent: String,
    val afterContent: String,
    val unifiedDiff: String,
    val testSummary: String,
    val testPassed: Boolean,
    val status: ImprovementStatus,
    val createdAtMs: Long,
    val backupVersionName: String? = null
)
