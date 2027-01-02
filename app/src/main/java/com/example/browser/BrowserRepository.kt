package com.example.browser

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.browserDataStore by preferencesDataStore(name = "assistente_browser_prefs")

data class BrowserPersistedState(
    val bookmarks: List<BrowserBookmark> = emptyList(),
    val history: List<BrowserHistoryEntry> = emptyList(),
    val downloads: List<BrowserDownloadItem> = emptyList(),
    val darkModeEnabled: Boolean = true,
    val selectedSearchEngine: BrowserSearchEngine = BrowserSearchEngine.GOOGLE,
    val customSearchTemplate: String = "",
    val permissionSettings: SitePermissionSettings = SitePermissionSettings()
)

/**
 * Local DataStore persistence for ASSISTENTE BROWSER preferences, bookmarks,
 * history, download metadata, and permission policies.
 * Intentionally does NOT store cookies, form inputs, passwords, or private tabs.
 */
class BrowserRepository(private val context: Context) {

    private object Keys {
        val BOOKMARKS_JSON = stringPreferencesKey("bookmarks_json")
        val HISTORY_JSON = stringPreferencesKey("history_json")
        val DOWNLOADS_JSON = stringPreferencesKey("downloads_json")
        val DARK_MODE = booleanPreferencesKey("dark_mode_enabled")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine_id")
        val CUSTOM_SEARCH_TEMPLATE = stringPreferencesKey("custom_search_template")
        val PERMISSIONS_JSON = stringPreferencesKey("site_permissions_json")
    }

    val stateFlow: Flow<BrowserPersistedState> = context.browserDataStore.data.map { prefs ->
        val engineId = prefs[Keys.SEARCH_ENGINE]
        val engine = BrowserSearchEngine.entries.firstOrNull { it.id == engineId }
            ?: BrowserSearchEngine.GOOGLE
        BrowserPersistedState(
            bookmarks = decodeBookmarks(prefs[Keys.BOOKMARKS_JSON]),
            history = decodeHistory(prefs[Keys.HISTORY_JSON]),
            downloads = decodeDownloads(prefs[Keys.DOWNLOADS_JSON]),
            darkModeEnabled = prefs[Keys.DARK_MODE] ?: true,
            selectedSearchEngine = engine,
            customSearchTemplate = prefs[Keys.CUSTOM_SEARCH_TEMPLATE].orEmpty(),
            permissionSettings = decodePermissions(prefs[Keys.PERMISSIONS_JSON])
        )
    }

    suspend fun loadOnce(): BrowserPersistedState = stateFlow.first()

    suspend fun saveBookmarks(bookmarks: List<BrowserBookmark>) {
        val safeList = bookmarks
            .filter {
                it.url != BrowserModelsDefaults.HOME_URL &&
                    BrowserSecurityPolicy.validateNavigationUrl(it.url) is UrlValidationResult.Allowed
            }
            .distinctBy { it.url.lowercase() }
            .take(BrowserModelsDefaults.MAX_BOOKMARKS)
        context.browserDataStore.edit { it[Keys.BOOKMARKS_JSON] = encodeBookmarks(safeList) }
    }

    suspend fun saveHistory(history: List<BrowserHistoryEntry>) {
        val safeList = history
            .filter {
                it.url != BrowserModelsDefaults.BLANK_URL &&
                    it.url != BrowserModelsDefaults.HOME_URL &&
                    BrowserSecurityPolicy.validateNavigationUrl(it.url) is UrlValidationResult.Allowed
            }
            .take(BrowserModelsDefaults.MAX_HISTORY)
        context.browserDataStore.edit { it[Keys.HISTORY_JSON] = encodeHistory(safeList) }
    }

    suspend fun saveDownloads(downloads: List<BrowserDownloadItem>) {
        context.browserDataStore.edit {
            it[Keys.DOWNLOADS_JSON] = encodeDownloads(downloads.take(BrowserModelsDefaults.MAX_DOWNLOADS))
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun saveSearchEngine(engine: BrowserSearchEngine, customTemplate: String) {
        context.browserDataStore.edit {
            it[Keys.SEARCH_ENGINE] = engine.id
            it[Keys.CUSTOM_SEARCH_TEMPLATE] = customTemplate.trim().take(240)
        }
    }

    suspend fun savePermissions(settings: SitePermissionSettings) {
        context.browserDataStore.edit { it[Keys.PERMISSIONS_JSON] = encodePermissions(settings) }
    }

    suspend fun clearHistory() {
        context.browserDataStore.edit { it.remove(Keys.HISTORY_JSON) }
    }

    companion object {
        internal fun encodeBookmarks(items: List<BrowserBookmark>): String {
            val arr = JSONArray()
            items.forEach { b ->
                arr.put(
                    JSONObject()
                        .put("id", b.id)
                        .put("title", b.title.take(140))
                        .put("url", b.url.take(512))
                        .put("createdAtMs", b.createdAtMs)
                )
            }
            return arr.toString()
        }

        internal fun decodeBookmarks(raw: String?): List<BrowserBookmark> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                val out = mutableListOf<BrowserBookmark>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").orEmpty()
                    if (url == BrowserModelsDefaults.HOME_URL ||
                        BrowserSecurityPolicy.validateNavigationUrl(url) !is UrlValidationResult.Allowed
                    ) continue
                    out.add(
                        BrowserBookmark(
                            id = obj.optString("id").ifBlank { "bm_$i" },
                            title = obj.optString("title").ifBlank { url },
                            url = url,
                            createdAtMs = obj.optLong("createdAtMs", 0L)
                        )
                    )
                }
                out
            }.getOrDefault(emptyList())
        }

        internal fun encodeHistory(items: List<BrowserHistoryEntry>): String {
            val arr = JSONArray()
            items.forEach { h ->
                arr.put(
                    JSONObject()
                        .put("id", h.id)
                        .put("title", h.title.take(140))
                        .put("url", h.url.take(512))
                        .put("visitedAtMs", h.visitedAtMs)
                )
            }
            return arr.toString()
        }

        internal fun decodeHistory(raw: String?): List<BrowserHistoryEntry> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                val out = mutableListOf<BrowserHistoryEntry>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").orEmpty()
                    if (url == BrowserModelsDefaults.BLANK_URL ||
                        url == BrowserModelsDefaults.HOME_URL ||
                        BrowserSecurityPolicy.validateNavigationUrl(url) !is UrlValidationResult.Allowed
                    ) continue
                    out.add(
                        BrowserHistoryEntry(
                            id = obj.optString("id").ifBlank { "hist_$i" },
                            title = obj.optString("title").ifBlank { url },
                            url = url,
                            visitedAtMs = obj.optLong("visitedAtMs", 0L)
                        )
                    )
                }
                out
            }.getOrDefault(emptyList())
        }

        internal fun encodeDownloads(items: List<BrowserDownloadItem>): String {
            val arr = JSONArray()
            items.forEach { d ->
                arr.put(
                    JSONObject()
                        .put("id", d.id)
                        .put("filename", d.filename.take(120))
                        .put("url", d.url.take(512))
                        .put("mimeType", d.mimeType.take(80))
                        .put("status", d.status.name)
                        .put("startedAtMs", d.startedAtMs)
                        .put("downloadManagerId", d.downloadManagerId)
                )
            }
            return arr.toString()
        }

        internal fun decodeDownloads(raw: String?): List<BrowserDownloadItem> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                val out = mutableListOf<BrowserDownloadItem>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val status = BrowserDownloadStatus.entries.firstOrNull {
                        it.name == obj.optString("status")
                    } ?: BrowserDownloadStatus.STARTED
                    out.add(
                        BrowserDownloadItem(
                            id = obj.optString("id").ifBlank { "dl_$i" },
                            filename = obj.optString("filename").ifBlank { "arquivo" },
                            url = obj.optString("url").orEmpty(),
                            mimeType = obj.optString("mimeType").orEmpty(),
                            status = status,
                            startedAtMs = obj.optLong("startedAtMs", 0L),
                            downloadManagerId = obj.optLong("downloadManagerId", -1L)
                        )
                    )
                }
                out
            }.getOrDefault(emptyList())
        }

        internal fun encodePermissions(settings: SitePermissionSettings): String {
            val obj = JSONObject()
                .put("js", settings.javascriptEnabled)
                .put("cookies1p", settings.allowFirstPartyCookies)
                .put("geo", settings.geolocationPolicy.name)
                .put("media", settings.mediaPolicy.name)
            return obj.toString()
        }

        internal fun decodePermissions(raw: String?): SitePermissionSettings {
            if (raw.isNullOrBlank()) return SitePermissionSettings()
            return runCatching {
                val obj = JSONObject(raw)
                val geo = SitePermissionPolicy.entries.firstOrNull { it.name == obj.optString("geo") }
                    ?: SitePermissionPolicy.DENY
                val media = SitePermissionPolicy.entries.firstOrNull { it.name == obj.optString("media") }
                    ?: SitePermissionPolicy.DENY
                SitePermissionSettings(
                    javascriptEnabled = obj.optBoolean("js", true),
                    allowFirstPartyCookies = obj.optBoolean("cookies1p", true),
                    geolocationPolicy = geo,
                    mediaPolicy = media
                )
            }.getOrDefault(SitePermissionSettings())
        }
    }
}
