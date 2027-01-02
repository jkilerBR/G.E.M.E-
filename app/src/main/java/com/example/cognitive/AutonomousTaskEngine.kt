package com.example.cognitive

import com.example.data.AppDatabase
import com.example.data.ExecutionLogEntity
import com.example.model.ExecutionLogItem
import com.example.model.ExecutionPhase
import org.json.JSONArray

/**
 * Autonomous Task Execution Engine (ATEE).
 * Executes real authorized operations in explicit phases:
 * PLANNING -> EXECUTION -> VERIFICATION -> CORRECTION -> CONCLUSION.
 * Blocks sensitive/destructive steps until user authorization is granted.
 */
class AutonomousTaskEngine(private val db: AppDatabase) {

    data class ExecutionOutcome(
        val logId: Long,
        val phase: ExecutionPhase,
        val steps: List<String>,
        val summary: String,
        val error: String? = null
    )

    suspend fun runSupervisedTask(
        skillId: String,
        taskTitle: String,
        requiresPermission: Boolean,
        userAuthorized: Boolean,
        action: suspend () -> Pair<Boolean, String>,
        verify: suspend () -> Pair<Boolean, String>
    ): ExecutionOutcome {
        val steps = mutableListOf<String>()
        val now = System.currentTimeMillis()
        steps.add("Planejamento: objetivo \"$taskTitle\" preparado.")

        if (requiresPermission && !userAuthorized) {
            steps.add("Bloqueio de segurança: aguardando autorização explícita do usuário.")
            val id = db.executionLogDao().insert(
                ExecutionLogEntity(
                    skillId = skillId,
                    taskTitle = taskTitle,
                    phase = ExecutionPhase.AWAITING_AUTH.name,
                    stepsJson = JSONArray(steps).toString(),
                    permissionRequired = true,
                    userAuthorized = false,
                    resultSummary = "Aguardando autorização para executar.",
                    timestampMs = now
                )
            )
            return ExecutionOutcome(
                logId = id,
                phase = ExecutionPhase.AWAITING_AUTH,
                steps = steps,
                summary = "Ação sensível bloqueada até autorização explícita."
            )
        }

        val (execOk, execDetail) = try {
            action()
        } catch (e: Exception) {
            steps.add("Falha na execução: ${e.localizedMessage ?: "erro interno"}.")
            val id = db.executionLogDao().insert(
                ExecutionLogEntity(
                    skillId = skillId,
                    taskTitle = taskTitle,
                    phase = ExecutionPhase.FAILED.name,
                    stepsJson = JSONArray(steps).toString(),
                    permissionRequired = requiresPermission,
                    userAuthorized = userAuthorized,
                    resultSummary = "Erro durante execução.",
                    errorDetail = e.localizedMessage,
                    timestampMs = now
                )
            )
            return ExecutionOutcome(id, ExecutionPhase.FAILED, steps, "Erro durante execução.", e.localizedMessage)
        }
        steps.add("Execução: $execDetail")

        if (!execOk) {
            steps.add("Verificação interrompida: etapa de execução falhou.")
            val id = db.executionLogDao().insert(
                ExecutionLogEntity(
                    skillId = skillId,
                    taskTitle = taskTitle,
                    phase = ExecutionPhase.FAILED.name,
                    stepsJson = JSONArray(steps).toString(),
                    permissionRequired = requiresPermission,
                    userAuthorized = userAuthorized,
                    resultSummary = execDetail,
                    errorDetail = execDetail,
                    timestampMs = now
                )
            )
            return ExecutionOutcome(id, ExecutionPhase.FAILED, steps, execDetail, execDetail)
        }

        val (verifyOk, verifyDetail) = verify()
        steps.add("Verificação: $verifyDetail")

        val finalPhase = if (verifyOk) ExecutionPhase.CONCLUSION else ExecutionPhase.CORRECTION
        val finalSummary = if (verifyOk) {
            "Concluído e verificado: $verifyDetail"
        } else {
            "Requer correção após verificação: $verifyDetail"
        }

        val id = db.executionLogDao().insert(
            ExecutionLogEntity(
                skillId = skillId,
                taskTitle = taskTitle,
                phase = finalPhase.name,
                stepsJson = JSONArray(steps).toString(),
                permissionRequired = requiresPermission,
                userAuthorized = userAuthorized,
                resultSummary = finalSummary,
                errorDetail = if (verifyOk) null else verifyDetail,
                timestampMs = now
            )
        )
        return ExecutionOutcome(id, finalPhase, steps, finalSummary, if (verifyOk) null else verifyDetail)
    }
}

fun ExecutionLogEntity.toDomain(): ExecutionLogItem {
    val parsedSteps = runCatching {
        val arr = JSONArray(stepsJson)
        (0 until arr.length()).map { arr.optString(it) }
    }.getOrDefault(emptyList())
    return ExecutionLogItem(
        id = id,
        skillId = skillId,
        taskTitle = taskTitle,
        phase = ExecutionPhase.entries.find { it.name == phase } ?: ExecutionPhase.CONCLUSION,
        steps = parsedSteps,
        permissionRequired = permissionRequired,
        userAuthorized = userAuthorized,
        resultSummary = resultSummary,
        errorDetail = errorDetail,
        timestampMs = timestampMs
    )
}
