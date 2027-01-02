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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.cloud.AppUpdateUiState
import com.example.cloud.CloudAccountState
import com.example.agent.AgentRunReport
import com.example.agent.ImprovementProposal
import com.example.agent.MultiAgentAutonomyMode
import com.example.agent.MultiAgentRunState
import com.example.agent.PersistentTaskState
import com.example.localai.HybridRouterState
import com.example.localai.LocalEngineStatus
import com.example.localai.LocalResourceSnapshot
import com.example.localai.ModelCatalogEntry
import com.example.localai.ModelDownloadProgress
import com.example.cloud.GITHUB_REPO_URL
import com.example.data.NetworkUsageSnapshot
import com.example.model.AdaptivePersonalityProfile
import com.example.voice.AvailableVoiceOption
import com.example.voice.VoiceAssistantSettings
import com.example.voice.VoiceAssistantTelemetry
import com.example.voice.VoiceSensitivity
import com.example.model.AutonomyLevel
import com.example.model.ConnectivitySnapshot
import com.example.model.DeviceResourceProfile
import com.example.model.LocalModelItem
import com.example.model.MemoryStorageStats
import com.example.model.ModuleDiagnostic
import com.example.model.PersonaArchetype
import com.example.model.PersonaSettings
import com.example.model.PreferredOperationMode
import com.example.model.SarcasmLevel
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.DeepSpaceSurfaceHighest
import com.example.ui.theme.DeepSpaceVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloCyanContainer
import com.example.ui.theme.HoloCyanSoft
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale

private enum class SystemSectionFilter(val label: String) {
    ALL("Tudo"),
    INTELLIGENCE("Inteligência"),
    PERSONALITY("Personalidade"),
    AUTONOMY("Autonomia"),
    MEMORY("Memória"),
    PRIVACY("Privacidade"),
    PERFORMANCE("Desempenho")
}

@Composable
fun PersonaScreen(
    settings: PersonaSettings,
    cloudAccount: CloudAccountState,
    isSyncingCloud: Boolean,
    hasOverlayPermission: Boolean,
    isBubbleActive: Boolean,
    onSelectSarcasm: (SarcasmLevel) -> Unit,
    onSelectArchetype: (PersonaArchetype) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit = {},
    moduleDiagnostics: List<ModuleDiagnostic> = emptyList(),
    onChangePitch: (Float) -> Unit,
    onChangeRate: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onLinkGoogleAccount: () -> Unit,
    onSyncCloudNow: () -> Unit,
    onUnlinkGoogleAccount: () -> Unit,
    onToggleFloatingBubble: (Boolean) -> Unit,
    onOpenOverlayNow: () -> Unit,
    onPinHomeWidget: () -> Unit,
    currentVersionName: String,
    updateState: AppUpdateUiState,
    onCheckUpdates: () -> Unit,
    onOpenUpdateUrl: (String) -> Unit,
    connectivitySnapshot: ConnectivitySnapshot = ConnectivitySnapshot(),
    personalityProfile: AdaptivePersonalityProfile = AdaptivePersonalityProfile(),
    deviceProfile: DeviceResourceProfile? = null,
    localModels: List<LocalModelItem> = emptyList(),
    onSelectOperationMode: (PreferredOperationMode) -> Unit = {},
    onSelectAutonomy: (AutonomyLevel) -> Unit = {},
    onUpdatePersonalityProfile: (AdaptivePersonalityProfile) -> Unit = {},
    onResetPersonalityProfile: () -> Unit = {},
    onRefreshDeviceProfile: () -> Unit = {},
    onPickModelSaf: () -> Unit = {},
    onScanLocalModels: () -> Unit = {},
    onSelectLocalModel: (Long) -> Unit = {},
    onDeleteLocalModel: (Long) -> Unit = {},
    onToggleAutoWeb: (Boolean) -> Unit = {},
    onToggleCloudSync: (Boolean) -> Unit = {},
    networkUsage: NetworkUsageSnapshot = NetworkUsageSnapshot(),
    onClearNetworkUsage: () -> Unit = {},
    voiceSettings: VoiceAssistantSettings = VoiceAssistantSettings(),
    voiceTelemetry: VoiceAssistantTelemetry = VoiceAssistantTelemetry(),
    availableVoices: List<AvailableVoiceOption> = emptyList(),
    isSpeaking: Boolean = false,
    onToggleActiveListening: (Boolean) -> Unit = {},
    onToggleBackgroundListening: (Boolean) -> Unit = {},
    onToggleOfflinePriority: (Boolean) -> Unit = {},
    onToggleActivationSound: (Boolean) -> Unit = {},
    onSelectVoiceSensitivity: (VoiceSensitivity) -> Unit = {},
    onSelectVoice: (String?) -> Unit = {},
    onInterruptVoice: () -> Unit = {},
    agentLastReport: AgentRunReport? = null,
    improvementProposals: List<ImprovementProposal> = emptyList(),
    agentToolCount: Int = 13,
    onRunAgentDiagnostic: () -> Unit = {},
    onInspectImprovements: () -> Unit = {},
    onApplyProposal: (String) -> Unit = {},
    onRollbackProposal: (String) -> Unit = {},
    routerState: HybridRouterState = HybridRouterState.ONLINE_REMOTE,
    localEngineStatus: LocalEngineStatus = LocalEngineStatus.UNLOADED,
    loadedLocalModelName: String? = null,
    localEngineError: String? = null,
    localResourceSnapshot: LocalResourceSnapshot = LocalResourceSnapshot(),
    localModelCatalog: List<ModelCatalogEntry> = emptyList(),
    modelDownloadProgress: ModelDownloadProgress = ModelDownloadProgress(),
    onInstallCatalogModel: (ModelCatalogEntry) -> Unit = {},
    onCancelModelDownload: () -> Unit = {},
    onDeleteLocalModelItem: (LocalModelItem) -> Unit = {},
    onTestLocalInference: () -> Unit = {},
    onUnloadLocalModel: () -> Unit = {},
    multiAgentState: MultiAgentRunState = MultiAgentRunState(),
    persistentTasks: List<PersistentTaskState> = emptyList(),
    onSelectMultiAgentMode: (MultiAgentAutonomyMode) -> Unit = {},
    onRunMultiAgentDiagnostic: () -> Unit = {},
    onCancelMultiAgentRun: () -> Unit = {},
    onResumePersistentTask: (Long) -> Unit = {},
    onCancelPersistentTask: (Long) -> Unit = {},
    storageStats: MemoryStorageStats? = null,
    hasMicPermission: Boolean = false,
    onRequestMicPermission: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onClearAllHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeFilter by rememberSaveable { mutableStateOf(SystemSectionFilter.ALL) }
    var showClearHistoryDialog by rememberSaveable { mutableStateOf(false) }

    val emblemPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_geme_logo_2_1798753534207)
    } else {
        null
    }

    val showIntelligence = activeFilter == SystemSectionFilter.ALL || activeFilter == SystemSectionFilter.INTELLIGENCE
    val showPersonality = activeFilter == SystemSectionFilter.ALL || activeFilter == SystemSectionFilter.PERSONALITY
    val showAutonomy = activeFilter == SystemSectionFilter.ALL || activeFilter == SystemSectionFilter.AUTONOMY
    val showMemory = activeFilter == SystemSectionFilter.ALL || activeFilter == SystemSectionFilter.MEMORY
    val showPrivacy = activeFilter == SystemSectionFilter.ALL || activeFilter == SystemSectionFilter.PRIVACY
    val showPerformance = activeFilter == SystemSectionFilter.ALL || activeFilter == SystemSectionFilter.PERFORMANCE

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = DeepSpaceSurfaceHigh,
            title = { Text("Limpar histórico de conversas?", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    text = "Todos os registros de conversa armazenados localmente serão excluídos permanentemente. Recomendamos exportar um backup JSON antes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllHistory()
                        showClearHistoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorCoral, contentColor = Color.Black)
                ) {
                    Text("Limpar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.Center),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item {
                Column {
                    Text(
                        text = "CENTRAL DE CONFIGURAÇÕES",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoloCyan
                    )
                    Text(
                        text = stringResource(R.string.nav_persona),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // 6-section filter chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SystemSectionFilter.entries, key = { it.name }) { section ->
                        val isSel = activeFilter == section
                        FilterChip(
                            selected = isSel,
                            onClick = { activeFilter = section },
                            label = {
                                Text(
                                    text = section.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricBlueContainer,
                                selectedLabelColor = HoloCyan,
                                containerColor = DeepSpaceSurface,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSel,
                                borderColor = HoloBorder,
                                selectedBorderColor = HoloCyan.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier.testTag("system_filter_${section.name.lowercase()}")
                        )
                    }
                }
            }

            // ===== 1. INTELIGÊNCIA =====
            if (showIntelligence) {
                item { SectionAccentLabel(text = "INTELIGÊNCIA") }

                item {
                    Surface(
                        color = DeepSpaceSurface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                brush = Brush.linearGradient(
                                    listOf(ElectricBlue.copy(alpha = 0.55f), HoloBorder, HoloCyan.copy(alpha = 0.30f))
                                ),
                                shape = RoundedCornerShape(20.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = R.drawable.img_geme_logo_2_1798753534207,
                                contentDescription = stringResource(R.string.geme_emblem_content_description),
                                placeholder = emblemPreview,
                                error = emblemPreview,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.dp, HoloCyan.copy(alpha = 0.50f), RoundedCornerShape(14.dp))
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.brand_company),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricBlueBright
                                )
                                Text(
                                    text = stringResource(R.string.persona_about_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(HoloCyanContainer)
                                        .border(1.dp, HoloCyan.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Gemini Online • Firebase AI Logic",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoloCyan,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    HybridModeControlCard(
                        connectivity = connectivitySnapshot,
                        profile = personalityProfile,
                        onSelectOperationMode = onSelectOperationMode,
                        onSelectAutonomy = onSelectAutonomy,
                        showAutonomy = false
                    )
                }

                item {
                    VoiceSynthesisCard(
                        settings = settings,
                        onToggleAutoSpeak = onToggleAutoSpeak,
                        onChangePitch = onChangePitch,
                        onChangeRate = onChangeRate,
                        onTestVoice = onTestVoice
                    )
                }

                item {
                    LocalIntelligenceCard(
                        routerState = routerState,
                        engineStatus = localEngineStatus,
                        loadedModelName = loadedLocalModelName,
                        lastEngineError = localEngineError,
                        resourceSnapshot = localResourceSnapshot,
                        installedModels = localModels,
                        catalog = localModelCatalog,
                        downloadProgress = modelDownloadProgress,
                        onInstallCatalogModel = onInstallCatalogModel,
                        onCancelDownload = onCancelModelDownload,
                        onImportModel = onPickModelSaf,
                        onSelectModel = onSelectLocalModel,
                        onDeleteModel = onDeleteLocalModelItem,
                        onTestInference = onTestLocalInference,
                        onUnloadEngine = onUnloadLocalModel
                    )
                }

                item {
                    MultiAgentPanelCard(
                        state = multiAgentState,
                        persistentTasks = persistentTasks,
                        onSelectMode = onSelectMultiAgentMode,
                        onRunOrchestration = onRunMultiAgentDiagnostic,
                        onCancel = onCancelMultiAgentRun,
                        onResumeTask = onResumePersistentTask,
                        onCancelTask = onCancelPersistentTask
                    )
                }
            }

            // ===== 2. PERSONALIDADE =====
            if (showPersonality) {
                item { SectionAccentLabel(text = "PERSONALIDADE") }

                item {
                    AdaptivePersonalityCard(
                        profile = personalityProfile,
                        onUpdateProfile = onUpdatePersonalityProfile,
                        onResetProfile = onResetPersonalityProfile
                    )
                }

                item {
                    PersonaStyleCard(
                        settings = settings,
                        onSelectSarcasm = onSelectSarcasm,
                        onSelectArchetype = onSelectArchetype
                    )
                }
            }

            // ===== 3. AUTONOMIA =====
            if (showAutonomy) {
                item { SectionAccentLabel(text = "AUTONOMIA") }

                item {
                    AutonomyControlCard(
                        profile = personalityProfile,
                        onSelectAutonomy = onSelectAutonomy
                    )
                }
            }

            // ===== 4. MEMÓRIA =====
            if (showMemory) {
                item { SectionAccentLabel(text = "MEMÓRIA") }

                item {
                    MemoryStorageSystemCard(
                        storageStats = storageStats,
                        onExportBackup = onExportBackup,
                        onImportBackup = onImportBackup,
                        onRequestClearHistory = { showClearHistoryDialog = true }
                    )
                }

                item {
                    GoogleAccountSyncCard(
                        account = cloudAccount,
                        isSyncing = isSyncingCloud,
                        onLink = onLinkGoogleAccount,
                        onSyncNow = onSyncCloudNow,
                        onUnlink = onUnlinkGoogleAccount
                    )
                }
            }

            // ===== 5. PRIVACIDADE =====
            if (showPrivacy) {
                item { SectionAccentLabel(text = "PRIVACIDADE") }

                item {
                    RealPermissionsCard(
                        hasMicPermission = hasMicPermission,
                        hasOverlayPermission = hasOverlayPermission,
                        onRequestMicPermission = onRequestMicPermission,
                        onOpenOverlaySettings = { onToggleFloatingBubble(true) }
                    )
                }

                item {
                    PrivacyAndPermissionsCard(
                        profile = personalityProfile,
                        onToggleAutoWeb = onToggleAutoWeb,
                        onToggleCloudSync = onToggleCloudSync
                    )
                }

                item {
                    VoiceAssistantControlCard(
                        voiceSettings = voiceSettings,
                        telemetry = voiceTelemetry,
                        availableVoices = availableVoices,
                        isSpeaking = isSpeaking,
                        onToggleActiveListening = onToggleActiveListening,
                        onToggleBackgroundListening = onToggleBackgroundListening,
                        onToggleOfflinePriority = onToggleOfflinePriority,
                        onToggleActivationSound = onToggleActivationSound,
                        onSelectSensitivity = onSelectVoiceSensitivity,
                        onSelectVoice = onSelectVoice,
                        onInterruptVoice = onInterruptVoice
                    )
                }

                item {
                    AgentControlCard(
                        lastReport = agentLastReport,
                        proposals = improvementProposals,
                        toolCount = agentToolCount,
                        onRunDiagnosticPlan = onRunAgentDiagnostic,
                        onInspectImprovements = onInspectImprovements,
                        onApplyProposal = onApplyProposal,
                        onRollbackProposal = onRollbackProposal
                    )
                }

                item {
                    NetworkUsageCard(
                        snapshot = networkUsage,
                        onClearLog = onClearNetworkUsage
                    )
                }

                item {
                    Surface(
                        color = DeepSpaceSurface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, EmeraldOnline.copy(alpha = 0.40f), RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = EmeraldOnline,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.safety_protocol_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = stringResource(R.string.safety_protocol_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // ===== 6. DESEMPENHO =====
            if (showPerformance) {
                item { SectionAccentLabel(text = "DESEMPENHO") }

                if (deviceProfile != null) {
                    item {
                        OfflineIntelligenceCard(
                            deviceProfile = deviceProfile,
                            localModels = localModels,
                            onRefreshProfile = onRefreshDeviceProfile,
                            onPickModelSaf = onPickModelSaf,
                            onScanModels = onScanLocalModels,
                            onSelectModel = onSelectLocalModel,
                            onDeleteModel = onDeleteLocalModel
                        )
                    }
                }

                item {
                    Surface(
                        color = DeepSpaceSurface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    tint = HoloCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.persona_low_perf_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.persona_low_perf_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = settings.reducedMotion,
                                onCheckedChange = onToggleReducedMotion,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = HoloCyan,
                                    checkedThumbColor = Color.Black,
                                    uncheckedTrackColor = DeepSpaceSurfaceHigh,
                                    uncheckedBorderColor = HoloBorder
                                ),
                                modifier = Modifier.testTag("reduced_motion_switch")
                            )
                        }
                    }
                }

                item {
                    OverlayShortcutCard(
                        hasOverlayPermission = hasOverlayPermission,
                        isBubbleActive = isBubbleActive,
                        onToggleBubble = onToggleFloatingBubble,
                        onOpenOverlayNow = onOpenOverlayNow,
                        onPinHomeWidget = onPinHomeWidget
                    )
                }

                if (moduleDiagnostics.isNotEmpty()) {
                    item {
                        Surface(
                            color = DeepSpaceSurface.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Hub,
                                        contentDescription = null,
                                        tint = HoloCyan,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Text(
                                        text = "Módulos Lógicos (Estado Real)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                moduleDiagnostics.forEach { mod ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(DeepSpaceSurfaceHigh)
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = mod.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = mod.role,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = mod.statusLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (mod.isActive) EmeraldOnline else ErrorCoral
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    AppUpdatesCard(
                        currentVersionName = currentVersionName,
                        updateState = updateState,
                        onCheckUpdates = onCheckUpdates,
                        onOpenUrl = onOpenUpdateUrl
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun SectionAccentLabel(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 16.dp, height = 2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(HoloCyan)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = HoloCyan
        )
    }
}

@Composable
private fun MemoryStorageSystemCard(
    storageStats: MemoryStorageStats?,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onRequestClearHistory: () -> Unit
) {
    val dbKb = if (storageStats != null) storageStats.dbSizeBytes / 1024L else 0L
    val savings = storageStats?.compressionSavingsPercent ?: 0
    val quotaFraction = if (storageStats != null) {
        (storageStats.dbSizeBytes.toFloat() / (16L * 1024L * 1024L).toFloat()).coerceIn(0.02f, 1f)
    } else 0.02f

    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Storage, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Armazenamento & Backup (CLMD)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (storageStats != null) "$dbKb KB" else "--",
                    style = MaterialTheme.typography.labelSmall,
                    color = HoloCyan
                )
            }

            if (storageStats != null) {
                LinearProgressIndicator(
                    progress = { quotaFraction },
                    color = HoloCyan,
                    trackColor = DeepSpaceSurfaceHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Text(
                    text = "${storageStats.fullHistoryCount} conversas • ${storageStats.consolidatedMemoryCount} memórias • ${storageStats.webKnowledgeCount} web • GZIP: -$savings%",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onExportBackup,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("system_export_backup_button")
                ) {
                    Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Exportar JSON", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onImportBackup,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("system_import_backup_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Importar JSON", maxLines = 1)
                }
            }

            OutlinedButton(
                onClick = onRequestClearHistory,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("system_clear_history_button")
            ) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = ErrorCoral, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Limpar histórico local", color = ErrorCoral)
            }
        }
    }
}

@Composable
private fun RealPermissionsCard(
    hasMicPermission: Boolean,
    hasOverlayPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onOpenOverlaySettings: () -> Unit
) {
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(20.dp))
                Text(
                    text = "Permissões do Dispositivo (Estado Real)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            PermissionStatusRow(
                label = "Microfone (voz)",
                granted = hasMicPermission,
                grantedText = "Concedida",
                deniedText = "Negada",
                onAction = if (!hasMicPermission) onRequestMicPermission else null,
                actionLabel = "Autorizar"
            )
            PermissionStatusRow(
                label = "Sobreposição flutuante",
                granted = hasOverlayPermission,
                grantedText = "Ativa",
                deniedText = "Inativa",
                onAction = if (!hasOverlayPermission) onOpenOverlaySettings else null,
                actionLabel = "Configurar"
            )
            PermissionStatusRow(
                label = "Arquivos e backups (SAF)",
                granted = true,
                grantedText = "Sob demanda",
                deniedText = "",
                onAction = null,
                actionLabel = ""
            )
            PermissionStatusRow(
                label = "Internet (rede Android)",
                granted = true,
                grantedText = "Declarada",
                deniedText = "",
                onAction = null,
                actionLabel = ""
            )
        }
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    grantedText: String,
    deniedText: String,
    onAction: (() -> Unit)?,
    actionLabel: String
) {
    val color = if (granted) EmeraldOnline else AmberWarning
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(DeepSpaceSurfaceHigh)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(text = if (granted) grantedText else deniedText, style = MaterialTheme.typography.labelSmall, color = color)
        }
        if (onAction != null) {
            TextButton(onClick = onAction, modifier = Modifier.height(48.dp)) {
                Text(actionLabel, color = HoloCyan, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun PersonaStyleCard(
    settings: PersonaSettings,
    onSelectSarcasm: (SarcasmLevel) -> Unit,
    onSelectArchetype: (PersonaArchetype) -> Unit
) {
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.persona_section_sarcasm),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SarcasmLevel.entries.forEachIndexed { idx, level ->
                        val isSelected = settings.sarcasmLevel == level
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = SarcasmLevel.entries.size
                            ),
                            onClick = { onSelectSarcasm(level) },
                            selected = isSelected,
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = ElectricBlueContainer,
                                activeContentColor = HoloCyanSoft,
                                inactiveContainerColor = DeepSpaceSurfaceHigh,
                                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                activeBorderColor = HoloCyan,
                                inactiveBorderColor = HoloBorder
                            ),
                            modifier = Modifier.testTag("sarcasm_${level.name.lowercase()}")
                        ) {
                            Text(
                                text = level.label,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Text(
                    text = settings.sarcasmLevel.shortDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HoloBorder)
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.persona_section_archetype),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                PersonaArchetype.entries.forEach { archetype ->
                    val selected = settings.archetype == archetype
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (selected) ElectricBlueContainer.copy(alpha = 0.65f) else DeepSpaceSurfaceHigh
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) HoloCyan else HoloBorder,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelectArchetype(archetype) }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("archetype_${archetype.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (selected) HoloCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = archetype.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = archetype.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) ElectricBlue.copy(alpha = 0.25f) else DeepSpaceSurface
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) HoloCyan.copy(alpha = 0.55f) else HoloBorder,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = if (selected) "ATIVA" else "MODO",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) HoloCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceSynthesisCard(
    settings: PersonaSettings,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onChangePitch: (Float) -> Unit,
    onChangeRate: (Float) -> Unit,
    onTestVoice: () -> Unit
) {
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(ElectricBlueContainer)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RecordVoiceOver,
                        contentDescription = null,
                        tint = HoloCyan,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.persona_section_voice),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(DeepSpaceSurfaceHigh)
                    .border(1.dp, HoloBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.persona_auto_speak),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = settings.autoSpeak,
                    onCheckedChange = onToggleAutoSpeak,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = ElectricBlue,
                        checkedThumbColor = Color.White,
                        uncheckedTrackColor = DeepSpaceSurface,
                        uncheckedBorderColor = HoloBorder,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("auto_speak_switch")
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.persona_pitch_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = String.format(Locale.US, "%.2fx", settings.voicePitch),
                        style = MaterialTheme.typography.labelMedium,
                        color = HoloCyanSoft
                    )
                }
                Slider(
                    value = settings.voicePitch,
                    onValueChange = onChangePitch,
                    valueRange = 0.55f..1.35f,
                    colors = SliderDefaults.colors(
                        thumbColor = HoloCyanSoft,
                        activeTrackColor = ElectricBlue,
                        inactiveTrackColor = DeepSpaceSurfaceHighest,
                        activeTickColor = Color.Transparent,
                        inactiveTickColor = Color.Transparent
                    ),
                    modifier = Modifier.testTag("voice_pitch_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Grave", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text("Agudo", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.persona_rate_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = String.format(Locale.US, "%.2fx", settings.voiceRate),
                        style = MaterialTheme.typography.labelMedium,
                        color = HoloCyan
                    )
                }
                Slider(
                    value = settings.voiceRate,
                    onValueChange = onChangeRate,
                    valueRange = 0.65f..1.45f,
                    colors = SliderDefaults.colors(
                        thumbColor = HoloCyan,
                        activeTrackColor = HoloCyan,
                        inactiveTrackColor = DeepSpaceSurfaceHighest,
                        activeTickColor = Color.Transparent,
                        inactiveTickColor = Color.Transparent
                    ),
                    modifier = Modifier.testTag("voice_rate_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Lenta", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text("Rápida", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }

            Button(
                onClick = onTestVoice,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricBlue,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("test_voice_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_test_voice))
            }
        }
    }
}

@Composable
private fun GoogleAccountSyncCard(
    account: CloudAccountState,
    isSyncing: Boolean,
    onLink: () -> Unit,
    onSyncNow: () -> Unit,
    onUnlink: () -> Unit
) {
    val badgeColor = if (account.isSignedIn) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (account.isSignedIn) EmeraldOnline.copy(alpha = 0.42f) else HoloBorder,
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (account.isSignedIn) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = if (account.isSignedIn) EmeraldOnline else ElectricBlueBright,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.persona_section_account),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .border(1.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (account.isSignedIn) R.string.account_synced_badge else R.string.account_local_badge
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        maxLines = 1
                    )
                }
            }

            if (account.isSignedIn) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(DeepSpaceSurfaceHigh)
                        .border(1.dp, HoloBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = null,
                        tint = HoloCyan,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.displayName ?: "Conta Google",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = account.email ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onSyncNow,
                        enabled = !isSyncing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("sync_cloud_button")
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.account_sync_now), maxLines = 1)
                    }

                    TextButton(
                        onClick = onUnlink,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("unlink_google_button")
                    ) {
                        Text(
                            text = stringResource(R.string.account_unlink_button),
                            color = ErrorCoral
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.account_optional_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onLink,
                    enabled = !account.isConnecting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlueContainer,
                        contentColor = HoloCyanSoft
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .border(1.dp, ElectricBlue.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .testTag("link_google_button")
                ) {
                    if (account.isConnecting) {
                        CircularProgressIndicator(
                            color = HoloCyanSoft,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.account_link_button))
                }
            }
        }
    }
}

@Composable
private fun OverlayShortcutCard(
    hasOverlayPermission: Boolean,
    isBubbleActive: Boolean,
    onToggleBubble: (Boolean) -> Unit,
    onOpenOverlayNow: () -> Unit,
    onPinHomeWidget: () -> Unit
) {
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureInPictureAlt,
                    contentDescription = null,
                    tint = HoloCyan,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.persona_section_overlay),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(DeepSpaceSurfaceHigh)
                    .border(1.dp, HoloBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.overlay_toggle_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            if (hasOverlayPermission) {
                                R.string.overlay_toggle_desc
                            } else {
                                R.string.overlay_permission_prompt
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isBubbleActive,
                    onCheckedChange = onToggleBubble,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = ElectricBlue,
                        checkedThumbColor = Color.White,
                        uncheckedTrackColor = DeepSpaceSurface,
                        uncheckedBorderColor = HoloBorder,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("floating_bubble_switch")
                )
            }

            Button(
                onClick = onOpenOverlayNow,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricBlueContainer,
                    contentColor = HoloCyanSoft
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .border(1.dp, ElectricBlue.copy(alpha = 0.50f), RoundedCornerShape(12.dp))
                    .testTag("persona_open_overlay_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureInPictureAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.overlay_open_sheet_button))
            }

            OutlinedButton(
                onClick = onPinHomeWidget,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pin_home_widget_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Widgets,
                    contentDescription = null,
                    tint = HoloCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.overlay_pin_widget_button),
                    color = HoloCyan
                )
            }
        }
    }
}

@Composable
private fun AppUpdatesCard(
    currentVersionName: String,
    updateState: AppUpdateUiState,
    onCheckUpdates: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val isChecking = updateState is AppUpdateUiState.Checking
    val badgeText = when (updateState) {
        is AppUpdateUiState.UpdateAvailable -> "NOVA"
        is AppUpdateUiState.UpToDate -> "ATUAL"
        else -> "v$currentVersionName"
    }
    val badgeColor = when (updateState) {
        is AppUpdateUiState.UpdateAvailable -> HoloCyan
        is AppUpdateUiState.UpToDate -> EmeraldOnline
        is AppUpdateUiState.Error -> ErrorCoral
        else -> HoloCyanSoft
    }

    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (updateState is AppUpdateUiState.UpdateAvailable) {
                    HoloCyan.copy(alpha = 0.55f)
                } else {
                    HoloBorder
                },
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(HoloCyanContainer)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = HoloCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.persona_section_updates),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .border(1.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        maxLines = 1
                    )
                }
            }

            Text(
                text = stringResource(R.string.updates_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            when (updateState) {
                is AppUpdateUiState.UpdateAvailable -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(DeepSpaceSurfaceHigh)
                            .border(1.dp, HoloCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${updateState.title} (${updateState.latestVersion})",
                            style = MaterialTheme.typography.titleSmall,
                            color = HoloCyan
                        )
                        if (updateState.publishedDate.isNotBlank()) {
                            Text(
                                text = "Publicado em ${updateState.publishedDate}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = updateState.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Button(
                        onClick = { onOpenUrl(updateState.downloadOrPageUrl) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HoloCyanContainer,
                            contentColor = HoloCyan
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .border(1.dp, HoloCyan.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .testTag("open_update_github_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.updates_open_github))
                    }
                }

                is AppUpdateUiState.UpToDate -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(DeepSpaceSurfaceHigh)
                            .border(1.dp, EmeraldOnline.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Versão instalada: v${updateState.currentVersion} • ${updateState.latestRefLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOnline
                        )
                        Text(
                            text = updateState.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                is AppUpdateUiState.Error -> {
                    Text(
                        text = updateState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorCoral
                    )
                }

                else -> Unit
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCheckUpdates,
                    enabled = !isChecking,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlueContainer,
                        contentColor = HoloCyanSoft
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .border(1.dp, ElectricBlue.copy(alpha = 0.50f), RoundedCornerShape(12.dp))
                        .testTag("check_updates_button")
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            color = HoloCyanSoft,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.updates_checking), maxLines = 1)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.updates_check_button), maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = { onOpenUrl(GITHUB_REPO_URL) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("open_github_repo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = stringResource(R.string.updates_open_repo),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = stringResource(R.string.updates_policy_note),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}
