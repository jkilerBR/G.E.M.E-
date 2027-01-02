package com.example.browser

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.webkit.WebView
import androidx.core.net.toUri
import com.example.agent.WebResearchEngine
import com.example.ai.DarkAiRepository
import com.example.cognitive.WebKnowledgeEngine
import com.example.model.WebSourceLink
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

private const val TAG = "BrowserManager"

/**
 * Coordinates ASSISTENTE BROWSER (Android System WebView / Chromium-based):
 * tabs & RAM suspension, private browsing isolation, configurable search engines,
 * download records, site permissions, bookmarks/history, and isolated AI tools.
 */
class BrowserManager(
    private val context: Context? = null,
    private val repository: BrowserRepository? = null,
    private val webResearchEngine: WebResearchEngine? = null,
    private val aiRepository: DarkAiRepository? = null,
    private val webKnowledgeEngine: WebKnowledgeEngine? = null,
    private val onSaveMemory: (suspend (title: String, content: String, url: String) -> Unit)? = null,
    private val allowWebSearchProvider: () -> Boolean = { true },
    private val isOnlineProvider: () -> Boolean = { true },
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val initialTab = BrowserTabState(
        id = "tab_home",
        title = "Início",
        url = BrowserModelsDefaults.HOME_URL
    )
    private val tabSavedBundles = LinkedHashMap<String, Bundle>()

    private val detectedEngineVersion: String? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && context != null) {
            WebView.getCurrentWebViewPackage()?.versionName
        } else {
            null
        }
    }.getOrNull()

    private val _uiState = MutableStateFlow(
        BrowserUiState(
            tabs = listOf(initialTab),
            activeTabId = initialTab.id,
            addressInput = "",
            engineLabel = "Android WebView (Chromium)",
            engineVersion = detectedEngineVersion
        )
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    init {
        repository?.let { repo ->
            scope.launch {
                val persisted = runCatching { repo.loadOnce() }.getOrNull() ?: return@launch
                _uiState.update { state ->
                    state.copy(
                        bookmarks = persisted.bookmarks,
                        history = persisted.history,
                        downloads = persisted.downloads,
                        darkModeEnabled = persisted.darkModeEnabled,
                        selectedSearchEngine = persisted.selectedSearchEngine,
                        customSearchTemplate = persisted.customSearchTemplate,
                        permissionSettings = persisted.permissionSettings
                    )
                }
            }
        }
    }

    fun getSavedBundle(tabId: String): Bundle? = tabSavedBundles[tabId]

    fun putSavedBundle(tabId: String, bundle: Bundle) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId }
        if (tab?.isPrivate == true) return
        tabSavedBundles[tabId] = bundle
    }

    fun updateAddressInput(text: String) {
        _uiState.update { it.copy(addressInput = text) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null, statusBannerIsError = false) }
    }

    fun clearAiInsight() {
        _uiState.update {
            it.copy(
                aiInsightTitle = null,
                aiInsightBody = null,
                aiInsightLinks = emptyList(),
                aiInsightUrl = null
            )
        }
    }

    fun showBanner(message: String, isError: Boolean = false) {
        _uiState.update { it.copy(statusBanner = message, statusBannerIsError = isError) }
    }

    fun goHome() {
        navigateActiveTab(BrowserModelsDefaults.HOME_URL)
    }

    fun selectSearchEngine(engine: BrowserSearchEngine, customTemplate: String = _uiState.value.customSearchTemplate): Boolean {
        if (engine == BrowserSearchEngine.CUSTOM) {
            val check = BrowserSecurityPolicy.validateCustomSearchTemplate(customTemplate)
            if (check is UrlValidationResult.Blocked) {
                showBanner(check.reason, isError = true)
                return false
            }
        }
        val cleanTemplate = customTemplate.trim()
        _uiState.update {
            it.copy(
                selectedSearchEngine = engine,
                customSearchTemplate = cleanTemplate,
                statusBanner = "Mecanismo de pesquisa: ${engine.displayName}.",
                statusBannerIsError = false
            )
        }
        repository?.let { repo ->
            scope.launch { runCatching { repo.saveSearchEngine(engine, cleanTemplate) } }
        }
        return true
    }

    fun updatePermissionSettings(transform: (SitePermissionSettings) -> SitePermissionSettings) {
        _uiState.update { state ->
            val next = transform(state.permissionSettings)
            repository?.let { repo ->
                scope.launch { runCatching { repo.savePermissions(next) } }
            }
            state.copy(
                permissionSettings = next,
                statusBanner = "Política de permissões atualizada.",
                statusBannerIsError = false
            )
        }
    }

    fun submitAddressOrSearch(rawInput: String = _uiState.value.addressInput): Boolean {
        val state = _uiState.value
        val validation = BrowserSecurityPolicy.validateUserInputOrUrl(
            rawInput = rawInput,
            allowWebSearch = allowWebSearchProvider(),
            searchEngine = state.selectedSearchEngine,
            customSearchTemplate = state.customSearchTemplate
        )
        return when (validation) {
            is UrlValidationResult.Allowed -> {
                navigateActiveTab(validation.normalizedUrl)
                true
            }
            is UrlValidationResult.ExternalScheme -> {
                _uiState.update {
                    it.copy(
                        pendingAuthorization = BrowserAuthorizationRequest.OpenExternalApp(
                            url = validation.url,
                            schemeLabel = validation.scheme
                        )
                    )
                }
                false
            }
            is UrlValidationResult.Blocked -> {
                showBanner(validation.reason, isError = true)
                false
            }
        }
    }

    fun requestAiNavigation(
        rawTarget: String,
        reason: String,
        requireConfirmation: Boolean = true
    ): Boolean {
        val state = _uiState.value
        val validation = BrowserSecurityPolicy.validateUserInputOrUrl(
            rawInput = rawTarget,
            allowWebSearch = allowWebSearchProvider(),
            searchEngine = state.selectedSearchEngine,
            customSearchTemplate = state.customSearchTemplate
        )
        return when (validation) {
            is UrlValidationResult.Allowed -> {
                if (requireConfirmation) {
                    _uiState.update {
                        it.copy(
                            pendingAuthorization = BrowserAuthorizationRequest.Navigate(
                                url = validation.normalizedUrl,
                                reason = reason
                            )
                        )
                    }
                } else {
                    navigateActiveTab(validation.normalizedUrl)
                }
                true
            }
            is UrlValidationResult.ExternalScheme -> {
                _uiState.update {
                    it.copy(
                        pendingAuthorization = BrowserAuthorizationRequest.OpenExternalApp(
                            url = validation.url,
                            schemeLabel = validation.scheme
                        )
                    )
                }
                false
            }
            is UrlValidationResult.Blocked -> {
                showBanner(validation.reason, isError = true)
                false
            }
        }
    }

    fun navigateActiveTab(safeUrl: String) {
        val validated = BrowserSecurityPolicy.validateNavigationUrl(safeUrl)
        if (validated !is UrlValidationResult.Allowed) {
            val reason = (validated as? UrlValidationResult.Blocked)?.reason ?: "URL bloqueada."
            showBanner(reason, isError = true)
            return
        }
        val isHome = validated.normalizedUrl == BrowserModelsDefaults.HOME_URL
        val now = System.currentTimeMillis()
        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == state.activeTabId) {
                    tab.copy(
                        url = validated.normalizedUrl,
                        title = if (isHome) "Início" else tab.title,
                        isLoading = !isHome && validated.normalizedUrl != BrowserModelsDefaults.BLANK_URL,
                        progress = if (!isHome && validated.normalizedUrl != BrowserModelsDefaults.BLANK_URL) 10 else 0,
                        isSuspended = false,
                        rendererCrashed = false,
                        sslBlocked = false,
                        errorMessage = null,
                        lastActiveAtMs = now
                    )
                } else tab
            }
            state.copy(
                tabs = updatedTabs,
                addressInput = if (isHome) "" else validated.normalizedUrl,
                statusBanner = null,
                statusBannerIsError = false,
                navigationNonce = state.navigationNonce + 1L
            )
        }
    }

    fun goBack() {
        _uiState.update { it.copy(backNonce = it.backNonce + 1L) }
    }

    fun goForward() {
        _uiState.update { it.copy(forwardNonce = it.forwardNonce + 1L) }
    }

    fun reload() {
        val active = _uiState.value.activeTab
        if (active.isHomePage) return
        _uiState.update { state ->
            if (!isOnlineProvider()) {
                state.copy(
                    statusBanner = "Sem conexão no momento. Exibindo conteúdo disponível.",
                    statusBannerIsError = true
                )
            } else if (active.rendererCrashed) {
                tabSavedBundles.remove(active.id)
                val updated = state.tabs.map { tab ->
                    if (tab.id == active.id) {
                        tab.copy(
                            rendererCrashed = false,
                            isSuspended = false,
                            isLoading = true,
                            progress = 10,
                            errorMessage = null
                        )
                    } else tab
                }
                state.copy(
                    tabs = updated,
                    statusBanner = null,
                    statusBannerIsError = false
                )
            } else {
                state.copy(reloadNonce = state.reloadNonce + 1L, statusBanner = null)
            }
        }
    }

    fun openNewTab(
        initialUrl: String = BrowserModelsDefaults.HOME_URL,
        isPrivate: Boolean = false
    ) {
        val validated = BrowserSecurityPolicy.validateNavigationUrl(initialUrl)
        val safeUrl = if (validated is UrlValidationResult.Allowed) {
            validated.normalizedUrl
        } else {
            BrowserModelsDefaults.HOME_URL
        }
        val now = System.currentTimeMillis()
        val newTab = BrowserTabState(
            id = "tab_${UUID.randomUUID().toString().take(8)}",
            title = if (isPrivate) "Aba privada" else if (safeUrl == BrowserModelsDefaults.HOME_URL) "Início" else "Carregando…",
            url = safeUrl,
            isPrivate = isPrivate,
            isSuspended = false,
            lastActiveAtMs = now
        )
        _uiState.update { state ->
            val currentList = if (state.tabs.size >= BrowserModelsDefaults.MAX_TABS) {
                val oldestInactive = state.tabs
                    .filter { it.id != state.activeTabId }
                    .minByOrNull { it.lastActiveAtMs }
                if (oldestInactive != null) {
                    tabSavedBundles.remove(oldestInactive.id)
                    state.tabs.filterNot { it.id == oldestInactive.id }
                } else state.tabs
            } else state.tabs
            val suspended = currentList.map { it.copy(isSuspended = true) }
            state.copy(
                tabs = suspended + newTab,
                activeTabId = newTab.id,
                addressInput = if (newTab.isHomePage) "" else newTab.url,
                statusBanner = if (isPrivate) "Aba privada: histórico e dados não serão salvos." else if (state.tabs.size >= BrowserModelsDefaults.MAX_TABS) {
                    "Limite de ${BrowserModelsDefaults.MAX_TABS} abas: a aba mais antiga foi fechada para economizar RAM."
                } else null,
                navigationNonce = state.navigationNonce + 1L
            )
        }
    }

    fun selectTab(tabId: String) {
        val now = System.currentTimeMillis()
        _uiState.update { state ->
            if (state.activeTabId == tabId) return@update state
            val target = state.tabs.firstOrNull { it.id == tabId } ?: return@update state
            val updated = state.tabs.map { tab ->
                if (tab.id == tabId) tab.copy(isSuspended = false, lastActiveAtMs = now)
                else tab.copy(isSuspended = true)
            }
            state.copy(
                tabs = updated,
                activeTabId = target.id,
                addressInput = if (target.isHomePage) "" else target.url,
                statusBanner = null
            )
        }
    }

    fun closeTab(tabId: String) {
        val closingTab = _uiState.value.tabs.firstOrNull { it.id == tabId }
        tabSavedBundles.remove(tabId)
        _uiState.update { state ->
            val clearNonce = if (closingTab?.isPrivate == true) state.clearWebDataNonce + 1L else state.clearWebDataNonce
            if (state.tabs.size <= 1) {
                val reset = BrowserTabState(
                    id = "tab_${UUID.randomUUID().toString().take(8)}",
                    title = "Início",
                    url = BrowserModelsDefaults.HOME_URL
                )
                return@update state.copy(
                    tabs = listOf(reset),
                    activeTabId = reset.id,
                    addressInput = "",
                    clearWebDataNonce = clearNonce
                )
            }
            val remaining = state.tabs.filterNot { it.id == tabId }
            val nextActive = if (state.activeTabId == tabId) remaining.last() else remaining.first { it.id == state.activeTabId }
            val adjusted = remaining.map { it.copy(isSuspended = it.id != nextActive.id) }
            state.copy(
                tabs = adjusted,
                activeTabId = nextActive.id,
                addressInput = if (nextActive.isHomePage) "" else nextActive.url,
                clearWebDataNonce = clearNonce
            )
        }
    }

    fun suspendAllTabsForBackground() {
        _uiState.update { state ->
            state.copy(tabs = state.tabs.map { it.copy(isSuspended = true, isLoading = false) })
        }
    }

    fun resumeActiveTab() {
        val now = System.currentTimeMillis()
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == state.activeTabId) tab.copy(isSuspended = false, lastActiveAtMs = now) else tab
                }
            )
        }
    }

    fun onPageStarted(tabId: String, url: String) {
        _uiState.update { state ->
            val updated = state.tabs.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        url = url,
                        isLoading = true,
                        progress = 12,
                        sslBlocked = false,
                        errorMessage = null
                    )
                } else tab
            }
            state.copy(
                tabs = updated,
                addressInput = if (tabId == state.activeTabId) url else state.addressInput
            )
        }
    }

    fun onProgressChanged(tabId: String, progress: Int, canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update { state ->
            val updated = state.tabs.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        progress = progress.coerceIn(0, 100),
                        isLoading = progress < 100,
                        canGoBack = canGoBack,
                        canGoForward = canGoForward
                    )
                } else tab
            }
            state.copy(tabs = updated)
        }
    }

    fun onPageFinished(
        tabId: String,
        url: String,
        title: String,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) {
        val cleanTitle = title.trim().ifBlank { url }
        val validated = BrowserSecurityPolicy.validateNavigationUrl(url)
        _uiState.update { state ->
            val currentTab = state.tabs.firstOrNull { it.id == tabId }
            val updated = state.tabs.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        url = url,
                        title = cleanTitle.take(140),
                        isLoading = false,
                        progress = 100,
                        canGoBack = canGoBack,
                        canGoForward = canGoForward
                    )
                } else tab
            }
            val shouldRecordHistory = currentTab?.isPrivate != true &&
                url != BrowserModelsDefaults.BLANK_URL &&
                url != BrowserModelsDefaults.HOME_URL &&
                validated is UrlValidationResult.Allowed
            val newHistory = if (shouldRecordHistory) {
                val entry = BrowserHistoryEntry(
                    id = "hist_${System.currentTimeMillis()}_${url.hashCode()}",
                    title = cleanTitle.take(140),
                    url = (validated as UrlValidationResult.Allowed).normalizedUrl,
                    visitedAtMs = System.currentTimeMillis()
                )
                val deduped = state.history.filterNot {
                    it.url.equals(entry.url, ignoreCase = true) &&
                        (entry.visitedAtMs - it.visitedAtMs) < 30_000L
                }
                (listOf(entry) + deduped).take(BrowserModelsDefaults.MAX_HISTORY)
            } else {
                state.history
            }
            if (newHistory !== state.history) {
                repository?.let { repo -> scope.launch { runCatching { repo.saveHistory(newHistory) } } }
            }
            state.copy(
                tabs = updated,
                history = newHistory,
                addressInput = if (tabId == state.activeTabId) url else state.addressInput
            )
        }
    }

    fun onSslError(tabId: String, host: String) {
        _uiState.update { state ->
            val msg = "Certificado SSL inválido para $host. Conexão bloqueada por segurança."
            val updated = state.tabs.map { tab ->
                if (tab.id == tabId) tab.copy(isLoading = false, sslBlocked = true, errorMessage = msg) else tab
            }
            state.copy(tabs = updated, statusBanner = msg, statusBannerIsError = true)
        }
    }

    fun onPageError(tabId: String, description: String) {
        _uiState.update { state ->
            val msg = description.ifBlank { "Não foi possível carregar a página." }
            val updated = state.tabs.map { tab ->
                if (tab.id == tabId) tab.copy(isLoading = false, errorMessage = msg) else tab
            }
            state.copy(tabs = updated, statusBanner = msg, statusBannerIsError = true)
        }
    }

    fun onRenderProcessCrash(tabId: String, didCrash: Boolean = false) {
        tabSavedBundles.remove(tabId)
        val detailMessage = if (didCrash) {
            "O motor de renderização encontrou uma falha inesperada e foi encerrado com segurança."
        } else {
            "A aba foi encerrada pelo sistema para liberar memória."
        }
        _uiState.update { state ->
            val updated = state.tabs.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        isSuspended = true,
                        rendererCrashed = true,
                        isLoading = false,
                        progress = 0,
                        errorMessage = detailMessage
                    )
                } else tab
            }
            state.copy(
                tabs = updated,
                statusBanner = if (didCrash) "Aba encerrada após falha do renderizador." else "Página suspensa pelo sistema para liberar memória.",
                statusBannerIsError = true
            )
        }
    }

    fun toggleBookmarkCurrent() {
        val tab = _uiState.value.activeTab
        if (tab.isHomePage ||
            BrowserSecurityPolicy.validateNavigationUrl(tab.url) !is UrlValidationResult.Allowed
        ) {
            showBanner("Não é possível favoritar esta página.", isError = true)
            return
        }
        _uiState.update { state ->
            val exists = state.bookmarks.any { it.url.equals(tab.url, ignoreCase = true) }
            val next = if (exists) {
                state.bookmarks.filterNot { it.url.equals(tab.url, ignoreCase = true) }
            } else {
                val bm = BrowserBookmark(
                    id = "bm_${System.currentTimeMillis()}",
                    title = tab.title.ifBlank { tab.url }.take(140),
                    url = tab.url
                )
                (listOf(bm) + state.bookmarks).take(BrowserModelsDefaults.MAX_BOOKMARKS)
            }
            repository?.let { repo -> scope.launch { runCatching { repo.saveBookmarks(next) } } }
            state.copy(
                bookmarks = next,
                statusBanner = if (exists) "Removido dos favoritos." else "Salvo nos favoritos.",
                statusBannerIsError = false
            )
        }
    }

    fun removeBookmark(id: String) {
        _uiState.update { state ->
            val next = state.bookmarks.filterNot { it.id == id }
            repository?.let { repo -> scope.launch { runCatching { repo.saveBookmarks(next) } } }
            state.copy(bookmarks = next)
        }
    }

    fun clearHistory() {
        _uiState.update { state ->
            repository?.let { repo -> scope.launch { runCatching { repo.clearHistory() } } }
            state.copy(
                history = emptyList(),
                statusBanner = "Histórico local do navegador limpo.",
                statusBannerIsError = false
            )
        }
    }

    fun clearWebCacheAndCookies() {
        _uiState.update {
            it.copy(
                clearWebDataNonce = it.clearWebDataNonce + 1L,
                statusBanner = "Cache, cookies e dados temporários removidos.",
                statusBannerIsError = false
            )
        }
    }

    fun toggleDarkMode() {
        _uiState.update { state ->
            val next = !state.darkModeEnabled
            repository?.let { repo -> scope.launch { runCatching { repo.setDarkMode(next) } } }
            state.copy(darkModeEnabled = next)
        }
    }

    fun requestDownload(
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String,
        contentLength: Long
    ) {
        if (!BrowserSecurityPolicy.isSafeDownloadUrl(url)) {
            showBanner("Download bloqueado: URL insegura ou inválida.", isError = true)
            return
        }
        val rawName = contentDisposition
            .substringAfter("filename=", missingDelimiterValue = "")
            .trim()
            .trim('"')
            .ifBlank { url.substringAfterLast('/').substringBefore('?') }
        val safeName = BrowserSecurityPolicy.sanitizeFilename(rawName, fallback = "arquivo")
        _uiState.update {
            it.copy(
                pendingAuthorization = BrowserAuthorizationRequest.Download(
                    BrowserDownloadRequest(
                        url = url,
                        userAgent = userAgent,
                        contentDisposition = contentDisposition,
                        mimeType = mimeType,
                        contentLength = contentLength,
                        suggestedFilename = safeName
                    )
                )
            )
        }
    }

    fun removeDownloadRecord(id: String) {
        _uiState.update { state ->
            val next = state.downloads.filterNot { it.id == id }
            repository?.let { repo -> scope.launch { runCatching { repo.saveDownloads(next) } } }
            state.copy(downloads = next)
        }
    }

    fun openSystemDownloads() {
        val ctx = context ?: return
        runCatching {
            val intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
        }.onFailure {
            showBanner("Gerenciador de downloads do sistema indisponível.", isError = true)
        }
    }

    fun requestExtractAndSummarize() {
        if (_uiState.value.activeTab.isHomePage) {
            showBanner("Abra uma página HTTPS antes de resumir.", isError = true)
            return
        }
        _uiState.update {
            it.copy(
                isSummarizing = true,
                extractForAnalysis = false,
                extractNonce = it.extractNonce + 1L,
                statusBanner = null
            )
        }
    }

    fun requestExtractAndAnalyze() {
        if (_uiState.value.activeTab.isHomePage) {
            showBanner("Abra uma página HTTPS antes de analisar.", isError = true)
            return
        }
        _uiState.update {
            it.copy(
                isSummarizing = true,
                extractForAnalysis = true,
                extractNonce = it.extractNonce + 1L,
                statusBanner = null
            )
        }
    }

    fun onExtractedJsonFromWebView(rawJsonResult: String?) {
        val activeTab = _uiState.value.activeTab
        val forAnalysis = _uiState.value.extractForAnalysis
        val parsed = parseExtractedPayload(rawJsonResult)
        val safeText = BrowserSecurityPolicy.sanitizeExtractedText(parsed.first)
        val safeLinks = parsed.second
            .filter { BrowserSecurityPolicy.validateNavigationUrl(it.url) is UrlValidationResult.Allowed }
            .take(BrowserModelsDefaults.MAX_EXTRACTED_LINKS)

        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == state.activeTabId) tab.copy(extractedText = safeText, extractedLinks = safeLinks) else tab
                }
            )
        }

        if (safeText.isBlank()) {
            if (allowWebSearchProvider() && webResearchEngine != null &&
                BrowserSecurityPolicy.isSafeDownloadUrl(activeTab.url)
            ) {
                scope.launch {
                    val result = webResearchEngine.readWebpage(activeTab.url)
                    result.fold(
                        onSuccess = { page ->
                            processExtractedContent(page.title, page.url, page.textExcerpt, safeLinks, forAnalysis)
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    isSummarizing = false,
                                    statusBanner = err.message ?: "Não foi possível ler a página.",
                                    statusBannerIsError = true
                                )
                            }
                        }
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSummarizing = false,
                        statusBanner = "Nenhum texto legível encontrado nesta página.",
                        statusBannerIsError = true
                    )
                }
            }
            return
        }
        processExtractedContent(activeTab.title, activeTab.url, safeText, safeLinks, forAnalysis)
    }

    fun processExtractedContent(
        title: String,
        url: String,
        rawText: String,
        links: List<BrowserLink>,
        isAnalysis: Boolean = false
    ) {
        val cleanText = BrowserSecurityPolicy.sanitizeExtractedText(rawText)
        if (cleanText.isBlank()) {
            _uiState.update { it.copy(isSummarizing = false, statusBanner = "Página vazia.", statusBannerIsError = true) }
            return
        }
        scope.launch {
            val resultText: String = if (isOnlineProvider() && aiRepository != null) {
                val goal = if (isAnalysis) {
                    BrowserSecurityPolicy.buildAnalysisGoal()
                } else {
                    "Resuma de forma clara e objetiva os principais pontos desta página em português."
                }
                val prompt = BrowserSecurityPolicy.buildIsolatedWebPrompt(
                    title = title,
                    url = url,
                    rawPageText = cleanText,
                    links = links,
                    userGoal = goal
                )
                aiRepository.summarizeUntrustedWebPage(prompt).getOrElse {
                    buildLocalExtractiveSummary(cleanText)
                }
            } else {
                buildLocalExtractiveSummary(cleanText)
            }
            val labelPrefix = if (isAnalysis) "Análise" else "Resumo"
            _uiState.update { state ->
                val updatedTabs = state.tabs.map { tab ->
                    if (tab.id == state.activeTabId) tab.copy(lastSummary = resultText, extractedText = cleanText, extractedLinks = links) else tab
                }
                state.copy(
                    tabs = updatedTabs,
                    isSummarizing = false,
                    aiInsightTitle = "$labelPrefix: ${title.ifBlank { "Página atual" }.take(56)}",
                    aiInsightBody = resultText,
                    aiInsightLinks = links,
                    aiInsightUrl = url
                )
            }
        }
    }

    fun showLinksFromCurrentPage() {
        val tab = _uiState.value.activeTab
        if (tab.isHomePage) {
            showBanner("Abra uma página HTTPS para extrair links.", isError = true)
            return
        }
        if (tab.extractedLinks.isEmpty()) {
            requestExtractAndSummarize()
            return
        }
        _uiState.update {
            it.copy(
                aiInsightTitle = "Links relevantes (${tab.extractedLinks.size})",
                aiInsightBody = "Links HTTPS verificados extraídos da página atual:",
                aiInsightLinks = tab.extractedLinks,
                aiInsightUrl = tab.url
            )
        }
    }

    fun compareSources(rawTopic: String = "") {
        if (!allowWebSearchProvider()) {
            showBanner("Pesquisa web desativada nas configurações do assistente.", isError = true)
            return
        }
        val query = rawTopic.trim().ifBlank {
            val t = _uiState.value.activeTab.title
            if (_uiState.value.activeTab.isHomePage || t == "Início") _uiState.value.addressInput.trim() else t
        }
        if (query.isBlank()) {
            showBanner("Digite um tema na barra de endereço ou abra um artigo para comparar fontes.", isError = true)
            return
        }
        val engine = webResearchEngine ?: run {
            showBanner("Motor de pesquisa indisponível offline.", isError = true)
            return
        }
        _uiState.update { it.copy(isResearching = true, statusBanner = null) }
        scope.launch {
            val report = runCatching { engine.researchTopic(query, readTopPage = false) }.getOrNull()
            if (report == null) {
                _uiState.update {
                    it.copy(
                        isResearching = false,
                        statusBanner = "Falha ao comparar fontes. Verifique a conexão.",
                        statusBannerIsError = true
                    )
                }
                return@launch
            }
            val links = report.sources.mapNotNull { src ->
                if (BrowserSecurityPolicy.validateNavigationUrl(src.url) is UrlValidationResult.Allowed) {
                    BrowserLink(src.title.ifBlank { src.domain }, src.url)
                } else null
            }
            val body = buildString {
                appendLine(report.summary)
                if (report.contradictions.isNotEmpty()) {
                    appendLine("\nDivergências detectadas:")
                    report.contradictions.take(3).forEach { c ->
                        appendLine("• ${c.sourceA} (${c.claimA}) vs ${c.sourceB} (${c.claimB})")
                    }
                }
                if (report.sources.isNotEmpty()) {
                    appendLine("\nFontes analisadas:")
                    report.sources.take(4).forEach { s ->
                        appendLine("• ${s.domain}: ${s.title.take(70)}")
                    }
                }
            }.trim()
            _uiState.update {
                it.copy(
                    isResearching = false,
                    aiInsightTitle = "Comparação: ${query.take(44)}",
                    aiInsightBody = body,
                    aiInsightLinks = links,
                    aiInsightUrl = links.firstOrNull()?.url
                )
            }
        }
    }

    fun requestSaveCurrentToMemory() {
        val tab = _uiState.value.activeTab
        val summary = tab.lastSummary ?: _uiState.value.aiInsightBody ?: buildLocalExtractiveSummary(tab.extractedText)
        if (summary.isBlank() || tab.isHomePage || BrowserSecurityPolicy.validateNavigationUrl(tab.url) !is UrlValidationResult.Allowed) {
            showBanner("Leia ou resuma a página antes de salvar na memória.", isError = true)
            return
        }
        _uiState.update {
            it.copy(
                pendingAuthorization = BrowserAuthorizationRequest.SaveKnowledge(
                    title = tab.title.ifBlank { tab.url }.take(120),
                    url = tab.url,
                    summary = summary.take(800)
                )
            )
        }
    }

    fun requestOpenExternalBrowser(url: String) {
        val validation = BrowserSecurityPolicy.validateNavigationUrl(url)
        when (validation) {
            is UrlValidationResult.Allowed -> {
                if (validation.normalizedUrl == BrowserModelsDefaults.BLANK_URL ||
                    validation.normalizedUrl == BrowserModelsDefaults.HOME_URL
                ) return
                openExternalIntent(validation.normalizedUrl)
            }
            is UrlValidationResult.ExternalScheme -> {
                _uiState.update {
                    it.copy(
                        pendingAuthorization = BrowserAuthorizationRequest.OpenExternalApp(
                            url = validation.url,
                            schemeLabel = validation.scheme
                        )
                    )
                }
            }
            is UrlValidationResult.Blocked -> showBanner(validation.reason, isError = true)
        }
    }

    fun confirmPendingAuthorization() {
        val request = _uiState.value.pendingAuthorization ?: return
        _uiState.update { it.copy(pendingAuthorization = null) }
        when (request) {
            is BrowserAuthorizationRequest.Download -> enqueueSafeDownload(request.request)
            is BrowserAuthorizationRequest.SaveKnowledge -> saveAuthorizedKnowledge(request)
            is BrowserAuthorizationRequest.Navigate -> navigateActiveTab(request.url)
            is BrowserAuthorizationRequest.OpenExternalApp -> openExternalIntent(request.url)
        }
    }

    fun dismissPendingAuthorization() {
        _uiState.update {
            it.copy(
                pendingAuthorization = null,
                statusBanner = "Ação cancelada pelo usuário.",
                statusBannerIsError = false
            )
        }
    }

    private fun enqueueSafeDownload(req: BrowserDownloadRequest) {
        val ctx = context ?: return
        if (!BrowserSecurityPolicy.isSafeDownloadUrl(req.url)) {
            showBanner("Download bloqueado por segurança.", isError = true)
            return
        }
        var dmId = -1L
        var status = BrowserDownloadStatus.STARTED
        runCatching {
            val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: throw IllegalStateException("DownloadManager indisponível.")
            val request = DownloadManager.Request(req.url.toUri())
                .setMimeType(req.mimeType.ifBlank { null })
                .addRequestHeader("User-Agent", req.userAgent)
                .setTitle(req.suggestedFilename)
                .setDescription("Download autorizado • ASSISTENTE BROWSER")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, req.suggestedFilename)
            dmId = dm.enqueue(request)
            showBanner("Download iniciado: ${req.suggestedFilename}")
        }.onFailure { err ->
            status = BrowserDownloadStatus.FAILED
            Log.w(TAG, "Download enqueue failed", err)
            showBanner("Não foi possível iniciar o download: ${err.message ?: "erro interno"}", isError = true)
        }
        if (!_uiState.value.activeTab.isPrivate) {
            val item = BrowserDownloadItem(
                id = "dl_${System.currentTimeMillis()}",
                filename = req.suggestedFilename,
                url = req.url,
                mimeType = req.mimeType,
                status = status,
                downloadManagerId = dmId
            )
            _uiState.update { state ->
                val next = (listOf(item) + state.downloads).take(BrowserModelsDefaults.MAX_DOWNLOADS)
                repository?.let { repo -> scope.launch { runCatching { repo.saveDownloads(next) } } }
                state.copy(downloads = next)
            }
        }
    }

    private fun saveAuthorizedKnowledge(req: BrowserAuthorizationRequest.SaveKnowledge) {
        scope.launch {
            val source = WebSourceLink(title = req.title, uri = req.url, publishedAt = null)
            val saved = withContext(ioDispatcher) {
                runCatching {
                    webKnowledgeEngine?.consolidateSources(
                        query = req.title,
                        sources = listOf(source),
                        responseExcerpt = req.summary
                    )
                    onSaveMemory?.invoke(
                        "Web: ${req.title.take(80)}",
                        "${req.summary.take(500)}\nFonte: ${req.url}",
                        req.url
                    )
                    true
                }.onFailure { Log.w(TAG, "Failed saving web knowledge", it) }
                    .getOrDefault(false)
            }
            showBanner(
                if (saved) "Conhecimento autorizado salvo na memória local."
                else "Não foi possível salvar na memória.",
                isError = !saved
            )
        }
    }

    private fun openExternalIntent(url: String) {
        val ctx = context ?: return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
        }.onFailure {
            showBanner("Nenhum aplicativo disponível para abrir este link.", isError = true)
        }
    }

    companion object {
        internal fun parseExtractedPayload(rawJsonResult: String?): Pair<String, List<BrowserLink>> {
            if (rawJsonResult.isNullOrBlank()) return "" to emptyList()
            return runCatching {
                val decoded = if (rawJsonResult.startsWith("\"") && rawJsonResult.endsWith("\"")) {
                    JSONObject("{\"v\":$rawJsonResult}").getString("v")
                } else {
                    rawJsonResult
                }
                val obj = JSONObject(decoded)
                val text = obj.optString("text").orEmpty()
                val arr = obj.optJSONArray("links")
                val links = mutableListOf<BrowserLink>()
                if (arr != null) {
                    for (i in 0 until arr.length().coerceAtMost(BrowserModelsDefaults.MAX_EXTRACTED_LINKS)) {
                        val item = arr.optJSONObject(i) ?: continue
                        val url = item.optString("url").orEmpty()
                        val title = item.optString("title").orEmpty()
                        if (url.startsWith("https://") && title.isNotBlank()) {
                            links.add(BrowserLink(title, url))
                        }
                    }
                }
                text to links
            }.getOrDefault("" to emptyList())
        }

        internal fun buildLocalExtractiveSummary(text: String): String {
            val clean = BrowserSecurityPolicy.sanitizeExtractedText(text, 2_500)
            if (clean.isBlank()) return ""
            val sentences = clean.split(Regex("(?<=[.!?])\\s+")).filter { it.length >= 25 }
            return if (sentences.isNotEmpty()) {
                "Resumo local (offline): " + sentences.take(4).joinToString(" ").take(560)
            } else {
                "Resumo local (offline): " + clean.take(420)
            }
        }
    }
}
