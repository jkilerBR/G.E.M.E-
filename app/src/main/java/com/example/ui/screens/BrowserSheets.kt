package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.browser.BrowserAuthorizationRequest
import com.example.browser.BrowserSearchEngine
import com.example.browser.BrowserUiState
import com.example.browser.SitePermissionPolicy
import com.example.browser.SitePermissionSettings
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.DeepSpaceVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloCyanSoft
import com.example.ui.theme.HoloViolet
import com.example.ui.theme.TextMuted

@Composable
internal fun BrowserAiInsightCard(
    uiState: BrowserUiState,
    onDismiss: () -> Unit,
    onSaveToMemory: () -> Unit,
    onOpenLink: (String) -> Unit
) {
    Surface(
        color = DeepSpaceSurfaceHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .border(1.dp, HoloCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .testTag("browser_ai_insight_card")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = HoloCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = uiState.aiInsightTitle ?: "Leitura da IA",
                    style = MaterialTheme.typography.labelLarge,
                    color = HoloCyanSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Fechar resumo", tint = TextMuted)
                }
            }
            Text(
                text = uiState.aiInsightBody.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 10,
                overflow = TextOverflow.Ellipsis
            )
            if (uiState.aiInsightLinks.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                uiState.aiInsightLinks.take(4).forEach { link ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenLink(link.url) }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Link, null, tint = HoloCyan, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = link.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = HoloCyanSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(
                    onClick = onSaveToMemory,
                    modifier = Modifier.testTag("browser_save_insight_button")
                ) {
                    Icon(Icons.Rounded.Save, null, tint = HoloCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Salvar na Memória", color = HoloCyan)
                }
            }
        }
    }
}

@Composable
internal fun BrowserTabsDialog(
    uiState: BrowserUiState,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepSpaceSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Abas (${uiState.tabs.size})", modifier = Modifier.weight(1f))
                TextButton(onClick = onNewPrivateTab) {
                    Icon(Icons.Rounded.PrivacyTip, null, tint = HoloViolet, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Privada", color = HoloViolet)
                }
                TextButton(onClick = onNewTab) {
                    Icon(Icons.Rounded.Add, null, tint = HoloCyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Nova", color = HoloCyan)
                }
            }
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 320.dp)
            ) {
                items(uiState.tabs, key = { it.id }) { tab ->
                    val isActive = tab.id == uiState.activeTabId
                    val borderTint = when {
                        isActive && tab.isPrivate -> HoloViolet
                        isActive -> HoloCyan
                        else -> HoloBorder
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isActive) ElectricBlueContainer else DeepSpaceSurfaceHigh)
                            .border(1.dp, borderTint, RoundedCornerShape(12.dp))
                            .clickable { onSelectTab(tab.id) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (tab.isPrivate) {
                                    Icon(Icons.Rounded.PrivacyTip, null, tint = HoloViolet, modifier = Modifier.size(14.dp))
                                }
                                Text(
                                    text = tab.title.ifBlank { "Início" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (tab.isHomePage) "ASSISTENTE BROWSER" else tab.url.removePrefix("https://").take(34),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (!isActive && tab.isSuspended) {
                                    Text("• Suspensa", style = MaterialTheme.typography.labelSmall, color = AmberWarning)
                                }
                            }
                        }
                        IconButton(onClick = { onCloseTab(tab.id) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Fechar aba", tint = TextMuted)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar", color = HoloCyan) }
        }
    )
}

@Composable
internal fun BrowserLibraryDialog(
    uiState: BrowserUiState,
    onOpenUrl: (String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepSpaceSurface,
        title = {
            TabRow(selectedTabIndex = selectedTab, containerColor = DeepSpaceVoid, contentColor = HoloCyan) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Favoritos (${uiState.bookmarks.size})") },
                    icon = { Icon(Icons.Rounded.Bookmark, null, modifier = Modifier.size(16.dp)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Histórico (${uiState.history.size})") },
                    icon = { Icon(Icons.Rounded.History, null, modifier = Modifier.size(16.dp)) }
                )
            }
        },
        text = {
            if (selectedTab == 0) {
                if (uiState.bookmarks.isEmpty()) {
                    Text("Nenhum favorito salvo ainda.", color = TextMuted)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.heightIn(max = 300.dp)) {
                        items(uiState.bookmarks, key = { it.id }) { bm ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DeepSpaceSurfaceHigh)
                                    .clickable { onOpenUrl(bm.url) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(bm.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                    Text(bm.url.removePrefix("https://"), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                                IconButton(onClick = { onRemoveBookmark(bm.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remover favorito", tint = ErrorCoral)
                                }
                            }
                        }
                    }
                }
            } else {
                if (uiState.history.isEmpty()) {
                    Text("Nenhum registro no histórico local.", color = TextMuted)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.heightIn(max = 300.dp)) {
                        items(uiState.history, key = { it.id }) { entry ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DeepSpaceSurfaceHigh)
                                    .clickable { onOpenUrl(entry.url) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                Text(entry.url.removePrefix("https://"), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (selectedTab == 1 && uiState.history.isNotEmpty()) {
                TextButton(onClick = onClearHistory) { Text("Limpar histórico", color = ErrorCoral) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar", color = HoloCyan) }
        }
    )
}

@Composable
internal fun BrowserDownloadsDialog(
    uiState: BrowserUiState,
    onOpenSystemDownloads: () -> Unit,
    onRemoveRecord: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepSpaceSurface,
        icon = { Icon(Icons.Rounded.Download, null, tint = HoloCyan) },
        title = { Text("Downloads (${uiState.downloads.size})") },
        text = {
            if (uiState.downloads.isEmpty()) {
                Text("Nenhum download autorizado registrado.", color = TextMuted, style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.heightIn(max = 280.dp)) {
                    items(uiState.downloads, key = { it.id }) { dl ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(DeepSpaceSurfaceHigh)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dl.filename, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${dl.status.label} • ${dl.url.removePrefix("https://").substringBefore('/')}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (dl.status.name == "STARTED") EmeraldOnline else ErrorCoral
                                )
                            }
                            IconButton(onClick = { onRemoveRecord(dl.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remover registro", tint = TextMuted)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenSystemDownloads) { Text("Pasta Downloads", color = HoloCyanSoft) }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar", color = HoloCyan) }
        }
    )
}

@Composable
internal fun BrowserSearchEngineDialog(
    currentEngine: BrowserSearchEngine,
    currentTemplate: String,
    onSelect: (BrowserSearchEngine, String) -> Boolean,
    onDismiss: () -> Unit
) {
    var selected by remember { mutableStateOf(currentEngine) }
    var customInput by remember { mutableStateOf(currentTemplate) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepSpaceSurface,
        icon = { Icon(Icons.Rounded.Search, null, tint = HoloCyan) },
        title = { Text("Mecanismo de pesquisa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Nenhum mecanismo é obrigatório. Você pode alternar ou usar apenas URLs/IA.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Spacer(Modifier.height(4.dp))
                BrowserSearchEngine.entries.forEach { engine ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selected = engine }
                            .padding(vertical = 2.dp)
                    ) {
                        RadioButton(
                            selected = selected == engine,
                            onClick = { selected = engine },
                            colors = RadioButtonDefaults.colors(selectedColor = HoloCyan)
                        )
                        Text(engine.displayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (selected == BrowserSearchEngine.CUSTOM) {
                    OutlinedTextField(
                        value = customInput,
                        onValueChange = { customInput = it },
                        label = { Text("Template HTTPS com {query}") },
                        placeholder = { Text("https://exemplo.com/busca?q={query}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = TextMuted) }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (onSelect(selected, customInput)) onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
            ) {
                Text("Salvar")
            }
        }
    )
}

@Composable
internal fun BrowserPermissionsDialog(
    settings: SitePermissionSettings,
    onUpdate: ((SitePermissionSettings) -> SitePermissionSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val hasMic = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val hasCamera = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepSpaceSurface,
        icon = { Icon(Icons.Rounded.Security, null, tint = HoloCyan) },
        title = { Text("Gerenciador de permissões") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Status Android: Microfone (${if (hasMic) "Concedido" else "Negado"}) • Câmera (${if (hasCamera) "Concedida" else "Negada"})",
                    style = MaterialTheme.typography.labelSmall,
                    color = HoloCyanSoft
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("JavaScript em sites", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.javascriptEnabled,
                        onCheckedChange = { enabled -> onUpdate { it.copy(javascriptEnabled = enabled) } }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Cookies primários", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.allowFirstPartyCookies,
                        onCheckedChange = { enabled -> onUpdate { it.copy(allowFirstPartyCookies = enabled) } }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Geolocalização", style = MaterialTheme.typography.bodySmall)
                        Text("Bloqueada por padrão", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    TextButton(
                        onClick = {
                            onUpdate {
                                val next = if (it.geolocationPolicy == SitePermissionPolicy.DENY) SitePermissionPolicy.ASK else SitePermissionPolicy.DENY
                                it.copy(geolocationPolicy = next)
                            }
                        }
                    ) {
                        Text(settings.geolocationPolicy.label, color = HoloCyan)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Câmera e microfone web", style = MaterialTheme.typography.bodySmall)
                        Text("Exige permissão Android", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    TextButton(
                        onClick = {
                            onUpdate {
                                val next = if (it.mediaPolicy == SitePermissionPolicy.DENY) SitePermissionPolicy.ASK else SitePermissionPolicy.DENY
                                it.copy(mediaPolicy = next)
                            }
                        }
                    ) {
                        Text(settings.mediaPolicy.label, color = HoloCyan)
                    }
                }
                Text(
                    "Cookies de terceiros, pontes JS nativas e acesso a arquivos locais permanecem sempre bloqueados.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Concluir", color = HoloCyan) }
        }
    )
}

@Composable
internal fun BrowserAuthorizationDialog(
    request: BrowserAuthorizationRequest,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val (title, body, icon, confirmLabel) = when (request) {
        is BrowserAuthorizationRequest.Download -> Quad(
            "Autorizar download?",
            "Arquivo: ${request.request.suggestedFilename}\nOrigem: ${request.request.url.take(120)}\n\nConfirme apenas se confiar nesta fonte.",
            Icons.Rounded.Download,
            "Baixar"
        )
        is BrowserAuthorizationRequest.SaveKnowledge -> Quad(
            "Salvar na memória local?",
            "Título: ${request.title}\nFonte: ${request.url.take(120)}\n\nResumo:\n${request.summary.take(260)}",
            Icons.Rounded.Save,
            "Salvar"
        )
        is BrowserAuthorizationRequest.Navigate -> Quad(
            "Permitir navegação?",
            "Motivo: ${request.reason}\nDestino: ${request.url.take(140)}",
            Icons.Rounded.Shield,
            "Abrir página"
        )
        is BrowserAuthorizationRequest.OpenExternalApp -> Quad(
            "Abrir aplicativo externo?",
            "O link utiliza o protocolo ${request.schemeLabel}: e será aberto fora do ASSISTENTE BROWSER:\n${request.url.take(120)}",
            Icons.Rounded.Shield,
            "Abrir"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepSpaceSurface,
        icon = { Icon(icon, null, tint = HoloCyan) },
        title = { Text(title) },
        text = { Text(body, style = MaterialTheme.typography.bodySmall) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier.testTag("browser_auth_confirm_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("browser_auth_cancel_button")
            ) {
                Text("Cancelar", color = TextMuted)
            }
        }
    )
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
