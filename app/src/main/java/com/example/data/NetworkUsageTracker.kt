package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private const val TAG = "NetworkUsageTracker"
private const val PREFS_NAME = "assistente_network_usage"
private const val KEY_SNAPSHOT_JSON = "snapshot_json"
private const val MAX_RECENT_ENTRIES = 60
private const val MAX_LABEL_LEN = 80

enum class NetworkUsageCategory(
    val label: String,
    val isEstimatedPayload: Boolean
) {
    GEMINI_AI("Gemini IA", isEstimatedPayload = true),
    WEB_SEARCH("Pesquisa Web", isEstimatedPayload = false),
    IMAGE_GEN("Geração de Imagens", isEstimatedPayload = false),
    CLOUD_SYNC("Nuvem (Firestore)", isEstimatedPayload = true),
    UPDATES("Atualizações GitHub", isEstimatedPayload = false),
    MODEL_DOWNLOAD("Download de Modelos", isEstimatedPayload = false)
}

data class CategoryUsageTotals(
    val sentBytes: Long = 0L,
    val receivedBytes: Long = 0L,
    val requests: Int = 0,
    val failedRequests: Int = 0
) {
    val totalBytes: Long get() = sentBytes + receivedBytes
}

data class NetworkUsageEntry(
    val id: Long,
    val timestampMs: Long,
    val category: NetworkUsageCategory,
    val label: String,
    val bytesSent: Long,
    val bytesReceived: Long,
    val durationMs: Long,
    val succeeded: Boolean,
    val isEstimatedPayload: Boolean
) {
    val totalBytes: Long get() = bytesSent + bytesReceived
}

data class NetworkUsageSnapshot(
    val totalSentBytes: Long = 0L,
    val totalReceivedBytes: Long = 0L,
    val totalRequests: Int = 0,
    val failedRequests: Int = 0,
    val categoryTotals: Map<NetworkUsageCategory, CategoryUsageTotals> = emptyMap(),
    val recentEntries: List<NetworkUsageEntry> = emptyList(),
    val sinceTimestampMs: Long = 0L
) {
    val totalBytes: Long get() = totalSentBytes + totalReceivedBytes
}

/**
 * Local-only persistent tracker for real internet bytes sent and received by the assistant.
 *
 * Direct HTTP connections (Web search APIs, image generators, GitHub update checks) record
 * exact request/response body bytes. Firebase SDK transports (Gemini AI Logic, Firestore)
 * do not expose TLS/HTTP framing byte counts, so those entries honestly record measured
 * UTF-8 payload sizes marked with [NetworkUsageEntry.isEstimatedPayload] = true.
 */
class NetworkUsageTracker internal constructor(
    private val prefs: SharedPreferences?
) {
    constructor(context: Context) : this(
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull()
    )

    private val lock = Any()
    private var nextId: Long = 1L

    private val _snapshot = MutableStateFlow(loadInitial())
    val snapshot: StateFlow<NetworkUsageSnapshot> = _snapshot.asStateFlow()

    fun record(
        category: NetworkUsageCategory,
        label: String,
        bytesSent: Long,
        bytesReceived: Long,
        durationMs: Long,
        succeeded: Boolean,
        isEstimatedPayload: Boolean = category.isEstimatedPayload,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val safeSent = bytesSent.coerceAtLeast(0L)
        val safeReceived = bytesReceived.coerceAtLeast(0L)
        val safeDuration = durationMs.coerceAtLeast(0L)
        val cleanLabel = label
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .trim()
            .ifBlank { category.label }
            .take(MAX_LABEL_LEN)

        synchronized(lock) {
            val current = _snapshot.value
            val entry = NetworkUsageEntry(
                id = nextId++,
                timestampMs = timestampMs,
                category = category,
                label = cleanLabel,
                bytesSent = safeSent,
                bytesReceived = safeReceived,
                durationMs = safeDuration,
                succeeded = succeeded,
                isEstimatedPayload = isEstimatedPayload
            )

            val prevCat = current.categoryTotals[category] ?: CategoryUsageTotals()
            val updatedCategories = current.categoryTotals.toMutableMap().apply {
                put(
                    category,
                    prevCat.copy(
                        sentBytes = prevCat.sentBytes + safeSent,
                        receivedBytes = prevCat.receivedBytes + safeReceived,
                        requests = prevCat.requests + 1,
                        failedRequests = prevCat.failedRequests + if (succeeded) 0 else 1
                    )
                )
            }

            val updatedEntries = (listOf(entry) + current.recentEntries).take(MAX_RECENT_ENTRIES)
            val updated = NetworkUsageSnapshot(
                totalSentBytes = current.totalSentBytes + safeSent,
                totalReceivedBytes = current.totalReceivedBytes + safeReceived,
                totalRequests = current.totalRequests + 1,
                failedRequests = current.failedRequests + if (succeeded) 0 else 1,
                categoryTotals = updatedCategories,
                recentEntries = updatedEntries,
                sinceTimestampMs = if (current.sinceTimestampMs == 0L) timestampMs else current.sinceTimestampMs
            )
            _snapshot.value = updated
            persistLocked(updated)
        }
    }

    fun clear() {
        synchronized(lock) {
            nextId = 1L
            val empty = NetworkUsageSnapshot()
            _snapshot.value = empty
            runCatching {
                prefs?.edit()?.remove(KEY_SNAPSHOT_JSON)?.apply()
            }.onFailure { e ->
                Log.w(TAG, "Failed to clear network usage log", e)
            }
        }
    }

    private fun loadInitial(): NetworkUsageSnapshot {
        val raw = runCatching { prefs?.getString(KEY_SNAPSHOT_JSON, null) }.getOrNull()
            ?: return NetworkUsageSnapshot()
        if (raw.isBlank()) return NetworkUsageSnapshot()

        return runCatching {
            val root = JSONObject(raw)
            val catMap = mutableMapOf<NetworkUsageCategory, CategoryUsageTotals>()
            val catsObj = root.optJSONObject("categories")
            if (catsObj != null) {
                for (category in NetworkUsageCategory.entries) {
                    val obj = catsObj.optJSONObject(category.name) ?: continue
                    catMap[category] = CategoryUsageTotals(
                        sentBytes = obj.optLong("sent", 0L).coerceAtLeast(0L),
                        receivedBytes = obj.optLong("received", 0L).coerceAtLeast(0L),
                        requests = obj.optInt("requests", 0).coerceAtLeast(0),
                        failedRequests = obj.optInt("failed", 0).coerceAtLeast(0)
                    )
                }
            }

            val entries = mutableListOf<NetworkUsageEntry>()
            val entriesArr = root.optJSONArray("entries")
            var maxId = 0L
            if (entriesArr != null) {
                for (i in 0 until entriesArr.length()) {
                    val item = entriesArr.optJSONObject(i) ?: continue
                    val cat = NetworkUsageCategory.entries.find { it.name == item.optString("category") }
                        ?: continue
                    val id = item.optLong("id", (i + 1).toLong()).coerceAtLeast(1L)
                    if (id > maxId) maxId = id
                    entries.add(
                        NetworkUsageEntry(
                            id = id,
                            timestampMs = item.optLong("ts", 0L).coerceAtLeast(0L),
                            category = cat,
                            label = item.optString("label", cat.label).take(MAX_LABEL_LEN),
                            bytesSent = item.optLong("sent", 0L).coerceAtLeast(0L),
                            bytesReceived = item.optLong("received", 0L).coerceAtLeast(0L),
                            durationMs = item.optLong("durationMs", 0L).coerceAtLeast(0L),
                            succeeded = item.optBoolean("ok", true),
                            isEstimatedPayload = item.optBoolean("estimated", cat.isEstimatedPayload)
                        )
                    )
                }
            }
            nextId = maxId + 1L

            NetworkUsageSnapshot(
                totalSentBytes = root.optLong("totalSent", 0L).coerceAtLeast(0L),
                totalReceivedBytes = root.optLong("totalReceived", 0L).coerceAtLeast(0L),
                totalRequests = root.optInt("totalRequests", 0).coerceAtLeast(0),
                failedRequests = root.optInt("failedRequests", 0).coerceAtLeast(0),
                categoryTotals = catMap,
                recentEntries = entries.take(MAX_RECENT_ENTRIES),
                sinceTimestampMs = root.optLong("sinceTs", 0L).coerceAtLeast(0L)
            )
        }.onFailure { e ->
            Log.w(TAG, "Failed to restore network usage log", e)
        }.getOrDefault(NetworkUsageSnapshot())
    }

    private fun persistLocked(snapshot: NetworkUsageSnapshot) {
        val target = prefs ?: return
        runCatching {
            val catsObj = JSONObject()
            for ((cat, totals) in snapshot.categoryTotals) {
                catsObj.put(
                    cat.name,
                    JSONObject()
                        .put("sent", totals.sentBytes)
                        .put("received", totals.receivedBytes)
                        .put("requests", totals.requests)
                        .put("failed", totals.failedRequests)
                )
            }
            val entriesArr = JSONArray()
            for (entry in snapshot.recentEntries.take(MAX_RECENT_ENTRIES)) {
                entriesArr.put(
                    JSONObject()
                        .put("id", entry.id)
                        .put("ts", entry.timestampMs)
                        .put("category", entry.category.name)
                        .put("label", entry.label)
                        .put("sent", entry.bytesSent)
                        .put("received", entry.bytesReceived)
                        .put("durationMs", entry.durationMs)
                        .put("ok", entry.succeeded)
                        .put("estimated", entry.isEstimatedPayload)
                )
            }
            val root = JSONObject()
                .put("totalSent", snapshot.totalSentBytes)
                .put("totalReceived", snapshot.totalReceivedBytes)
                .put("totalRequests", snapshot.totalRequests)
                .put("failedRequests", snapshot.failedRequests)
                .put("sinceTs", snapshot.sinceTimestampMs)
                .put("categories", catsObj)
                .put("entries", entriesArr)

            target.edit().putString(KEY_SNAPSHOT_JSON, root.toString()).apply()
        }.onFailure { e ->
            Log.w(TAG, "Failed to persist network usage log", e)
        }
    }

    companion object {
        private val PT_BR: Locale = Locale.forLanguageTag("pt-BR")

        fun utf8Size(text: String?): Long =
            text?.toByteArray(Charsets.UTF_8)?.size?.toLong() ?: 0L

        fun urlRequestBytes(urlString: String, method: String = "GET", bodyBytes: Long = 0L): Long {
            val requestLineBytes = utf8Size("$method $urlString HTTP/1.1\r\n")
            return requestLineBytes + bodyBytes.coerceAtLeast(0L)
        }

        fun formatBytes(bytes: Long): String {
            val safe = bytes.coerceAtLeast(0L)
            return when {
                safe < 1024L -> "$safe B"
                safe < 1024L * 1024L -> String.format(PT_BR, "%.1f KB", safe / 1024.0)
                safe < 1024L * 1024L * 1024L -> String.format(PT_BR, "%.2f MB", safe / (1024.0 * 1024.0))
                else -> String.format(PT_BR, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
            }
        }
    }
}
