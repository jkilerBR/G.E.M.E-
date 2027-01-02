package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.browser.BrowserManager
import com.example.browser.BrowserModelsDefaults
import com.example.browser.BrowserSecurityPolicy
import com.example.browser.BrowserUiState
import com.example.browser.SitePermissionSettings
import com.example.browser.UrlValidationResult
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.DeepSpaceVoid
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloCyanSoft
import com.example.ui.theme.HoloViolet
import com.example.ui.theme.TextMuted

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    uiState: BrowserUiState,
    browserManager: BrowserManager,
    onCloseBrowser: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTab = uiState.activeTab
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showLibrarySheet by remember { mutableStateOf(false) }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    var showPermissionsSheet by remember { mutableStateOf(false) }
    var showSearchSettingsSheet by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(lifecycleOwner) {
        browserManager.resumeActiveTab()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    webViewRef?.takeIf { it.tag != WEBVIEW_TAG_RENDERER_GONE }?.onPause()
                    browserManager.suspendAllTabsForBackground()
                }
                Lifecycle.Event.ON_RESUME -> {
                    browserManager.resumeActiveTab()
                    webViewRef?.takeIf { it.tag != WEBVIEW_TAG_RENDERER_GONE }?.onResume()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            webViewRef?.let { wv ->
                if (wv.tag != WEBVIEW_TAG_RENDERER_GONE) {
                    if (!activeTab.isPrivate && !activeTab.rendererCrashed) {
                        val stateBundle = Bundle()
                        runCatching { wv.saveState(stateBundle) }
                        browserManager.putSavedBundle(activeTab.id, stateBundle)
                    }
                    runCatching {
                        wv.stopLoading()
                        wv.onPause()
                    }
                }
            }
            browserManager.suspendAllTabsForBackground()
        }
    }

    BackHandler(enabled = true) {
        val wv = webViewRef
        when {
            showTabsSheet -> showTabsSheet = false
            showLibrarySheet -> showLibrarySheet = false
            showDownloadsSheet -> showDownloadsSheet = false
            showPermissionsSheet -> showPermissionsSheet = false
            showSearchSettingsSheet -> showSearchSettingsSheet = false
            uiState.aiInsightBody != null -> browserManager.clearAiInsight()
            wv != null && wv.canGoBack() -> wv.goBack()
            !activeTab.isHomePage -> browserManager.goHome()
            else -> onCloseBrowser()
        }
    }

    LaunchedEffect(uiState.navigationNonce) {
        if (uiState.navigationNonce > 0L) {
            val target = activeTab.url
            if (!activeTab.isHomePage && BrowserSecurityPolicy.validateNavigationUrl(target) is UrlValidationResult.Allowed) {
                webViewRef?.loadUrl(target)
            }
        }
    }
    LaunchedEffect(uiState.reloadNonce) {
        if (uiState.reloadNonce > 0L) webViewRef?.reload()
    }
    LaunchedEffect(uiState.backNonce) {
        if (uiState.backNonce > 0L && webViewRef?.canGoBack() == true) webViewRef?.goBack()
    }
    LaunchedEffect(uiState.forwardNonce) {
        if (uiState.forwardNonce > 0L && webViewRef?.canGoForward() == true) webViewRef?.goForward()
    }
    LaunchedEffect(uiState.extractNonce) {
        if (uiState.extractNonce > 0L) {
            val wv = webViewRef
            if (wv == null) {
                browserManager.onExtractedJsonFromWebView(null)
            } else {
                wv.evaluateJavascript(BrowserSecurityPolicy.SAFE_READ_PAGE_JS) { result ->
                    browserManager.onExtractedJsonFromWebView(result)
                }
            }
        }
    }
    LaunchedEffect(uiState.clearWebDataNonce) {
        if (uiState.clearWebDataNonce > 0L) {
            runCatching {
                webViewRef?.takeIf { it.tag != WEBVIEW_TAG_RENDERER_GONE }?.let { wv ->
                    wv.clearCache(true)
                    wv.clearFormData()
                }
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
            }
        }
    }
    LaunchedEffect(uiState.darkModeEnabled) {
        webViewRef?.settings?.let { applyWebViewDarkMode(it, uiState.darkModeEnabled) }
    }
    LaunchedEffect(uiState.permissionSettings, activeTab.isPrivate) {
        webViewRef?.let { wv ->
            applySitePermissions(wv, uiState.permissionSettings, activeTab.isPrivate)
        }
    }

    val barAccent = if (activeTab.isPrivate) HoloViolet else HoloCyan

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceVoid)
            .testTag("browser_screen")
    ) {
        Surface(color = DeepSpaceSurface, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onCloseBrowser,
                        modifier = Modifier.testTag("browser_close_button")
                    ) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.cd_browser_close), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(DeepSpaceSurfaceHigh)
                            .border(
                                width = 1.dp,
                                color = when {
                                    activeTab.sslBlocked -> ErrorCoral.copy(alpha = 0.7f)
                                    activeTab.isPrivate -> HoloViolet.copy(alpha = 0.65f)
                                    else -> HoloBorder
                                },
                                shape = RoundedCornerShape(22.dp)
                            )
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when {
                                activeTab.sslBlocked -> Icons.Rounded.GppBad
                                activeTab.isPrivate -> Icons.Rounded.PrivacyTip
                                else -> Icons.Rounded.Lock
                            },
                            contentDescription = when {
                                activeTab.sslBlocked -> "SSL bloqueado"
                                activeTab.isPrivate -> "Modo privado"
                                else -> "Conexão segura HTTPS"
                            },
                            tint = when {
                                activeTab.sslBlocked -> ErrorCoral
                                activeTab.isPrivate -> HoloViolet
                                else -> EmeraldOnline
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            value = uiState.addressInput,
                            onValueChange = browserManager::updateAddressInput,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(barAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    focusManager.clearFocus()
                                    browserManager.submitAddressOrSearch()
                                }
                            ),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (uiState.addressInput.isBlank()) {
                                        Text(
                                            text = "ASSISTENTE BROWSER • URL ou busca",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("browser_address_input")
                        )
                        IconButton(
                            onClick = {
                                focusManager.clearFocus()
                                browserManager.submitAddressOrSearch()
                            },
                            modifier = Modifier.testTag("browser_go_button")
                        ) {
                            Icon(Icons.Rounded.Search, stringResource(R.string.cd_browser_go), tint = barAccent, modifier = Modifier.size(18.dp))
                        }
                    }

                    Box(modifier = Modifier.testTag("browser_tabs_button")) {
                        IconButton(onClick = { showTabsSheet = true }) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(24.dp)
                                    .border(1.4.dp, barAccent, RoundedCornerShape(6.dp))
                            ) {
                                Text("${uiState.tabs.size}", style = MaterialTheme.typography.labelSmall, color = barAccent)
                            }
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("browser_menu_button")
                        ) {
                            Icon(Icons.Rounded.MoreVert, stringResource(R.string.cd_browser_menu), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = DeepSpaceSurfaceHigh
                        ) {
                            DropdownMenuItem(
                                text = { Text("Nova aba privada") },
                                leadingIcon = { Icon(Icons.Rounded.PrivacyTip, null, tint = HoloViolet) },
                                onClick = {
                                    showOverflowMenu = false
                                    browserManager.openNewTab(isPrivate = true)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Favoritos e histórico") },
                                leadingIcon = { Icon(Icons.Rounded.History, null, tint = HoloCyan) },
                                onClick = {
                                    showOverflowMenu = false
                                    showLibrarySheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Downloads (${uiState.downloads.size})") },
                                leadingIcon = { Icon(Icons.Rounded.Download, null, tint = HoloCyanSoft) },
                                onClick = {
                                    showOverflowMenu = false
                                    showDownloadsSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Mecanismo: ${uiState.selectedSearchEngine.displayName}") },
                                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = HoloCyan) },
                                onClick = {
                                    showOverflowMenu = false
                                    showSearchSettingsSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Permissões de sites") },
                                leadingIcon = { Icon(Icons.Rounded.Security, null, tint = HoloCyanSoft) },
                                onClick = {
                                    showOverflowMenu = false
                                    showPermissionsSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (uiState.darkModeEnabled) "Desativar modo escuro" else "Ativar modo escuro") },
                                leadingIcon = {
                                    Icon(
                                        if (uiState.darkModeEnabled) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                        null,
                                        tint = HoloCyanSoft
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    browserManager.toggleDarkMode()
                                }
                            )
                            if (!activeTab.isHomePage) {
                                DropdownMenuItem(
                                    text = { Text("Abrir no navegador externo") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurface) },
                                    onClick = {
                                        showOverflowMenu = false
                                        browserManager.requestOpenExternalBrowser(activeTab.url)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Limpar cache e cookies") },
                                leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null, tint = ErrorCoral) },
                                onClick = {
                                    showOverflowMenu = false
                                    browserManager.clearWebCacheAndCookies()
                                }
                            )
                        }
                    }
                }

                // Compact Navigation + AI Action Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(onClick = browserManager::goHome, modifier = Modifier.testTag("browser_home_button")) {
                        Icon(Icons.Rounded.Home, contentDescription = "Início", tint = barAccent)
                    }
                    IconButton(
                        onClick = browserManager::goBack,
                        enabled = activeTab.canGoBack,
                        modifier = Modifier.testTag("browser_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Voltar",
                            tint = if (activeTab.canGoBack) MaterialTheme.colorScheme.onSurface else TextMuted
                        )
                    }
                    IconButton(
                        onClick = browserManager::goForward,
                        enabled = activeTab.canGoForward,
                        modifier = Modifier.testTag("browser_forward_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Avançar",
                            tint = if (activeTab.canGoForward) MaterialTheme.colorScheme.onSurface else TextMuted
                        )
                    }
                    IconButton(
                        onClick = browserManager::reload,
                        enabled = !activeTab.isHomePage,
                        modifier = Modifier.testTag("browser_reload_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Atualizar", tint = if (!activeTab.isHomePage) HoloCyanSoft else TextMuted)
                    }
                    IconButton(
                        onClick = browserManager::toggleBookmarkCurrent,
                        enabled = !activeTab.isHomePage,
                        modifier = Modifier.testTag("browser_bookmark_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.isCurrentBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Favoritar página",
                            tint = when {
                                activeTab.isHomePage -> TextMuted
                                uiState.isCurrentBookmarked -> HoloCyan
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    BrowserActionChip(
                        icon = Icons.Rounded.AutoAwesome,
                        label = if (uiState.isSummarizing) "Lendo…" else "Resumir",
                        onClick = browserManager::requestExtractAndSummarize,
                        testTag = "browser_ai_summarize_chip"
                    )
                    BrowserActionChip(
                        icon = Icons.Rounded.Psychology,
                        label = "Analisar",
                        onClick = browserManager::requestExtractAndAnalyze,
                        testTag = "browser_ai_analyze_chip"
                    )
                    BrowserActionChip(
                        icon = Icons.Rounded.CompareArrows,
                        label = if (uiState.isResearching) "Comparando…" else "Fontes",
                        onClick = { browserManager.compareSources() },
                        testTag = "browser_ai_compare_chip"
                    )
                    BrowserActionChip(
                        icon = Icons.Rounded.Link,
                        label = "Links",
                        onClick = browserManager::showLinksFromCurrentPage,
                        testTag = "browser_ai_links_chip"
                    )
                    BrowserActionChip(
                        icon = Icons.Rounded.Save,
                        label = "Salvar",
                        onClick = browserManager::requestSaveCurrentToMemory,
                        testTag = "browser_ai_save_chip"
                    )
                }

                if (activeTab.isLoading && activeTab.progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { activeTab.progress / 100f },
                        color = barAccent,
                        trackColor = ElectricBlueContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .testTag("browser_loading_bar")
                    )
                }
            }
        }

        AnimatedVisibility(visible = !uiState.statusBanner.isNullOrBlank()) {
            uiState.statusBanner?.let { msg ->
                Surface(
                    color = if (uiState.statusBannerIsError) ErrorCoral.copy(alpha = 0.16f) else ElectricBlueContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (uiState.statusBannerIsError) ErrorCoral else HoloCyanSoft,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = browserManager::clearBanner) {
                            Text("OK", color = HoloCyan)
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = !uiState.aiInsightBody.isNullOrBlank()) {
            BrowserAiInsightCard(
                uiState = uiState,
                onDismiss = browserManager::clearAiInsight,
                onSaveToMemory = browserManager::requestSaveCurrentToMemory,
                onOpenLink = { url -> browserManager.navigateActiveTab(url) }
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (activeTab.isHomePage) {
                BrowserHomePage(
                    uiState = uiState,
                    onNavigate = browserManager::navigateActiveTab,
                    onSearch = browserManager::submitAddressOrSearch,
                    onCompareSources = browserManager::compareSources,
                    onOpenLibrary = { showLibrarySheet = true },
                    onOpenDownloads = { showDownloadsSheet = true },
                    onOpenPermissions = { showPermissionsSheet = true },
                    onOpenSearchSettings = { showSearchSettingsSheet = true },
                    onOpenPrivateTab = { browserManager.openNewTab(isPrivate = true) }
                )
            } else if (activeTab.rendererCrashed) {
                BrowserRendererRecoveryCard(
                    message = activeTab.errorMessage
                        ?: "A aba foi encerrada pelo sistema para liberar memória.",
                    onReload = browserManager::reload,
                    onGoHome = browserManager::goHome
                )
            } else {
                key(activeTab.id) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("browser_webview"),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                configureHardenedWebView(
                                    webView = this,
                                    darkModeEnabled = uiState.darkModeEnabled,
                                    permissions = uiState.permissionSettings,
                                    isPrivate = activeTab.isPrivate,
                                    tabId = activeTab.id,
                                    browserManager = browserManager,
                                    onRendererGone = { dead ->
                                        if (webViewRef === dead) webViewRef = null
                                    }
                                )
                                val saved = if (!activeTab.isPrivate) browserManager.getSavedBundle(activeTab.id) else null
                                if (saved != null && !saved.isEmpty) {
                                    restoreState(saved)
                                } else if (BrowserSecurityPolicy.validateNavigationUrl(activeTab.url) is UrlValidationResult.Allowed) {
                                    loadUrl(activeTab.url)
                                } else {
                                    loadUrl(BrowserModelsDefaults.BLANK_URL)
                                }
                                webViewRef = this
                            }
                        },
                        onRelease = { view ->
                            val alreadyDead = view.tag == WEBVIEW_TAG_RENDERER_GONE
                            if (webViewRef === view) webViewRef = null
                            if (!alreadyDead) {
                                if (activeTab.isPrivate) {
                                    runCatching {
                                        view.clearCache(true)
                                        view.clearHistory()
                                        view.clearFormData()
                                        CookieManager.getInstance().removeSessionCookies(null)
                                    }
                                } else if (!activeTab.rendererCrashed) {
                                    val bundle = Bundle()
                                    runCatching { view.saveState(bundle) }
                                    browserManager.putSavedBundle(activeTab.id, bundle)
                                }
                                runCatching {
                                    view.stopLoading()
                                    view.onPause()
                                    (view.parent as? ViewGroup)?.removeView(view)
                                    view.destroy()
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showTabsSheet) {
        BrowserTabsDialog(
            uiState = uiState,
            onSelectTab = {
                browserManager.selectTab(it)
                showTabsSheet = false
            },
            onCloseTab = browserManager::closeTab,
            onNewTab = {
                browserManager.openNewTab()
                showTabsSheet = false
            },
            onNewPrivateTab = {
                browserManager.openNewTab(isPrivate = true)
                showTabsSheet = false
            },
            onDismiss = { showTabsSheet = false }
        )
    }

    if (showLibrarySheet) {
        BrowserLibraryDialog(
            uiState = uiState,
            onOpenUrl = { url ->
                browserManager.navigateActiveTab(url)
                showLibrarySheet = false
            },
            onRemoveBookmark = browserManager::removeBookmark,
            onClearHistory = browserManager::clearHistory,
            onDismiss = { showLibrarySheet = false }
        )
    }

    if (showDownloadsSheet) {
        BrowserDownloadsDialog(
            uiState = uiState,
            onOpenSystemDownloads = browserManager::openSystemDownloads,
            onRemoveRecord = browserManager::removeDownloadRecord,
            onDismiss = { showDownloadsSheet = false }
        )
    }

    if (showPermissionsSheet) {
        BrowserPermissionsDialog(
            settings = uiState.permissionSettings,
            onUpdate = browserManager::updatePermissionSettings,
            onDismiss = { showPermissionsSheet = false }
        )
    }

    if (showSearchSettingsSheet) {
        BrowserSearchEngineDialog(
            currentEngine = uiState.selectedSearchEngine,
            currentTemplate = uiState.customSearchTemplate,
            onSelect = browserManager::selectSearchEngine,
            onDismiss = { showSearchSettingsSheet = false }
        )
    }

    uiState.pendingAuthorization?.let { request ->
        BrowserAuthorizationDialog(
            request = request,
            onConfirm = browserManager::confirmPendingAuthorization,
            onDismiss = browserManager::dismissPendingAuthorization
        )
    }
}

@Composable
private fun BrowserActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ElectricBlueContainer.copy(alpha = 0.72f))
            .border(1.dp, HoloBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag(testTag)
    ) {
        Icon(icon, contentDescription = label, tint = HoloCyan, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = HoloCyanSoft, maxLines = 1)
    }
}

private const val WEBVIEW_TAG_RENDERER_GONE = "webview_renderer_gone"

@Composable
private fun BrowserRendererRecoveryCard(
    message: String,
    onReload: () -> Unit,
    onGoHome: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepSpaceVoid)
            .padding(24.dp)
            .testTag("browser_renderer_recovery"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(DeepSpaceSurface)
                .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.GppBad,
                contentDescription = "Aba encerrada",
                tint = HoloCyan,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "Aba encerrada com segurança",
                style = MaterialTheme.typography.titleMedium,
                color = HoloCyanSoft
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = HoloCyanSoft.copy(alpha = 0.8f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onGoHome,
                    modifier = Modifier.testTag("browser_recovery_home_button")
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Início")
                }
                Button(
                    onClick = onReload,
                    modifier = Modifier.testTag("browser_recovery_reload_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Recarregar")
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION")
private fun configureHardenedWebView(
    webView: WebView,
    darkModeEnabled: Boolean,
    permissions: SitePermissionSettings,
    isPrivate: Boolean,
    tabId: String,
    browserManager: BrowserManager,
    onRendererGone: (WebView) -> Unit
) {
    val settings = webView.settings
    applySitePermissions(webView, permissions, isPrivate)
    settings.databaseEnabled = false
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.allowFileAccessFromFileURLs = false
    settings.allowUniversalAccessFromFileURLs = false
    settings.saveFormData = false
    settings.setSupportMultipleWindows(false)
    settings.javaScriptCanOpenWindowsAutomatically = false
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    settings.cacheMode = if (isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        settings.safeBrowsingEnabled = true
        webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
    }
    applyWebViewDarkMode(settings, darkModeEnabled)

    // No addJavascriptInterface exposed!

    webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
        browserManager.requestDownload(
            url = url.orEmpty(),
            userAgent = userAgent.orEmpty(),
            contentDisposition = contentDisposition.orEmpty(),
            mimeType = mimetype.orEmpty(),
            contentLength = contentLength
        )
    }

    webView.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            browserManager.onProgressChanged(
                tabId = tabId,
                progress = newProgress,
                canGoBack = view?.canGoBack() ?: false,
                canGoForward = view?.canGoForward() ?: false
            )
        }

        override fun onPermissionRequest(request: PermissionRequest?) {
            // Deny web camera/mic access by default to respect Android privacy
            request?.deny()
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String?,
            callback: GeolocationPermissions.Callback?
        ) {
            callback?.invoke(origin, false, false)
        }
    }

    webView.webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            val targetUrl = request?.url?.toString().orEmpty()
            return when (val result = BrowserSecurityPolicy.validateNavigationUrl(targetUrl)) {
                is UrlValidationResult.Allowed -> {
                    if (result.normalizedUrl == BrowserModelsDefaults.HOME_URL) {
                        browserManager.goHome()
                        true
                    } else false
                }
                is UrlValidationResult.ExternalScheme -> {
                    browserManager.requestOpenExternalBrowser(result.url)
                    true
                }
                is UrlValidationResult.Blocked -> {
                    browserManager.showBanner(result.reason, isError = true)
                    true
                }
            }
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            if (!url.isNullOrBlank()) browserManager.onPageStarted(tabId, url)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            if (!url.isNullOrBlank()) {
                browserManager.onPageFinished(
                    tabId = tabId,
                    url = url,
                    title = view?.title.orEmpty(),
                    canGoBack = view?.canGoBack() ?: false,
                    canGoForward = view?.canGoForward() ?: false
                )
            }
        }

        override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
            handler?.cancel()
            val host = error?.url?.let { runCatching { android.net.Uri.parse(it).host }.getOrNull() }.orEmpty()
            browserManager.onSslError(tabId, host.ifBlank { "site" })
        }

        override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
            if (request?.isForMainFrame == true) {
                browserManager.onPageError(tabId, error?.description?.toString().orEmpty())
            }
        }

        override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
            if (view != null && view.tag != WEBVIEW_TAG_RENDERER_GONE) {
                view.tag = WEBVIEW_TAG_RENDERER_GONE
                onRendererGone(view)
                runCatching {
                    view.stopLoading()
                    (view.parent as? ViewGroup)?.removeView(view)
                    view.destroy()
                }
            }
            val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                detail?.didCrash() == true
            } else {
                false
            }
            browserManager.onRenderProcessCrash(tabId, didCrash = didCrash)
            return true
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun applySitePermissions(
    webView: WebView,
    permissions: SitePermissionSettings,
    isPrivate: Boolean
) {
    webView.settings.javaScriptEnabled = permissions.javascriptEnabled
    webView.settings.domStorageEnabled = !isPrivate
    val cookieManager = CookieManager.getInstance()
    cookieManager.setAcceptCookie(!isPrivate && permissions.allowFirstPartyCookies)
    cookieManager.setAcceptThirdPartyCookies(webView, false)
}

@Suppress("DEPRECATION")
private fun applyWebViewDarkMode(settings: WebSettings, enabled: Boolean) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            settings.isAlgorithmicDarkeningAllowed = enabled
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            settings.forceDark = if (enabled) WebSettings.FORCE_DARK_ON else WebSettings.FORCE_DARK_OFF
        }
    }
}
