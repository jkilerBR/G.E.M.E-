package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AssistantStatus
import com.example.model.ChatEntry
import com.example.model.PersonaSettings
import com.example.ui.CoreUiState
import com.example.ui.components.DarkAiOrb
import com.example.ui.theme.AbyssalCyan
import com.example.ui.theme.AmethystBright
import com.example.ui.theme.AmethystContainer
import com.example.ui.theme.AmethystGlow
import com.example.ui.theme.AmethystPrimary
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonSecondary
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianLowest
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianVoid

@Composable
fun CoreScreen(
    uiState: CoreUiState,
    personaSettings: PersonaSettings,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onMicClick: () -> Unit,
    onStopClick: () -> Unit,
    onInputChange: (String) -> Unit,
    onSendText: (String) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onOpenGoogleAssistant: () -> Unit,
    onOpenOverlay: () -> Unit,
    onReplaySpeech: (String) -> Unit,
    onRetryLast: () -> Unit,
    onDismissExchange: () -> Unit,
    onDismissBanner: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val copiedToast = stringResource(R.string.voice_copied)
    val hasExchange = uiState.latestExchange != null

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF1A0D2B),
                        0.34f to Color(0xFF0E0916),
                        0.72f to ObsidianVoid,
                        1.0f to Color(0xFF0D0814)
                    )
                )
            )
    ) {
        val adaptiveOrbSize = when {
            maxHeight < 420.dp -> if (hasExchange) 72.dp else 92.dp
            maxHeight < 520.dp -> if (hasExchange) 96.dp else 118.dp
            maxHeight < 620.dp || maxWidth < 340.dp -> if (hasExchange) 118.dp else 148.dp
            maxHeight < 740.dp -> if (hasExchange) 144.dp else 188.dp
            else -> if (hasExchange) 164.dp else 216.dp
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            AmethystPrimary.copy(alpha = 0.09f),
                            Color.Transparent
                        ),
                        radius = 760f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Clean Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            AmethystPrimary.copy(alpha = 0.28f),
                                            AmethystContainer.copy(alpha = 0.72f)
                                        )
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    color = AmethystPrimary.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.brand_company),
                                style = MaterialTheme.typography.labelSmall,
                                color = AmethystGlow
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusPill(status = uiState.status)
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    HeaderGlassIconButton(
                        icon = Icons.Rounded.PictureInPictureAlt,
                        contentDescription = stringResource(R.string.cd_open_overlay),
                        tint = AmethystGlow,
                        borderTint = AmethystPrimary.copy(alpha = 0.35f),
                        onClick = onOpenOverlay,
                        testTag = "open_overlay_button"
                    )
                    HeaderGlassIconButton(
                        icon = Icons.Rounded.AutoAwesome,
                        contentDescription = stringResource(R.string.cd_open_assistant),
                        tint = AbyssalCyan,
                        borderTint = AbyssalCyan.copy(alpha = 0.35f),
                        onClick = onOpenGoogleAssistant,
                        testTag = "open_assistant_button"
                    )
                    HeaderGlassIconButton(
                        icon = if (personaSettings.autoSpeak) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        },
                        contentDescription = stringResource(R.string.cd_toggle_tts),
                        tint = if (personaSettings.autoSpeak) AmethystBright else MaterialTheme.colorScheme.onSurfaceVariant,
                        borderTint = if (personaSettings.autoSpeak) AmethystPrimary.copy(alpha = 0.45f) else ObsidianBorder,
                        onClick = { onToggleAutoSpeak(!personaSettings.autoSpeak) },
                        testTag = "toggle_tts_button"
                    )
                }
            }

            // Optional Banners
            AnimatedVisibility(visible = !hasMicPermission) {
                Surface(
                    color = ObsidianSurfaceHigh,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .border(1.dp, CrimsonSecondary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = CrimsonBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.perm_mic_rationale),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onRequestMicPermission,
                            modifier = Modifier.testTag("grant_mic_permission_button")
                        ) {
                            Text(text = "Ativar", color = CrimsonBright)
                        }
                    }
                }
            }

            AnimatedVisibility(visible = !uiState.bannerMessage.isNullOrBlank()) {
                uiState.bannerMessage?.let { msg ->
                    Surface(
                        color = ObsidianSurfaceHigh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissBanner,
                                modifier = Modifier.testTag("dismiss_banner_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Fechar aviso",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Minimalist Centerpiece Stage
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (hasExchange) Arrangement.Top else Arrangement.Center
            ) {
                if (hasExchange) {
                    Spacer(modifier = Modifier.height(8.dp))
                }

                DarkAiOrb(
                    status = uiState.status,
                    rmsDb = uiState.rmsDb,
                    orbSize = adaptiveOrbSize,
                    onClick = {
                        if (uiState.status == AssistantStatus.LISTENING || uiState.status == AssistantStatus.SPEAKING) {
                            onStopClick()
                        } else {
                            onMicClick()
                        }
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                AnimatedContent(
                    targetState = uiState.status to uiState.partialTranscript,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "orb_subtitle"
                ) { (status, partial) ->
                    val subtitleText = when {
                        status == AssistantStatus.LISTENING && partial.isNotBlank() -> "“$partial”"
                        status == AssistantStatus.LISTENING -> "Ouvindo…"
                        status == AssistantStatus.THINKING -> "Processando…"
                        status == AssistantStatus.SPEAKING -> "Falando…"
                        else -> "Toque no núcleo para falar"
                    }
                    Text(
                        text = subtitleText,
                        style = if (status == AssistantStatus.LISTENING && partial.isNotBlank()) {
                            MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic)
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        color = if (status == AssistantStatus.LISTENING) CrimsonBright else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                uiState.latestExchange?.let { exchange ->
                    Spacer(modifier = Modifier.height(16.dp))
                    ResponseCard(
                        entry = exchange,
                        onReplaySpeech = { onReplaySpeech(exchange.aiText) },
                        onCopy = {
                            copyToClipboard(context, exchange.aiText)
                            onShowMessage(copiedToast)
                        },
                        onRetry = onRetryLast,
                        onDismiss = onDismissExchange
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            // Bottom Docked Luxury Glass Command Bar
            val isActive = uiState.status == AssistantStatus.LISTENING || uiState.status == AssistantStatus.SPEAKING
            Surface(
                color = ObsidianLowest.copy(alpha = 0.92f),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 12.dp)
                    .border(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            listOf(
                                ObsidianBorder,
                                if (isActive) CrimsonSecondary.copy(alpha = 0.55f) else AmethystPrimary.copy(alpha = 0.42f),
                                ObsidianBorder
                            )
                        ),
                        shape = RoundedCornerShape(28.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.inputText,
                        onValueChange = onInputChange,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.hint_command_input),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = false,
                        minLines = 1,
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            cursorColor = AmethystBright
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (uiState.inputText.isNotBlank()) onSendText(uiState.inputText)
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("command_input_field")
                    )

                    val actionGlow = if (isActive) CrimsonSecondary else AmethystPrimary
                    val buttonBrush = if (isActive) {
                        Brush.linearGradient(listOf(CrimsonBright, CrimsonSecondary))
                    } else {
                        Brush.linearGradient(listOf(AmethystBright, AmethystPrimary))
                    }
                    val hasText = uiState.inputText.isNotBlank()
                    val actionCd = stringResource(
                        when {
                            hasText -> R.string.cd_send_command
                            isActive -> R.string.cd_stop_voice
                            else -> R.string.cd_voice_mic
                        }
                    )
                    val actionIcon = when {
                        hasText -> Icons.AutoMirrored.Rounded.Send
                        isActive -> Icons.Rounded.Stop
                        else -> Icons.Rounded.Mic
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .padding(bottom = 2.dp)
                            .size(48.dp)
                            .shadow(
                                elevation = 10.dp,
                                shape = CircleShape,
                                ambientColor = actionGlow,
                                spotColor = actionGlow
                            )
                            .clip(CircleShape)
                            .background(buttonBrush)
                            .clickable(
                                onClick = {
                                    when {
                                        hasText -> onSendText(uiState.inputText)
                                        isActive -> onStopClick()
                                        else -> onMicClick()
                                    }
                                }
                            )
                            .testTag(if (hasText) "send_command_button" else "voice_mic_button")
                    ) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = actionCd,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    borderTint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianSurfaceHigh.copy(alpha = 0.85f))
                .border(1.dp, borderTint, RoundedCornerShape(12.dp))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun StatusPill(status: AssistantStatus) {
    val (labelRes, dotColor) = when (status) {
        AssistantStatus.IDLE -> R.string.status_idle to EmeraldOnline
        AssistantStatus.LISTENING -> R.string.status_listening to CrimsonBright
        AssistantStatus.THINKING -> R.string.status_thinking to AbyssalCyan
        AssistantStatus.SPEAKING -> R.string.status_speaking to AmethystBright
        AssistantStatus.ERROR -> R.string.status_error to CrimsonSecondary
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(dotColor.copy(alpha = 0.14f))
            .border(1.dp, dotColor.copy(alpha = 0.30f), RoundedCornerShape(20.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = dotColor,
            maxLines = 1
        )
    }
}

@Composable
private fun ResponseCard(
    entry: ChatEntry,
    onReplaySpeech: () -> Unit,
    onCopy: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val borderBrush = if (entry.isError) {
        Brush.linearGradient(listOf(CrimsonSecondary.copy(alpha = 0.75f), ObsidianBorder))
    } else {
        Brush.linearGradient(listOf(AmethystPrimary.copy(alpha = 0.62f), AbyssalCyan.copy(alpha = 0.28f)))
    }

    Surface(
        color = ObsidianSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderBrush, RoundedCornerShape(22.dp))
            .testTag("ai_response_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${entry.modality.label}  •  VOCÊ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.weight(1f))
                if (!entry.skillLabel.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .widthIn(max = 175.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(AbyssalCyan.copy(alpha = 0.16f))
                            .border(1.dp, AbyssalCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = entry.skillLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = AbyssalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (!entry.isStreaming && !entry.isError && entry.totalResponseMs != null) {
                    val latencyLabel = com.example.ai.DarkAiRepository.formatLatency(entry.totalResponseMs)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AmethystContainer.copy(alpha = 0.55f))
                            .border(1.dp, AmethystPrimary.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = latencyLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmethystGlow,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "“${entry.userText}”",
                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                ObsidianBorder,
                                AmethystPrimary.copy(alpha = 0.35f),
                                ObsidianBorder
                            )
                        )
                    )
            )

            if (entry.isStreaming && entry.aiText.isBlank()) {
                Text(
                    text = "Invocando resposta da IA das Trevas…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = AmethystBright,
                    trackColor = ObsidianSurfaceHigh
                )
            } else {
                Text(
                    text = entry.aiText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (entry.isError) CrimsonBright else MaterialTheme.colorScheme.onSurface
                )
            }

            if (!entry.isStreaming && entry.aiText.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (entry.isError) {
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonSecondary),
                            modifier = Modifier.testTag("retry_ai_button")
                        ) {
                            Text(stringResource(R.string.action_retry))
                        }
                    } else {
                        IconButton(
                            onClick = onReplaySpeech,
                            modifier = Modifier.testTag("replay_speech_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = stringResource(R.string.cd_replay_speech),
                                tint = AmethystBright,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.testTag("copy_response_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy_response),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("dismiss_response_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Fechar resposta",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("IA das Trevas", text))
    }
}
