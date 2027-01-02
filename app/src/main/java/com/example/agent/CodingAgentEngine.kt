package com.example.agent

import com.example.cognitive.AiDevelopmentEngine
import com.example.model.CodeAnalysisResult
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * AI Coding Agent running strictly inside the isolated per-project sandbox:
 * filesDir/assistente_projects/proj_<projectId>/
 *
 * Preserves version backups in `.versions/` before every overwrite or edit,
 * generates real unified diffs, supports rollback, runs real static/structural/contract
 * tests, and blocks destructive/secret payloads unless explicitly authorized.
 */
class CodingAgentEngine(
    private val devEngine: AiDevelopmentEngine
) {
    private val secretRegex = Regex("(AIza[0-9A-Za-z_-]{20,}|sk-[0-9A-Za-z]{16,}|ghp_[0-9A-Za-z]{20,})")
    private val destructiveSqlRegex = Regex("(?i)\\b(DROP\\s+TABLE|DROP\\s+DATABASE|TRUNCATE\\s+TABLE)\\b")

    private fun versionsDir(projectId: Long): File =
        File(devEngine.getProjectDir(projectId), ".versions").apply { mkdirs() }

    private fun sanitizeFileName(raw: String): String =
        raw.trim().substringAfterLast('/').substringAfterLast('\\')

    fun listFiles(projectId: Long): List<String> = devEngine.listSandboxFiles(projectId)

    fun readFile(projectId: Long, fileName: String): Result<String> =
        devEngine.readSandboxFile(projectId, fileName)

    fun deleteFile(projectId: Long, fileName: String): Result<Boolean> =
        devEngine.deleteSandboxFile(projectId, fileName)

    fun listVersions(projectId: Long, fileName: String): List<String> {
        val safe = sanitizeFileName(fileName)
        return versionsDir(projectId).listFiles()
            ?.filter { it.isFile && it.name.startsWith("${safe}.") && it.name.endsWith(".bak") }
            ?.sortedByDescending { it.name }
            ?.map { it.name }
            .orEmpty()
    }

    fun isSensitiveContent(content: String): Boolean =
        secretRegex.containsMatchIn(content) || destructiveSqlRegex.containsMatchIn(content)

    fun writeFileWithVersioning(
        projectId: Long,
        fileName: String,
        content: String,
        allowSensitiveOverwrite: Boolean = false
    ): Result<FilePatch> {
        if (!allowSensitiveOverwrite && isSensitiveContent(content)) {
            return Result.failure(
                SecurityException("Conteúdo sensível detectado (possível segredo ou SQL destrutivo). Autorização explícita necessária.")
            )
        }
        return devEngine.resolveSafeSandboxFile(projectId, fileName).mapCatching { target ->
            val before = if (target.exists() && target.isFile) target.readText(Charsets.UTF_8) else ""
            val backupName = if (target.exists() && target.isFile) {
                createBackupSnapshot(projectId, target.name, before)
            } else null

            target.writeText(content, Charsets.UTF_8)
            val verified = target.readText(Charsets.UTF_8)
            check(verified == content) { "Falha na verificação pós-gravação do arquivo ${target.name}." }

            FilePatch(
                fileName = target.name,
                beforeContent = before,
                afterContent = content,
                unifiedDiff = generateUnifiedDiff(target.name, before, content),
                versionBackupName = backupName
            )
        }
    }

    fun editFile(
        projectId: Long,
        fileName: String,
        findText: String,
        replaceText: String,
        allowSensitiveOverwrite: Boolean = false
    ): Result<FilePatch> {
        if (findText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Trecho original (find) não pode ser vazio."))
        }
        return readFile(projectId, fileName).mapCatching { before ->
            require(before.contains(findText)) {
                "Trecho não encontrado em '$fileName'. Nenhuma alteração foi realizada."
            }
            val after = before.replaceFirst(findText, replaceText)
            writeFileWithVersioning(projectId, fileName, after, allowSensitiveOverwrite).getOrThrow()
        }
    }

    fun restoreVersion(projectId: Long, fileName: String, backupName: String? = null): Result<FilePatch> {
        val safeName = sanitizeFileName(fileName)
        val candidates = listVersions(projectId, safeName)
        val chosen = backupName?.let { b -> candidates.firstOrNull { it == b } } ?: candidates.firstOrNull()
            ?: return Result.failure(IllegalStateException("Nenhuma versão anterior encontrada para '$safeName'."))
        val backupFile = File(versionsDir(projectId), chosen)
        if (!backupFile.exists()) {
            return Result.failure(IllegalStateException("Backup '$chosen' não encontrado."))
        }
        val restoredContent = backupFile.readText(Charsets.UTF_8)
        return writeFileWithVersioning(projectId, safeName, restoredContent, allowSensitiveOverwrite = true)
    }

    fun analyzeProject(projectId: Long): Map<String, CodeAnalysisResult> {
        val files = listFiles(projectId)
        val map = LinkedHashMap<String, CodeAnalysisResult>()
        for (name in files) {
            val content = readFile(projectId, name).getOrNull() ?: continue
            map[name] = AiDevelopmentEngine.analyzeCode(content, fileName = name)
        }
        return map
    }

    /**
     * Runs real structural, syntax, JSON parse, delimiter, secret-hygiene, and optional
     * content assertion checks on the isolated project sandbox.
     * Honestly reports that JVM/Gradle compilation requires the desktop/cloud toolchain.
     */
    fun runSandboxTests(
        projectId: Long,
        targetFileName: String? = null,
        requiredSubstring: String? = null
    ): SandboxTestSuiteReport {
        val files = if (!targetFileName.isNullOrBlank()) {
            val safe = sanitizeFileName(targetFileName)
            listFiles(projectId).filter { it == safe }
        } else {
            listFiles(projectId)
        }

        if (files.isEmpty()) {
            return SandboxTestSuiteReport(
                projectId = projectId,
                totalChecks = 0,
                passedChecks = 0,
                failedChecks = 1,
                results = listOf(
                    SandboxTestCaseResult(
                        fileName = targetFileName ?: "(projeto)",
                        checkName = "existencia_arquivos",
                        passed = false,
                        detail = "Nenhum arquivo encontrado no sandbox para validar."
                    )
                ),
                summary = "0 verificações executadas: sandbox vazio ou arquivo não encontrado."
            )
        }

        val results = mutableListOf<SandboxTestCaseResult>()
        for (fileName in files) {
            val content = readFile(projectId, fileName).getOrNull()
            if (content == null) {
                results.add(SandboxTestCaseResult(fileName, "leitura_arquivo", false, "Falha ao ler arquivo."))
                continue
            }

            // 1. Non-empty check
            results.add(
                SandboxTestCaseResult(
                    fileName = fileName,
                    checkName = "conteudo_nao_vazio",
                    passed = content.isNotBlank(),
                    detail = if (content.isNotBlank()) "${content.length} caracteres." else "Arquivo vazio."
                )
            )

            // 2. Real static/parser check
            val analysis = AiDevelopmentEngine.analyzeCode(content, fileName = fileName)
            val errors = analysis.issues.filter { it.severity == "ERRO" }
            results.add(
                SandboxTestCaseResult(
                    fileName = fileName,
                    checkName = "sintaxe_e_estrutura",
                    passed = errors.isEmpty(),
                    detail = if (errors.isEmpty()) {
                        "${analysis.language} válido (${analysis.lineCount} linhas)."
                    } else {
                        errors.joinToString("; ") { "L${it.line}: ${it.message}" }
                    }
                )
            )

            // 3. Explicit secret hygiene check
            val hasSecret = secretRegex.containsMatchIn(content)
            results.add(
                SandboxTestCaseResult(
                    fileName = fileName,
                    checkName = "higiene_segredos",
                    passed = !hasSecret,
                    detail = if (hasSecret) "Possível chave/token fixo detectado." else "Sem chaves fixas detectadas."
                )
            )

            // 4. Optional substring/contract assertion
            if (!requiredSubstring.isNullOrBlank()) {
                val matched = content.contains(requiredSubstring)
                results.add(
                    SandboxTestCaseResult(
                        fileName = fileName,
                        checkName = "asserção_contrato",
                        passed = matched,
                        detail = if (matched) {
                            "Contém trecho esperado."
                        } else {
                            "Trecho esperado ausente: '$requiredSubstring'."
                        }
                    )
                )
            }
        }

        val passed = results.count { it.passed }
        val failed = results.size - passed
        val summary = "Testes locais de sandbox (análise sintática, JSON, delimitadores e segurança): $passed/${results.size} aprovados" +
            if (failed > 0) ", $failed falha(s)." else "." +
                " (Nota: compilação JVM/Gradle não executa dentro do APK Android.)"

        return SandboxTestSuiteReport(
            projectId = projectId,
            totalChecks = results.size,
            passedChecks = passed,
            failedChecks = failed,
            results = results,
            summary = summary
        )
    }

    private fun createBackupSnapshot(projectId: Long, safeName: String, content: String): String {
        val ts = System.currentTimeMillis()
        val backupName = "$safeName.$ts.bak"
        val dir = versionsDir(projectId)
        val out = File(dir, backupName)
        out.writeText(content, Charsets.UTF_8)

        // Retain at most 10 latest backups per file to bound storage usage.
        val existing = dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("$safeName.") && it.name.endsWith(".bak") }
            ?.sortedByDescending { it.name }
            .orEmpty()
        if (existing.size > 10) {
            existing.drop(10).forEach { it.delete() }
        }
        return backupName
    }

    companion object {
        fun generateUnifiedDiff(fileName: String, before: String, after: String): String {
            if (before == after) return "--- a/$fileName\n+++ b/$fileName\n(sem alterações)"
            val oldLines = if (before.isEmpty()) emptyList() else before.lines()
            val newLines = if (after.isEmpty()) emptyList() else after.lines()
            val sb = StringBuilder()
            sb.appendLine("--- a/$fileName")
            sb.appendLine("+++ b/$fileName")
            sb.appendLine("@@ -1,${oldLines.size} +1,${newLines.size} @@")

            val max = maxOf(oldLines.size, newLines.size)
            for (i in 0 until max) {
                val o = oldLines.getOrNull(i)
                val n = newLines.getOrNull(i)
                when {
                    o == n && o != null -> sb.appendLine(" $o")
                    o != null && n != null -> {
                        sb.appendLine("-$o")
                        sb.appendLine("+$n")
                    }
                    o != null -> sb.appendLine("-$o")
                    n != null -> sb.appendLine("+$n")
                }
            }
            return sb.toString().trimEnd()
        }

        fun serializeAnalysisMap(map: Map<String, CodeAnalysisResult>): JSONObject {
            val out = JSONObject()
            val filesArr = JSONArray()
            var totalErrors = 0
            var totalWarnings = 0
            for ((name, res) in map) {
                val errors = res.issues.count { it.severity == "ERRO" }
                val warnings = res.issues.count { it.severity == "ALERTA" }
                totalErrors += errors
                totalWarnings += warnings
                filesArr.put(
                    JSONObject()
                        .put("file", name)
                        .put("language", res.language)
                        .put("lines", res.lineCount)
                        .put("valid", res.isValid)
                        .put("errors", errors)
                        .put("warnings", warnings)
                        .put("summary", res.summary)
                )
            }
            return out
                .put("fileCount", map.size)
                .put("totalErrors", totalErrors)
                .put("totalWarnings", totalWarnings)
                .put("files", filesArr)
        }
    }
}
