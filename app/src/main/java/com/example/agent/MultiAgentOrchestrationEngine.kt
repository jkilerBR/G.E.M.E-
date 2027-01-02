package com.example.agent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

enum class MultiAgentAutonomyMode(val label: String, val description: String) {
    MANUAL("Manual", "Somente planeja; nenhuma escrita ou busca ocorre sem autorização."),
    SUPERVISED("Supervisionado", "Executa leituras locais e pede aprovação para ações sensíveis."),
    ASSISTED("Assistido", "Executa fluxo completo dentro do sandbox com reversão disponível.")
}

data class AgentDescriptor(
    val id: String,
    val role: AgentRole,
    val assignedTools: List<String>,
    val permissionsLabel: String,
    val status: String = "Inativo",
    val lastTaskSummary: String? = null,
    val lastError: String? = null
)

data class MultiAgentRunState(
    val isRunning: Boolean = false,
    val activeRole: AgentRole? = null,
    val objective: String = "",
    val mode: MultiAgentAutonomyMode = MultiAgentAutonomyMode.SUPERVISED,
    val agents: List<AgentDescriptor> = defaultDescriptors(),
    val lastReport: AgentRunReport? = null,
    val wasCancelled: Boolean = false
) {
    companion object {
        fun defaultDescriptors(): List<AgentDescriptor> = listOf(
            AgentDescriptor("agent_planner", AgentRole.PLANNER, listOf("get_device_status"), "Leitura local"),
            AgentDescriptor("agent_coding", AgentRole.CODER, listOf("list_files", "read_file", "write_file", "edit_file", "analyze_code", "create_project"), "Sandbox supervisionado"),
            AgentDescriptor("agent_research", AgentRole.RESEARCHER, listOf("web_search", "read_webpage"), "Rede HTTPS (quando autorizado)"),
            AgentDescriptor("agent_memory", AgentRole.MEMORY, listOf("search_memory", "save_memory"), "SQLite local (HCMS/EMS)"),
            AgentDescriptor("agent_reviewer", AgentRole.REVIEWER, listOf("run_tests", "analyze_code"), "Verificação local"),
            AgentDescriptor("agent_voice", AgentRole.VOICE, emptyList(), "Microfone / TTS sob demanda"),
            AgentDescriptor("agent_system", AgentRole.SYSTEM, listOf("get_device_status"), "Diagnóstico de recursos")
        )
    }
}

/**
 * Multi-Agent Orchestration Engine (v4.0):
 * Coordinates the 7 specialized logical agents sequentially over a single shared
 * model/tool layer (no duplicate LLM instances), with explicit permissions,
 * cancellation, and real status tracking.
 */
class MultiAgentOrchestrationEngine(
    private val reasoningEngine: AgenticReasoningEngine,
    private val functionCalling: FunctionCallingEngine
) {
    private val cancelFlag = AtomicBoolean(false)

    private val _state = MutableStateFlow(MultiAgentRunState())
    val state: StateFlow<MultiAgentRunState> = _state.asStateFlow()

    fun setAutonomyMode(mode: MultiAgentAutonomyMode) {
        _state.value = _state.value.copy(mode = mode)
    }

    fun cancelCurrentRun() {
        cancelFlag.set(true)
    }

    suspend fun orchestrate(
        objective: String,
        projectId: Long = 1L,
        isOnline: Boolean = true,
        allowWebSearch: Boolean = false,
        mode: MultiAgentAutonomyMode = _state.value.mode
    ): AgentRunReport {
        cancelFlag.set(false)
        val allowWebNow = isOnline && allowWebSearch && mode != MultiAgentAutonomyMode.MANUAL
        val allowSensitive = mode == MultiAgentAutonomyMode.ASSISTED

        val rawPlan = reasoningEngine.planForObjective(
            objective = objective,
            defaultProjectId = projectId,
            allowWebSearch = allowWebNow
        )

        // Manual mode never executes side effects automatically — only plans and reports.
        if (mode == MultiAgentAutonomyMode.MANUAL) {
            val report = AgentRunReport(
                objective = objective,
                finalPhase = AgentPhase.BLOCKED_PERMISSION,
                steps = rawPlan.map { it.copy(status = "PLANNED", observation = "Modo manual: aguardando autorização para executar.") },
                toolResults = emptyList(),
                phaseTrace = listOf(AgentPhase.OBJECTIVE, AgentPhase.PLANNING, AgentPhase.BLOCKED_PERMISSION),
                citations = emptyList(),
                summary = "Plano gerado (${rawPlan.size} etapa(s)). Modo MANUAL ativo — nenhuma ferramenta executada sem sua aprovação.",
                elapsedMs = 0L,
                toolCallsUsed = 0,
                correctionsUsed = 0,
                agentsInvolved = rawPlan.map { it.role }.toSet() + AgentRole.PLANNER
            )
            _state.value = _state.value.copy(
                isRunning = false,
                activeRole = null,
                objective = objective,
                mode = mode,
                lastReport = report,
                wasCancelled = false
            )
            return report
        }

        _state.value = _state.value.copy(
            isRunning = true,
            activeRole = AgentRole.PLANNER,
            objective = objective,
            mode = mode,
            wasCancelled = false
        )

        val stepsToRun = mutableListOf<AgentPlanStep>()
        val toolResults = mutableListOf<AgentToolResult>()
        val citations = LinkedHashSet<String>()
        val agentsUsed = LinkedHashSet<AgentRole>().apply { add(AgentRole.PLANNER) }
        val executedOk = mutableSetOf<Int>()
        val phaseTrace = mutableListOf(AgentPhase.OBJECTIVE, AgentPhase.PLANNING)
        val startedNs = System.nanoTime()

        for (step in rawPlan.take(8)) {
            if (cancelFlag.get()) {
                phaseTrace.add(AgentPhase.FAILED)
                val cancelledReport = AgentRunReport(
                    objective = objective,
                    finalPhase = AgentPhase.FAILED,
                    steps = stepsToRun,
                    toolResults = toolResults,
                    phaseTrace = phaseTrace,
                    citations = citations.toList(),
                    summary = "Execução multiagente interrompida pelo usuário.",
                    elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L,
                    toolCallsUsed = toolResults.size,
                    correctionsUsed = 0,
                    agentsInvolved = agentsUsed
                )
                updateAgentsIdle(cancelledReport, cancelled = true)
                return cancelledReport
            }

            if (step.dependsOnStep != null && step.dependsOnStep !in executedOk) {
                stepsToRun.add(step.copy(status = "SKIPPED", observation = "Dependência #${step.dependsOnStep} não concluída."))
                continue
            }

            agentsUsed.add(step.role)
            markAgentStatus(step.role, "Executando", step.description, error = null)
            _state.value = _state.value.copy(activeRole = step.role)
            phaseTrace.add(AgentPhase.EXECUTION)

            val res = functionCalling.execute(
                toolName = step.toolName,
                args = step.args,
                allowWebSearch = allowWebNow,
                allowSensitiveWrites = allowSensitive
            )
            toolResults.add(res)
            val citArr = res.data.optJSONArray("citations")
            if (citArr != null) {
                for (i in 0 until citArr.length()) {
                    citArr.optString(i).takeIf { it.isNotBlank() }?.let { citations.add(it) }
                }
            }

            if (res.succeeded) {
                executedOk.add(step.index)
                stepsToRun.add(step.copy(status = "DONE", observation = res.summary))
                markAgentStatus(step.role, "Concluído", res.summary, error = null)
            } else {
                stepsToRun.add(step.copy(status = if (res.requiresAuthorization) "BLOCKED" else "FAILED", observation = res.summary))
                markAgentStatus(step.role, if (res.requiresAuthorization) "Aguardando" else "Falha", res.summary, error = res.error)
            }
            phaseTrace.add(AgentPhase.OBSERVATION)
        }

        agentsUsed.add(AgentRole.REVIEWER)
        phaseTrace.add(AgentPhase.VERIFICATION)
        val finalPhase = when {
            stepsToRun.any { it.status == "BLOCKED" } -> AgentPhase.BLOCKED_PERMISSION
            executedOk.isEmpty() && stepsToRun.isNotEmpty() -> AgentPhase.FAILED
            else -> AgentPhase.RESULT
        }
        phaseTrace.add(finalPhase)

        val doneCount = stepsToRun.count { it.status == "DONE" }
        val report = AgentRunReport(
            objective = objective,
            finalPhase = finalPhase,
            steps = stepsToRun,
            toolResults = toolResults,
            phaseTrace = phaseTrace,
            citations = citations.toList(),
            summary = "Multiagente: $doneCount/${stepsToRun.size} etapa(s) concluída(s) (${agentsUsed.joinToString { it.label }}). " +
                (toolResults.lastOrNull()?.summary.orEmpty()),
            elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L,
            toolCallsUsed = toolResults.size,
            correctionsUsed = 0,
            agentsInvolved = agentsUsed
        )
        updateAgentsIdle(report, cancelled = false)
        return report
    }

    private fun markAgentStatus(role: AgentRole, status: String, summary: String?, error: String?) {
        val updated = _state.value.agents.map { desc ->
            if (desc.role == role) desc.copy(status = status, lastTaskSummary = summary, lastError = error)
            else desc
        }
        _state.value = _state.value.copy(agents = updated)
    }

    private fun updateAgentsIdle(report: AgentRunReport, cancelled: Boolean) {
        _state.value = _state.value.copy(
            isRunning = false,
            activeRole = null,
            lastReport = report,
            wasCancelled = cancelled
        )
    }
}
