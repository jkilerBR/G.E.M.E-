package com.example.cognitive

import android.content.Context
import com.example.model.CodeAnalysisIssue
import com.example.model.CodeAnalysisResult
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * AI Development Engine (AIDE):
 * - Real static code analysis for Kotlin, Java, Python, JS, TS, HTML, CSS, JSON, SQL
 * - Safe isolated sandbox file manager under filesDir/assistente_projects/<slug>/
 */
class AiDevelopmentEngine(private val context: Context) {

    private val sandboxRoot: File by lazy {
        File(context.filesDir, "assistente_projects").apply { mkdirs() }
    }

    fun getProjectDir(projectId: Long): File =
        File(sandboxRoot, "proj_$projectId").apply { mkdirs() }

    fun listSandboxFiles(projectId: Long): List<String> {
        val dir = getProjectDir(projectId)
        return dir.listFiles()
            ?.filter { it.isFile }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            ?.map { it.name }
            .orEmpty()
    }

    /**
     * Prevents path traversal (e.g. "../") so all reads/writes remain strictly inside the sandbox.
     */
    fun resolveSafeSandboxFile(projectId: Long, rawFileName: String): Result<File> = runCatching {
        val sanitized = rawFileName.trim().substringAfterLast('/').substringAfterLast('\\')
        require(sanitized.isNotEmpty() && !sanitized.contains("..")) {
            "Nome de arquivo inválido."
        }
        val projectDir = getProjectDir(projectId).canonicalFile
        val target = File(projectDir, sanitized).canonicalFile
        require(target.parentFile == projectDir) {
            "Acesso bloqueado fora do sandbox isolado do projeto."
        }
        target
    }

    fun writeSandboxFile(projectId: Long, fileName: String, content: String): Result<File> =
        resolveSafeSandboxFile(projectId, fileName).mapCatching { file ->
            file.writeText(content, Charsets.UTF_8)
            file
        }

    fun readSandboxFile(projectId: Long, fileName: String): Result<String> =
        resolveSafeSandboxFile(projectId, fileName).mapCatching { file ->
            require(file.exists() && file.isFile) { "Arquivo não encontrado no sandbox." }
            file.readText(Charsets.UTF_8)
        }

    fun deleteSandboxFile(projectId: Long, fileName: String): Result<Boolean> =
        resolveSafeSandboxFile(projectId, fileName).map { file ->
            if (file.exists()) file.delete() else false
        }

    companion object {
        data class ChatFileCreationRequest(
            val fileName: String,
            val content: String,
            val isSensitiveContent: Boolean
        )

        val SUPPORTED_LANGUAGES = listOf(
            "Kotlin", "Java", "Python", "JavaScript", "TypeScript", "HTML", "CSS", "JSON", "SQL"
        )

        private val SECRET_REGEX = Regex("(AIza[0-9A-Za-z_-]{20,}|sk-[0-9A-Za-z]{16,}|ghp_[0-9A-Za-z]{20,})")
        private val UNGUARDED_SQL_REGEX = Regex("(?i)\\b(DROP\\s+TABLE|DROP\\s+DATABASE|TRUNCATE\\s+TABLE)\\b")
        private val DELETE_ALL_SQL_REGEX = Regex("(?i)\\bDELETE\\s+FROM\\s+[a-zA-Z0-9_]+\\s*;")

        /**
         * Parses explicit chat requests to create/save a sandbox file.
         * Example: "Crie o arquivo assistente.json com {\"nome\": \"ASSISTENTE\"}"
         */
        fun parseChatFileCreationRequest(rawText: String): ChatFileCreationRequest? {
            val clean = rawText.trim()
            if (clean.length < 14) return null
            val headerRegex = Regex(
                "(?is)^(?:cri[ae]|salv[ae]|grav[ae]|ger[ae])\\s+(?:um\\s+|o\\s+)?arquivo\\s+(?:chamado\\s+)?([a-zA-Z0-9_.-]+\\.[a-zA-Z0-9]{1,8})\\s*(?:com(?:\\s+o\\s+conte[uú]do)?\\s*:?|conte[uú]do\\s*:?)\\s+(.+)$"
            )
            val match = headerRegex.find(clean) ?: return null
            val fileName = match.groupValues[1].trim()
            var body = match.groupValues[2].trim()
            // Strip optional markdown code fences around the payload
            val fenceRegex = Regex("(?s)^```[a-zA-Z0-9]*\\s*\\n?(.*?)\\n?```$")
            fenceRegex.find(body)?.groupValues?.getOrNull(1)?.let { body = it.trim() }
            if (fileName.isBlank() || body.isBlank()) return null

            val sensitive = SECRET_REGEX.containsMatchIn(body) ||
                UNGUARDED_SQL_REGEX.containsMatchIn(body) ||
                DELETE_ALL_SQL_REGEX.containsMatchIn(body)
            return ChatFileCreationRequest(
                fileName = fileName,
                content = body,
                isSensitiveContent = sensitive
            )
        }

        fun detectLanguage(fileName: String?, code: String): String {
            val ext = fileName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()
            return when (ext) {
                "kt", "kts" -> "Kotlin"
                "java" -> "Java"
                "py" -> "Python"
                "js", "mjs", "cjs" -> "JavaScript"
                "ts", "tsx" -> "TypeScript"
                "html", "htm" -> "HTML"
                "css", "scss" -> "CSS"
                "json" -> "JSON"
                "sql" -> "SQL"
                else -> inferLanguageFromContent(code)
            }
        }

        private fun inferLanguageFromContent(code: String): String {
            val t = code.trim()
            return when {
                t.startsWith("{") || t.startsWith("[") -> "JSON"
                t.contains("fun ") && (t.contains("val ") || t.contains("var ") || t.contains("package ")) -> "Kotlin"
                t.contains("public class ") || t.contains("System.out.println") -> "Java"
                t.contains("def ") && t.contains(":") -> "Python"
                t.contains("interface ") && t.contains(": string") -> "TypeScript"
                t.contains("function ") || t.contains("const ") || t.contains("console.log") -> "JavaScript"
                t.contains("<html") || t.contains("<!DOCTYPE") || t.contains("<div") -> "HTML"
                t.contains("{") && t.contains("color:") || t.contains("display:") -> "CSS"
                Regex("(?i)\\b(SELECT|INSERT|UPDATE|CREATE\\s+TABLE)\\b").containsMatchIn(t) -> "SQL"
                else -> "Texto"
            }
        }

        fun analyzeCode(code: String, fileName: String? = null, explicitLanguage: String? = null): CodeAnalysisResult {
            val language = explicitLanguage?.takeIf { it.isNotBlank() } ?: detectLanguage(fileName, code)
            val lines = if (code.isEmpty()) emptyList() else code.lines()
            val issues = mutableListOf<CodeAnalysisIssue>()

            if (code.isBlank()) {
                return CodeAnalysisResult(
                    language = language,
                    lineCount = 0,
                    charCount = 0,
                    isValid = false,
                    summary = "Nenhum código informado para análise.",
                    issues = listOf(CodeAnalysisIssue(1, "ALERTA", "O conteúdo está vazio."))
                )
            }

            // Real JSON parser check
            if (language == "JSON") {
                try {
                    val trimmed = code.trim()
                    if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
                } catch (e: Exception) {
                    issues.add(
                        CodeAnalysisIssue(
                            line = 1,
                            severity = "ERRO",
                            message = "JSON inválido: ${e.message ?: "erro de sintaxe"}"
                        )
                    )
                }
            }

            // Balanced delimiter check for brace/paren/bracket languages
            if (language in setOf("Kotlin", "Java", "JavaScript", "TypeScript", "CSS", "Python", "SQL")) {
                checkBalancedDelimiters(code, issues)
            }

            // HTML tag balance check (lightweight)
            if (language == "HTML") {
                val opens = Regex("<(div|section|main|header|footer|ul|ol|p|form|table)\\b", RegexOption.IGNORE_CASE).findAll(code).count()
                val closes = Regex("</(div|section|main|header|footer|ul|ol|p|form|table)>", RegexOption.IGNORE_CASE).findAll(code).count()
                if (opens != closes) {
                    issues.add(
                        CodeAnalysisIssue(1, "ALERTA", "Contagem de tags HTML abertas ($opens) e fechadas ($closes) difere.")
                    )
                }
            }

            // Line-by-line security & hygiene scan
            lines.forEachIndexed { idx, line ->
                val lineNum = idx + 1
                if (SECRET_REGEX.containsMatchIn(line)) {
                    issues.add(CodeAnalysisIssue(lineNum, "ERRO", "Possível chave/token secreto fixo no código."))
                }
                if (language == "SQL") {
                    if (UNGUARDED_SQL_REGEX.containsMatchIn(line)) {
                        issues.add(CodeAnalysisIssue(lineNum, "ALERTA", "Comando SQL destrutivo detectado; confirme backup antes de executar."))
                    }
                    if (DELETE_ALL_SQL_REGEX.containsMatchIn(line)) {
                        issues.add(CodeAnalysisIssue(lineNum, "ALERTA", "DELETE sem cláusula WHERE detectado."))
                    }
                }
                if (line.contains("TODO") || line.contains("FIXME")) {
                    issues.add(CodeAnalysisIssue(lineNum, "INFO", "Pendência marcada no código (TODO/FIXME)."))
                }
            }

            val errors = issues.count { it.severity == "ERRO" }
            val warnings = issues.count { it.severity == "ALERTA" }
            val isValid = errors == 0
            val summary = when {
                errors > 0 -> "$language: $errors erro(s) e $warnings alerta(s) encontrados."
                warnings > 0 -> "$language: estrutura íntegra com $warnings alerta(s)."
                else -> "$language: nenhum erro estrutural ou segredo detectado (${lines.size} linhas)."
            }
            return CodeAnalysisResult(
                language = language,
                lineCount = lines.size,
                charCount = code.length,
                isValid = isValid,
                summary = summary,
                issues = issues
            )
        }

        private fun checkBalancedDelimiters(code: String, issues: MutableList<CodeAnalysisIssue>) {
            val stack = ArrayDeque<Pair<Char, Int>>()
            var line = 1
            var inSingle = false
            var inDouble = false
            var escaped = false

            for (ch in code) {
                if (ch == '\n') line++
                if (escaped) {
                    escaped = false
                    continue
                }
                if (ch == '\\' && (inSingle || inDouble)) {
                    escaped = true
                    continue
                }
                if (ch == '"' && !inSingle) {
                    inDouble = !inDouble
                    continue
                }
                if (ch == '\'' && !inDouble) {
                    inSingle = !inSingle
                    continue
                }
                if (inSingle || inDouble) continue

                when (ch) {
                    '{', '(', '[' -> stack.addLast(ch to line)
                    '}', ')', ']' -> {
                        val expected = when (ch) {
                            '}' -> '{'
                            ')' -> '('
                            else -> '['
                        }
                        if (stack.isEmpty() || stack.last().first != expected) {
                            issues.add(CodeAnalysisIssue(line, "ERRO", "Delimitador '$ch' sem abertura correspondente."))
                        } else {
                            stack.removeLast()
                        }
                    }
                }
            }
            if (stack.isNotEmpty()) {
                val (unclosed, openLine) = stack.last()
                issues.add(CodeAnalysisIssue(openLine, "ERRO", "Delimitador '$unclosed' aberto sem fechamento."))
            }
        }
    }
}
