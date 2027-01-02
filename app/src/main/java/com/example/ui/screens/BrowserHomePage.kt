package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.browser.BrowserModelsDefaults
import com.example.browser.BrowserSearchEngine
import com.example.browser.BrowserUiState
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.DeepSpaceVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloCyanSoft
import com.example.ui.theme.HoloViolet
import com.example.ui.theme.TextMuted

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BrowserHomePage(
    uiState: BrowserUiState,
    onNavigate: (String) -> Unit,
    onSearch: (String) -> Unit,
    onCompareSources: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSearchSettings: () -> Unit,
    onOpenPrivateTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPrivate = uiState.activeTab.isPrivate
    var homeQuery by remember { mutableStateOf("") }
    val accent = if (isPrivate) HoloViolet else HoloCyan
    val engineSummary = buildString {
        append(uiState.engineLabel)
        if (!uiState.engineVersion.isNullOrBlank()) append(" • v${uiState.engineVersion}")
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to if (isPrivate) Color(0xFF141126) else Color(0xFF071122),
                        0.55f to DeepSpaceVoid,
                        1.0f to Color(0xFF03060B)
                    )
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 22.dp)
            .testTag("browser_home_page")
    ) {
        Spacer(Modifier.height(10.dp))

        // Branded Emblem
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            accent.copy(alpha = 0.28f),
                            ElectricBlueContainer.copy(alpha = 0.72f)
                        )
                    )
                )
                .border(1.4.dp, accent.copy(alpha = 0.65f), CircleShape)
        ) {
            Icon(
                imageVector = if (isPrivate) Icons.Rounded.PrivacyTip else Icons.Rounded.Public,
                contentDescription = "ASSISTENTE BROWSER",
                tint = accent,
                modifier = Modifier.size(30.dp)
            )
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = if (isPrivate) "MODO PRIVADO" else "ASSISTENTE BROWSER",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (isPrivate) {
                "Esta aba não salva histórico, cookies de sessão ou cache."
            } else {
                engineSummary
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (isPrivate) accent else HoloCyanSoft.copy(alpha = 0.85f)
        )

        Spacer(Modifier.height(22.dp))

        // Integrated Search Bar using selected engine (no engine mandatory!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(25.dp))
                .background(DeepSpaceSurfaceHigh)
                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(25.dp))
                .padding(horizontal = 16.dp)
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = homeQuery,
                onValueChange = { homeQuery = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (homeQuery.isNotBlank()) onSearch(homeQuery)
                    }
                ),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (homeQuery.isBlank()) {
                            val hint = when (uiState.selectedSearchEngine) {
                                BrowserSearchEngine.NONE -> "Digite uma URL HTTPS ou use Comparar IA…"
                                else -> "Pesquisar com ${uiState.selectedSearchEngine.displayName} ou digitar URL…"
                            }
                            Text(hint, style = MaterialTheme.typography.bodyMedium, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("browser_home_search_input")
            )
            if (homeQuery.isNotBlank()) {
                Text(
                    text = "Ir",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSearch(homeQuery) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Search engine selector pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(DeepSpaceSurface)
                .border(1.dp, HoloBorder, RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenSearchSettings)
                .padding(horizontal = 12.dp, vertical = 7.dp)
                .testTag("browser_home_engine_button")
        ) {
            Icon(Icons.Rounded.Settings, null, tint = HoloCyanSoft, modifier = Modifier.size(15.dp))
            Text(
                text = "Pesquisa: ${uiState.selectedSearchEngine.displayName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(22.dp))

        // Quick Control Tiles
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            HomeToolChip(
                icon = Icons.Rounded.CompareArrows,
                label = "Comparar fontes",
                accent = ElectricBlueBright,
                onClick = { onCompareSources(homeQuery) },
                testTag = "home_compare_sources_chip"
            )
            HomeToolChip(
                icon = Icons.Rounded.PrivacyTip,
                label = "Aba privada",
                accent = HoloViolet,
                onClick = onOpenPrivateTab,
                testTag = "home_private_tab_chip"
            )
            HomeToolChip(
                icon = Icons.Rounded.Bookmark,
                label = "Favoritos (${uiState.bookmarks.size})",
                accent = HoloCyan,
                onClick = onOpenLibrary,
                testTag = "home_library_chip"
            )
            HomeToolChip(
                icon = Icons.Rounded.Download,
                label = "Downloads (${uiState.downloads.size})",
                accent = HoloCyanSoft,
                onClick = onOpenDownloads,
                testTag = "home_downloads_chip"
            )
            HomeToolChip(
                icon = Icons.Rounded.Security,
                label = "Permissões",
                accent = ElectricBlue,
                onClick = onOpenPermissions,
                testTag = "home_permissions_chip"
            )
        }

        Spacer(Modifier.height(24.dp))

        // Quick Access Sites (bookmarks first, then clean defaults — no DuckDuckGo promo)
        val shortcuts = remember(uiState.bookmarks) {
            val fromBookmarks = uiState.bookmarks.take(4).map {
                Pair(it.title, it.url)
            }
            if (fromBookmarks.size >= 4) fromBookmarks else {
                fromBookmarks + BrowserModelsDefaults.defaultShortcuts
                    .filter { d -> fromBookmarks.none { it.second == d.url } }
                    .take(4 - fromBookmarks.size)
                    .map { it.title to it.url }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ACESSO RÁPIDO",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            shortcuts.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { (title, url) ->
                        Surface(
                            color = DeepSpaceSurface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, HoloBorder, RoundedCornerShape(14.dp))
                                .clickable { onNavigate(url) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Icon(Icons.Rounded.Public, null, tint = accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = url.removePrefix("https://").substringBefore('/'),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Surface(
            color = ElectricBlueContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, HoloBorder, RoundedCornerShape(12.dp))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = HoloCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Motor honesto: usa Android System WebView (Chromium) com SSL estrito, zero bridges JS inseguros e isolamento de conteúdo para IA.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HomeToolChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(DeepSpaceSurfaceHigh)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag(testTag)
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
