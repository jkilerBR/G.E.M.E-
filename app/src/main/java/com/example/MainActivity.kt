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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.BuildConfig
import com.example.ai.configureAppCheck
import com.example.cloud.GitHubUpdateChecker
import com.example.model.InputModality
import com.example.overlay.OverlayUtils
import com.example.ui.AssistantViewModel
import com.example.ui.screens.CoreScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ImageGenScreen
import com.example.ui.screens.PersonaScreen
import com.example.ui.screens.SkillsScreen
import com.example.widget.DarkAssistantWidgetProvider
import com.example.ui.theme.AmethystBright
import com.example.ui.theme.AmethystContainer
import com.example.ui.theme.AmethystPrimary
import com.example.ui.theme.IADasTrevasTheme
import com.example.ui.theme.ObsidianBorderSubtle
import com.example.ui.theme.ObsidianLowest
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianVoid
import kotlinx.coroutines.launch

private enum class AppDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CORE("core", R.string.nav_core, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    HISTORY("history", R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History),
    SKILLS("skills", R.string.nav_skills, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    IMAGE("image", R.string.nav_image, Icons.Rounded.Image, Icons.Outlined.Image),
    PERSONA("persona", R.string.nav_persona, Icons.Rounded.Tune, Icons.Outlined.Tune)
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
            IADasTrevasTheme {
                DarkAssistantApp(initialRoute = initialRoute)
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
    val personaSettings by viewModel.personaSettings.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()
    val cloudAccount by viewModel.cloudAccount.collectAsStateWithLifecycle()
    val isSyncingCloud by viewModel.isSyncingCloud.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val isBubbleActive by OverlayUtils.isBubbleActive.collectAsStateWithLifecycle()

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
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasOverlayPermission by remember {
        mutableStateOf(OverlayUtils.canDrawOverlays(context))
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
                hasOverlayPermission = OverlayUtils.canDrawOverlays(context)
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
            .background(ObsidianVoid)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianVoid,
            contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ObsidianSurfaceHigh,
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
                                .height(1.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            ObsidianBorderSubtle,
                                            AmethystPrimary.copy(alpha = 0.40f),
                                            ObsidianBorderSubtle
                                        )
                                    )
                                )
                        )
                        NavigationBar(
                            containerColor = ObsidianLowest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            AppDestination.entries.forEach { dest ->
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
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = AmethystBright,
                                        selectedTextColor = AmethystBright,
                                        indicatorColor = AmethystContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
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
                        containerColor = ObsidianLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        AppDestination.entries.forEach { dest ->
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
                                    selectedIconColor = AmethystBright,
                                    selectedTextColor = AmethystBright,
                                    indicatorColor = AmethystContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentDestination) {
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
                            onReplaySpeech = viewModel::speakText,
                            onRetryLast = viewModel::retryLastCommand,
                            onDismissExchange = viewModel::dismissLatestExchange,
                            onDismissBanner = viewModel::clearBanner,
                            onShowMessage = showMessage
                        )

                        AppDestination.HISTORY -> HistoryScreen(
                            entries = historyEntries,
                            isCloudLinked = cloudAccount.isSignedIn,
                            onReplaySpeech = viewModel::speakText,
                            onDeleteRecord = viewModel::deleteHistoryRecord,
                            onClearAll = viewModel::clearAllHistory,
                            onShowMessage = showMessage
                        )

                        AppDestination.SKILLS -> SkillsScreen(
                            telemetry = coreState.telemetry,
                            skills = viewModel.skillCatalog,
                            onRefreshTelemetry = viewModel::refreshTelemetry,
                            onToggleTorch = viewModel::toggleTorchDirect,
                            onExecuteSkill = { skill ->
                                if (skill.id == "generate_image") {
                                    currentDestination = AppDestination.IMAGE
                                } else {
                                    currentDestination = AppDestination.CORE
                                }
                                viewModel.executeSkillFromCatalog(skill)
                            }
                        )

                        AppDestination.IMAGE -> ImageGenScreen(
                            state = imageStudioState,
                            onPromptChange = viewModel::updateImagePrompt,
                            onSelectAspect = viewModel::selectImageAspect,
                            onSelectEngine = viewModel::selectImageEngine,
                            onReferenceImagePicked = viewModel::setReferenceImage,
                            onGenerateClick = { viewModel.generateImageWithNanoBanana() },
                            onSelectRecent = viewModel::selectRecentImage,
                            onShowMessage = showMessage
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
                            }
                        )
                    }
                }
            }
        }
    }
}
