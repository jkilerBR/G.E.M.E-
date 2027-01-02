package com.example.cloud

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.example.data.CommandRecordEntity
import com.example.data.NetworkUsageCategory
import com.example.data.NetworkUsageTracker
import com.example.model.PersonaArchetype
import com.example.model.PersonaSettings
import com.example.model.SarcasmLevel
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

private const val TAG = "CloudSyncRepository"

@Keep
@IgnoreExtraProperties
data class CloudCommandRecord(
    val userId: String = "",
    val userText: String = "",
    val aiText: String = "",
    val timestampMs: Long = 0L,
    val modality: String = "TEXT",
    val skillCode: String? = null,
    val skillLabel: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudPersonaConfig(
    val userId: String = "",
    val sarcasmLevel: String = SarcasmLevel.SHARP.name,
    val archetype: String = PersonaArchetype.GOTHIC.name,
    val autoSpeak: Boolean = true,
    val voicePitch: Double = 0.80,
    val voiceRate: Double = 0.98,
    val updatedAt: Timestamp? = null
)

class CloudSyncRepository(
    private val appContext: Context,
    private val networkTracker: NetworkUsageTracker? = null
) {

    /**
     * Defense-in-depth authorization flag. Must be explicitly enabled by the user
     * (`allowCloudSync = true`) before any Firestore listener or transmission runs.
     */
    @Volatile
    var allowSync: Boolean = false

    private val db: FirebaseFirestore by lazy {
        val dbId = appContext.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(dbId)
    }

    private fun requireSyncAuthorized(): Result<Unit> {
        return if (allowSync) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Sincronização em nuvem desativada por privacidade."))
        }
    }

    private fun requireUserId(): String {
        if (!allowSync) {
            throw IllegalStateException("Sincronização em nuvem desativada por privacidade.")
        }
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Nenhuma conta Google vinculada para sincronização.")
        }
        return uid
    }

    fun deterministicCommandId(timestampMs: Long, userText: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$timestampMs|${userText.trim()}".toByteArray(Charsets.UTF_8))
        val hex = digest.take(8).joinToString("") { "%02x".format(it) }
        return "c_${timestampMs}_$hex".take(64)
    }

    private fun commandsCollection(userId: String) =
        db.collection("users").document(userId).collection("commands")

    private fun personaDoc(userId: String) =
        db.collection("users").document(userId).collection("settings").document("persona")

    fun observeCommands(userId: String): Flow<List<CommandRecordEntity>> {
        if (!allowSync) {
            Log.d(TAG, "Blocked observeCommands: allowSync is false")
            return emptyFlow()
        }
        val path = "users/$userId/commands"
        return commandsCollection(userId)
            .orderBy("timestampMs", Query.Direction.DESCENDING)
            .limit(200)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val userText = doc.getString("userText")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val aiText = doc.getString("aiText")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val ts = doc.getLong("timestampMs")
                        ?: doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
                        ?: return@mapNotNull null
                    val modality = doc.getString("modality") ?: "TEXT"
                    CommandRecordEntity(
                        id = 0L,
                        userText = userText,
                        aiText = aiText,
                        timestampMs = ts,
                        modality = modality,
                        skillCode = doc.getString("skillCode"),
                        skillLabel = doc.getString("skillLabel")
                    )
                }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    fun observePersona(userId: String): Flow<PersonaSettings?> {
        if (!allowSync) {
            Log.d(TAG, "Blocked observePersona: allowSync is false")
            return emptyFlow()
        }
        val path = "users/$userId/settings/persona"
        return personaDoc(userId)
            .snapshots()
            .map { doc ->
                if (!doc.exists()) return@map null
                val sarcasm = doc.getString("sarcasmLevel")?.let { name ->
                    SarcasmLevel.entries.find { it.name == name }
                } ?: SarcasmLevel.SHARP
                val archetype = doc.getString("archetype")?.let { name ->
                    PersonaArchetype.entries.find { it.name == name }
                } ?: PersonaArchetype.GOTHIC
                val autoSpeak = doc.getBoolean("autoSpeak") ?: true
                val pitch = (doc.getDouble("voicePitch") ?: 0.80).toFloat().coerceIn(0.55f, 1.35f)
                val rate = (doc.getDouble("voiceRate") ?: 0.98).toFloat().coerceIn(0.65f, 1.45f)
                PersonaSettings(
                    sarcasmLevel = sarcasm,
                    archetype = archetype,
                    autoSpeak = autoSpeak,
                    voicePitch = pitch,
                    voiceRate = rate
                )
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.GET, path)
                emit(null)
            }
    }

    suspend fun uploadCommand(record: CommandRecordEntity): Result<Unit> {
        requireSyncAuthorized().onFailure { return Result.failure(it) }
        val userId = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docId = deterministicCommandId(record.timestampMs, record.userText)
        val path = "users/$userId/commands/$docId"
        return try {
            val safeModality = when (record.modality) {
                "VOICE", "TEXT", "SKILL_TAP" -> record.modality
                else -> "TEXT"
            }
            val safeUserText = record.userText.trim().take(2000)
            val safeAiText = record.aiText.trim().take(8000)
            if (safeUserText.isEmpty() || safeAiText.isEmpty()) {
                return Result.success(Unit)
            }
            val safeTs = record.timestampMs.coerceIn(1L, 4102444800000L)
            val startedNs = System.nanoTime()
            val payloadBytes = NetworkUsageTracker.utf8Size(safeUserText) +
                NetworkUsageTracker.utf8Size(safeAiText) +
                NetworkUsageTracker.utf8Size(safeModality) +
                NetworkUsageTracker.utf8Size(record.skillCode) +
                NetworkUsageTracker.utf8Size(record.skillLabel) +
                NetworkUsageTracker.utf8Size(docId)
            val docRef = commandsCollection(userId).document(docId)
            val existing = docRef.get().await()
            val existingBytes = if (existing.exists()) {
                NetworkUsageTracker.utf8Size(existing.getString("userText")) +
                    NetworkUsageTracker.utf8Size(existing.getString("aiText"))
            } else 0L
            if (existing.exists()) {
                val updateData = mutableMapOf<String, Any?>(
                    "userText" to safeUserText,
                    "aiText" to safeAiText,
                    "timestampMs" to safeTs,
                    "modality" to safeModality,
                    "skillCode" to record.skillCode?.trim()?.take(40)?.ifBlank { null },
                    "skillLabel" to record.skillLabel?.trim()?.take(100)?.ifBlank { null },
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updateData).await()
            } else {
                val createData = mutableMapOf<String, Any?>(
                    "userId" to userId,
                    "userText" to safeUserText,
                    "aiText" to safeAiText,
                    "timestampMs" to safeTs,
                    "modality" to safeModality,
                    "skillCode" to record.skillCode?.trim()?.take(40)?.ifBlank { null },
                    "skillLabel" to record.skillLabel?.trim()?.take(100)?.ifBlank { null },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createData).await()
            }
            val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
            networkTracker?.record(
                category = NetworkUsageCategory.CLOUD_SYNC,
                label = "Sync comando (Firestore)",
                bytesSent = payloadBytes,
                bytesReceived = existingBytes,
                durationMs = elapsedMs,
                succeeded = true,
                isEstimatedPayload = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCommand(timestampMs: Long, userText: String): Result<Unit> {
        requireSyncAuthorized().onFailure { return Result.failure(it) }
        val userId = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docId = deterministicCommandId(timestampMs, userText)
        val path = "users/$userId/commands/$docId"
        return try {
            commandsCollection(userId).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllCommands(): Result<Unit> {
        requireSyncAuthorized().onFailure { return Result.failure(it) }
        val userId = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "users/$userId/commands"
        return try {
            val snapshot = commandsCollection(userId).get().await()
            val docs = snapshot.documents
            for (chunk in docs.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun savePersona(settings: PersonaSettings): Result<Unit> {
        requireSyncAuthorized().onFailure { return Result.failure(it) }
        val userId = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "users/$userId/settings/persona"
        return try {
            val startedNs = System.nanoTime()
            val data = mapOf(
                "userId" to userId,
                "sarcasmLevel" to settings.sarcasmLevel.name,
                "archetype" to settings.archetype.name,
                "autoSpeak" to settings.autoSpeak,
                "voicePitch" to settings.voicePitch.coerceIn(0.55f, 1.35f).toDouble(),
                "voiceRate" to settings.voiceRate.coerceIn(0.65f, 1.45f).toDouble(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            personaDoc(userId).set(data, SetOptions.merge()).await()
            val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
            val sentBytes = NetworkUsageTracker.utf8Size(
                "$userId|${settings.sarcasmLevel.name}|${settings.archetype.name}|${settings.autoSpeak}|${settings.voicePitch}|${settings.voiceRate}"
            )
            networkTracker?.record(
                category = NetworkUsageCategory.CLOUD_SYNC,
                label = "Sync persona (Firestore)",
                bytesSent = sentBytes,
                bytesReceived = 0L,
                durationMs = elapsedMs,
                succeeded = true,
                isEstimatedPayload = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushLocalRecords(records: List<CommandRecordEntity>): Result<Int> {
        requireSyncAuthorized().onFailure { return Result.failure(it) }
        val userId = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        var uploaded = 0
        return try {
            for (record in records.take(100)) {
                val res = uploadCommand(record)
                if (res.isSuccess) uploaded++
            }
            Log.d(TAG, "Synced $uploaded local records to Firestore for $userId")
            Result.success(uploaded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$userId/commands")
            Result.failure(e)
        }
    }
}
