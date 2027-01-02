package com.example.agent

data class DebugReport(
    val projectId: Long,
    val problemDescription: String,
    val affectedFiles: List<String>,
    val rootCauses: List<String>,
    val generatedPatchId: String?,
    val testsBefore: SandboxTestSuiteReport,
    val testsAfter: SandboxTestSuiteReport?,
    val attemptsUsed: Int,
    val summary: String
)

/**
 * Autonomous Debugging Engine (bounded, supervised):
 * 1. Runs real sandbox checks to locate failures
 * 2. Identifies concrete root causes (JSON parse, unclosed braces, hardcoded secrets)
 * 3. Generates a reversible ManagedCodePatch via CodePatchManager
 * 4. Optionally applies & re-verifies ONLY when userAuthorized = true
 * 5. Stops immediately on repeated failure without progress (never loops forever)
 */
class AutonomousDebuggingEngine(
    private val codingAgent: CodingAgentEngine,
    private val patchManager: CodePatchManager
) {
    fun diagnoseAndPropose(
        projectId: Long,
        problemDescription: String = "Diagnóstico automático de falhas no sandbox",
        userAuthorizedApply: Boolean = false,
        maxAttempts: Int = 2
    ): DebugReport {
        val before = codingAgent.runSandboxTests(projectId)
        val failingFiles = before.results.filter { !it.passed }.map { it.fileName }.distinct()
        val rootCauses = before.results.filter { !it.passed }.map { "${it.fileName} (${it.checkName}): ${it.detail}" }

        if (failingFiles.isEmpty()) {
            return DebugReport(
                projectId = projectId,
                problemDescription = problemDescription,
                affectedFiles = emptyList(),
                rootCauses = emptyList(),
                generatedPatchId = null,
                testsBefore = before,
                testsAfter = before,
                attemptsUsed = 1,
                summary = "Nenhum erro encontrado nos testes locais de sandbox."
            )
        }

        val fixes = LinkedHashMap<String, String>()
        for (fileName in failingFiles) {
            val content = codingAgent.readFile(projectId, fileName).getOrNull() ?: continue
            val candidate = attemptSafeFix(fileName, content)
            if (candidate != null && candidate != content) {
                fixes[fileName] = candidate
            }
        }

        if (fixes.isEmpty()) {
            return DebugReport(
                projectId = projectId,
                problemDescription = problemDescription,
                affectedFiles = failingFiles,
                rootCauses = rootCauses,
                generatedPatchId = null,
                testsBefore = before,
                testsAfter = null,
                attemptsUsed = 1,
                summary = "${failingFiles.size} arquivo(s) com falha detectada; revisão manual necessária (nenhuma correção automática segura aplicável)."
            )
        }

        val patch = patchManager.createPatch(
            projectId = projectId,
            description = "Correção sugerida para: ${failingFiles.joinToString(", ")}",
            newContentByFile = fixes
        )

        var after: SandboxTestSuiteReport? = null
        var attempts = 1
        if (userAuthorizedApply && attempts <= maxAttempts) {
            patchManager.approvePatch(patch.id)
            patchManager.applyPatch(patch.id)
            after = codingAgent.runSandboxTests(projectId)
            attempts++
        }

        val summary = buildString {
            append("${rootCauses.size} erro(s) identificado(s) em ${failingFiles.joinToString(", ")}. ")
            append("Patch ${patch.id} gerado (${fixes.size} arquivo(s)). ")
            if (after != null) {
                append("Após aplicação autorizada: ${after.passedChecks}/${after.totalChecks} verificações aprovadas.")
            } else {
                append("Aguardando aprovação explícita do usuário para aplicar.")
            }
        }

        return DebugReport(
            projectId = projectId,
            problemDescription = problemDescription,
            affectedFiles = failingFiles,
            rootCauses = rootCauses,
            generatedPatchId = patch.id,
            testsBefore = before,
            testsAfter = after,
            attemptsUsed = attempts,
            summary = summary
        )
    }

    private fun attemptSafeFix(fileName: String, content: String): String? {
        // 1. Redact hardcoded secret tokens cleanly
        val secretRegex = Regex("(AIza[0-9A-Za-z_-]{20,}|sk-[0-9A-Za-z]{16,}|ghp_[0-9A-Za-z]{20,})")
        if (secretRegex.containsMatchIn(content)) {
            return secretRegex.replace(content, "REDACTED_USE_SECRETS_PANEL")
        }
        // 2. Balance simple missing closing braces for JSON / Kotlin stubs
        if (fileName.endsWith(".json", ignoreCase = true) || fileName.endsWith(".kt", ignoreCase = true)) {
            val openBraces = content.count { it == '{' }
            val closeBraces = content.count { it == '}' }
            if (openBraces > closeBraces && (openBraces - closeBraces) <= 3) {
                return content.trimEnd() + "\n" + "}".repeat(openBraces - closeBraces) + "\n"
            }
        }
        return null
    }
}
