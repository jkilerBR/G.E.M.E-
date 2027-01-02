package com.example.agent

import com.example.ai.LiveWebSearchClient
import com.example.cognitive.AiDevelopmentEngine
import com.example.cognitive.CognitiveMemoryEngine
import com.example.cognitive.OfflineIntelligenceEngine
import com.example.data.AppDatabase
import com.example.data.AssistantProjectEntity
import com.example.data.MemoryCompression
import com.example.data.MemoryEntryEntity
import com.example.model.MemoryConfidence
import com.example.model.MemoryLayer
import com.example.model.MemoryType
import com.example.skills.GemeSkillsEngine
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import org.json.JSONArray
import org.json.JSONObject

/**
 * Function Calling Engine registering and executing the 13 real tools:
 * read_file, write_file, edit_file, list_files, search_files, search_memory, save_memory,
 * web_search, read_webpage, analyze_code, create_project, run_tests, get_device_status.
 *
 * Never fabricates execution results; enforces permission checks on sensitive/network actions.
 */
class FunctionCallingEngine(
    private val db: AppDatabase,
    private val codingAgent: CodingAgentEngine,
    private val ragEngine: LocalRagEngine,
    private val cognitiveMemory: CognitiveMemoryEngine,
    private val webSearchClient: LiveWebSearchClient,
    private val webResearch: WebResearchEngine,
    private val skillsEngine: GemeSkillsEngine,
    private val offlineEngine: OfflineIntelligenceEngine
) {
    val toolSpecs: List<AgentToolSpec> = listOf(
        AgentToolSpec(
            name = TOOL_READ_FILE,
            description = "Lê um arquivo existente dentro do sandbox isolado de um projeto.",
            parameters = mapOf("project_id" to "ID numérico do projeto (padrão 1)", "file_name" to "Nome do arquivo"),
            requiredParams = listOf("file_name"),
            permission = ToolPermission.SAFE_LOCAL
        ),
        AgentToolSpec(
            name = TOOL_WRITE_FILE,
            description = "Cria ou sobrescreve um arquivo no sandbox do projeto, salvando backup da versão anterior.",
            parameters = mapOf("project_id" to "ID do projeto", "file_name" to "Nome do arquivo", "content" to "Conteúdo completo"),
            requiredParams = listOf("file_name", "content"),
            permission = ToolPermission.FILE_WRITE
        ),
        AgentToolSpec(
            name = TOOL_EDIT_FILE,
            description = "Edita um arquivo existente substituindo um trecho exato e gerando diff unificado reversível.",
            parameters = mapOf("project_id" to "ID do projeto", "file_name" to "Nome do arquivo", "find" to "Trecho atual", "replace" to "Novo trecho"),
            requiredParams = listOf("file_name", "find", "replace"),
            permission = ToolPermission.FILE_WRITE
        ),
        AgentToolSpec(
            name = TOOL_LIST_FILES,
            description = "Lista os arquivos presentes no sandbox isolado de um projeto.",
            parameters = mapOf("project_id" to "ID do projeto (padrão 1)"),
            requiredParams = emptyList(),
            permission = ToolPermission.SAFE_LOCAL
        ),
        AgentToolSpec(
            name = TOOL_SEARCH_FILES,
            description = "Busca texto/código em todos os arquivos do sandbox isolado de um projeto.",
            parameters = mapOf("project_id" to "ID do projeto (padrão 1)", "query" to "Trecho ou termo a procurar"),
            requiredParams = listOf("query"),
            permission = ToolPermission.SAFE_LOCAL
        ),
        AgentToolSpec(
            name = TOOL_SEARCH_MEMORY,
            description = "Pesquisa memórias persistentes, projetos, histórico e conhecimento salvo usando RAG local.",
            parameters = mapOf("query" to "Consulta ou palavra-chave"),
            requiredParams = listOf("query"),
            permission = ToolPermission.SAFE_LOCAL
        ),
        AgentToolSpec(
            name = TOOL_SAVE_MEMORY,
            description = "Grava uma memória consolidada persistente no banco local SQLite.",
            parameters = mapOf("title" to "Título curto", "content" to "Conteúdo factual", "type" to "CONTEXTUAL|PROJECT|ADAPTIVE|SEMANTIC"),
            requiredParams = listOf("title", "content"),
            permission = ToolPermission.FILE_WRITE
        ),
        AgentToolSpec(
            name = TOOL_WEB_SEARCH,
            description = "Executa pesquisa online real (notícias, fatos recentes, documentação pública).",
            parameters = mapOf("query" to "Termo de pesquisa"),
            requiredParams = listOf("query"),
            permission = ToolPermission.NETWORK_READ
        ),
        AgentToolSpec(
            name = TOOL_READ_WEBPAGE,
            description = "Lê o texto público de uma página HTTPS (com proteção SSRF).",
            parameters = mapOf("url" to "URL pública https://"),
            requiredParams = listOf("url"),
            permission = ToolPermission.NETWORK_READ
        ),
        AgentToolSpec(
            name = TOOL_ANALYZE_CODE,
            description = "Analisa sintaxe, delimitadores, JSON e segurança de um código ou arquivo do projeto.",
            parameters = mapOf("project_id" to "ID do projeto", "file_name" to "Arquivo opcional", "code" to "Código opcional"),
            requiredParams = emptyList(),
            permission = ToolPermission.SAFE_LOCAL
        ),
        AgentToolSpec(
            name = TOOL_CREATE_PROJECT,
            description = "Cria um novo projeto persistente com sandbox isolado.",
            parameters = mapOf("name" to "Nome do projeto", "language" to "Linguagem principal", "description" to "Descrição"),
            requiredParams = listOf("name"),
            permission = ToolPermission.FILE_WRITE
        ),
        AgentToolSpec(
            name = TOOL_RUN_TESTS,
            description = "Executa a suíte local de verificação sintática, JSON, delimitadores, segredos e asserções no sandbox.",
            parameters = mapOf("project_id" to "ID do projeto", "file_name" to "Arquivo opcional", "expect_contains" to "Trecho esperado opcional"),
            requiredParams = emptyList(),
            permission = ToolPermission.SAFE_LOCAL
        ),
        AgentToolSpec(
            name = TOOL_GET_DEVICE_STATUS,
            description = "Consulta bateria, hora, data, RAM livre, armazenamento, ABI e estado térmico real do dispositivo.",
            parameters = emptyMap(),
            requiredParams = emptyList(),
            permission = ToolPermission.SAFE_LOCAL
        )
    )

    suspend fun execute(
        toolName: String,
        args: Map<String, String>,
        allowWebSearch: Boolean = false,
        allowSensitiveWrites: Boolean = false
    ): AgentToolResult {
        val startedNs = System.nanoTime()
        val spec = toolSpecs.find { it.name == toolName }
            ?: return AgentToolResult(
                toolName = toolName,
                succeeded = false,
                summary = "Ferramenta desconhecida: $toolName",
                error = "Tool '$toolName' não está registrada.",
                durationMs = elapsedMs(startedNs)
            )

        if (spec.permission == ToolPermission.NETWORK_READ && !allowWebSearch) {
            return AgentToolResult(
                toolName = toolName,
                succeeded = false,
                requiresAuthorization = true,
                summary = "Ferramenta de rede bloqueada: pesquisa automática na web está desativada nas preferências de privacidade.",
                error = "allowAutoWebSearch=false",
                durationMs = elapsedMs(startedNs)
            )
        }

        val missing = spec.requiredParams.filter { args[it].isNullOrBlank() }
        if (missing.isNotEmpty()) {
            return AgentToolResult(
                toolName = toolName,
                succeeded = false,
                summary = "Parâmetros obrigatórios ausentes para $toolName: ${missing.joinToString()}",
                error = "missing_params:${missing.joinToString()}",
                durationMs = elapsedMs(startedNs)
            )
        }

        return try {
            when (toolName) {
                TOOL_READ_FILE -> handleReadFile(args, startedNs)
                TOOL_WRITE_FILE -> handleWriteFile(args, allowSensitiveWrites, startedNs)
                TOOL_EDIT_FILE -> handleEditFile(args, allowSensitiveWrites, startedNs)
                TOOL_LIST_FILES -> handleListFiles(args, startedNs)
                TOOL_SEARCH_FILES -> handleSearchFiles(args, startedNs)
                TOOL_SEARCH_MEMORY -> handleSearchMemory(args, startedNs)
                TOOL_SAVE_MEMORY -> handleSaveMemory(args, allowSensitiveWrites, startedNs)
                TOOL_WEB_SEARCH -> handleWebSearch(args, startedNs)
                TOOL_READ_WEBPAGE -> handleReadWebpage(args, startedNs)
                TOOL_ANALYZE_CODE -> handleAnalyzeCode(args, startedNs)
                TOOL_CREATE_PROJECT -> handleCreateProject(args, allowSensitiveWrites, startedNs)
                TOOL_RUN_TESTS -> handleRunTests(args, startedNs)
                TOOL_GET_DEVICE_STATUS -> handleDeviceStatus(startedNs)
                else -> AgentToolResult(toolName, false, "Não implementada.", error = "unimplemented", durationMs = elapsedMs(startedNs))
            }
        } catch (e: Exception) {
            AgentToolResult(
                toolName = toolName,
                succeeded = false,
                summary = "Erro ao executar $toolName: ${e.localizedMessage ?: "falha interna"}",
                error = e.localizedMessage ?: e.javaClass.simpleName,
                durationMs = elapsedMs(startedNs)
            )
        }
    }

    private suspend fun resolveProjectId(args: Map<String, String>): Long {
        val explicit = args["project_id"]?.toLongOrNull()
        if (explicit != null && explicit > 0L) return explicit
        val projects = runCatching { db.assistantProjectDao().getAllOnce() }.getOrDefault(emptyList())
        return projects.firstOrNull()?.id ?: 1L
    }

    private suspend fun handleReadFile(args: Map<String, String>, startedNs: Long): AgentToolResult {
        val projectId = resolveProjectId(args)
        val fileName = args["file_name"].orEmpty()
        val res = codingAgent.readFile(projectId, fileName)
        return res.fold(
            onSuccess = { content ->
                AgentToolResult(
                    toolName = TOOL_READ_FILE,
                    succeeded = true,
                    summary = "Arquivo '$fileName' lido (${content.length} caracteres, projeto #$projectId).",
                    data = JSONObject()
                        .put("project_id", projectId)
                        .put("file_name", fileName)
                        .put("content", content.take(8_000)),
                    durationMs = elapsedMs(startedNs)
                )
            },
            onFailure = { e ->
                AgentToolResult(
                    toolName = TOOL_READ_FILE,
                    succeeded = false,
                    summary = "Não foi possível ler '$fileName': ${e.localizedMessage}",
                    error = e.localizedMessage,
                    durationMs = elapsedMs(startedNs)
                )
            }
        )
    }

    private suspend fun handleWriteFile(
        args: Map<String, String>,
        allowSensitiveWrites: Boolean,
        startedNs: Long
    ): AgentToolResult {
        val projectId = resolveProjectId(args)
        val fileName = args["file_name"].orEmpty()
        val content = args["content"].orEmpty()
        if (!allowSensitiveWrites && codingAgent.isSensitiveContent(content)) {
            return AgentToolResult(
                toolName = TOOL_WRITE_FILE,
                succeeded = false,
                requiresAuthorization = true,
                summary = "Gravação bloqueada: '$fileName' contém segredo/SQL destrutivo e exige autorização explícita.",
                error = "sensitive_content_blocked",
                durationMs = elapsedMs(startedNs)
            )
        }
        val res = codingAgent.writeFileWithVersioning(projectId, fileName, content, allowSensitiveWrites)
        return res.fold(
            onSuccess = { patch ->
                AgentToolResult(
                    toolName = TOOL_WRITE_FILE,
                    succeeded = true,
                    summary = "Arquivo '${patch.fileName}' gravado e verificado no projeto #$projectId (${patch.afterContent.length} chars).",
                    data = JSONObject()
                        .put("project_id", projectId)
                        .put("file_name", patch.fileName)
                        .put("backup", patch.versionBackupName ?: JSONObject.NULL)
                        .put("diff", patch.unifiedDiff.take(2_500)),
                    durationMs = elapsedMs(startedNs)
                )
            },
            onFailure = { e ->
                AgentToolResult(
                    toolName = TOOL_WRITE_FILE,
                    succeeded = false,
                    summary = "Falha ao gravar '$fileName': ${e.localizedMessage}",
                    error = e.localizedMessage,
                    durationMs = elapsedMs(startedNs)
                )
            }
        )
    }

    private suspend fun handleEditFile(
        args: Map<String, String>,
        allowSensitiveWrites: Boolean,
        startedNs: Long
    ): AgentToolResult {
        val projectId = resolveProjectId(args)
        val fileName = args["file_name"].orEmpty()
        val find = args["find"].orEmpty()
        val replace = args["replace"].orEmpty()
        if (!allowSensitiveWrites && codingAgent.isSensitiveContent(replace)) {
            return AgentToolResult(
                toolName = TOOL_EDIT_FILE,
                succeeded = false,
                requiresAuthorization = true,
                summary = "Edição bloqueada: novo conteúdo sensível exige autorização explícita.",
                error = "sensitive_content_blocked",
                durationMs = elapsedMs(startedNs)
            )
        }
        val res = codingAgent.editFile(projectId, fileName, find, replace, allowSensitiveWrites)
        return res.fold(
            onSuccess = { patch ->
                AgentToolResult(
                    toolName = TOOL_EDIT_FILE,
                    succeeded = true,
                    summary = "Arquivo '${patch.fileName}' editado com backup '${patch.versionBackupName ?: "novo"}'.",
                    data = JSONObject()
                        .put("project_id", projectId)
                        .put("file_name", patch.fileName)
                        .put("backup", patch.versionBackupName ?: JSONObject.NULL)
                        .put("diff", patch.unifiedDiff.take(2_500)),
                    durationMs = elapsedMs(startedNs)
                )
            },
            onFailure = { e ->
                AgentToolResult(
                    toolName = TOOL_EDIT_FILE,
                    succeeded = false,
                    summary = "Falha ao editar '$fileName': ${e.localizedMessage}",
                    error = e.localizedMessage,
                    durationMs = elapsedMs(startedNs)
                )
            }
        )
    }

    private suspend fun handleListFiles(args: Map<String, String>, startedNs: Long): AgentToolResult {
        val projectId = resolveProjectId(args)
        val files = codingAgent.listFiles(projectId)
        return AgentToolResult(
            toolName = TOOL_LIST_FILES,
            succeeded = true,
            summary = if (files.isEmpty()) "Sandbox do projeto #$projectId vazio." else "${files.size} arquivo(s) no projeto #$projectId: ${files.joinToString()}",
            data = JSONObject()
                .put("project_id", projectId)
                .put("files", JSONArray(files)),
            durationMs = elapsedMs(startedNs)
        )
    }

    private suspend fun handleSearchFiles(args: Map<String, String>, startedNs: Long): AgentToolResult {
        val projectId = resolveProjectId(args)
        val query = args["query"].orEmpty().trim()
        if (query.isEmpty()) {
            return AgentToolResult(
                toolName = TOOL_SEARCH_FILES,
                succeeded = false,
                summary = "Consulta de busca vazia.",
                error = "empty_query",
                durationMs = elapsedMs(startedNs)
            )
        }
        val hits = ProjectContextIndexer(codingAgent).searchInProject(projectId, query)
        val hitsArr = JSONArray()
        hits.take(50).forEach { h ->
            hitsArr.put(
                JSONObject()
                    .put("file", h.fileName)
                    .put("line", h.lineNumber)
                    .put("snippet", h.lineSnippet)
            )
        }
        return AgentToolResult(
            toolName = TOOL_SEARCH_FILES,
            succeeded = true,
            summary = "${hits.size} ocorrência(s) encontrada(s) para '$query' no projeto #$projectId.",
            data = JSONObject()
                .put("project_id", projectId)
                .put("query", query)
                .put("total_hits", hits.size)
                .put("hits", hitsArr),
            durationMs = elapsedMs(startedNs)
        )
    }

    private suspend fun handleSearchMemory(args: Map<String, String>, startedNs: Long): AgentToolResult {
        val query = args["query"].orEmpty()
        val packet = ragEngine.retrieveContext(query)
        val docsArr = JSONArray()
        packet.documents.forEach { d ->
            docsArr.put(
                JSONObject()
                    .put("ref_id", d.refId)
                    .put("source", d.sourceType)
                    .put("title", d.title)
                    .put("content", d.content)
                    .put("score", d.score)
            )
        }
        return AgentToolResult(
            toolName = TOOL_SEARCH_MEMORY,
            succeeded = true,
            summary = "${packet.documents.size} registro(s) relevante(s) encontrado(s) para '$query'.",
            data = JSONObject()
                .put("intent", packet.intentLabel)
                .put("citations", JSONArray(packet.citations))
                .put("documents", docsArr)
                .put("context", packet.formattedContext),
            durationMs = elapsedMs(startedNs)
        )
    }

    private suspend fun handleSaveMemory(
        args: Map<String, String>,
        allowSensitiveWrites: Boolean,
        startedNs: Long
    ): AgentToolResult {
        val title = args["title"].orEmpty().trim()
        val content = args["content"].orEmpty().trim()
        if (!allowSensitiveWrites && (codingAgent.isSensitiveContent(title) || codingAgent.isSensitiveContent(content))) {
            return AgentToolResult(
                toolName = TOOL_SAVE_MEMORY,
                succeeded = false,
                requiresAuthorization = true,
                summary = "Gravação de memória bloqueada: contém segredo ou SQL destrutivo e exige autorização explícita.",
                error = "sensitive_content_blocked",
                durationMs = elapsedMs(startedNs)
            )
        }
        val type = MemoryType.entries.find { it.name.equals(args["type"], ignoreCase = true) }
            ?: MemoryType.CONTEXTUAL
        val dedup = MemoryCompression.dedupKey(type.name, "$title|$content")
        val existing = db.memoryEntryDao().findByDedupKey(dedup)
        val now = System.currentTimeMillis()
        val savedId = if (existing != null) {
            db.memoryEntryDao().update(existing.copy(content = content, updatedAtMs = now))
            existing.id
        } else {
            db.memoryEntryDao().insert(
                MemoryEntryEntity(
                    type = type.name,
                    title = title,
                    content = content,
                    source = "Ferramenta save_memory",
                    layer = MemoryLayer.CONSOLIDATED.name,
                    confidence = MemoryConfidence.CONFIRMED.name,
                    importance = 4,
                    dedupKey = dedup,
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
        }
        return AgentToolResult(
            toolName = TOOL_SAVE_MEMORY,
            succeeded = savedId > 0L,
            summary = "Memória '$title' salva (id=#$savedId, tipo=${type.name}).",
            data = JSONObject().put("memory_id", savedId).put("title", title).put("type", type.name),
            durationMs = elapsedMs(startedNs)
        )
    }

    private suspend fun handleWebSearch(args: Map<String, String>, startedNs: Long): AgentToolResult {
        val query = args["query"].orEmpty()
        val report = webResearch.researchTopic(query, readTopPage = false)
        val arr = JSONArray()
        report.sources.forEach { s ->
            arr.put(
                JSONObject()
                    .put("title", s.title)
                    .put("domain", s.domain)
                    .put("url", s.url)
                    .put("excerpt", s.textExcerpt.take(300))
            )
        }
        return AgentToolResult(
            toolName = TOOL_WEB_SEARCH,
            succeeded = report.sources.isNotEmpty(),
            summary = report.summary,
            data = JSONObject()
                .put("consulted_at", report.consultedAtLabel)
                .put("sources", arr)
                .put("contradictions_count", report.contradictions.size),
            error = if (report.sources.isEmpty()) "Nenhum resultado retornado pela pesquisa." else null,
            durationMs = elapsedMs(startedNs)
        )
    }

    private suspend fun handleReadWebpage(args: Map<String, String>, startedNs: Long): AgentToolResult {
        val url = args["url"].orEmpty()
        val res = webResearch.readWebpage(url)
        return res.fold(
            onSuccess = { page ->
                AgentToolResult(
                    toolName = TOOL_READ_WEBPAGE,
                    succeeded = true,
                    summary = "Página '${page.title}' (${page.domain}) lida (${page.bytesDownloaded} B).",
                    data = JSONObject()
                        .put("url", page.url)
                        .put("domain", page.domain)
                        .put("title", page.title)
                        .put("excerpt", page.textExcerpt)
                        .put("bytes", page.bytesDownloaded)
                        .put("consulted_at", page.consultedAtLabel),
                    durationMs = elapsedMs(startedNs)
                )
            },
            onFailure = { e ->
                AgentToolResult(
                    toolName = TOOL_READ_WEBPAGE,
                    succeeded = false,
                    summary = "Falha ao ler página: ${e.localizedMessage}",
                    error = e.localizedMessage,
                    durationMs = elapsedMs(startedNs)
                )
            }
        )
    }

    private suspend fun handleAnalyzeCode(args: Map<String, String>, startedNs: Long): AgentToolResult {
        val inlineCode = args["code"]
        val fileName = args["file_name"]
        return if (!inlineCode.isNullOrBlank()) {
            val result = AiDevelopmentEngine.analyzeCode(inlineCode, fileName = fileName)
            AgentToolResult(
                toolName = TOOL_ANALYZE_CODE,
                succeeded = true,
                summary = result.summary,
                data = JSONObject()
                    .put("language", result.language)
                    .put("valid", result.isValid)
                    .put("lines", result.lineCount)
                    .put("issues_count", result.issues.size),
                durationMs = elapsedMs(startedNs)
            )
        } else {
            val projectId = resolveProjectId(args)
            val analysis = if (!fileName.isNullOrBlank()) {
                val content = codingAgent.readFile(projectId, fileName).getOrElse { e ->
                    return AgentToolResult(
                        toolName = TOOL_ANALYZE_CODE,
                        succeeded = false,
                        summary = "Arquivo não encontrado: ${e.localizedMessage}",
                        error = e.localizedMessage,
                        durationMs = elapsedMs(startedNs)
                    )
                }
                mapOf(fileName to AiDevelopmentEngine.analyzeCode(content, fileName = fileName))
            } else {
                codingAgent.analyzeProject(projectId)
            }
            val json = CodingAgentEngine.serializeAnalysisMap(analysis)
            AgentToolResult(
                toolName = TOOL_ANALYZE_CODE,
                succeeded = analysis.isNotEmpty(),
                summary = "Projeto #$projectId analisado: ${json.optInt("fileCount")} arquivo(s), ${json.optInt("totalErrors")} erro(s), ${json.optInt("totalWarnings")} alerta(s).",
                data = json,
                error = if (analysis.isEmpty()) "Sandbox vazio." else null,
                durationMs = elapsedMs(startedNs)
            )
        }
    }

    private suspend fun handleCreateProject(
        args: Map<String, String>,
        allowSensitiveWrites: Boolean,
        startedNs: Long
    ): AgentToolResult {
        val name = args["name"].orEmpty().trim()
        val language = args["language"]?.trim().takeUnless { it.isNullOrBlank() } ?: "Kotlin"
        val description = args["description"]?.trim().orEmpty()
        if (!allowSensitiveWrites && (codingAgent.isSensitiveContent(name) || codingAgent.isSensitiveContent(description))) {
            return AgentToolResult(
                toolName = TOOL_CREATE_PROJECT,
                succeeded = false,
                requiresAuthorization = true,
                summary = "Criação de projeto bloqueada: contém segredo ou SQL destrutivo e exige autorização explícita.",
                error = "sensitive_content_blocked",
                durationMs = elapsedMs(startedNs)
            )
        }
        val now = System.currentTimeMillis()
        val id = db.assistantProjectDao().insert(
            AssistantProjectEntity(
                name = name,
                primaryLanguage = language,
                description = description,
                status = "ATIVO",
                notes = "",
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        // Ensure isolated sandbox directory exists
        codingAgent.listFiles(id)
        return AgentToolResult(
            toolName = TOOL_CREATE_PROJECT,
            succeeded = id > 0L,
            summary = "Projeto '$name' criado (id=#$id, $language).",
            data = JSONObject().put("project_id", id).put("name", name).put("language", language),
            durationMs = elapsedMs(startedNs)
        )
    }

    private suspend fun handleRunTests(args: Map<String, String>, startedNs: Long): AgentToolResult {
        val projectId = resolveProjectId(args)
        val report = codingAgent.runSandboxTests(
            projectId = projectId,
            targetFileName = args["file_name"],
            requiredSubstring = args["expect_contains"]
        )
        val resultsArr = JSONArray()
        report.results.forEach { r ->
            resultsArr.put(
                JSONObject()
                    .put("file", r.fileName)
                    .put("check", r.checkName)
                    .put("passed", r.passed)
                    .put("detail", r.detail)
            )
        }
        return AgentToolResult(
            toolName = TOOL_RUN_TESTS,
            succeeded = report.allPassed,
            summary = report.summary,
            data = JSONObject()
                .put("project_id", projectId)
                .put("total", report.totalChecks)
                .put("passed", report.passedChecks)
                .put("failed", report.failedChecks)
                .put("results", resultsArr),
            error = if (report.allPassed) null else "${report.failedChecks} verificação(ões) falharam.",
            durationMs = elapsedMs(startedNs)
        )
    }

    private fun handleDeviceStatus(startedNs: Long): AgentToolResult {
        val tel = skillsEngine.readTelemetry()
        val dev = offlineEngine.profileDevice()
        return AgentToolResult(
            toolName = TOOL_GET_DEVICE_STATUS,
            succeeded = true,
            summary = "Hora ${tel.formattedTime}, bateria ${tel.batteryPercent}%, RAM livre ${OfflineIntelligenceEngine.formatMb(dev.availableRamMb)}, armazenamento livre ${OfflineIntelligenceEngine.formatMb(dev.freeStorageMb)}, ABI ${dev.abi}.",
            data = JSONObject()
                .put("time", tel.formattedTime)
                .put("date", tel.formattedDate)
                .put("battery_percent", tel.batteryPercent)
                .put("charging", tel.isCharging)
                .put("available_ram_mb", dev.availableRamMb)
                .put("total_ram_mb", dev.totalRamMb)
                .put("free_storage_mb", dev.freeStorageMb)
                .put("abi", dev.abi)
                .put("cpu_cores", dev.cpuCores)
                .put("thermal", dev.thermalStatusLabel)
                .put("local_llm_runtime", dev.runtimeEngineAvailable),
            durationMs = elapsedMs(startedNs)
        )
    }

    fun isRegisteredTool(name: String): Boolean = toolSpecs.any { it.name == name }

    fun buildGeminiFunctionDeclarations(): List<FunctionDeclaration> = listOf(
        FunctionDeclaration(
            name = TOOL_READ_FILE,
            description = "Lê um arquivo no sandbox do projeto.",
            parameters = mapOf("project_id" to Schema.string("ID do projeto"), "file_name" to Schema.string("Nome do arquivo"))
        ),
        FunctionDeclaration(
            name = TOOL_WRITE_FILE,
            description = "Cria ou sobrescreve um arquivo no sandbox com backup automático.",
            parameters = mapOf(
                "project_id" to Schema.string("ID do projeto"),
                "file_name" to Schema.string("Nome do arquivo"),
                "content" to Schema.string("Conteúdo completo")
            )
        ),
        FunctionDeclaration(
            name = TOOL_EDIT_FILE,
            description = "Substitui um trecho exato em um arquivo do sandbox gerando diff.",
            parameters = mapOf(
                "project_id" to Schema.string("ID do projeto"),
                "file_name" to Schema.string("Nome do arquivo"),
                "find" to Schema.string("Trecho original"),
                "replace" to Schema.string("Novo trecho")
            )
        ),
        FunctionDeclaration(
            name = TOOL_LIST_FILES,
            description = "Lista arquivos do sandbox do projeto.",
            parameters = mapOf("project_id" to Schema.string("ID do projeto"))
        ),
        FunctionDeclaration(
            name = TOOL_SEARCH_FILES,
            description = "Busca texto ou código dentro dos arquivos do sandbox do projeto.",
            parameters = mapOf(
                "project_id" to Schema.string("ID do projeto"),
                "query" to Schema.string("Trecho ou termo a procurar")
            )
        ),
        FunctionDeclaration(
            name = TOOL_SEARCH_MEMORY,
            description = "Busca memórias persistentes e projetos usando RAG local.",
            parameters = mapOf("query" to Schema.string("Termo de busca"))
        ),
        FunctionDeclaration(
            name = TOOL_SAVE_MEMORY,
            description = "Salva uma memória persistente no SQLite local.",
            parameters = mapOf(
                "title" to Schema.string("Título curto"),
                "content" to Schema.string("Conteúdo"),
                "type" to Schema.string("CONTEXTUAL, PROJECT, ADAPTIVE ou SEMANTIC")
            )
        ),
        FunctionDeclaration(
            name = TOOL_WEB_SEARCH,
            description = "Pesquisa informações reais na web.",
            parameters = mapOf("query" to Schema.string("Consulta"))
        ),
        FunctionDeclaration(
            name = TOOL_READ_WEBPAGE,
            description = "Lê conteúdo público de uma URL HTTPS.",
            parameters = mapOf("url" to Schema.string("URL pública https://"))
        ),
        FunctionDeclaration(
            name = TOOL_ANALYZE_CODE,
            description = "Analisa sintaxe, estrutura e segurança de código ou projeto.",
            parameters = mapOf(
                "project_id" to Schema.string("ID do projeto"),
                "file_name" to Schema.string("Nome do arquivo"),
                "code" to Schema.string("Trecho de código")
            )
        ),
        FunctionDeclaration(
            name = TOOL_CREATE_PROJECT,
            description = "Cria um novo projeto persistente com sandbox isolado.",
            parameters = mapOf(
                "name" to Schema.string("Nome do projeto"),
                "language" to Schema.string("Linguagem"),
                "description" to Schema.string("Descrição")
            )
        ),
        FunctionDeclaration(
            name = TOOL_RUN_TESTS,
            description = "Executa testes locais de sintaxe, estrutura, JSON e higiene de segredos no sandbox.",
            parameters = mapOf(
                "project_id" to Schema.string("ID do projeto"),
                "file_name" to Schema.string("Arquivo opcional"),
                "expect_contains" to Schema.string("Texto esperado opcional")
            )
        ),
        FunctionDeclaration(
            name = TOOL_GET_DEVICE_STATUS,
            description = "Consulta hora, bateria, RAM, armazenamento e status térmico do aparelho.",
            parameters = emptyMap()
        )
    )

    private fun elapsedMs(startedNs: Long): Long =
        ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)

    companion object {
        const val TOOL_READ_FILE = "read_file"
        const val TOOL_WRITE_FILE = "write_file"
        const val TOOL_EDIT_FILE = "edit_file"
        const val TOOL_LIST_FILES = "list_files"
        const val TOOL_SEARCH_FILES = "search_files"
        const val TOOL_SEARCH_MEMORY = "search_memory"
        const val TOOL_SAVE_MEMORY = "save_memory"
        const val TOOL_WEB_SEARCH = "web_search"
        const val TOOL_READ_WEBPAGE = "read_webpage"
        const val TOOL_ANALYZE_CODE = "analyze_code"
        const val TOOL_CREATE_PROJECT = "create_project"
        const val TOOL_RUN_TESTS = "run_tests"
        const val TOOL_GET_DEVICE_STATUS = "get_device_status"
    }
}
