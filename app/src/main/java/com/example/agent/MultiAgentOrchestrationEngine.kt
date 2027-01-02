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
    val lastEvaluation: SelfEvaluationReport? = null,
    val activeTaskId: Long? = null,
    val wasCancelled: Boolean = false
) {
    companion object {
        fun defaultDescriptors(): List<AgentDescriptor> = listOf(
            AgentDescriptor("agent_planner", AgentRole.PLANNER, listOf("get_device_status"), "Leitura local"),
            AgentDescriptor("agent_coding", AgentRole.CODER, listOf("list_files", "read_file", "search_files", "write_file", "edit_file", "analyze_code", "create_project"), "Sandbox supervisionado"),
            AgentDescriptor("agent_research", AgentRole.RESEARCHER, listOf("web_search", "read_webpage"), "Rede HTTPS (quando autorizado)"),
            AgentDescriptor("agent_memory", AgentRole.MEMORY, listOf("search_memory", "save_memory"), "SQLite local (HCMS/EMS)"),
            AgentDescriptor("agent_reviewer", AgentRole.REVIEWER, listOf("run_tests", "analyze_code"), "Verificação local"),
            AgentDescriptor("agent_voice", AgentRole.VOICE, emptyList(), "Microfone / TTS sob demanda"),
            AgentDescriptor("agent_system", AgentRole.SYSTEM, listOf("get_device_status"), "Diagnóstico de recursos")
        )
    }
}

/**
 * Multi-Agent Orchestration Engine (v4.2):
 * Coordinates the 7 specialized logical agents over a single shared model/tool layer,
 * reusing AgenticReasoningEngine bounded self-correction, PersistentTaskManager restart
 * persistence, and SelfEvaluationEngine evidence-based verification.
 */
class MultiAgentOrchestrationEngine(
    private val reasoningEngine: AgenticReasoningEngine,
    private val functionCalling: FunctionCallingEngine,
    private val persistentTaskManager: PersistentTaskManager? = null,
    private val selfEvaluator: SelfEvaluationEngine = SelfEvaluationEngine(),
    private val defaultCorrectionPlanner: (suspend (AgentPlanStep, AgentToolResult) -> AgentPlanStep?)? = null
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
        mode: MultiAgentAutonomyMode = _state.value.mode,
        limits: AgentExecutionLimits = AgentExecutionLimits(),
        correctionPlanner: (suspend (AgentPlanStep, AgentToolResult) -> AgentPlanStep?)? = defaultCorrectionPlanner ?: buildSafeCorrectionPlanner(projectId),
        resumeFromTaskId: Long? = null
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
            val evaluation = selfEvaluator.evaluate(report)
            _state.value = _state.value.copy(
                isRunning = false,
                activeRole = null,
                objective = objective,
                mode = mode,
                lastReport = report,
                lastEvaluation = evaluation,
                activeTaskId = null,
                wasCancelled = false
            )
            return report
        }

        val taskId = if (resumeFromTaskId != null && persistentTaskManager != null) {
            persistentTaskManager.resumeTask(resumeFromTaskId, authorizationGranted = true)?.taskId
        } else {
            persistentTaskManager?.createTask(
                objective = objective,
                planSteps = rawPlan.map { it.description },
                authorizationGranted = true
            )?.taskId
        }

        _state.value = _state.value.copy(
            isRunning = true,
            activeRole = AgentRole.PLANNER,
            objective = objective,
            mode = mode,
            activeTaskId = taskId,
            wasCancelled = false
        )

        val stepsQueue = rawPlan.take(limits.maxSteps).toMutableList()
        val stepsToRun = mutableListOf<AgentPlanStep>()
        val toolResults = mutableListOf<AgentToolResult>()
        val citations = LinkedHashSet<String>()
        val agentsUsed = LinkedHashSet<AgentRole>().apply { add(AgentRole.PLANNER) }
        val executedOk = mutableSetOf<Int>()
        val phaseTrace = mutableListOf(AgentPhase.OBJECTIVE, AgentPhase.PLANNING)
        val startedNs = System.nanoTime()
        var correctionsUsed = 0
        var toolCallsUsed = 0

        var idx = 0
        while (idx < stepsQueue.size) {
            val step = stepsQueue[idx]
            val elapsed = (System.nanoTime() - startedNs) / 1_000_000L
            if (cancelFlag.get() || elapsed > limits.maxWallTimeMs || toolCallsUsed >= limits.maxToolCalls) {
                val cancelled = cancelFlag.get()
                val reason = if (cancelled) {
                    "Execução multiagente interrompida pelo usuário."
                } else {
                    "Limite de execução atingido (tempo=${elapsed}ms, chamadas=$toolCallsUsed/${limits.maxToolCalls})."
                }
                phaseTrace.add(AgentPhase.FAILED)
                val stoppedReport = AgentRunReport(
                    objective = objective,
                    finalPhase = AgentPhase.FAILED,
                    steps = stepsToRun,
                    toolResults = toolResults,
                    phaseTrace = phaseTrace,
                    citations = citations.toList(),
                    summary = reason,
                    elapsedMs = elapsed,
                    toolCallsUsed = toolCallsUsed,
                    correctionsUsed = correctionsUsed,
                    agentsInvolved = agentsUsed
                )
                val eval = selfEvaluator.evaluate(stoppedReport)
                if (taskId != null && persistentTaskManager != null) {
                    if (cancelled) persistentTaskManager.cancelTask(taskId, reason)
                    else persistentTaskManager.failTask(taskId, reason)
                }
                updateAgentsIdle(stoppedReport, eval, cancelled = cancelled)
                return stoppedReport
            }

            if (step.dependsOnStep != null && step.dependsOnStep !in executedOk) {
                stepsToRun.add(step.copy(status = "SKIPPED", observation = "Dependência #${step.dependsOnStep} não concluída."))
                idx++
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
            toolCallsUsed++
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
                if (taskId != null && persistentTaskManager != null) {
                    persistentTaskManager.recordStepProgress(
                        taskId = taskId,
                        toolName = step.toolName,
                        stepResult = res.summary,
                        touchedFile = res.data.optString("file_name").takeIf { it.isNotBlank() }
                    )
                }
            } else {
                var scheduledCorrection = false
                if (!res.requiresAuthorization && correctionsUsed < limits.maxCorrections && correctionPlanner != null && toolCallsUsed < limits.maxToolCalls) {
                    val retry = correctionPlanner(step, res)
                    if (retry != null) {
                        correctionsUsed++
                        phaseTrace.add(AgentPhase.CORRECTION)
                        stepsToRun.add(step.copy(status = "CORRECTING", observation = res.summary))
                        stepsQueue.add(idx + 1, retry)
                        scheduledCorrection = true
                    }
                }
                if (!scheduledCorrection) {
                    val st = if (res.requiresAuthorization) "BLOCKED" else "FAILED"
                    stepsToRun.add(step.copy(status = st, observation = res.summary))
                    markAgentStatus(step.role, if (res.requiresAuthorization) "Aguardando" else "Falha", res.summary, error = res.error)
                    if (taskId != null && persistentTaskManager != null) {
                        persistentTaskManager.recordStepProgress(
                            taskId = taskId,
                            toolName = step.toolName,
                            stepResult = null,
                            stepError = res.error ?: res.summary,
                            advanceStep = false
                        )
                    }
                }
            }
            phaseTrace.add(AgentPhase.OBSERVATION)
            idx++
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
            summary = "Multiagente: $doneCount/${stepsToRun.size} etapa(s) concluída(s)" +
                (if (correctionsUsed > 0) ", $correctionsUsed correção(ões)" else "") +
                " (${agentsUsed.joinToString { it.label }}). " +
                (toolResults.lastOrNull()?.summary.orEmpty()),
            elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L,
            toolCallsUsed = toolCallsUsed,
            correctionsUsed = correctionsUsed,
            agentsInvolved = agentsUsed
        )
        val evaluation = selfEvaluator.evaluate(report)
        if (taskId != null && persistentTaskManager != null) {
            when (finalPhase) {
                AgentPhase.BLOCKED_PERMISSION -> persistentTaskManager.pauseTask(taskId, "Aguardando autorização explícita")
                AgentPhase.FAILED -> persistentTaskManager.failTask(taskId, report.summary)
                else -> persistentTaskManager.completeTask(taskId, report.summary)
            }
        }
        updateAgentsIdle(report, evaluation, cancelled = false)
        return report
    }

    private fun markAgentStatus(role: AgentRole, status: String, summary: String?, error: String?) {
        val updated = _state.value.agents.map { desc ->
            if (desc.role == role) desc.copy(status = status, lastTaskSummary = summary, lastError = error)
            else desc
        }
        _state.value = _state.value.copy(agents = updated)
    }

    private fun updateAgentsIdle(report: AgentRunReport, evaluation: SelfEvaluationReport, cancelled: Boolean) {
        _state.value = _state.value.copy(
            isRunning = false,
            activeRole = null,
            activeTaskId = null,
            lastReport = report,
            lastEvaluation = evaluation,
            wasCancelled = cancelled
        )
    }

    companion object {
        /**
         * Safe non-destructive correction planner used in production when a step fails:
         * redirects missing-file reads to list_files, and falls back empty analyze_code
         * calls to get_device_status so the user gets honest context without looping.
         */
        fun buildSafeCorrectionPlanner(defaultProjectId: Long): suspend (AgentPlanStep, AgentToolResult) -> AgentPlanStep? =
            { failedStep, result ->
                when {
                    result.requiresAuthorization -> null
                    failedStep.toolName == FunctionCallingEngine.TOOL_READ_FILE &&
                        !failedStep.args["file_name"].isNullOrBlank() ->
                        AgentPlanStep(
                            index = failedStep.index + 100,
                            role = AgentRole.CODER,
                            toolName = FunctionCallingEngine.TOOL_LIST_FILES,
                            args = mapOf("project_id" to (failedStep.args["project_id"] ?: defaultProjectId.toString())),
                            description = "Autocorreção: listar arquivos disponíveis no sandbox após falha de leitura."
                        )
                    failedStep.toolName == FunctionCallingEngine.TOOL_ANALYZE_CODE &&
                        (result.error?.contains("vazio", ignoreCase = true) == true) ->
                        AgentPlanStep(
                            index = failedStep.index + 100,
                            role = AgentRole.CODER,
                            toolName = FunctionCallingEngine.TOOL_LIST_FILES,
                            args = mapOf("project_id" to (failedStep.args["project_id"] ?: defaultProjectId.toString())),
                            description = "Autocorreção: confirmar conteúdo atual do sandbox."
                        )
                    else -> null
                }
            }
    }
}
