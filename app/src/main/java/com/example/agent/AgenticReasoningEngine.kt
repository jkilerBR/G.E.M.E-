package com.example.agent

/**
 * Agentic Reasoning Engine + Multi-Agent Orchestrator.
 *
 * Implements the explicit bounded lifecycle:
 * OBJECTIVE -> PLANNING -> EXECUTION -> OBSERVATION -> VERIFICATION -> CORRECTION -> RESULT
 *
 * Specializes roles (PLANNER, CODER, RESEARCHER, MEMORY, REVIEWER, VOICE) over a single
 * shared FunctionCallingEngine (no redundant simultaneous LLM instances).
 */
class AgenticReasoningEngine(
    private val functionCalling: FunctionCallingEngine
) {
    /**
     * Executes a multi-step plan strictly respecting [limits] to prevent infinite loops.
     */
    suspend fun executePlan(
        objective: String,
        plannedSteps: List<AgentPlanStep>,
        allowWebSearch: Boolean = false,
        allowSensitiveWrites: Boolean = false,
        limits: AgentExecutionLimits = AgentExecutionLimits(),
        correctionPlanner: (suspend (AgentPlanStep, AgentToolResult) -> AgentPlanStep?)? = null
    ): AgentRunReport {
        val startedNs = System.nanoTime()
        val phaseTrace = mutableListOf(AgentPhase.OBJECTIVE, AgentPhase.PLANNING)
        val boundedSteps = plannedSteps.take(limits.maxSteps).toMutableList()
        val toolResults = mutableListOf<AgentToolResult>()
        val citations = LinkedHashSet<String>()
        val agentsInvolved = LinkedHashSet<AgentRole>().apply { add(AgentRole.PLANNER) }

        var toolCallsUsed = 0
        var correctionsUsed = 0
        var blockedByPermission = false
        var hardFailure = false

        val executedOkIndices = mutableSetOf<Int>()

        var i = 0
        while (i < boundedSteps.size) {
            val elapsed = (System.nanoTime() - startedNs) / 1_000_000L
            if (elapsed > limits.maxWallTimeMs || toolCallsUsed >= limits.maxToolCalls) {
                phaseTrace.add(AgentPhase.RESULT)
                return AgentRunReport(
                    objective = objective,
                    finalPhase = AgentPhase.FAILED,
                    steps = boundedSteps,
                    toolResults = toolResults,
                    phaseTrace = phaseTrace,
                    citations = citations.toList(),
                    summary = "Execução interrompida pelo limite de recursos (tempo=${elapsed}ms, chamadas=$toolCallsUsed/${limits.maxToolCalls}).",
                    elapsedMs = elapsed,
                    toolCallsUsed = toolCallsUsed,
                    correctionsUsed = correctionsUsed,
                    agentsInvolved = agentsInvolved
                )
            }

            val step = boundedSteps[i]
            val dep = step.dependsOnStep
            if (dep != null && dep !in executedOkIndices) {
                boundedSteps[i] = step.copy(
                    status = "SKIPPED",
                    observation = "Etapa ignorada pois a dependência #$dep não concluiu com sucesso."
                )
                hardFailure = true
                i++
                continue
            }

            agentsInvolved.add(step.role)
            phaseTrace.add(AgentPhase.EXECUTION)
            val result = functionCalling.execute(
                toolName = step.toolName,
                args = step.args,
                allowWebSearch = allowWebSearch,
                allowSensitiveWrites = allowSensitiveWrites
            )
            toolCallsUsed++
            toolResults.add(result)

            phaseTrace.add(AgentPhase.OBSERVATION)
            // Capture citations from memory search results
            val citArr = result.data.optJSONArray("citations")
            if (citArr != null) {
                for (c in 0 until citArr.length()) {
                    citArr.optString(c).takeIf { it.isNotBlank() }?.let { citations.add(it) }
                }
            }

            phaseTrace.add(AgentPhase.VERIFICATION)
            agentsInvolved.add(AgentRole.REVIEWER)

            if (result.requiresAuthorization) {
                boundedSteps[i] = step.copy(status = "BLOCKED", observation = result.summary)
                blockedByPermission = true
                phaseTrace.add(AgentPhase.BLOCKED_PERMISSION)
                break
            }

            if (result.succeeded) {
                boundedSteps[i] = step.copy(status = "DONE", observation = result.summary)
                executedOkIndices.add(step.index)
            } else {
                // Attempt bounded self-correction if available
                if (correctionsUsed < limits.maxCorrections && correctionPlanner != null) {
                    val retryStep = correctionPlanner(step, result)
                    if (retryStep != null && toolCallsUsed < limits.maxToolCalls) {
                        correctionsUsed++
                        phaseTrace.add(AgentPhase.CORRECTION)
                        boundedSteps[i] = step.copy(status = "CORRECTING", observation = result.summary)
                        boundedSteps.add(i + 1, retryStep)
                        i++
                        continue
                    }
                }
                boundedSteps[i] = step.copy(status = "FAILED", observation = result.summary)
                hardFailure = true
            }
            i++
        }

        val finalPhase = when {
            blockedByPermission -> AgentPhase.BLOCKED_PERMISSION
            hardFailure && executedOkIndices.isEmpty() -> AgentPhase.FAILED
            else -> AgentPhase.RESULT
        }
        phaseTrace.add(finalPhase)

        val elapsedTotal = (System.nanoTime() - startedNs) / 1_000_000L
        val doneCount = boundedSteps.count { it.status == "DONE" }
        val summary = buildString {
            append("Objetivo: \"$objective\" — ")
            append("$doneCount/${boundedSteps.size} etapa(s) concluída(s) ")
            append("(${agentsInvolved.joinToString { it.label }}). ")
            val lastObs = toolResults.lastOrNull()?.summary
            if (!lastObs.isNullOrBlank()) append(lastObs)
        }

        return AgentRunReport(
            objective = objective,
            finalPhase = finalPhase,
            steps = boundedSteps,
            toolResults = toolResults,
            phaseTrace = phaseTrace,
            citations = citations.toList(),
            summary = summary,
            elapsedMs = elapsedTotal,
            toolCallsUsed = toolCallsUsed,
            correctionsUsed = correctionsUsed,
            agentsInvolved = agentsInvolved
        )
    }

    /**
     * Deterministic multi-agent planner decomposing common engineering, memory,
     * research, and diagnostic objectives into ordered dependency-linked steps.
     */
    fun planForObjective(
        objective: String,
        defaultProjectId: Long = 1L,
        allowWebSearch: Boolean = false
    ): List<AgentPlanStep> {
        val lower = objective.lowercase()
        val steps = mutableListOf<AgentPlanStep>()
        var idx = 1

        // Always consult memory first when asking about context/projects/history
        if (lower.contains("lembr") || lower.contains("memoria") || lower.contains("projeto") || lower.contains("codigo")) {
            steps.add(
                AgentPlanStep(
                    index = idx++,
                    role = AgentRole.MEMORY,
                    toolName = FunctionCallingEngine.TOOL_SEARCH_MEMORY,
                    args = mapOf("query" to objective),
                    description = "Recuperar contexto relevante via RAG local."
                )
            )
        }

        if (lower.contains("analis") || lower.contains("revis") || lower.contains("projeto") || lower.contains("codigo") || lower.contains("arquivo")) {
            val listIdx = idx++
            steps.add(
                AgentPlanStep(
                    index = listIdx,
                    role = AgentRole.CODER,
                    toolName = FunctionCallingEngine.TOOL_LIST_FILES,
                    args = mapOf("project_id" to defaultProjectId.toString()),
                    description = "Listar arquivos do sandbox isolado."
                )
            )
            val analyzeIdx = idx++
            steps.add(
                AgentPlanStep(
                    index = analyzeIdx,
                    role = AgentRole.CODER,
                    toolName = FunctionCallingEngine.TOOL_ANALYZE_CODE,
                    args = mapOf("project_id" to defaultProjectId.toString()),
                    description = "Analisar sintaxe, estrutura e segurança do projeto.",
                    dependsOnStep = listIdx
                )
            )
            steps.add(
                AgentPlanStep(
                    index = idx++,
                    role = AgentRole.REVIEWER,
                    toolName = FunctionCallingEngine.TOOL_RUN_TESTS,
                    args = mapOf("project_id" to defaultProjectId.toString()),
                    description = "Executar suíte local de verificação no sandbox.",
                    dependsOnStep = analyzeIdx
                )
            )
        }

        if ((lower.contains("pesquis") || lower.contains("busq") || lower.contains("noticia") || lower.contains("documenta")) && allowWebSearch) {
            steps.add(
                AgentPlanStep(
                    index = idx++,
                    role = AgentRole.RESEARCHER,
                    toolName = FunctionCallingEngine.TOOL_WEB_SEARCH,
                    args = mapOf("query" to objective),
                    description = "Pesquisar fontes reais na web."
                )
            )
        }

        if (lower.contains("status") || lower.contains("bateria") || lower.contains("ram") || lower.contains("dispositivo") || steps.isEmpty()) {
            steps.add(
                AgentPlanStep(
                    index = idx++,
                    role = AgentRole.PLANNER,
                    toolName = FunctionCallingEngine.TOOL_GET_DEVICE_STATUS,
                    args = emptyMap(),
                    description = "Verificar status atual do dispositivo."
                )
            )
        }

        return steps
    }
}
