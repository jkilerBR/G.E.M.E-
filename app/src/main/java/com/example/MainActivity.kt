package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.model.InputModality
import com.example.ui.AssistantViewModel
import com.example.ui.screens.CoreScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.PersonaScreen
import com.example.ui.screens.SkillsScreen
import com.example.ui.theme.AmethystBright
import com.example.ui.theme.AmethystContainer
import com.example.ui.theme.IADasTrevasTheme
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

        setContent {
            IADasTrevasTheme {
                DarkAssistantApp()
            }
        }
    }
}

@Composable
private fun DarkAssistantApp(
    viewModel: AssistantViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val coreState by viewModel.coreState.collectAsStateWithLifecycle()
    val personaSettings by viewModel.personaSettings.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()

    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.CORE) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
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
                    snackbarHostState.showSnackbar(context.getString(R.string.voice_not_available))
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
                snackbarHostState.showSnackbar(context.getString(R.string.perm_mic_rationale))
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianVoid,
            contentWindowInsets = WindowInsets.safeDrawing,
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
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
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
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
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
                            onQuickPromptClick = { viewModel.sendCommand(it, InputModality.TEXT) },
                            onToggleAutoSpeak = viewModel::toggleAutoSpeak,
                            onOpenGoogleAssistant = viewModel::openGoogleAssistantDirect,
                            onReplaySpeech = viewModel::speakText,
                            onRetryLast = viewModel::retryLastCommand,
                            onDismissBanner = viewModel::clearBanner,
                            onShowMessage = showMessage
                        )

                        AppDestination.HISTORY -> HistoryScreen(
                            entries = historyEntries,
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
                                currentDestination = AppDestination.CORE
                                viewModel.executeSkillFromCatalog(skill)
                            }
                        )

                        AppDestination.PERSONA -> PersonaScreen(
                            settings = personaSettings,
                            onSelectSarcasm = viewModel::setSarcasmLevel,
                            onSelectArchetype = viewModel::setArchetype,
                            onToggleAutoSpeak = viewModel::toggleAutoSpeak,
                            onChangePitch = viewModel::setVoicePitch,
                            onChangeRate = viewModel::setVoiceRate,
                            onTestVoice = viewModel::testPersonaVoice
                        )
                    }
                }
            }
        }
    }
}
