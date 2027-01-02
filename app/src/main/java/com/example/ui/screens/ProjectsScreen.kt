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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.agent.DebugReport
import com.example.agent.ManagedCodePatch
import com.example.agent.ManagedPatchStatus
import com.example.agent.ProjectIndexSummary
import com.example.agent.ProjectSearchHit
import com.example.cognitive.AiDevelopmentEngine
import com.example.model.AssistantProjectItem
import com.example.model.CodeAnalysisResult
import com.example.model.ExecutionLogItem
import com.example.model.ExecutionPhase
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DeepSpaceLowest
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.DeepSpaceVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloBorderSubtle
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloCyanContainer
import com.example.ui.theme.HoloVioletBright
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ProjectsTab(val label: String) {
    PROJECTS("Projetos"),
    CODE("Editor"),
    LOGS("Execuções")
}

private data class PendingFileDelete(val projectId: Long, val projectName: String, val fileName: String)

@Composable
fun ProjectsScreen(
    projects: List<AssistantProjectItem>,
    executionLogs: List<ExecutionLogItem>,
    lastCodeAnalysis: CodeAnalysisResult?,
    projectFeedback: String?,
    onCreateProject: (name: String, description: String, language: String, notes: String) -> Unit,
    onDeleteProject: (Long) -> Unit,
    onSaveProjectFile: (projectId: Long, fileName: String, content: String, onDone: (String) -> Unit) -> Unit,
    onReadProjectFile: (projectId: Long, fileName: String, onLoaded: (String?) -> Unit) -> Unit,
    onDeleteProjectFile: (projectId: Long, fileName: String) -> Unit,
    onAnalyzeCode: (code: String, fileName: String?, language: String?) -> Unit,
    projectIndex: ProjectIndexSummary? = null,
    projectSearchHits: List<ProjectSearchHit> = emptyList(),
    lastDebugReport: DebugReport? = null,
    managedPatches: List<ManagedCodePatch> = emptyList(),
    onIndexProject: (Long) -> Unit = {},
    onSearchInProject: (Long, String) -> Unit = { _, _ -> },
    onRunAutonomousDebug: (Long) -> Unit = {},
    onApplyPatch: (String) -> Unit = {},
    onRollbackPatch: (String) -> Unit = {},
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeTab by rememberSaveable { mutableStateOf(ProjectsTab.PROJECTS) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDeleteProject by remember { mutableStateOf<AssistantProjectItem?>(null) }
    var pendingDeleteFile by remember { mutableStateOf<PendingFileDelete?>(null) }
    var selectedProjectId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editorFileName by rememberSaveable { mutableStateOf("main.kt") }
    var editorLanguage by rememberSaveable { mutableStateOf("Kotlin") }
    var editorCode by rememberSaveable {
        mutableStateOf("fun main() {\n    println(\"Olá, ASSISTENTE!\")\n}\n")
    }

    val selectedProject = remember(projects, selectedProjectId) {
        projects.firstOrNull { it.id == selectedProjectId } ?: projects.firstOrNull()
    }
    val lineCount = remember(editorCode) { editorCode.lines().size.coerceAtLeast(1) }

    if (showCreateDialog) {
        CreateProjectDialog(
            onDismiss = { showCreateDialog = false },
            onSave = { name, desc, lang, notes ->
                onCreateProject(name, desc, lang, notes)
                showCreateDialog = false
            }
        )
    }

    pendingDeleteProject?.let { proj ->
        AlertDialog(
            onDismissRequest = { pendingDeleteProject = null },
            containerColor = DeepSpaceSurfaceHigh,
            title = { Text("Excluir projeto?", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    text = "O projeto \"${proj.name}\" e ${proj.fileNames.size} arquivo(s) no sandbox serão removidos permanentemente.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProject(proj.id)
                        if (selectedProjectId == proj.id) selectedProjectId = null
                        pendingDeleteProject = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorCoral, contentColor = Color.Black)
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteProject = null }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    pendingDeleteFile?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteFile = null },
            containerColor = DeepSpaceSurfaceHigh,
            title = { Text("Excluir arquivo?", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    text = "Remover permanentemente \"${target.fileName}\" do projeto \"${target.projectName}\"?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProjectFile(target.projectId, target.fileName)
                        pendingDeleteFile = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorCoral, contentColor = Color.Black)
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteFile = null }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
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
                        0.26f to Color(0xFF050B16),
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
                            text = "AIDE • SANDBOX & ATEE",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoloCyan
                        )
                        Text(
                            text = stringResource(R.string.nav_projects),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(HoloCyanContainer)
                            .border(1.dp, HoloCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${projects.size} proj. • ${executionLogs.size} logs",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoloCyan
                        )
                    }
                }
                if (!projectFeedback.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = EmeraldOnline.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, EmeraldOnline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = projectFeedback,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldOnline,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ProjectsTab.entries.forEachIndexed { idx, tab ->
                        val isSel = activeTab == tab
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(idx, ProjectsTab.entries.size),
                            selected = isSel,
                            onClick = { activeTab = tab },
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = ElectricBlueContainer,
                                activeContentColor = HoloCyan,
                                inactiveContainerColor = DeepSpaceSurface,
                                inactiveContentColor = TextSecondary,
                                activeBorderColor = HoloCyan.copy(alpha = 0.6f),
                                inactiveBorderColor = HoloBorder
                            ),
                            modifier = Modifier.testTag("projects_tab_${tab.name.lowercase()}")
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            when (activeTab) {
                ProjectsTab.PROJECTS -> {
                    if (projects.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(ElectricBlueContainer.copy(alpha = 0.65f))
                                        .border(1.dp, HoloCyan.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = HoloCyan,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Nenhum projeto criado",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Crie um projeto para organizar arquivos em sandbox isolado e realizar análise estática em Kotlin, Java, Python, JS, TS, HTML, CSS, JSON ou SQL.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 16.dp),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(projects, key = { it.id }) { proj ->
                                val isSel = selectedProject?.id == proj.id
                                ProjectCard(
                                    project = proj,
                                    isSelected = isSel,
                                    onSelect = {
                                        selectedProjectId = proj.id
                                        editorLanguage = proj.primaryLanguage
                                    },
                                    onOpenFile = { fileName ->
                                        selectedProjectId = proj.id
                                        editorFileName = fileName
                                        editorLanguage = AiDevelopmentEngine.detectLanguage(fileName, "")
                                        onReadProjectFile(proj.id, fileName) { content ->
                                            if (content != null) {
                                                editorCode = content
                                                activeTab = ProjectsTab.CODE
                                            } else {
                                                onShowMessage("Não foi possível ler \"$fileName\".")
                                            }
                                        }
                                    },
                                    onRequestDeleteFile = { fileName ->
                                        pendingDeleteFile = PendingFileDelete(proj.id, proj.name, fileName)
                                    },
                                    onRequestDeleteProject = {
                                        pendingDeleteProject = proj
                                    },
                                    onOpenEditor = {
                                        selectedProjectId = proj.id
                                        editorLanguage = proj.primaryLanguage
                                        activeTab = ProjectsTab.CODE
                                    }
                                )
                            }
                        }
                    }
                }

                ProjectsTab.CODE -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Active Sandbox Banner
                        item {
                            Surface(
                                color = DeepSpaceSurface.copy(alpha = 0.94f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        if (selectedProject != null) EmeraldOnline.copy(alpha = 0.35f) else AmberWarning.copy(alpha = 0.35f),
                                        RoundedCornerShape(12.dp)
                                    )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (selectedProject != null) {
                                            "Sandbox: ${selectedProject.name}"
                                        } else {
                                            "Análise avulsa (sem projeto selecionado)"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selectedProject != null) EmeraldOnline else AmberWarning,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "$lineCount linha(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoloCyan
                                    )
                                }
                            }
                        }

                        // Project file quick picker inside Editor
                        if (selectedProject != null && selectedProject.fileNames.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Arquivos do projeto",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(selectedProject.fileNames, key = { it }) { file ->
                                            val isSel = file == editorFileName
                                            FilterChip(
                                                selected = isSel,
                                                onClick = {
                                                    editorFileName = file
                                                    editorLanguage = AiDevelopmentEngine.detectLanguage(file, "")
                                                    onReadProjectFile(selectedProject.id, file) { content ->
                                                        if (content != null) {
                                                            editorCode = content
                                                        } else {
                                                            onShowMessage("Não foi possível ler \"$file\".")
                                                        }
                                                    }
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Description,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                },
                                                label = { Text(file, maxLines = 1, softWrap = false) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = HoloCyanContainer,
                                                    selectedLabelColor = HoloCyan,
                                                    selectedLeadingIconColor = HoloCyan,
                                                    containerColor = DeepSpaceSurface,
                                                    labelColor = TextSecondary
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    enabled = true,
                                                    selected = isSel,
                                                    borderColor = HoloBorderSubtle,
                                                    selectedBorderColor = HoloCyan.copy(alpha = 0.65f)
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Language Chips
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(AiDevelopmentEngine.SUPPORTED_LANGUAGES) { lang ->
                                    val isSel = editorLanguage == lang
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { editorLanguage = lang },
                                        label = { Text(lang, maxLines = 1, softWrap = false) },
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
                        }

                        item {
                            OutlinedTextField(
                                value = editorFileName,
                                onValueChange = { editorFileName = it },
                                label = { Text("Nome do arquivo") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = DeepSpaceSurface,
                                    unfocusedContainerColor = DeepSpaceSurface,
                                    focusedBorderColor = HoloCyan,
                                    unfocusedBorderColor = HoloBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("aide_filename_input")
                            )
                        }

                        item {
                            OutlinedTextField(
                                value = editorCode,
                                onValueChange = { editorCode = it },
                                label = { Text("Código-fonte • $editorLanguage ($lineCount L)") },
                                minLines = 8,
                                maxLines = 16,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = DeepSpaceLowest,
                                    unfocusedContainerColor = DeepSpaceLowest,
                                    focusedBorderColor = HoloCyan,
                                    unfocusedBorderColor = HoloBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("aide_code_input")
                            )
                        }

                        // Honest Execution Transparency Banner
                        item {
                            Surface(
                                color = HoloCyanContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, HoloCyan.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = HoloCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "A execução de código não é simulada neste dispositivo; apenas análise estática e persistência em sandbox real são executadas.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onAnalyzeCode(editorCode, editorFileName, editorLanguage) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("aide_analyze_button")
                                ) {
                                    Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Analisar", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val proj = selectedProject
                                        if (proj == null) {
                                            onShowMessage("Crie ou selecione um projeto na aba Projetos.")
                                        } else {
                                            onSaveProjectFile(proj.id, editorFileName, editorCode, onShowMessage)
                                        }
                                    },
                                    enabled = selectedProject != null && editorFileName.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("aide_save_file_button")
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Salvar", maxLines = 1)
                                }
                            }
                        }

                        if (lastCodeAnalysis != null) {
                            item {
                                CodeAnalysisCard(result = lastCodeAnalysis)
                            }
                        }

                        // v4.2 Integrated Coding Agent Controls (ProjectContextIndexer, AutonomousDebuggingEngine, CodePatchManager)
                        item {
                            Surface(
                                color = DeepSpaceSurface.copy(alpha = 0.94f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, HoloBorder, RoundedCornerShape(14.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Indexação, Busca & Depuração (v4.2)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = HoloCyan
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            label = { Text("Buscar no projeto") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f).testTag("aide_search_input")
                                        )
                                        Button(
                                            onClick = {
                                                selectedProject?.let { onSearchInProject(it.id, searchQuery) }
                                                    ?: onShowMessage("Selecione um projeto primeiro.")
                                            },
                                            enabled = selectedProject != null && searchQuery.isNotBlank(),
                                            modifier = Modifier.height(48.dp).align(Alignment.CenterVertically).testTag("aide_search_button")
                                        ) { Text("Buscar") }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                selectedProject?.let { onIndexProject(it.id) }
                                                    ?: onShowMessage("Selecione um projeto primeiro.")
                                            },
                                            enabled = selectedProject != null,
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("aide_index_button")
                                        ) { Text("Indexar", maxLines = 1) }
                                        Button(
                                            onClick = {
                                                selectedProject?.let { onRunAutonomousDebug(it.id) }
                                                    ?: onShowMessage("Selecione um projeto primeiro.")
                                            },
                                            enabled = selectedProject != null,
                                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("aide_debug_button")
                                        ) { Text("Depurar", maxLines = 1) }
                                    }
                                    projectIndex?.takeIf { selectedProject?.id == it.projectId }?.let { idx ->
                                        Text(
                                            text = "${idx.files.size} arquivo(s) • ${idx.totalLines} linhas • ${idx.languageCounts.entries.joinToString { "${it.key}: ${it.value}" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                    if (projectSearchHits.isNotEmpty()) {
                                        Text(
                                            text = "${projectSearchHits.size} ocorrência(s):",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldOnline
                                        )
                                        projectSearchHits.take(6).forEach { hit ->
                                            Text(
                                                text = "${hit.fileName}:${hit.lineNumber} — ${hit.lineSnippet}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    lastDebugReport?.takeIf { selectedProject?.id == it.projectId }?.let { dbg ->
                                        Text(
                                            text = dbg.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (dbg.rootCauses.isEmpty()) EmeraldOnline else AmberWarning
                                        )
                                    }
                                    managedPatches.filter { selectedProject == null || it.projectId == selectedProject.id }.take(3).forEach { patch ->
                                        Surface(
                                            color = DeepSpaceLowest,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth().border(1.dp, HoloBorderSubtle, RoundedCornerShape(10.dp))
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = "${patch.status.label} • ${patch.description}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = patch.unifiedDiff.take(280),
                                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                    color = TextMuted,
                                                    maxLines = 5,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    if (patch.status == ManagedPatchStatus.PROPOSED || patch.status == ManagedPatchStatus.APPROVED) {
                                                        Button(
                                                            onClick = { onApplyPatch(patch.id) },
                                                            modifier = Modifier.height(48.dp).testTag("apply_patch_${patch.id}")
                                                        ) { Text("Aprovar e Aplicar", maxLines = 1) }
                                                    }
                                                    if (patch.status == ManagedPatchStatus.APPLIED) {
                                                        OutlinedButton(
                                                            onClick = { onRollbackPatch(patch.id) },
                                                            modifier = Modifier.height(48.dp).testTag("rollback_patch_${patch.id}")
                                                        ) { Text("Reverter", maxLines = 1) }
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

                ProjectsTab.LOGS -> {
                    if (executionLogs.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Nenhuma execução registrada",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Ações supervisionadas e verificações do ATEE aparecerão aqui com fase, etapas e horário real.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val doneCount = executionLogs.count { it.phase == ExecutionPhase.CONCLUSION }
                        val awaitingCount = executionLogs.count { it.phase == ExecutionPhase.AWAITING_AUTH }
                        val failedCount = executionLogs.count { it.phase == ExecutionPhase.FAILED }

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 16.dp),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LogMetricChip("Total", "${executionLogs.size}", HoloCyan, Modifier.weight(1f))
                                    LogMetricChip("OK", "$doneCount", EmeraldOnline, Modifier.weight(1f))
                                    LogMetricChip("Aguard.", "$awaitingCount", AmberWarning, Modifier.weight(1f))
                                    LogMetricChip("Falhas", "$failedCount", ErrorCoral, Modifier.weight(1f))
                                }
                            }
                            items(executionLogs, key = { it.id }) { log ->
                                ExecutionLogCard(log = log)
                            }
                        }
                    }
                }
            }
        }

        if (activeTab == ProjectsTab.PROJECTS) {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = ElectricBlue,
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("add_project_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Criar projeto")
            }
        }
    }
}

@Composable
private fun LogMetricChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, style = MaterialTheme.typography.titleMedium, color = color)
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ProjectCard(
    project: AssistantProjectItem,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onOpenFile: (String) -> Unit,
    onRequestDeleteFile: (String) -> Unit,
    onRequestDeleteProject: () -> Unit,
    onOpenEditor: () -> Unit
) {
    val updatedLabel = remember(project.updatedAtMs) {
        SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR")).format(Date(project.updatedAtMs))
    }
    val statusColor = when {
        project.status.contains("ATIV", ignoreCase = true) -> EmeraldOnline
        project.status.contains("PAUS", ignoreCase = true) -> AmberWarning
        else -> HoloCyan
    }

    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isSelected) HoloCyan.copy(alpha = 0.75f) else HoloBorder,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onSelect)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPillBadge(project.primaryLanguage, ElectricBlueBright)
                        StatusPillBadge(project.status.uppercase(), statusColor)
                    }
                }
                IconButton(onClick = onRequestDeleteProject) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Excluir projeto",
                        tint = ErrorCoral,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Atualizado em $updatedLabel • ${project.fileNames.size} arquivo(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }

            if (project.description.isNotBlank()) {
                Text(
                    text = project.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (project.fileNames.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    project.fileNames.forEach { file ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DeepSpaceSurfaceHigh)
                                .border(1.dp, HoloBorderSubtle, RoundedCornerShape(10.dp))
                                .clickable { onOpenFile(file) }
                                .padding(start = 12.dp, end = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = HoloCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = file,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onRequestDeleteFile(file) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Excluir arquivo $file",
                                    tint = ErrorCoral.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenEditor,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Abrir no editor")
            }
        }
    }
}

@Composable
private fun StatusPillBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.38f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun CodeAnalysisCard(result: CodeAnalysisResult) {
    val accent = if (result.isValid) EmeraldOnline else ErrorCoral
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .testTag("aide_analysis_result_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (result.isValid) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = result.summary,
                    style = MaterialTheme.typography.titleSmall,
                    color = accent
                )
            }
            Text(
                text = "${result.language} • ${result.lineCount} linhas • ${result.charCount} caracteres",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            result.issues.forEach { issue ->
                val (icon, color) = when (issue.severity) {
                    "ERRO" -> Icons.Rounded.ErrorOutline to ErrorCoral
                    "ALERTA" -> Icons.Rounded.WarningAmber to AmberWarning
                    else -> Icons.Rounded.Info to HoloCyan
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
                    Text(
                        text = "L${issue.line} [${issue.severity}] ${issue.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun ExecutionLogCard(log: ExecutionLogItem) {
    val dateLabel = remember(log.timestampMs) {
        SimpleDateFormat("dd/MM HH:mm:ss", Locale.forLanguageTag("pt-BR")).format(Date(log.timestampMs))
    }
    val phaseColor = when (log.phase) {
        ExecutionPhase.CONCLUSION -> EmeraldOnline
        ExecutionPhase.AWAITING_AUTH -> AmberWarning
        ExecutionPhase.FAILED -> ErrorCoral
        ExecutionPhase.CORRECTION -> HoloVioletBright
        else -> HoloCyan
    }
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, phaseColor.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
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
                    Icon(Icons.Rounded.History, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(16.dp))
                    Text(
                        text = log.skillId,
                        style = MaterialTheme.typography.labelMedium,
                        color = HoloCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPillBadge(log.phase.label.uppercase(), phaseColor)
            }
            Text(
                text = log.taskTitle,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = log.resultSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!log.errorDetail.isNullOrBlank()) {
                Text(
                    text = "Erro: ${log.errorDetail}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ErrorCoral
                )
            }
            log.steps.forEach { step ->
                Text(
                    text = "• $step",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary.copy(alpha = 0.9f)
                )
            }
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}

@Composable
private fun CreateProjectDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, description: String, language: String, notes: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("Kotlin") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepSpaceSurfaceHigh,
        title = { Text("Novo projeto", color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome do projeto") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AiDevelopmentEngine.SUPPORTED_LANGUAGES) { lang ->
                        val isSel = language == lang
                        FilterChip(
                            selected = isSel,
                            onClick = { language = lang },
                            label = { Text(lang, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descrição") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notas / objetivos") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), description.trim(), language, notes.trim()) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White)
            ) {
                Text("Criar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}
