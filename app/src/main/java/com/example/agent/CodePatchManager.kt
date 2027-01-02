package com.example.agent

import java.util.UUID

enum class ManagedPatchStatus(val label: String) {
    PROPOSED("Proposto"),
    APPROVED("Aprovado"),
    APPLIED("Aplicado"),
    ROLLED_BACK("Revertido"),
    FAILED("Falhou")
}

data class ManagedCodePatch(
    val id: String,
    val projectId: Long,
    val affectedFiles: List<String>,
    val description: String,
    val beforeContentByFile: Map<String, String>,
    val afterContentByFile: Map<String, String>,
    val unifiedDiff: String,
    val createdAtMs: Long,
    val status: ManagedPatchStatus,
    val testSummary: String = "Não testado",
    val backupVersionsByFile: Map<String, String> = emptyMap(),
    val preExistingFiles: Set<String> = emptySet()
)

/**
 * Code Patch Management System (CPMS):
 * Manages explicit review -> approve -> apply -> verify -> rollback lifecycle
 * backed by CodingAgentEngine's `.versions/` snapshots.
 */
class CodePatchManager(
    private val codingAgent: CodingAgentEngine
) {
    private val patches = LinkedHashMap<String, ManagedCodePatch>()

    fun listPatches(projectId: Long? = null): List<ManagedCodePatch> {
        val values = patches.values.sortedByDescending { it.createdAtMs }
        return if (projectId == null) values else values.filter { it.projectId == projectId }
    }

    fun getPatch(patchId: String): ManagedCodePatch? = patches[patchId]

    fun createPatch(
        projectId: Long,
        description: String,
        newContentByFile: Map<String, String>
    ): ManagedCodePatch {
        val currentFiles = codingAgent.listFiles(projectId).toSet()
        val preExisting = LinkedHashSet<String>()
        val beforeMap = LinkedHashMap<String, String>()
        val diffBuilder = StringBuilder()
        for ((fileName, after) in newContentByFile) {
            if (fileName in currentFiles) {
                preExisting.add(fileName)
            }
            val before = codingAgent.readFile(projectId, fileName).getOrDefault("")
            beforeMap[fileName] = before
            if (diffBuilder.isNotEmpty()) diffBuilder.appendLine()
            diffBuilder.append(CodingAgentEngine.generateUnifiedDiff(fileName, before, after))
        }
        val patch = ManagedCodePatch(
            id = "patch_${UUID.randomUUID().toString().take(8)}",
            projectId = projectId,
            affectedFiles = newContentByFile.keys.toList(),
            description = description,
            beforeContentByFile = beforeMap,
            afterContentByFile = newContentByFile,
            unifiedDiff = diffBuilder.toString(),
            createdAtMs = System.currentTimeMillis(),
            status = ManagedPatchStatus.PROPOSED,
            preExistingFiles = preExisting
        )
        patches[patch.id] = patch
        return patch
    }

    fun approvePatch(patchId: String): Result<ManagedCodePatch> {
        val existing = patches[patchId]
            ?: return Result.failure(IllegalArgumentException("Patch '$patchId' não encontrado."))
        val updated = existing.copy(status = ManagedPatchStatus.APPROVED)
        patches[patchId] = updated
        return Result.success(updated)
    }

    fun applyPatch(patchId: String, allowSensitiveOverwrite: Boolean = false): Result<ManagedCodePatch> {
        val existing = patches[patchId]
            ?: return Result.failure(IllegalArgumentException("Patch '$patchId' não encontrado."))
        if (existing.status != ManagedPatchStatus.APPROVED) {
            return Result.failure(
                SecurityException("Patch bloqueado: aprove explicitamente antes de aplicar.")
            )
        }
        val backups = LinkedHashMap<String, String>()
        for ((fileName, after) in existing.afterContentByFile) {
            val writeRes = codingAgent.writeFileWithVersioning(
                projectId = existing.projectId,
                fileName = fileName,
                content = after,
                allowSensitiveOverwrite = allowSensitiveOverwrite
            )
            val filePatch = writeRes.getOrElse { err ->
                // Roll back any already written files inside this patch atomically.
                for ((doneFile, bName) in backups) {
                    codingAgent.restoreVersion(existing.projectId, doneFile, bName)
                }
                val failed = existing.copy(
                    status = ManagedPatchStatus.FAILED,
                    testSummary = "Falha ao aplicar '$fileName': ${err.localizedMessage}"
                )
                patches[patchId] = failed
                return Result.failure(err)
            }
            filePatch.versionBackupName?.let { backups[fileName] = it }
        }
        val suite = codingAgent.runSandboxTests(existing.projectId)
        val updated = existing.copy(
            status = ManagedPatchStatus.APPLIED,
            testSummary = suite.summary,
            backupVersionsByFile = backups
        )
        patches[patchId] = updated
        return Result.success(updated)
    }

    fun rollbackPatch(patchId: String): Result<ManagedCodePatch> {
        val existing = patches[patchId]
            ?: return Result.failure(IllegalArgumentException("Patch '$patchId' não encontrado."))
        if (existing.status != ManagedPatchStatus.APPLIED) {
            return Result.failure(
                IllegalStateException("Rollback bloqueado: apenas patches com status APPLIED podem ser revertidos (status atual: ${existing.status.name}).")
            )
        }
        for (fileName in existing.affectedFiles) {
            val backupName = existing.backupVersionsByFile[fileName]
            when {
                !backupName.isNullOrBlank() -> {
                    codingAgent.restoreVersion(existing.projectId, fileName, backupName)
                        .getOrElse { return Result.failure(it) }
                }
                fileName in existing.preExistingFiles -> {
                    val orig = existing.beforeContentByFile[fileName] ?: ""
                    codingAgent.writeFileWithVersioning(existing.projectId, fileName, orig, allowSensitiveOverwrite = true)
                        .getOrElse { return Result.failure(it) }
                }
                else -> {
                    codingAgent.deleteFile(existing.projectId, fileName)
                        .getOrElse { return Result.failure(it) }
                }
            }
        }
        val updated = existing.copy(
            status = ManagedPatchStatus.ROLLED_BACK,
            testSummary = "Alteração revertida para versão anterior."
        )
        patches[patchId] = updated
        return Result.success(updated)
    }
}
