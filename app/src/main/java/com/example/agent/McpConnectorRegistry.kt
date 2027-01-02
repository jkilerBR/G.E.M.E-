package com.example.agent

import java.net.URL

enum class McpConnectorStatus(val label: String) {
    DISCONNECTED("Desconectado"),
    REGISTERED("Registrado (aguardando servidor real)"),
    BLOCKED("Bloqueado por segurança")
}

data class McpToolDescriptor(
    val name: String,
    val description: String,
    val requiredParams: List<String> = emptyList(),
    val permission: ToolPermission = ToolPermission.NETWORK_READ
)

data class McpConnectorSpec(
    val id: String,
    val name: String,
    val endpointUrl: String,
    val description: String,
    val declaredTools: List<McpToolDescriptor> = emptyList()
)

data class McpConnectorRecord(
    val spec: McpConnectorSpec,
    val status: McpConnectorStatus,
    val userAuthorized: Boolean,
    val lastMessage: String
)

sealed interface McpValidationResult {
    data class Valid(val connectorId: String, val toolName: String) : McpValidationResult
    data class Denied(val reason: String) : McpValidationResult
}

/**
 * Extensible MCP Connector Registry (ASSISTENTE AI 4.1).
 *
 * Enforces explicit user authorization, strict HTTPS, and SSRF protection (blocks
 * localhost/private/link-local hosts via WebResearchEngine.isBlockedLocalHost).
 * Honest scope: registers, discovers declared tool schemas, validates calls, and disconnects.
 * Does NOT silently connect to unknown servers or fabricate remote RPC execution results.
 */
class McpConnectorRegistry {
    private val connectors = LinkedHashMap<String, McpConnectorRecord>()

    @Synchronized
    fun registerConnector(spec: McpConnectorSpec, userAuthorized: Boolean): Result<McpConnectorRecord> {
        val id = spec.id.trim()
        if (id.isEmpty() || spec.name.isBlank()) {
            return Result.failure(IllegalArgumentException("ID e nome do conector MCP são obrigatórios."))
        }
        if (!userAuthorized) {
            val blocked = McpConnectorRecord(
                spec = spec,
                status = McpConnectorStatus.BLOCKED,
                userAuthorized = false,
                lastMessage = "Conexão MCP recusada: exige autorização explícita do usuário."
            )
            connectors[id] = blocked
            return Result.failure(SecurityException(blocked.lastMessage))
        }

        val parsed = runCatching { URL(spec.endpointUrl.trim()) }.getOrElse {
            return Result.failure(IllegalArgumentException("URL de endpoint MCP inválida."))
        }
        if (!parsed.protocol.equals("https", ignoreCase = true)) {
            return Result.failure(SecurityException("Conectores MCP exigem HTTPS."))
        }
        val host = parsed.host.orEmpty()
        if (host.isBlank() || WebResearchEngine.isBlockedLocalHost(host, failClosedOnDnsError = false)) {
            return Result.failure(SecurityException("Endpoint MCP bloqueado por proteção SSRF ($host)."))
        }

        val record = McpConnectorRecord(
            spec = spec.copy(id = id, endpointUrl = spec.endpointUrl.trim()),
            status = McpConnectorStatus.REGISTERED,
            userAuthorized = true,
            lastMessage = "Registrado com ${spec.declaredTools.size} ferramenta(s) declarada(s). Execução remota requer servidor MCP HTTPS ativo."
        )
        connectors[id] = record
        return Result.success(record)
    }

    @Synchronized
    fun discoverTools(connectorId: String): List<McpToolDescriptor> {
        val record = connectors[connectorId] ?: return emptyList()
        if (!record.userAuthorized || record.status != McpConnectorStatus.REGISTERED) return emptyList()
        return record.spec.declaredTools
    }

    @Synchronized
    fun validateToolCall(
        connectorId: String,
        toolName: String,
        args: Map<String, String>
    ): McpValidationResult {
        val record = connectors[connectorId]
            ?: return McpValidationResult.Denied("Conector MCP '$connectorId' não registrado.")
        if (!record.userAuthorized || record.status != McpConnectorStatus.REGISTERED) {
            return McpValidationResult.Denied("Conector MCP '$connectorId' está ${record.status.label.lowercase()}.")
        }
        val tool = record.spec.declaredTools.find { it.name == toolName }
            ?: return McpValidationResult.Denied("Ferramenta '$toolName' não declarada pelo conector '$connectorId'.")
        val missing = tool.requiredParams.filter { args[it].isNullOrBlank() }
        if (missing.isNotEmpty()) {
            return McpValidationResult.Denied("Parâmetros obrigatórios ausentes para '$toolName': ${missing.joinToString()}.")
        }
        return McpValidationResult.Valid(connectorId, toolName)
    }

    @Synchronized
    fun disconnect(connectorId: String): Boolean {
        val current = connectors[connectorId] ?: return false
        connectors[connectorId] = current.copy(
            status = McpConnectorStatus.DISCONNECTED,
            userAuthorized = false,
            lastMessage = "Desconectado pelo usuário."
        )
        return true
    }

    @Synchronized
    fun listConnectors(): List<McpConnectorRecord> = connectors.values.toList()
}
