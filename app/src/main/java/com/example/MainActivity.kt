package com.example

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.cloud.GitHubUpdateChecker
import com.example.cognitive.OfflineIntelligenceEngine
import com.example.model.AssistantStatus
import com.example.model.ConnectivityStatus
import com.example.model.EvolutionApprovalStatus
import com.example.model.InputModality
import com.example.model.ModuleDiagnostic
import com.example.overlay.OverlayUtils
import com.example.ui.AssistantViewModel
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.CoreScreen
import com.example.ui.screens.EvolutionScreen
import com.example.ui.screens.ImageGenScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.PersonaScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.theme.DeepSpaceLowest
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.DeepSpaceVoid
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloBorderSubtle
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.IADasTrevasTheme
import com.example.widget.DarkAssistantWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AppDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val showInPrimaryNav: Boolean = true
) {
    CORE("core", R.string.nav_core, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    MEMORY("history", R.string.nav_memory, Icons.Rounded.Memory, Icons.Outlined.Memory),
    PROJECTS("projects", R.string.nav_projects, Icons.Rounded.Code, Icons.Outlined.Code),
    SKILLS("skills", R.string.nav_skills, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    PERSONA("persona", R.string.nav_persona, Icons.Rounded.Tune, Icons.Outlined.Tune),
    IMAGE("image", R.string.nav_image, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, showInPrimaryNav = false),
    BROWSER("browser", R.string.nav_browser, Icons.Rounded.Public, Icons.Rounded.Public, showInPrimaryNav = false)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val initialRoute = intent?.getStringExtra(OverlayUtils.EXTRA_INITIAL_TAB)

        setContent {
            val appViewModel: AssistantViewModel = viewModel()
            val liveUiConfig by appViewModel.uiConfig.collectAsStateWithLifecycle()
            IADasTrevasTheme(uiConfig = liveUiConfig) {
                DarkAssistantApp(initialRoute = initialRoute, viewModel = appViewModel)
            }
        }
    }
}

@Composable
private fun DarkAssistantApp(
    initialRoute: String? = null,
    viewModel: AssistantViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val voiceNotAvailableMsg = stringResource(R.string.voice_not_available)
    val micRationaleMsg = stringResource(R.string.perm_mic_rationale)
    val overlayPermMsg = stringResource(R.string.overlay_permission_prompt)
    val widgetPinFallbackMsg = stringResource(R.string.overlay_widget_pin_unsupported)

    val coreState by viewModel.coreState.collectAsStateWithLifecycle()
    val imageStudioState by viewModel.imageStudioState.collectAsStateWithLifecycle()
    val pendingImageNav by viewModel.pendingImageNavigation.collectAsStateWithLifecycle()
    val browserUiState by viewModel.browserUiState.collectAsStateWithLifecycle()
    val pendingBrowserNav by viewModel.pendingBrowserNavigation.collectAsStateWithLifecycle()
    val personaSettings by viewModel.personaSettings.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()
    val memoryEntries by viewModel.memoryEntries.collectAsStateWithLifecycle()
    val skillEvolutions by viewModel.skillEvolutions.collectAsStateWithLifecycle()
    val moduleDiagnostics by viewModel.moduleDiagnostics.collectAsStateWithLifecycle()
    val isGeneratingProposal by viewModel.isGeneratingProposal.collectAsStateWithLifecycle()
    val proposalFeedback by viewModel.proposalFeedback.collectAsStateWithLifecycle()
    val cloudAccount by viewModel.cloudAccount.collectAsStateWithLifecycle()
    val isSyncingCloud by viewModel.isSyncingCloud.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val uiConfig by viewModel.uiConfig.collectAsStateWithLifecycle()
    val canRollbackUi by viewModel.canRollbackUi.collectAsStateWithLifecycle()
    val pendingUiAdjustment by viewModel.pendingUiAdjustment.collectAsStateWithLifecycle()
    val maintenanceReport by viewModel.maintenanceReport.collectAsStateWithLifecycle()
    val isRunningMaintenance by viewModel.isRunningMaintenance.collectAsStateWithLifecycle()
    val maintenanceFeedback by viewModel.maintenanceFeedback.collectAsStateWithLifecycle()
    val isBubbleActive by OverlayUtils.isBubbleActive.collectAsStateWithLifecycle()
    val connectivitySnapshot by viewModel.connectivitySnapshot.collectAsStateWithLifecycle()
    val networkUsage by viewModel.networkUsage.collectAsStateWithLifecycle()
    val voiceSettings by viewModel.voiceSettings.collectAsStateWithLifecycle()
    val voiceTelemetry by viewModel.voiceTelemetry.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val localResourceSnapshot by viewModel.localResourceSnapshot.collectAsStateWithLifecycle()
    val localEngineStatus by viewModel.localEngineStatus.collectAsStateWithLifecycle()
    val localLoadedModelName by viewModel.localLoadedModelName.collectAsStateWithLifecycle()
    val localEngineLastError by viewModel.localEngineLastError.collectAsStateWithLifecycle()
    val modelDownloadProgress by viewModel.modelDownloadProgress.collectAsStateWithLifecycle()
    val hybridRouterState by viewModel.hybridRouterState.collectAsStateWithLifecycle()
    val multiAgentState by viewModel.multiAgentState.collectAsStateWithLifecycle()
    val persistentTasks by viewModel.persistentTasks.collectAsStateWithLifecycle()
    val projectIndexSummary by viewModel.projectIndexSummary.collectAsStateWithLifecycle()
    val projectSearchHits by viewModel.projectSearchHits.collectAsStateWithLifecycle()
    val lastDebugReport by viewModel.lastDebugReport.collectAsStateWithLifecycle()
    val managedPatches by viewModel.managedPatches.collectAsStateWithLifecycle()
    val operationalTrace by viewModel.operationalTrace.collectAsStateWithLifecycle()
    val agentLastReport by viewModel.agentLastReport.collectAsStateWithLifecycle()
    val improvementProposals by viewModel.improvementProposals.collectAsStateWithLifecycle()
    val voiceNavEvent by viewModel.voiceNavEvent.collectAsStateWithLifecycle()
    val personalityProfile by viewModel.personalityProfile.collectAsStateWithLifecycle()
    val webKnowledgeEntries by viewModel.webKnowledgeEntries.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val executionLogs by viewModel.executionLogs.collectAsStateWithLifecycle()
    val lastCodeAnalysis by viewModel.lastCodeAnalysis.collectAsStateWithLifecycle()
    val projectFeedback by viewModel.projectFeedback.collectAsStateWithLifecycle()
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()
    val deviceProfile by viewModel.deviceResourceProfile.collectAsStateWithLifecycle()
    val dynamicSkills by viewModel.dynamicSkills.collectAsStateWithLifecycle()

    val startDest = remember(initialRoute) {
        AppDestination.entries.find { it.route == initialRoute } ?: AppDestination.CORE
    }
    var currentDestination by rememberSaveable { mutableStateOf(startDest) }

    LaunchedEffect(pendingImageNav) {
        if (pendingImageNav) {
            currentDestination = AppDestination.IMAGE
            viewModel.consumeImageNavigation()
        }
    }
    LaunchedEffect(pendingBrowserNav) {
        if (pendingBrowserNav) {
            currentDestination = AppDestination.BROWSER
            viewModel.consumeBrowserNavigation()
        }
    }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasOverlayPermission by remember {
        mutableStateOf(OverlayUtils.canDrawOverlays(context))
    }

    LaunchedEffect(voiceNavEvent) {
        when (voiceNavEvent) {
            "projects" -> currentDestination = AppDestination.PROJECTS
            "persona" -> currentDestination = AppDestination.PERSONA
            "memory" -> currentDestination = AppDestination.MEMORY
            "history" -> currentDestination = AppDestination.MEMORY
            "browser" -> currentDestination = AppDestination.BROWSER
        }
        if (voiceNavEvent != null) viewModel.consumeVoiceNavEvent()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.updateVoiceAssistantSettings { it.copy(backgroundListeningAllowed = true) }
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Permissão de notificação negada; escuta em segundo plano desativada.")
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.onAppBackgrounded()
            } else if (event == Lifecycle.Event.ON_RESUME) {
                hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasMicPermission && voiceSettings.activeListeningEnabled) {
                    viewModel.onMicPermissionRevoked()
                }
                hasOverlayPermission = OverlayUtils.canDrawOverlays(context)
                viewModel.onAppForegrounded()
                viewModel.refreshTelemetry()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val fallbackSpeechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val transcript = matches?.firstOrNull()?.trim().orEmpty()
            if (transcript.isNotEmpty()) {
                currentDestination = AppDestination.CORE
                viewModel.sendCommand(transcript, InputModality.VOICE)
            }
        }
    }

    val triggerVoiceInput: () -> Unit = {
        val started = viewModel.startVoiceListening()
        if (!started) {
            runCatching {
                fallbackSpeechLauncher.launch(viewModel.buildFallbackRecognizerIntent())
            }.onFailure {
                scope.launch {
                    snackbarHostState.showSnackbar(voiceNotAvailableMsg)
                }
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            triggerVoiceInput()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(micRationaleMsg)
            }
        }
    }

    val onMicAction: () -> Unit = {
        val grantedNow = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasMicPermission = grantedNow
        if (grantedNow) {
            triggerVoiceInput()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.exportBackupJson()
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } != null
                    }.getOrDefault(false)
                }
                showMessage(if (ok) "Backup JSON exportado com sucesso." else "Falha ao gravar backup JSON.")
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.getOrNull()
                }
                if (raw.isNullOrBlank()) {
                    showMessage("Não foi possível ler o arquivo selecionado.")
                } else {
                    viewModel.importBackupJson(raw, onDone = showMessage)
                }
            }
        }
    }

    val pickLocalModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.registerLocalModel(uri, onFeedback = showMessage)
        }
    }

    if (currentDestination != AppDestination.CORE) {
        BackHandler {
            currentDestination = AppDestination.CORE
        }
    }

    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepSpaceVoid)
    ) {
        val useRail = maxWidth >= 600.dp
        val showRightConsolePane = maxWidth >= 900.dp

        Scaffold(
            containerColor = DeepSpaceVoid,
            contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = DeepSpaceSurfaceHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            bottomBar = {
                if (!useRail && !isImeVisible) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.8.dp)
                                .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.06f))
                        )
                        NavigationBar(
                            containerColor = DeepSpaceVoid,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            AppDestination.entries.filter { it.showInPrimaryNav }.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = HoloCyan,
                                        selectedTextColor = HoloCyan,
                                        indicatorColor = ElectricBlueContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = DeepSpaceLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))
                        AppDestination.entries.filter { it.showInPrimaryNav }.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = HoloCyan,
                                    selectedTextColor = HoloCyan,
                                    indicatorColor = ElectricBlueContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                val activeModelLabel = remember(connectivitySnapshot.status, localModels, deviceProfile) {
                    val selectedLocal = localModels.firstOrNull { it.isSelected }
                    when {
                        connectivitySnapshot.status == ConnectivityStatus.OFFLINE && selectedLocal != null && deviceProfile?.runtimeEngineAvailable == true ->
                            selectedLocal.displayName
                        connectivitySnapshot.status == ConnectivityStatus.OFFLINE ->
                            "HCMS Offline"
                        else -> "Gemini Online"
                    }
                }
                val availableRamLabel = remember(deviceProfile) {
                    val profile = deviceProfile
                    if (profile != null && profile.availableRamMb > 0L) {
                        "${OfflineIntelligenceEngine.formatMb(profile.availableRamMb)} RAM"
                    } else ""
                }

                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = currentDestination,
                        transitionSpec = {
                            if (personaSettings.reducedMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                            }
                        },
                        label = "destination_transition"
                    ) { destination ->
                        when (destination) {
                            AppDestination.CORE -> CoreScreen(
                                uiState = coreState,
                                personaSettings = personaSettings,
                                hasMicPermission = hasMicPermission,
                                onRequestMicPermission = {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                onMicClick = onMicAction,
                                onStopClick = viewModel::stopVoiceOrSpeech,
                                onInputChange = viewModel::updateInputText,
                                onSendText = { viewModel.sendCommand(it, InputModality.TEXT) },
                                onToggleAutoSpeak = viewModel::toggleAutoSpeak,
                                onOpenGoogleAssistant = viewModel::openGoogleAssistantDirect,
                                onOpenOverlay = {
                                    OverlayUtils.launchAssistantOverlay(context, autoListen = false)
                                },
                                onOpenImageStudio = { currentDestination = AppDestination.IMAGE },
                                onOpenBrowser = { currentDestination = AppDestination.BROWSER },
                                onOpenWebUrl = { url -> viewModel.openUrlInIntegratedBrowser(url) },
                                onReplaySpeech = viewModel::speakText,
                                onRetryLast = viewModel::retryLastCommand,
                                onDismissExchange = viewModel::dismissLatestExchange,
                                onDismissBanner = viewModel::clearBanner,
                                onShowMessage = showMessage,
                                canRollbackUi = canRollbackUi,
                                pendingUiAdjustment = pendingUiAdjustment,
                                onApplyPendingUi = viewModel::applyPendingUiAdjustment,
                                onDismissPendingUi = viewModel::dismissPendingUiAdjustment,
                                onRollbackUi = viewModel::rollbackUiConfig,
                                recentHistory = historyEntries,
                                activeModelLabel = activeModelLabel,
                                availableRamLabel = availableRamLabel,
                                voiceTelemetry = voiceTelemetry,
                                operationalTrace = operationalTrace,
                                onOpenHistory = { currentDestination = AppDestination.MEMORY }
                            )

                            AppDestination.MEMORY -> MemoryScreen(
                                memories = memoryEntries,
                                historyEntries = historyEntries,
                                webKnowledge = webKnowledgeEntries,
                                projects = projects,
                                storageStats = storageStats,
                                isCloudLinked = cloudAccount.isSignedIn,
                                onAddMemory = viewModel::addMemory,
                                onUpdateMemory = viewModel::updateMemory,
                                onDeleteMemory = viewModel::deleteMemory,
                                onDeleteWebKnowledge = viewModel::deleteWebKnowledge,
                                onClearWebKnowledge = viewModel::clearWebKnowledge,
                                onExportBackup = {
                                    exportBackupLauncher.launch("assistente_backup.json")
                                },
                                onImportBackup = {
                                    importBackupLauncher.launch(arrayOf("application/json", "text/*"))
                                },
                                onReplaySpeech = viewModel::speakText,
                                onDeleteHistoryRecord = viewModel::deleteHistoryRecord,
                                onClearAllHistory = viewModel::clearAllHistory,
                                onShowMessage = showMessage,
                                reducedMotion = personaSettings.reducedMotion
                            )

                        AppDestination.PROJECTS -> ProjectsScreen(
                            projects = projects,
                            executionLogs = executionLogs,
                            lastCodeAnalysis = lastCodeAnalysis,
                            projectFeedback = projectFeedback,
                            onCreateProject = viewModel::createProject,
                            onDeleteProject = viewModel::deleteProject,
                            onSaveProjectFile = viewModel::saveProjectFile,
                            onReadProjectFile = viewModel::readProjectFile,
                            onDeleteProjectFile = viewModel::deleteProjectFile,
                            onAnalyzeCode = viewModel::analyzeProjectCode,
                            projectIndex = projectIndexSummary,
                            projectSearchHits = projectSearchHits,
                            lastDebugReport = lastDebugReport,
                            managedPatches = managedPatches,
                            onIndexProject = { id -> viewModel.indexSelectedProject(id, showMessage) },
                            onSearchInProject = { id, q -> viewModel.searchInSelectedProject(id, q, showMessage) },
                            onRunAutonomousDebug = { id -> viewModel.runAutonomousDebug(id, showMessage) },
                            onApplyPatch = { id -> viewModel.approveAndApplyPatch(id, showMessage) },
                            onRollbackPatch = { id -> viewModel.rollbackManagedPatch(id, showMessage) },
                            onShowMessage = showMessage
                        )

                        AppDestination.SKILLS -> EvolutionScreen(
                            telemetry = coreState.telemetry,
                            skills = viewModel.skillCatalog,
                            dynamicSkills = dynamicSkills,
                            onToggleDynamicSkill = viewModel::setSkillEnabled,
                            evolutions = skillEvolutions,
                            isGeneratingProposal = isGeneratingProposal,
                            proposalFeedback = proposalFeedback,
                            onRefreshTelemetry = viewModel::refreshTelemetry,
                            onToggleTorch = viewModel::toggleTorchDirect,
                            onExecuteSkill = { skill ->
                                if (skill.id == "generate_image") {
                                    currentDestination = AppDestination.IMAGE
                                } else {
                                    currentDestination = AppDestination.CORE
                                }
                                viewModel.executeSkillFromCatalog(skill)
                            },
                            onGenerateProposal = viewModel::generateSkillProposal,
                            onRunEvolutionTest = viewModel::runEvolutionSelfTest,
                            onAuthorizeAndApply = viewModel::authorizeAndApplyEvolution,
                            onRollbackEvolution = viewModel::rollbackEvolution,
                            uiConfig = uiConfig,
                            canRollbackUi = canRollbackUi,
                            pendingUiAdjustment = pendingUiAdjustment,
                            maintenanceReport = maintenanceReport,
                            isRunningMaintenance = isRunningMaintenance,
                            maintenanceFeedback = maintenanceFeedback,
                            onSelectTheme = { viewModel.setThemePreset(it) },
                            onSelectHoloScale = { viewModel.setHoloScale(it) },
                            onSelectDensity = { viewModel.setUiDensity(it) },
                            onToggleOrbitalRings = viewModel::setShowOrbitalRings,
                            onToggleScanline = viewModel::setShowScanline,
                            onToggleAutoApplyUi = viewModel::setAutoApplyUiAdjustments,
                            onApplyPendingUi = viewModel::applyPendingUiAdjustment,
                            onDismissPendingUi = viewModel::dismissPendingUiAdjustment,
                            onRollbackUi = viewModel::rollbackUiConfig,
                            onResetUiDefault = viewModel::resetUiConfigToDefault,
                            onRunDiagnostics = { viewModel.runSystemDiagnostics(showBanner = false) },
                            onRunAutoMaintenance = viewModel::runSafeAutoMaintenance,
                            onCleanCache = { viewModel.cleanSafeCache(showBanner = false) },
                            executionLogs = executionLogs,
                            runtimeAvailable = deviceProfile?.runtimeEngineAvailable == true
                        )

                        AppDestination.IMAGE -> ImageGenScreen(
                            state = imageStudioState,
                            onPromptChange = viewModel::updateImagePrompt,
                            onSelectAspect = viewModel::selectImageAspect,
                            onGenerateClick = { viewModel.generateImage() },
                            onSelectRecent = viewModel::selectRecentImage,
                            onShowMessage = showMessage
                        )

                        AppDestination.BROWSER -> BrowserScreen(
                            uiState = browserUiState,
                            browserManager = viewModel.browserManager,
                            onCloseBrowser = { currentDestination = AppDestination.CORE }
                        )

                        AppDestination.PERSONA -> PersonaScreen(
                            settings = personaSettings,
                            cloudAccount = cloudAccount,
                            isSyncingCloud = isSyncingCloud,
                            hasOverlayPermission = hasOverlayPermission,
                            isBubbleActive = isBubbleActive,
                            onSelectSarcasm = viewModel::setSarcasmLevel,
                            onSelectArchetype = viewModel::setArchetype,
                            onToggleAutoSpeak = viewModel::toggleAutoSpeak,
                            onToggleReducedMotion = viewModel::setReducedMotion,
                            moduleDiagnostics = moduleDiagnostics,
                            onChangePitch = viewModel::setVoicePitch,
                            onChangeRate = viewModel::setVoiceRate,
                            onTestVoice = viewModel::testPersonaVoice,
                            onLinkGoogleAccount = {
                                viewModel.linkGoogleAccount(context, onFeedback = showMessage)
                            },
                            onSyncCloudNow = {
                                viewModel.syncCloudNow(onFeedback = showMessage)
                            },
                            onUnlinkGoogleAccount = {
                                viewModel.unlinkGoogleAccount(onFeedback = showMessage)
                            },
                            onToggleFloatingBubble = { enable ->
                                if (enable) {
                                    if (OverlayUtils.canDrawOverlays(context)) {
                                        val started = OverlayUtils.startFloatingBubble(context)
                                        if (!started) {
                                            showMessage(overlayPermMsg)
                                        }
                                    } else {
                                        showMessage(overlayPermMsg)
                                        OverlayUtils.openOverlayPermissionSettings(context)
                                    }
                                } else {
                                    OverlayUtils.stopFloatingBubble(context)
                                }
                            },
                            onOpenOverlayNow = {
                                OverlayUtils.launchAssistantOverlay(context, autoListen = false)
                            },
                            onPinHomeWidget = {
                                val manager = AppWidgetManager.getInstance(context)
                                val provider = ComponentName(context, DarkAssistantWidgetProvider::class.java)
                                val pinned = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                    manager.isRequestPinAppWidgetSupported
                                ) {
                                    runCatching {
                                        manager.requestPinAppWidget(provider, null, null)
                                    }.getOrDefault(false)
                                } else {
                                    false
                                }
                                if (!pinned) {
                                    showMessage(widgetPinFallbackMsg)
                                }
                            },
                            currentVersionName = BuildConfig.VERSION_NAME,
                            updateState = updateState,
                            onCheckUpdates = {
                                viewModel.checkForUpdates(onFeedback = showMessage)
                            },
                            onOpenUpdateUrl = { url ->
                                if (GitHubUpdateChecker.isSafeGitHubUrl(url)) {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    }.onFailure {
                                        showMessage("Não foi possível abrir o navegador para o GitHub.")
                                    }
                                } else {
                                    showMessage("Link de atualização inválido.")
                                }
                            },
                            connectivitySnapshot = connectivitySnapshot,
                            personalityProfile = personalityProfile,
                            deviceProfile = deviceProfile,
                            localModels = localModels,
                            onSelectOperationMode = viewModel::setPreferredOperationMode,
                            onSelectAutonomy = viewModel::setAutonomyLevel,
                            onUpdatePersonalityProfile = viewModel::updatePersonalityProfile,
                            onResetPersonalityProfile = { viewModel.resetPersonalityProfile(showMessage) },
                            onRefreshDeviceProfile = viewModel::refreshDeviceProfile,
                            onPickModelSaf = { pickLocalModelLauncher.launch(arrayOf("*/*")) },
                            onScanLocalModels = { viewModel.scanLocalModels(showMessage) },
                            onSelectLocalModel = viewModel::selectLocalModel,
                            onDeleteLocalModel = viewModel::deleteLocalModel,
                            onToggleAutoWeb = viewModel::setAutoWebSearch,
                            onToggleCloudSync = viewModel::setAllowCloudSync,
                            networkUsage = networkUsage,
                            onClearNetworkUsage = {
                                viewModel.clearNetworkUsageLog()
                                showMessage("Registro de consumo de internet limpo.")
                            },
                            voiceSettings = voiceSettings,
                            voiceTelemetry = voiceTelemetry,
                            availableVoices = availableVoices,
                            isSpeaking = coreState.status == AssistantStatus.SPEAKING,
                            onToggleActiveListening = { enable ->
                                if (enable && !hasMicPermission) {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    showMessage("Autorize o microfone e ative a escuta novamente.")
                                } else {
                                    viewModel.setWakeWordListeningEnabled(enable, onFeedback = showMessage)
                                }
                            },
                            onToggleBackgroundListening = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.updateVoiceAssistantSettings { it.copy(backgroundListeningAllowed = enable) }
                                }
                            },
                            onToggleOfflinePriority = { enable ->
                                viewModel.updateVoiceAssistantSettings { it.copy(preferOfflineRecognition = enable) }
                            },
                            onToggleActivationSound = { enable ->
                                viewModel.updateVoiceAssistantSettings { it.copy(activationSoundEnabled = enable) }
                            },
                            onSelectVoiceSensitivity = { sens ->
                                viewModel.updateVoiceAssistantSettings { it.copy(sensitivity = sens) }
                            },
                            onSelectVoice = { name ->
                                viewModel.updateVoiceAssistantSettings { it.copy(selectedVoiceName = name) }
                            },
                            onInterruptVoice = viewModel::interruptVoiceResponse,
                            agentLastReport = agentLastReport,
                            improvementProposals = improvementProposals,
                            agentToolCount = viewModel.functionCallingEngine.toolSpecs.size,
                            onRunAgentDiagnostic = { viewModel.runAgentDiagnosticPlan() },
                            onInspectImprovements = { viewModel.inspectSelfImprovements(showMessage) },
                            onApplyProposal = { id -> viewModel.applyImprovementProposal(id, showMessage) },
                            onRollbackProposal = { id -> viewModel.rollbackImprovementProposal(id, showMessage) },
                            routerState = hybridRouterState,
                            localEngineStatus = localEngineStatus,
                            loadedLocalModelName = localLoadedModelName,
                            localEngineError = localEngineLastError,
                            localResourceSnapshot = localResourceSnapshot,
                            localModelCatalog = viewModel.localModelManager.verifiedCatalog,
                            modelDownloadProgress = modelDownloadProgress,
                            onInstallCatalogModel = { entry -> viewModel.installCatalogModel(entry, showMessage) },
                            onCancelModelDownload = viewModel::cancelModelDownload,
                            onDeleteLocalModelItem = { item -> viewModel.deleteLocalModelAndStorage(item, showMessage) },
                            onTestLocalInference = { viewModel.testLocalInference(showMessage) },
                            onUnloadLocalModel = { viewModel.unloadLocalModel(showMessage) },
                            multiAgentState = multiAgentState,
                            persistentTasks = persistentTasks,
                            onSelectMultiAgentMode = viewModel::setMultiAgentMode,
                            onRunMultiAgentDiagnostic = { viewModel.runMultiAgentDiagnostic(showMessage) },
                            onCancelMultiAgentRun = viewModel::cancelMultiAgentRun,
                            onResumePersistentTask = { id -> viewModel.resumePersistentTask(id, showMessage) },
                            onCancelPersistentTask = { id -> viewModel.cancelPersistentTask(id, showMessage) },
                            storageStats = storageStats,
                            hasMicPermission = hasMicPermission,
                            onRequestMicPermission = {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onExportBackup = {
                                exportBackupLauncher.launch("assistente_backup.json")
                            },
                            onImportBackup = {
                                importBackupLauncher.launch(arrayOf("application/json", "text/*"))
                            },
                            onClearAllHistory = viewModel::clearAllHistory
                        )
                        }
                    }
                }

                // Right Supporting Console Pane on Expanded/Desktop Widths
                if (showRightConsolePane) {
                    RightSystemConsolePane(
                        diagnostics = moduleDiagnostics,
                        appliedEvolutionsCount = skillEvolutions.count { it.approvalStatus == EvolutionApprovalStatus.APPLIED },
                        batteryPercent = coreState.telemetry.batteryPercent,
                        timeText = coreState.telemetry.formattedTime
                    )
                }
            }
        }
    }
}

@Composable
private fun RightSystemConsolePane(
    diagnostics: List<ModuleDiagnostic>,
    appliedEvolutionsCount: Int,
    batteryPercent: Int,
    timeText: String
) {
    Column(
        modifier = Modifier
            .width(276.dp)
            .fillMaxHeight()
            .background(DeepSpaceLowest)
            .border(1.dp, HoloBorderSubtle)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "PAINEL OPERACIONAL",
            style = MaterialTheme.typography.labelMedium,
            color = HoloCyan
        )
        Surface(
            color = DeepSpaceSurface,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, HoloBorder, RoundedCornerShape(14.dp))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Hora", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(timeText, style = MaterialTheme.typography.labelMedium, color = HoloCyan)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Bateria", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (batteryPercent >= 0) "$batteryPercent%" else "--",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldOnline
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Evoluções", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$appliedEvolutionsCount aplicadas", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        Text(
            text = "MÓDULOS ATIVOS",
            style = MaterialTheme.typography.labelMedium,
            color = HoloCyan
        )
        diagnostics.forEach { mod ->
            Surface(
                color = DeepSpaceSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, HoloBorderSubtle, RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (mod.isActive) EmeraldOnline else ErrorCoral)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mod.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = mod.statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
