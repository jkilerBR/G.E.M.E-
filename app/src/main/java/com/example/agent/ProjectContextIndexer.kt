package com.example.agent

import java.io.File

data class ProjectSearchHit(
    val fileName: String,
    val lineNumber: Int,
    val lineSnippet: String
)

data class ToolchainCapabilityReport(
    val staticAnalyzerAvailable: Boolean = true,
    val jsonValidatorAvailable: Boolean = true,
    val secretScannerAvailable: Boolean = true,
    val kotlinCompilerAvailable: Boolean = false,
    val gradleAvailable: Boolean = false,
    val note: String = "Análise estática, validação JSON, delimitadores e scanner de segredos operam localmente no sandbox. Compilação Kotlin/Gradle completa requer ambiente desktop ou nuvem."
)

data class ProjectIndexSummary(
    val projectId: Long,
    val files: List<String>,
    val languageCounts: Map<String, Int>,
    val totalLines: Int,
    val detectedDependencies: List<String>,
    val toolchain: ToolchainCapabilityReport
)

/**
 * Indexes an isolated project sandbox: directory tree, languages, dependency hints,
 * full-text search across files, and honest execution toolchain detection.
 */
class ProjectContextIndexer(
    private val codingAgent: CodingAgentEngine
) {
    fun indexProject(projectId: Long): ProjectIndexSummary {
        val files = codingAgent.listFiles(projectId)
        val langCounts = LinkedHashMap<String, Int>()
        val deps = LinkedHashSet<String>()
        var totalLines = 0

        for (fileName in files) {
            val content = codingAgent.readFile(projectId, fileName).getOrNull() ?: continue
            val analysis = com.example.cognitive.AiDevelopmentEngine.analyzeCode(content, fileName = fileName)
            langCounts[analysis.language] = (langCounts[analysis.language] ?: 0) + 1
            totalLines += analysis.lineCount

            if (fileName.endsWith(".gradle.kts") || fileName.endsWith(".gradle")) {
                Regex("implementation\\(([^)]+)\\)").findAll(content).forEach { m ->
                    deps.add(m.groupValues[1].trim(' ', '"', '\''))
                }
            } else if (fileName.equals("package.json", ignoreCase = true)) {
                Regex("\"([@a-zA-Z0-9_/-]+)\"\\s*:\\s*\"[^\"]+\"").findAll(content).take(12).forEach { m ->
                    val key = m.groupValues[1]
                    if (key !in setOf("name", "version", "description", "main", "license")) deps.add(key)
                }
            }
        }

        return ProjectIndexSummary(
            projectId = projectId,
            files = files,
            languageCounts = langCounts,
            totalLines = totalLines,
            detectedDependencies = deps.toList(),
            toolchain = detectToolchain()
        )
    }

    fun searchInProject(projectId: Long, query: String): List<ProjectSearchHit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val hits = mutableListOf<ProjectSearchHit>()
        for (fileName in codingAgent.listFiles(projectId)) {
            val content = codingAgent.readFile(projectId, fileName).getOrNull() ?: continue
            content.lines().forEachIndexed { idx, line ->
                if (line.contains(q, ignoreCase = true)) {
                    hits.add(
                        ProjectSearchHit(
                            fileName = fileName,
                            lineNumber = idx + 1,
                            lineSnippet = line.trim().take(160)
                        )
                    )
                }
            }
        }
        return hits
    }

    fun detectToolchain(): ToolchainCapabilityReport {
        val hasKotlinc = File("/usr/bin/kotlinc").exists()
        val hasGradle = File("/usr/bin/gradle").exists()
        return ToolchainCapabilityReport(
            staticAnalyzerAvailable = true,
            jsonValidatorAvailable = true,
            secretScannerAvailable = true,
            kotlinCompilerAvailable = hasKotlinc,
            gradleAvailable = hasGradle
        )
    }
}
