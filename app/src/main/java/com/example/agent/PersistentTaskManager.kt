package com.example.agent

import com.example.data.AppDatabase
import com.example.data.ExecutionLogEntity
import org.json.JSONArray
import org.json.JSONObject

enum class PersistentTaskStatus(val label: String) {
    RUNNING("Em execução"),
    PAUSED("Pausada"),
    COMPLETED("Concluída"),
    CANCELLED("Cancelada"),
    FAILED("Falhou")
}

data class PersistentTaskState(
    val taskId: Long,
    val objective: String,
    val planSteps: List<String>,
    val currentStepIndex: Int,
    val toolsUsed: List<String>,
    val results: List<String>,
    val errors: List<String>,
    val relatedFiles: List<String>,
    val authorizationGranted: Boolean,
    val status: PersistentTaskStatus,
    val updatedAtMs: Long
)

/**
 * Persistent Multi-Step Task Manager (ASSISTENTE AI 4.1).
 *
 * Stores pause/resume/cancel/inspect state inside the existing Room `execution_logs` table
 * under `skillId = SKILL_ID` so tasks survive app restarts with zero destructive DB migration.
 */
class PersistentTaskManager(
    private val db: AppDatabase
) {
    private val dao get() = db.executionLogDao()

    suspend fun createTask(
        objective: String,
        planSteps: List<String>,
        relatedFiles: List<String> = emptyList(),
        authorizationGranted: Boolean = false
    ): PersistentTaskState {
        val now = System.currentTimeMillis()
        val initial = PersistentTaskState(
            taskId = 0L,
            objective = objective.trim(),
            planSteps = planSteps.map { it.trim() }.filter { it.isNotEmpty() },
            currentStepIndex = 0,
            toolsUsed = emptyList(),
            results = emptyList(),
            errors = emptyList(),
            relatedFiles = relatedFiles.distinct(),
            authorizationGranted = authorizationGranted,
            status = PersistentTaskStatus.RUNNING,
            updatedAtMs = now
        )
        val id = dao.insert(
            ExecutionLogEntity(
                skillId = SKILL_ID,
                taskTitle = initial.objective.take(120),
                phase = initial.status.name,
                stepsJson = serialize(initial).toString(),
                permissionRequired = !authorizationGranted,
                userAuthorized = authorizationGranted,
                resultSummary = "0/${initial.planSteps.size} etapa(s) concluída(s).",
                errorDetail = null,
                timestampMs = now
            )
        )
        return initial.copy(taskId = id)
    }

    suspend fun recordStepProgress(
        taskId: Long,
        toolName: String?,
        stepResult: String?,
        stepError: String? = null,
        advanceStep: Boolean = true,
        touchedFile: String? = null
    ): PersistentTaskState? {
        val current = getTask(taskId) ?: return null
        if (current.status == PersistentTaskStatus.CANCELLED || current.status == PersistentTaskStatus.COMPLETED) {
            return current
        }
        val nextIndex = if (advanceStep) {
            (current.currentStepIndex + 1).coerceAtMost(current.planSteps.size)
        } else {
            current.currentStepIndex
        }
        val updatedTools = if (!toolName.isNullOrBlank()) current.toolsUsed + toolName else current.toolsUsed
        val updatedResults = if (!stepResult.isNullOrBlank()) current.results + stepResult else current.results
        val updatedErrors = if (!stepError.isNullOrBlank()) current.errors + stepError else current.errors
        val updatedFiles = if (!touchedFile.isNullOrBlank()) (current.relatedFiles + touchedFile).distinct() else current.relatedFiles
        val updated = current.copy(
            currentStepIndex = nextIndex,
            toolsUsed = updatedTools,
            results = updatedResults,
            errors = updatedErrors,
            relatedFiles = updatedFiles,
            updatedAtMs = System.currentTimeMillis()
        )
        persist(updated)
        return updated
    }

    suspend fun pauseTask(taskId: Long, reason: String? = null): PersistentTaskState? {
        val current = getTask(taskId) ?: return null
        if (current.status == PersistentTaskStatus.COMPLETED || current.status == PersistentTaskStatus.CANCELLED) {
            return current
        }
        val updated = current.copy(
            status = PersistentTaskStatus.PAUSED,
            results = if (!reason.isNullOrBlank()) current.results + "Pausada: $reason" else current.results,
            updatedAtMs = System.currentTimeMillis()
        )
        persist(updated)
        return updated
    }

    suspend fun resumeTask(taskId: Long, authorizationGranted: Boolean? = null): PersistentTaskState? {
        val current = getTask(taskId) ?: return null
        if (current.status != PersistentTaskStatus.PAUSED && current.status != PersistentTaskStatus.FAILED) {
            return current
        }
        val updated = current.copy(
            status = PersistentTaskStatus.RUNNING,
            authorizationGranted = authorizationGranted ?: current.authorizationGranted,
            updatedAtMs = System.currentTimeMillis()
        )
        persist(updated)
        return updated
    }

    suspend fun cancelTask(taskId: Long, reason: String = "Cancelada pelo usuário"): PersistentTaskState? {
        val current = getTask(taskId) ?: return null
        val updated = current.copy(
            status = PersistentTaskStatus.CANCELLED,
            errors = current.errors + reason,
            updatedAtMs = System.currentTimeMillis()
        )
        persist(updated)
        return updated
    }

    suspend fun completeTask(taskId: Long, summary: String): PersistentTaskState? {
        val current = getTask(taskId) ?: return null
        val updated = current.copy(
            currentStepIndex = current.planSteps.size,
            status = PersistentTaskStatus.COMPLETED,
            results = current.results + summary,
            updatedAtMs = System.currentTimeMillis()
        )
        persist(updated)
        return updated
    }

    suspend fun failTask(taskId: Long, error: String): PersistentTaskState? {
        val current = getTask(taskId) ?: return null
        val updated = current.copy(
            status = PersistentTaskStatus.FAILED,
            errors = current.errors + error,
            updatedAtMs = System.currentTimeMillis()
        )
        persist(updated)
        return updated
    }

    suspend fun getTask(taskId: Long): PersistentTaskState? {
        val entity = dao.getById(taskId) ?: return null
        if (entity.skillId != SKILL_ID) return null
        return deserialize(entity)
    }

    suspend fun listTasks(): List<PersistentTaskState> {
        return dao.getBySkill(SKILL_ID).mapNotNull { deserialize(it) }
    }

    suspend fun listResumableTasks(): List<PersistentTaskState> {
        return listTasks().filter {
            it.status == PersistentTaskStatus.PAUSED || it.status == PersistentTaskStatus.RUNNING
        }
    }

    private suspend fun persist(state: PersistentTaskState) {
        val entity = ExecutionLogEntity(
            id = state.taskId,
            skillId = SKILL_ID,
            taskTitle = state.objective.take(120),
            phase = state.status.name,
            stepsJson = serialize(state).toString(),
            permissionRequired = !state.authorizationGranted,
            userAuthorized = state.authorizationGranted,
            resultSummary = "${state.currentStepIndex}/${state.planSteps.size} etapa(s) • ${state.status.label}",
            errorDetail = state.errors.lastOrNull(),
            timestampMs = state.updatedAtMs
        )
        dao.update(entity)
    }

    private fun serialize(state: PersistentTaskState): JSONObject = JSONObject()
        .put("objective", state.objective)
        .put("plan_steps", JSONArray(state.planSteps))
        .put("current_step_index", state.currentStepIndex)
        .put("tools_used", JSONArray(state.toolsUsed))
        .put("results", JSONArray(state.results))
        .put("errors", JSONArray(state.errors))
        .put("related_files", JSONArray(state.relatedFiles))
        .put("authorization_granted", state.authorizationGranted)
        .put("status", state.status.name)
        .put("updated_at_ms", state.updatedAtMs)

    private fun deserialize(entity: ExecutionLogEntity): PersistentTaskState? = runCatching {
        val json = JSONObject(entity.stepsJson)
        val status = PersistentTaskStatus.entries.find {
            it.name.equals(json.optString("status", entity.phase), ignoreCase = true)
        } ?: PersistentTaskStatus.PAUSED
        PersistentTaskState(
            taskId = entity.id,
            objective = json.optString("objective", entity.taskTitle),
            planSteps = json.optJSONArray("plan_steps").toStringList(),
            currentStepIndex = json.optInt("current_step_index", 0),
            toolsUsed = json.optJSONArray("tools_used").toStringList(),
            results = json.optJSONArray("results").toStringList(),
            errors = json.optJSONArray("errors").toStringList(),
            relatedFiles = json.optJSONArray("related_files").toStringList(),
            authorizationGranted = json.optBoolean("authorization_granted", entity.userAuthorized),
            status = status,
            updatedAtMs = json.optLong("updated_at_ms", entity.timestampMs)
        )
    }.getOrNull()

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val out = ArrayList<String>(length())
        for (i in 0 until length()) {
            val v = optString(i)
            if (v.isNotBlank()) out.add(v)
        }
        return out
    }

    companion object {
        const val SKILL_ID = "PERSISTENT_TASK"
    }
}
