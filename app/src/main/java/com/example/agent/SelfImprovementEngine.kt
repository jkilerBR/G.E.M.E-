package com.example.agent

import com.example.cognitive.AiDevelopmentEngine
import com.example.data.AppDatabase
import com.example.data.ExecutionLogEntity
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.util.UUID

/**
 * Supervised Self-Improvement Engine.
 *
 * Examines real execution logs and sandbox project files to detect concrete defects
 * (e.g. exposed placeholder tokens, whitespace/EOF hygiene), produces a real reversible
 * patch with unified diff and verification result, persists proposals in the existing
 * Room `execution_logs` table under `skillId = PROPOSAL_SKILL_ID`, and NEVER modifies
 * files without explicit user approval.
 */
class SelfImprovementEngine(
    private val db: AppDatabase,
    private val codingAgent: CodingAgentEngine
) {
    private val proposals = LinkedHashMap<String, ImprovementProposal>()

    fun listProposals(): List<ImprovementProposal> =
        proposals.values.sortedByDescending { it.createdAtMs }

    suspend fun loadPersistedProposals(): List<ImprovementProposal> {
        val rows = runCatching { db.executionLogDao().getBySkill(PROPOSAL_SKILL_ID) }.getOrDefault(emptyList())
        for (row in rows) {
            deserializeProposal(row)?.let { p ->
                proposals.putIfAbsent(p.id, p)
            }
        }
        return listProposals()
    }

    suspend fun inspectAndPropose(projectId: Long): List<ImprovementProposal> {
        loadPersistedProposals()
        val recentLogs = runCatching { db.executionLogDao().observeAll().first().take(30) }.getOrDefault(emptyList())
        val failedLogs = recentLogs.filter { it.phase == "FAILED" || it.phase == "CORRECTION" || !it.errorDetail.isNullOrBlank() }
        val logEvidence = if (failedLogs.isNotEmpty()) {
            failedLogs.take(3).joinToString(" | ") { "${it.taskTitle}: ${it.errorDetail ?: it.resultSummary}" }
        } else {
            "Inspeção proativa dos arquivos do sandbox #$projectId."
        }

        val generated = mutableListOf<ImprovementProposal>()
        val files = codingAgent.listFiles(projectId)
        for (fileName in files) {
            val content = codingAgent.readFile(projectId, fileName).getOrNull() ?: continue
            val analysis = AiDevelopmentEngine.analyzeCode(content, fileName = fileName)

            val candidate = buildSafeFixCandidate(fileName, content, analysis.language)
            if (candidate != null && candidate.second != content) {
                val (title, afterContent) = candidate
                val testPassed = AiDevelopmentEngine.analyzeCode(afterContent, fileName = fileName).isValid
                val diff = CodingAgentEngine.generateUnifiedDiff(fileName, content, afterContent)
                val proposal = ImprovementProposal(
                    id = "imp_${UUID.randomUUID().toString().take(8)}",
                    projectId = projectId,
                    targetFileName = fileName,
                    title = title,
                    logEvidence = logEvidence,
                    beforeContent = content,
                    afterContent = afterContent,
                    unifiedDiff = diff,
                    testSummary = if (testPassed) {
                        "Verificação isolada aprovada (${analysis.language} íntegro após patch)."
                    } else {
                        "Verificação isolada detectou erros remanescentes."
                    },
                    testPassed = testPassed,
                    status = if (testPassed) ImprovementStatus.VERIFIED else ImprovementStatus.PROPOSED,
                    createdAtMs = System.currentTimeMillis()
                )
                proposals[proposal.id] = proposal
                persistProposal(proposal)
                generated.add(proposal)
            }
        }
        return generated
    }

    fun applyProposal(proposalId: String, userApproved: Boolean): Result<ImprovementProposal> {
        val current = proposals[proposalId]
            ?: return Result.failure(IllegalArgumentException("Proposta '$proposalId' não encontrada."))
        if (!userApproved) {
            return Result.failure(SecurityException("Alteração bloqueada: requer aprovação explícita do usuário."))
        }
        val patchRes = codingAgent.writeFileWithVersioning(
            projectId = current.projectId,
            fileName = current.targetFileName,
            content = current.afterContent,
            allowSensitiveOverwrite = false
        )
        return patchRes.map { patch ->
            val updated = current.copy(
                status = ImprovementStatus.APPLIED,
                backupVersionName = patch.versionBackupName
            )
            proposals[proposalId] = updated
            updated
        }
    }

    suspend fun applyProposalPersistent(proposalId: String, userApproved: Boolean): Result<ImprovementProposal> {
        val res = applyProposal(proposalId, userApproved)
        res.onSuccess { persistProposal(it) }
        return res
    }

    fun rollbackProposal(proposalId: String): Result<ImprovementProposal> {
        val current = proposals[proposalId]
            ?: return Result.failure(IllegalArgumentException("Proposta '$proposalId' não encontrada."))
        val restoreRes = if (!current.backupVersionName.isNullOrBlank()) {
            codingAgent.restoreVersion(current.projectId, current.targetFileName, current.backupVersionName)
        } else {
            codingAgent.writeFileWithVersioning(current.projectId, current.targetFileName, current.beforeContent, true)
        }
        return restoreRes.map {
            val updated = current.copy(status = ImprovementStatus.ROLLED_BACK)
            proposals[proposalId] = updated
            updated
        }
    }

    suspend fun rollbackProposalPersistent(proposalId: String): Result<ImprovementProposal> {
        val res = rollbackProposal(proposalId)
        res.onSuccess { persistProposal(it) }
        return res
    }

    private suspend fun persistProposal(proposal: ImprovementProposal) {
        runCatching {
            val dao = db.executionLogDao()
            val payload = JSONObject()
                .put("id", proposal.id)
                .put("project_id", proposal.projectId)
                .put("target_file_name", proposal.targetFileName)
                .put("title", proposal.title)
                .put("log_evidence", proposal.logEvidence)
                .put("before_content", proposal.beforeContent)
                .put("after_content", proposal.afterContent)
                .put("unified_diff", proposal.unifiedDiff)
                .put("test_summary", proposal.testSummary)
                .put("test_passed", proposal.testPassed)
                .put("status", proposal.status.name)
                .put("created_at_ms", proposal.createdAtMs)
                .put("backup_version_name", proposal.backupVersionName ?: JSONObject.NULL)
                .toString()

            val existing = dao.getBySkill(PROPOSAL_SKILL_ID).firstOrNull { row ->
                runCatching { JSONObject(row.stepsJson).optString("id") == proposal.id }.getOrDefault(false)
            }
            val entity = ExecutionLogEntity(
                id = existing?.id ?: 0L,
                skillId = PROPOSAL_SKILL_ID,
                taskTitle = proposal.title.take(120),
                phase = proposal.status.name,
                stepsJson = payload,
                permissionRequired = true,
                userAuthorized = proposal.status == ImprovementStatus.APPLIED,
                resultSummary = proposal.testSummary.take(180),
                errorDetail = null,
                timestampMs = proposal.createdAtMs
            )
            if (existing != null) dao.update(entity) else dao.insert(entity)
        }
    }

    private fun deserializeProposal(row: ExecutionLogEntity): ImprovementProposal? = runCatching {
        val json = JSONObject(row.stepsJson)
        val status = ImprovementStatus.entries.find {
            it.name.equals(json.optString("status", row.phase), ignoreCase = true)
        } ?: ImprovementStatus.PROPOSED
        val backup = json.optString("backup_version_name").takeIf { it.isNotBlank() && it != "null" }
        ImprovementProposal(
            id = json.getString("id"),
            projectId = json.optLong("project_id", 1L),
            targetFileName = json.getString("target_file_name"),
            title = json.optString("title", row.taskTitle),
            logEvidence = json.optString("log_evidence"),
            beforeContent = json.optString("before_content"),
            afterContent = json.optString("after_content"),
            unifiedDiff = json.optString("unified_diff"),
            testSummary = json.optString("test_summary", row.resultSummary),
            testPassed = json.optBoolean("test_passed", false),
            status = status,
            createdAtMs = json.optLong("created_at_ms", row.timestampMs),
            backupVersionName = backup
        )
    }.getOrNull()

    private fun buildSafeFixCandidate(
        fileName: String,
        content: String,
        language: String
    ): Pair<String, String>? {
        val secretRegex = Regex("(AIza[0-9A-Za-z_-]{20,}|sk-[0-9A-Za-z]{16,}|ghp_[0-9A-Za-z]{20,})")
        if (secretRegex.containsMatchIn(content)) {
            val redacted = secretRegex.replace(content, "REDACTED_USE_SECRETS_PANEL")
            return "Remover token/segredo fixo em '$fileName'" to redacted
        }
        val normalized = content.lines().joinToString("\n") { it.trimEnd() }.trimEnd() + "\n"
        if (normalized != content && !language.equals("Texto", ignoreCase = true)) {
            return "Padronizar quebras de linha e espaços em '$fileName'" to normalized
        }
        return null
    }

    companion object {
        const val PROPOSAL_SKILL_ID = "IMPROVEMENT_PROPOSAL"
    }
}
