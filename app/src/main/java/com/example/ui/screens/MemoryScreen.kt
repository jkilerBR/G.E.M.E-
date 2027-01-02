package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.model.ChatEntry
import com.example.model.MemoryItem
import com.example.model.MemoryStorageStats
import com.example.model.MemoryType
import com.example.model.WebKnowledgeItem
import com.example.model.WebSourceLink
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.DeepSpaceVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloCyanContainer
import com.example.ui.theme.HoloViolet
import com.example.ui.theme.HoloVioletBright
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MemoryTab(val label: String) {
    HISTORY("Conversas"),
    MEMORIES("Memórias"),
    WEB("Conhecimento"),
    FILES("Arquivos")
}

@Composable
fun MemoryScreen(
    memories: List<MemoryItem>,
    historyEntries: List<ChatEntry>,
    webKnowledge: List<WebKnowledgeItem> = emptyList(),
    projects: List<com.example.model.AssistantProjectItem> = emptyList(),
    storageStats: MemoryStorageStats? = null,
    isCloudLinked: Boolean,
    onAddMemory: (MemoryType, String, String) -> Unit,
    onUpdateMemory: (MemoryItem, MemoryType, String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onDeleteWebKnowledge: (Long) -> Unit = {},
    onClearWebKnowledge: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onReplaySpeech: (String) -> Unit,
    onDeleteHistoryRecord: (Long) -> Unit,
    onClearAllHistory: () -> Unit,
    onShowMessage: (String) -> Unit,
    reducedMotion: Boolean = false,
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableStateOf(MemoryTab.MEMORIES) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTypeName by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingMemory by remember { mutableStateOf<MemoryItem?>(null) }
    var pendingDeleteMemory by remember { mutableStateOf<MemoryItem?>(null) }
    var pendingDeleteWeb by remember { mutableStateOf<WebKnowledgeItem?>(null) }
    var showClearWebDialog by remember { mutableStateOf(false) }

    val selectedType = selectedTypeName?.let { name -> MemoryType.entries.find { it.name == name } }

    val filteredMemories by remember(memories, searchQuery, selectedType) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            memories.filter { item ->
                val matchesType = selectedType == null || item.type == selectedType
                val matchesQuery = q.isEmpty() ||
                    item.title.lowercase(Locale.ROOT).contains(q) ||
                    item.content.lowercase(Locale.ROOT).contains(q)
                matchesType && matchesQuery
            }
        }
    }

    if (showAddDialog || editingMemory != null) {
        MemoryEditorDialog(
            initial = editingMemory,
            onDismiss = {
                showAddDialog = false
                editingMemory = null
            },
            onSave = { type, title, content ->
                val target = editingMemory
                if (target != null) {
                    onUpdateMemory(target, type, title, content)
                } else {
                    onAddMemory(type, title, content)
                }
                showAddDialog = false
                editingMemory = null
            }
        )
    }

    pendingDeleteMemory?.let { target ->
        ConfirmDeleteDialog(
            title = "Excluir memória permanente?",
            message = "A memória \"${target.title}\" será removida definitivamente do banco local.",
            onDismiss = { pendingDeleteMemory = null },
            onConfirm = {
                onDeleteMemory(target.id)
                pendingDeleteMemory = null
            }
        )
    }

    pendingDeleteWeb?.let { target ->
        ConfirmDeleteDialog(
            title = "Excluir conhecimento salvo?",
            message = "A fonte \"${target.title}\" será removida do cache offline.",
            onDismiss = { pendingDeleteWeb = null },
            onConfirm = {
                onDeleteWebKnowledge(target.id)
                pendingDeleteWeb = null
            }
        )
    }

    if (showClearWebDialog) {
        ConfirmDeleteDialog(
            title = "Limpar conhecimento offline?",
            message = "Todas as ${webKnowledge.size} fontes web salvas localmente serão excluídas permanentemente.",
            onDismiss = { showClearWebDialog = false },
            onConfirm = {
                onClearWebKnowledge()
                showClearWebDialog = false
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF071329),
                        0.28f to Color(0xFF050C1A),
                        1.0f to DeepSpaceVoid
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.Center)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "GERENCIADOR COGNITIVO • HCMS",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoloCyan
                        )
                        Text(
                            text = stringResource(R.string.nav_memory),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = onExportBackup,
                            modifier = Modifier.testTag("export_backup_button")
                        ) {
                            Icon(Icons.Rounded.Upload, contentDescription = "Exportar JSON", tint = HoloCyan, modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = onImportBackup,
                            modifier = Modifier.testTag("import_backup_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Importar JSON", tint = HoloCyan, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                // Compact Storage Telemetry Bar
                Surface(
                    color = DeepSpaceSurface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, HoloBorder, RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${historyEntries.size} conv. • ${memories.size} mem. • ${webKnowledge.size} web",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val savings = storageStats?.compressionSavingsPercent ?: 0
                            val dbKb = ((storageStats?.dbSizeBytes ?: 0L) / 1024L).coerceAtLeast(0L)
                            Text(
                                text = buildString {
                                    append("${dbKb} KB")
                                    if (savings > 0) append(" • GZIP -$savings%")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = HoloCyan
                            )
                        }
                        val compressedRatio = if ((storageStats?.fullHistoryCount ?: 0) > 0) {
                            ((storageStats?.compressedRecordsCount ?: 0).toFloat() / storageStats!!.fullHistoryCount).coerceIn(0f, 1f)
                        } else 0f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(DeepSpaceSurfaceHigh)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (compressedRatio > 0f) compressedRatio else 0.08f)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        Brush.horizontalGradient(listOf(ElectricBlue, HoloCyan))
                                    )
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    MemoryTab.entries.forEachIndexed { idx, tab ->
                        val isSelected = activeTab == tab
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(idx, MemoryTab.entries.size),
                            selected = isSelected,
                            onClick = { activeTab = tab },
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = ElectricBlueContainer,
                                activeContentColor = HoloCyan,
                                inactiveContainerColor = DeepSpaceSurface,
                                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                activeBorderColor = HoloCyan.copy(alpha = 0.65f),
                                inactiveBorderColor = HoloBorder
                            ),
                            modifier = Modifier.testTag("memory_tab_${tab.name.lowercase()}")
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (activeTab == MemoryTab.HISTORY) {
                HistoryScreen(
                    entries = historyEntries,
                    isCloudLinked = isCloudLinked,
                    onReplaySpeech = onReplaySpeech,
                    onDeleteRecord = onDeleteHistoryRecord,
                    onClearAll = onClearAllHistory,
                    onShowMessage = onShowMessage,
                    modifier = Modifier.weight(1f)
                )
            } else if (activeTab == MemoryTab.WEB) {
                WebKnowledgeTabContent(
                    items = webKnowledge,
                    onDelete = { id -> pendingDeleteWeb = webKnowledge.find { it.id == id } },
                    onClearAll = { showClearWebDialog = true },
                    onShowMessage = onShowMessage,
                    modifier = Modifier.weight(1f)
                )
            } else if (activeTab == MemoryTab.FILES) {
                MemoryFilesTabContent(
                    projects = projects,
                    storageStats = storageStats,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 16.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "Buscar memórias autorizadas…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Limpar busca",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = DeepSpaceSurface,
                            unfocusedContainerColor = DeepSpaceSurface,
                            focusedBorderColor = HoloCyan,
                            unfocusedBorderColor = HoloBorder,
                            cursorColor = HoloCyan
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("memory_search_input")
                    )

                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = selectedType == null,
                                onClick = { selectedTypeName = null },
                                label = { Text("Todas", maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlueContainer,
                                    selectedLabelColor = HoloCyan,
                                    containerColor = DeepSpaceSurface,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selectedType == null,
                                    borderColor = HoloBorder,
                                    selectedBorderColor = HoloCyan
                                )
                            )
                        }
                        items(MemoryType.entries) { type ->
                            val isSel = selectedType == type
                            FilterChip(
                                selected = isSel,
                                onClick = { selectedTypeName = if (isSel) null else type.name },
                                label = { Text(type.label, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlueContainer,
                                    selectedLabelColor = HoloCyan,
                                    containerColor = DeepSpaceSurface,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSel,
                                    borderColor = HoloBorder,
                                    selectedBorderColor = HoloCyan
                                )
                            )
                        }
                    }

                    if (filteredMemories.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(ElectricBlueContainer.copy(alpha = 0.6f))
                                        .border(1.dp, HoloCyan.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Memory,
                                        contentDescription = null,
                                        tint = HoloCyan,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = stringResource(R.string.memory_empty_title),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.memory_empty_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredMemories, key = { it.id }) { mem ->
                                MemoryItemCard(
                                    item = mem,
                                    onEdit = { editingMemory = mem },
                                    onDelete = { pendingDeleteMemory = mem }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (activeTab == MemoryTab.MEMORIES) {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = ElectricBlue,
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("add_memory_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Adicionar memória"
                )
            }
        }
    }
}

@Composable
private fun MemoryItemCard(
    item: MemoryItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val dateLabel = remember(item.updatedAtMs) {
        SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR")).format(Date(item.updatedAtMs))
    }
    val typeAccent = when (item.type) {
        MemoryType.CONTEXTUAL -> HoloCyan
        MemoryType.EPISODIC -> ElectricBlueBright
        MemoryType.SEMANTIC -> HoloVioletBright
        MemoryType.PROCEDURAL -> Color(0xFF34D399)
        MemoryType.ADAPTIVE -> HoloCyan
        MemoryType.EVOLUTIVE -> HoloViolet
        MemoryType.PROJECT -> ElectricBlueBright
        MemoryType.CORRECTION -> AmberWarning
    }

    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(typeAccent.copy(alpha = 0.14f))
                        .border(1.dp, typeAccent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = item.type.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = typeAccent
                    )
                }
                Text(
                    text = "${item.source} • $dateLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = buildString {
                    append(item.confidence.label)
                    append(" • imp. ${item.importance}/5")
                    if (item.sourceRecordIds.isNotEmpty()) {
                        append(" • ref. #${item.sourceRecordIds.joinToString(",")}")
                    }
                    if (item.supersededById != null) {
                        append(" • Substituída por #${item.supersededById}")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (item.supersededById != null) AmberWarning else HoloCyan.copy(alpha = 0.85f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onEdit, modifier = Modifier.testTag("memory_edit_${item.id}")) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Editar memória",
                        tint = HoloCyan,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("memory_delete_${item.id}")) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Excluir memória",
                        tint = ErrorCoral,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryEditorDialog(
    initial: MemoryItem?,
    onDismiss: () -> Unit,
    onSave: (MemoryType, String, String) -> Unit
) {
    var selectedType by remember { mutableStateOf(initial?.type ?: MemoryType.ADAPTIVE) }
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember { mutableStateOf(initial?.content.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepSpaceSurfaceHigh,
        title = {
            Text(
                text = if (initial == null) "Nova memória autorizada" else "Corrigir memória",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Categoria",
                    style = MaterialTheme.typography.labelMedium,
                    color = HoloCyan
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MemoryType.entries) { type ->
                        val isSel = selectedType == type
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSel) ElectricBlueContainer else DeepSpaceSurface)
                                .border(
                                    1.dp,
                                    if (isSel) HoloCyan else HoloBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { selectedType = type }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSel) HoloCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Informação a armazenar") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedType, title.trim(), content.trim()) },
                enabled = title.isNotBlank() && content.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun WebKnowledgeTabContent(
    items: List<WebKnowledgeItem>,
    onDelete: (Long) -> Unit,
    onClearAll: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR")) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        if (items.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Conhecimento salvo para uso offline (WKCE)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onClearAll) {
                    Text("Limpar", color = ErrorCoral)
                }
            }
        }
        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Nenhuma fonte web consolidada ainda. Pesquisas online são salvas automaticamente aqui para consulta offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp)
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    val stale = item.isStale()
                    val badgeColor = if (stale) AmberWarning else EmeraldOnline
                    Surface(
                        color = DeepSpaceSurface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, HoloBorder, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Public, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(15.dp))
                                    Text(
                                        text = item.domain,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoloCyan,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (stale) "Desatualizado" else "Recente",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor
                                )
                            }
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = dateFmt.format(Date(item.consultedAtMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                                Row {
                                    IconButton(onClick = {
                                        if (WebSourceLink.isSafeWebUrl(item.url)) {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, item.url.toUri()).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                )
                                            }.onFailure { onShowMessage("Não foi possível abrir o link.") }
                                        }
                                    }) {
                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Abrir fonte", tint = HoloCyan)
                                    }
                                    IconButton(onClick = { onDelete(item.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Excluir registro", tint = ErrorCoral)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepSpaceSurfaceHigh,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = ErrorCoral, contentColor = Color.Black)
            ) {
                Text("Excluir")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun MemoryFilesTabContent(
    projects: List<com.example.model.AssistantProjectItem>,
    storageStats: MemoryStorageStats?,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                color = DeepSpaceSurface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, HoloBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Backup e Armazenamento Local",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = buildString {
                            append("Registros: ${storageStats?.fullHistoryCount ?: 0} conversas")
                            append(" • ${storageStats?.compressedRecordsCount ?: 0} compactadas")
                            append(" • ${storageStats?.projectCount ?: projects.size} projeto(s)")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportBackup,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Exportar", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onImportBackup,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Importar", maxLines = 1)
                        }
                    }
                }
            }
        }

        if (projects.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Nenhum arquivo de projeto salvo no sandbox local ainda.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(projects, key = { it.id }) { proj ->
                Surface(
                    color = DeepSpaceSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, HoloBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = proj.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = proj.primaryLanguage,
                                style = MaterialTheme.typography.labelSmall,
                                color = HoloCyan
                            )
                        }
                        Text(
                            text = if (proj.fileNames.isEmpty()) "Sem arquivos criados neste sandbox."
                            else proj.fileNames.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
