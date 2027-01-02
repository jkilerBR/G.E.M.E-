package com.example.browser

enum class BrowserSearchEngine(
    val id: String,
    val displayName: String,
    val baseQueryUrl: String?
) {
    GOOGLE("google", "Google", "https://www.google.com/search?q="),
    BING("bing", "Bing", "https://www.bing.com/search?q="),
    DUCKDUCKGO("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q="),
    CUSTOM("custom", "Personalizado", null),
    NONE("none", "Nenhum (só URLs)", null)
}

enum class SitePermissionPolicy(val label: String) {
    DENY("Bloquear"),
    ASK("Perguntar"),
    ALLOW("Permitir")
}

data class SitePermissionSettings(
    val javascriptEnabled: Boolean = true,
    val allowFirstPartyCookies: Boolean = true,
    val geolocationPolicy: SitePermissionPolicy = SitePermissionPolicy.DENY,
    val mediaPolicy: SitePermissionPolicy = SitePermissionPolicy.DENY,
    val originOverrides: Map<String, SitePermissionPolicy> = emptyMap()
)

enum class BrowserDownloadStatus(val label: String) {
    STARTED("Iniciado"),
    BLOCKED("Bloqueado"),
    FAILED("Falhou")
}

data class BrowserDownloadItem(
    val id: String,
    val filename: String,
    val url: String,
    val mimeType: String,
    val status: BrowserDownloadStatus,
    val startedAtMs: Long = System.currentTimeMillis(),
    val downloadManagerId: Long = -1L
)

data class BrowserQuickShortcut(
    val title: String,
    val url: String,
    val domainLabel: String
)

data class BrowserLink(
    val title: String,
    val url: String
)

data class BrowserTabState(
    val id: String,
    val title: String = "Início",
    val url: String = BrowserModelsDefaults.HOME_URL,
    val isPrivate: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isSuspended: Boolean = false,
    val rendererCrashed: Boolean = false,
    val lastActiveAtMs: Long = System.currentTimeMillis(),
    val errorMessage: String? = null,
    val sslBlocked: Boolean = false,
    val extractedText: String = "",
    val extractedLinks: List<BrowserLink> = emptyList(),
    val lastSummary: String? = null
) {
    val isHomePage: Boolean
        get() = url == BrowserModelsDefaults.HOME_URL || url == BrowserModelsDefaults.BLANK_URL
}

data class BrowserBookmark(
    val id: String,
    val title: String,
    val url: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class BrowserHistoryEntry(
    val id: String,
    val title: String,
    val url: String,
    val visitedAtMs: Long = System.currentTimeMillis()
)

data class BrowserDownloadRequest(
    val url: String,
    val userAgent: String,
    val contentDisposition: String,
    val mimeType: String,
    val contentLength: Long,
    val suggestedFilename: String
)

sealed interface BrowserAuthorizationRequest {
    data class Download(val request: BrowserDownloadRequest) : BrowserAuthorizationRequest
    data class SaveKnowledge(
        val title: String,
        val url: String,
        val summary: String
    ) : BrowserAuthorizationRequest
    data class Navigate(
        val url: String,
        val reason: String
    ) : BrowserAuthorizationRequest
    data class OpenExternalApp(
        val url: String,
        val schemeLabel: String
    ) : BrowserAuthorizationRequest
}

data class BrowserUiState(
    val tabs: List<BrowserTabState>,
    val activeTabId: String,
    val addressInput: String = "",
    val bookmarks: List<BrowserBookmark> = emptyList(),
    val history: List<BrowserHistoryEntry> = emptyList(),
    val downloads: List<BrowserDownloadItem> = emptyList(),
    val darkModeEnabled: Boolean = true,
    val selectedSearchEngine: BrowserSearchEngine = BrowserSearchEngine.GOOGLE,
    val customSearchTemplate: String = "",
    val permissionSettings: SitePermissionSettings = SitePermissionSettings(),
    val engineLabel: String = "Android WebView (Chromium)",
    val engineVersion: String? = null,
    val isSummarizing: Boolean = false,
    val isResearching: Boolean = false,
    val statusBanner: String? = null,
    val statusBannerIsError: Boolean = false,
    val aiInsightTitle: String? = null,
    val aiInsightBody: String? = null,
    val aiInsightLinks: List<BrowserLink> = emptyList(),
    val aiInsightUrl: String? = null,
    val pendingAuthorization: BrowserAuthorizationRequest? = null,
    val navigationNonce: Long = 0L,
    val reloadNonce: Long = 0L,
    val backNonce: Long = 0L,
    val forwardNonce: Long = 0L,
    val extractNonce: Long = 0L,
    val extractForAnalysis: Boolean = false,
    val clearWebDataNonce: Long = 0L
) {
    val activeTab: BrowserTabState
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

    val isCurrentBookmarked: Boolean
        get() {
            val currentUrl = activeTab.url.trim()
            return currentUrl.isNotBlank() &&
                !activeTab.isHomePage &&
                bookmarks.any { it.url.equals(currentUrl, ignoreCase = true) }
        }
}

object BrowserModelsDefaults {
    const val HOME_URL = "assistente://home"
    const val BLANK_URL = "about:blank"
    const val START_URL = HOME_URL
    const val MAX_TABS = 6
    const val MAX_BOOKMARKS = 60
    const val MAX_HISTORY = 120
    const val MAX_DOWNLOADS = 40
    const val MAX_EXTRACTED_CHARS = 6_000
    const val MAX_EXTRACTED_LINKS = 20

    val defaultShortcuts: List<BrowserQuickShortcut> = listOf(
        BrowserQuickShortcut("Wikipédia", "https://pt.wikipedia.org/wiki/Wikip%C3%A9dia:P%C3%A1gina_principal", "wikipedia.org"),
        BrowserQuickShortcut("Android Dev", "https://developer.android.com", "developer.android.com"),
        BrowserQuickShortcut("Kotlin", "https://kotlinlang.org/docs/home.html", "kotlinlang.org"),
        BrowserQuickShortcut("GitHub", "https://github.com", "github.com")
    )
}
