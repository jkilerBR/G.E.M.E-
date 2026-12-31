package com.example.overlay

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.MainActivity
import com.example.R
import com.example.ai.configureAppCheck
import com.example.model.AssistantStatus
import com.example.model.InputModality
import com.example.ui.AssistantViewModel
import com.example.ui.components.DarkAiOrb
import com.example.ui.theme.AbyssalCyan
import com.example.ui.theme.AmethystBright
import com.example.ui.theme.AmethystContainer
import com.example.ui.theme.AmethystGlow
import com.example.ui.theme.AmethystPrimary
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonSecondary
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.IADasTrevasTheme
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianLowest
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ObsidianSurfaceHigh

class AssistantOverlayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Ensure Firebase App Check is configured before any Firebase / ViewModel calls.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val autoListen = intent?.getBooleanExtra(OverlayUtils.EXTRA_AUTO_LISTEN, true) ?: true

        setContent {
            IADasTrevasTheme {
                AssistantOverlaySheet(
                    autoListenOnOpen = autoListen,
                    onClose = { finish() },
                    onExpandToApp = {
                        val openMain = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        }
                        startActivity(openMain)
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
private fun AssistantOverlaySheet(
    autoListenOnOpen: Boolean,
    onClose: () -> Unit,
    onExpandToApp: () -> Unit,
    viewModel: AssistantViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coreState by viewModel.coreState.collectAsStateWithLifecycle()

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
                viewModel.sendCommand(transcript, InputModality.VOICE)
            }
        }
    }

    val triggerVoice: () -> Unit = {
        if (!viewModel.startVoiceListening()) {
            runCatching {
                fallbackSpeechLauncher.launch(viewModel.buildFallbackRecognizerIntent())
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) triggerVoice()
    }

    LaunchedEffect(autoListenOnOpen) {
        if (autoListenOnOpen && hasMicPermission) {
            triggerVoice()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.onAppBackgrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isActive = coreState.status == AssistantStatus.LISTENING ||
        coreState.status == AssistantStatus.SPEAKING

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            color = ObsidianSurface.copy(alpha = 0.97f),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .imePadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            AmethystPrimary.copy(alpha = 0.72f),
                            AbyssalCyan.copy(alpha = 0.25f),
                            Color.Transparent
                        )
                    ),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Drag Handle
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(AmethystBright.copy(alpha = 0.45f))
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Top Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val dotColor = when (coreState.status) {
                            AssistantStatus.IDLE -> EmeraldOnline
                            AssistantStatus.LISTENING -> AbyssalCyan
                            AssistantStatus.THINKING -> AmethystBright
                            AssistantStatus.SPEAKING -> AmethystPrimary
                            AssistantStatus.EXECUTING -> AmberWarning
                            AssistantStatus.ERROR -> CrimsonSecondary
                        }
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onExpandToApp,
                            modifier = Modifier.testTag("overlay_expand_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = stringResource(R.string.cd_expand_app),
                                tint = AbyssalCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("overlay_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_close_overlay),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Compact Orb
                DarkAiOrb(
                    status = coreState.status,
                    rmsDb = coreState.rmsDb,
                    orbSize = 104.dp,
                    reaction = coreState.currentReaction,
                    onClick = {
                        if (!hasMicPermission) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else if (isActive) {
                            viewModel.stopVoiceOrSpeech()
                        } else {
                            triggerVoice()
                        }
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                AnimatedContent(
                    targetState = coreState.status to coreState.partialTranscript,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "overlay_status_text"
                ) { (status, partial) ->
                    val label = when {
                        status == AssistantStatus.LISTENING && partial.isNotBlank() -> "“$partial”"
                        status == AssistantStatus.LISTENING -> "Ouvindo…"
                        status == AssistantStatus.THINKING -> "Processando…"
                        status == AssistantStatus.EXECUTING -> "Executando tarefa…"
                        status == AssistantStatus.SPEAKING -> "Falando…"
                        status == AssistantStatus.ERROR -> "Erro. Tente novamente."
                        else -> "Toque no núcleo para falar"
                    }
                    Text(
                        text = label,
                        style = if (status == AssistantStatus.LISTENING && partial.isNotBlank()) {
                            MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic)
                        } else {
                            MaterialTheme.typography.bodySmall
                        },
                        color = when (status) {
                            AssistantStatus.LISTENING -> AbyssalCyan
                            AssistantStatus.EXECUTING -> AmberWarning
                            AssistantStatus.ERROR -> CrimsonSecondary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!hasMicPermission) {
                    TextButton(
                        onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier.testTag("overlay_mic_perm_button")
                    ) {
                        Text(
                            text = "Permitir microfone para falar",
                            color = AmethystBright
                        )
                    }
                }

                // Latest text response (always shown as text AND spoken aloud by TTS)
                coreState.latestExchange?.let { entry ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = ObsidianSurfaceHigh,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 190.dp)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(14.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = "“${entry.userText}”",
                                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            if (entry.isStreaming && entry.aiText.isBlank()) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                    color = AmethystBright,
                                    trackColor = ObsidianSurface
                                )
                            } else {
                                Text(
                                    text = entry.aiText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (entry.isError) CrimsonBright else MaterialTheme.colorScheme.onSurface
                                )
                                if (!entry.isStreaming && !entry.isError) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        IconButton(
                                            onClick = { viewModel.speakText(entry.aiText) },
                                            modifier = Modifier.testTag("overlay_replay_speech_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Replay,
                                                contentDescription = stringResource(R.string.cd_replay_speech),
                                                tint = AmethystBright,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Quick Text / Voice Bar
                Surface(
                    color = ObsidianLowest,
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AmethystPrimary.copy(alpha = 0.45f), RoundedCornerShape(26.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = coreState.inputText,
                            onValueChange = viewModel::updateInputText,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.hint_command_input),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                cursorColor = AmethystBright
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (coreState.inputText.isNotBlank()) {
                                        viewModel.sendCommand(coreState.inputText, InputModality.TEXT)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("overlay_input_field")
                        )

                        val hasText = coreState.inputText.isNotBlank()
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isActive) CrimsonSecondary else AmethystPrimary
                                )
                                .clickable {
                                    when {
                                        hasText -> viewModel.sendCommand(coreState.inputText, InputModality.TEXT)
                                        isActive -> viewModel.stopVoiceOrSpeech()
                                        !hasMicPermission -> micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        else -> triggerVoice()
                                    }
                                }
                                .testTag("overlay_action_button")
                        ) {
                            Icon(
                                imageVector = when {
                                    hasText -> Icons.AutoMirrored.Rounded.Send
                                    isActive -> Icons.Rounded.Stop
                                    else -> Icons.Rounded.Mic
                                },
                                contentDescription = stringResource(
                                    when {
                                        hasText -> R.string.cd_send_command
                                        isActive -> R.string.cd_stop_voice
                                        else -> R.string.cd_voice_mic
                                    }
                                ),
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
