package com.example.agent

data class SelfEvaluationReport(
    val objective: String,
    val passed: Boolean,
    val completedSteps: Int,
    val totalSteps: Int,
    val incompleteSteps: List<String>,
    val errors: List<String>,
    val verifiedEvidence: List<String>,
    val limitations: List<String>,
    val confidenceNote: String,
    val summary: String
)

/**
 * Self-Evaluation Engine (ASSISTENTE AI 4.1).
 *
 * Strictly separates verifiable tool evidence from model confidence:
 * never marks a run as passed unless concrete step/tool results exist with zero blocking errors.
 */
class SelfEvaluationEngine {

    fun evaluate(
        report: AgentRunReport,
        expectedTools: Set<String> = emptySet(),
        expectedFilesExist: List<String> = emptyList(),
        fileExistsCheck: ((String) -> Boolean)? = null
    ): SelfEvaluationReport {
        val incompleteSteps = report.steps
            .filter { it.status != "DONE" && it.status != "CORRECTING" }
            .map { "#${it.index} [${it.status}] ${it.description}" }

        val errors = mutableListOf<String>()
        report.toolResults.filter { !it.succeeded }.forEach { res ->
            errors.add("${res.toolName}: ${res.error ?: res.summary}")
        }

        val evidence = mutableListOf<String>()
        report.toolResults.filter { it.succeeded }.forEach { res ->
            evidence.add("${res.toolName} (${res.durationMs}ms): ${res.summary}")
        }

        val limitations = mutableListOf<String>()
        if (report.finalPhase == AgentPhase.BLOCKED_PERMISSION) {
            limitations.add("Execução aguardando autorização explícita do usuário.")
        }

        val usedTools = report.toolResults.filter { it.succeeded }.map { it.toolName }.toSet()
        val missingTools = expectedTools - usedTools
        if (missingTools.isNotEmpty()) {
            limitations.add("Ferramentas esperadas sem confirmação de sucesso: ${missingTools.joinToString()}.")
        }

        val missingFiles = if (expectedFilesExist.isNotEmpty() && fileExistsCheck != null) {
            expectedFilesExist.filterNot { fileExistsCheck(it) }
        } else {
            emptyList()
        }
        if (missingFiles.isNotEmpty()) {
            errors.add("Arquivos esperados não encontrados: ${missingFiles.joinToString()}.")
        }
        if (expectedFilesExist.isNotEmpty() && fileExistsCheck == null) {
            limitations.add("Verificação física de existência dos arquivos não foi fornecida.")
        }

        val usedSandboxTests = "run_tests" in usedTools
        if (usedSandboxTests) {
            limitations.add("Testes de sandbox verificam sintaxe, delimitadores, JSON e segredos — não equivalem a compilação Gradle/kotlinc.")
        }

        val hasRealEvidence = evidence.isNotEmpty()
        val doneCount = report.steps.count { it.status == "DONE" }
        val passed = report.finalPhase == AgentPhase.RESULT &&
            hasRealEvidence &&
            incompleteSteps.isEmpty() &&
            errors.isEmpty() &&
            missingTools.isEmpty() &&
            missingFiles.isEmpty()

        val confidenceNote = when {
            passed -> "Aprovado com evidência real de ${evidence.size} execução(ões) de ferramenta."
            report.finalPhase == AgentPhase.BLOCKED_PERMISSION -> "Inconclusivo: bloqueado por política de permissão."
            !hasRealEvidence -> "Não comprovado: nenhuma ferramenta concluiu com evidência verificável."
            errors.isNotEmpty() -> "Reprovado: ${errors.size} erro(s) registrado(s) na execução (${incompleteSteps.size} etapa(s) incompleta(s))."
            else -> "Parcial ou falhou: ${incompleteSteps.size} etapa(s) incompleta(s), ${errors.size} erro(s)."
        }

        val summary = buildString {
            append(if (passed) "AVALIAÇÃO: APROVADO" else "AVALIAÇÃO: NÃO COMPROVADO / PENDENTE")
            append(" ($doneCount/${report.steps.size} etapa(s)). ")
            append(confidenceNote)
            if (limitations.isNotEmpty()) {
                append(" Limitações: ${limitations.joinToString(" ")}")
            }
        }

        return SelfEvaluationReport(
            objective = report.objective,
            passed = passed,
            completedSteps = doneCount,
            totalSteps = report.steps.size,
            incompleteSteps = incompleteSteps,
            errors = errors,
            verifiedEvidence = evidence,
            limitations = limitations,
            confidenceNote = confidenceNote,
            summary = summary
        )
    }
}
