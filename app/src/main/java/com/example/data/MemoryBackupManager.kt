package com.example.data

import android.content.Context
import com.example.cognitive.resolvedTexts
import com.example.model.AdaptivePersonalityProfile
import org.json.JSONArray
import org.json.JSONObject

data class BackupImportReport(
    val importedCommands: Int,
    val skippedDuplicates: Int,
    val importedMemories: Int,
    val importedWebKnowledge: Int,
    val importedProjects: Int,
    val checksumValid: Boolean,
    val personalityRestored: Boolean
)

/**
 * Full lossless JSON export/import and backup manager for CLMD/HCMS.
 * Uses Android SAF URIs at the UI layer so zero broad storage permissions are needed.
 */
class MemoryBackupManager(private val db: AppDatabase) {

    suspend fun exportToJson(
        profile: AdaptivePersonalityProfile,
        context: Context? = null
    ): String {
        val commands = db.commandRecordDao().getAllForBackup()
        val memories = db.memoryEntryDao().getAllOnce()
        val webKnowledge = db.webKnowledgeDao().getAllOnce()
        val projects = db.assistantProjectDao().getAllOnce()

        val cmdArray = JSONArray()
        for (c in commands) {
            val (resolvedUser, resolvedAi) = c.resolvedTexts()
            cmdArray.put(
                JSONObject()
                    .put("userText", resolvedUser)
                    .put("aiText", resolvedAi)
                    .put("timestampMs", c.timestampMs)
                    .put("modality", c.modality)
                    .put("skillCode", c.skillCode ?: "")
                    .put("skillLabel", c.skillLabel ?: "")
                    .put("sessionId", c.sessionId)
                    .put("connectivityMode", c.connectivityMode)
                    .put("dedupHash", c.dedupHash.ifBlank {
                        MemoryCompression.dedupKey("cmd", "${c.timestampMs}|$resolvedUser")
                    })
            )
        }

        val memArray = JSONArray()
        for (m in memories) {
            memArray.put(
                JSONObject()
                    .put("type", m.type)
                    .put("title", m.title)
                    .put("content", m.content)
                    .put("source", m.source)
                    .put("createdAtMs", m.createdAtMs)
                    .put("updatedAtMs", m.updatedAtMs)
                    .put("layer", m.layer)
                    .put("confidence", m.confidence)
                    .put("importance", m.importance)
                    .put("sourceRecordIds", m.sourceRecordIds)
                    .put("dedupKey", m.dedupKey.ifBlank {
                        MemoryCompression.dedupKey("mem", "${m.type}|${m.title}|${m.content}")
                    })
            )
        }

        val webArray = JSONArray()
        for (w in webKnowledge) {
            webArray.put(
                JSONObject()
                    .put("query", w.query)
                    .put("title", w.title)
                    .put("summary", w.summary)
                    .put("url", w.url)
                    .put("domain", w.domain)
                    .put("sourceName", w.sourceName)
                    .put("consultedAtMs", w.consultedAtMs)
                    .put("contentHash", w.contentHash)
                    .put("isVerified", w.isVerified)
                    .put("expiresAtMs", w.expiresAtMs)
                    .put("tags", w.tags)
            )
        }

        val projArray = JSONArray()
        for (p in projects) {
            projArray.put(
                JSONObject()
                    .put("name", p.name)
                    .put("description", p.description)
                    .put("primaryLanguage", p.primaryLanguage)
                    .put("status", p.status)
                    .put("notes", p.notes)
                    .put("fileNamesJson", p.fileNamesJson)
                    .put("createdAtMs", p.createdAtMs)
                    .put("updatedAtMs", p.updatedAtMs)
            )
        }

        val payload = JSONObject()
            .put("schemaVersion", 3)
            .put("app", "ASSISTENTE")
            .put("exportedAtMs", System.currentTimeMillis())
            .put("personalityProfile", JSONObject(profile.toJsonString()))
            .put("commands", cmdArray)
            .put("memories", memArray)
            .put("webKnowledge", webArray)
            .put("projects", projArray)

        val checksum = MemoryCompression.sha256Hex(payload.toString())
        val envelope = JSONObject()
            .put("format", "assistente_backup_v3")
            .put("checksumSha256", checksum)
            .put("payload", payload)

        return envelope.toString(2)
    }

    suspend fun importFromJson(
        rawJson: String,
        onRestoreProfile: suspend (AdaptivePersonalityProfile) -> Unit
    ): Result<BackupImportReport> = runCatching {
        val envelope = JSONObject(rawJson)
        val expectedChecksum = envelope.optString("checksumSha256")
        val payload = if (envelope.has("payload")) envelope.getJSONObject("payload") else envelope
        val checksumValid = if (expectedChecksum.isNotBlank()) {
            val actual = MemoryCompression.sha256Hex(payload.toString())
            actual.equals(expectedChecksum, ignoreCase = true)
        } else {
            true
        }
        if (!checksumValid) {
            throw SecurityException("Importação bloqueada: checksum SHA-256 inválido (backup possivelmente adulterado).")
        }

        var importedCmds = 0
        var skippedDupes = 0
        val cmds = payload.optJSONArray("commands") ?: JSONArray()
        for (i in 0 until cmds.length()) {
            val obj = cmds.optJSONObject(i) ?: continue
            val userText = obj.optString("userText").trim()
            val aiText = obj.optString("aiText").trim()
            val ts = obj.optLong("timestampMs", 0L)
            if (userText.isEmpty() || aiText.isEmpty() || ts <= 0L) continue
            val dedupHash = obj.optString("dedupHash")
                .ifBlank { MemoryCompression.dedupKey("cmd", "$ts|$userText") }

            val existsByHash = db.commandRecordDao().countByDedupHash(dedupHash)
            val existsByText = db.commandRecordDao().countByTimestampAndUserText(ts, userText)
            if (existsByHash > 0 || existsByText > 0) {
                skippedDupes++
                continue
            }
            val fullCombined = "$userText\n---\n$aiText"
            val compressed = MemoryCompression.compressIfBeneficial(fullCombined)
                ?.takeIf { MemoryCompression.decompress(it) == fullCombined }
            db.commandRecordDao().insert(
                CommandRecordEntity(
                    userText = if (compressed != null) "" else userText,
                    aiText = if (compressed != null) "" else aiText,
                    timestampMs = ts,
                    modality = obj.optString("modality", "TEXT").ifBlank { "TEXT" },
                    skillCode = obj.optString("skillCode").ifBlank { null },
                    skillLabel = obj.optString("skillLabel").ifBlank { null },
                    sessionId = obj.optString("sessionId", "imported"),
                    connectivityMode = obj.optString("connectivityMode", "ONLINE"),
                    compressedPayload = compressed,
                    dedupHash = dedupHash
                )
            )
            importedCmds++
        }

        var importedMems = 0
        val mems = payload.optJSONArray("memories") ?: JSONArray()
        for (i in 0 until mems.length()) {
            val obj = mems.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            val content = obj.optString("content").trim()
            val type = obj.optString("type", "SEMANTIC").ifBlank { "SEMANTIC" }
            if (title.isEmpty() || content.isEmpty()) continue
            val dedupKey = obj.optString("dedupKey")
                .ifBlank { MemoryCompression.dedupKey("mem", "$type|$title|$content") }
            if (db.memoryEntryDao().findByDedupKey(dedupKey) != null) {
                skippedDupes++
                continue
            }
            db.memoryEntryDao().insert(
                MemoryEntryEntity(
                    type = type,
                    title = title,
                    content = content,
                    source = obj.optString("source", "Backup").ifBlank { "Backup" },
                    createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                    updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
                    layer = obj.optString("layer", "CONSOLIDATED"),
                    confidence = obj.optString("confidence", "CONFIRMED"),
                    importance = obj.optInt("importance", 3).coerceIn(1, 5),
                    sourceRecordIds = obj.optString("sourceRecordIds", ""),
                    dedupKey = dedupKey
                )
            )
            importedMems++
        }

        var importedWeb = 0
        val webs = payload.optJSONArray("webKnowledge") ?: JSONArray()
        for (i in 0 until webs.length()) {
            val obj = webs.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            val url = obj.optString("url").trim()
            if (title.isEmpty() || url.isEmpty()) continue
            val hash = obj.optString("contentHash")
                .ifBlank { MemoryCompression.sha256Hex("$url|$title").take(32) }
            db.webKnowledgeDao().upsert(
                WebKnowledgeEntity(
                    query = obj.optString("query"),
                    title = title,
                    summary = obj.optString("summary"),
                    url = url,
                    domain = obj.optString("domain"),
                    sourceName = obj.optString("sourceName"),
                    consultedAtMs = obj.optLong("consultedAtMs", System.currentTimeMillis()),
                    contentHash = hash,
                    isVerified = obj.optBoolean("isVerified", true),
                    expiresAtMs = obj.optLong("expiresAtMs", System.currentTimeMillis() + 7L * 86_400_000L),
                    tags = obj.optString("tags")
                )
            )
            importedWeb++
        }

        var importedProjects = 0
        val projs = payload.optJSONArray("projects") ?: JSONArray()
        val existingProjNames = db.assistantProjectDao().getAllOnce().map { it.name.lowercase() }.toSet()
        for (i in 0 until projs.length()) {
            val obj = projs.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            if (name.isEmpty() || name.lowercase() in existingProjNames) continue
            db.assistantProjectDao().insert(
                AssistantProjectEntity(
                    name = name,
                    description = obj.optString("description"),
                    primaryLanguage = obj.optString("primaryLanguage", "Kotlin"),
                    status = obj.optString("status", "Ativo"),
                    notes = obj.optString("notes"),
                    fileNamesJson = obj.optString("fileNamesJson", "[]"),
                    createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                    updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
                )
            )
            importedProjects++
        }

        var profileRestored = false
        val profileObj = payload.optJSONObject("personalityProfile")
        if (profileObj != null) {
            val restored = AdaptivePersonalityProfile.fromJsonString(profileObj.toString())
            if (restored != null) {
                onRestoreProfile(restored)
                profileRestored = true
            }
        }

        BackupImportReport(
            importedCommands = importedCmds,
            skippedDuplicates = skippedDupes,
            importedMemories = importedMems,
            importedWebKnowledge = importedWeb,
            importedProjects = importedProjects,
            checksumValid = checksumValid,
            personalityRestored = profileRestored
        )
    }
}
