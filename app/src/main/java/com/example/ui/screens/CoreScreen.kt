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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.theme.AmethystPrimary
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonSecondary
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianVoid

private val QUICK_PROMPTS = listOf(
    "Quem é você?",
    "Que horas são?",
    "Status da bateria",
    "Ligar lanterna",
    "Me dê sarcasmo",
    "Alarme em 10 min"
)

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
    onQuickPromptClick: (String) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onOpenGoogleAssistant: () -> Unit,
    onReplaySpeech: (String) -> Unit,
    onRetryLast: () -> Unit,
    onDismissBanner: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val copiedToast = stringResource(R.string.voice_copied)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF150B21),
                        ObsidianVoid,
                        Color(0xFF0C0914)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Brand Header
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
                                .background(AmethystPrimary.copy(alpha = 0.22f))
                                .border(1.dp, AmethystPrimary.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.brand_company),
                                style = MaterialTheme.typography.labelSmall,
                                color = AmethystBright
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusPill(status = uiState.status)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenGoogleAssistant,
                        modifier = Modifier.testTag("open_assistant_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = stringResource(R.string.cd_open_assistant),
                            tint = AbyssalCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = { onToggleAutoSpeak(!personaSettings.autoSpeak) },
                        modifier = Modifier.testTag("toggle_tts_button")
                    ) {
                        Icon(
                            imageVector = if (personaSettings.autoSpeak) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = stringResource(R.string.cd_toggle_tts),
                            tint = if (personaSettings.autoSpeak) AmethystBright else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Scrollable Center Stage
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(visible = !hasMicPermission) {
                    Surface(
                        color = ObsidianSurfaceHigh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .border(1.dp, CrimsonSecondary.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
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
                                Text(
                                    text = "Ativar",
                                    color = CrimsonBright
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = !uiState.bannerMessage.isNullOrBlank()) {
                    uiState.bannerMessage?.let { msg ->
                        Surface(
                            color = ObsidianSurfaceHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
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

                DarkAiOrb(
                    status = uiState.status,
                    rmsDb = uiState.rmsDb,
                    orbSize = 168.dp,
                    onClick = {
                        if (uiState.status == AssistantStatus.LISTENING || uiState.status == AssistantStatus.SPEAKING) {
                            onStopClick()
                        } else {
                            onMicClick()
                        }
                    }
                )

                // Live listening subtitle or archetype hint
                AnimatedContent(
                    targetState = Triple(uiState.status, uiState.partialTranscript, personaSettings.archetype.title),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "orb_subtitle"
                ) { (status, partial, archetypeTitle) ->
                    val subtitleText = when {
                        status == AssistantStatus.LISTENING && partial.isNotBlank() -> "“$partial”"
                        status == AssistantStatus.LISTENING -> "Ouvindo suas ordens mortais…"
                        status == AssistantStatus.THINKING -> "Elaborando uma resposta à altura da G.E.M.E…"
                        status == AssistantStatus.SPEAKING -> "Transmitindo áudio sombrio…"
                        else -> "$archetypeTitle • Toque no núcleo para falar"
                    }
                    Text(
                        text = subtitleText,
                        style = if (status == AssistantStatus.LISTENING && partial.isNotBlank()) {
                            MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic)
                        } else {
                            MaterialTheme.typography.bodySmall
                        },
                        color = if (status == AssistantStatus.LISTENING) CrimsonBright else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Response Card
                val exchange = uiState.latestExchange
                if (exchange != null) {
                    ResponseCard(
                        entry = exchange,
                        onReplaySpeech = { onReplaySpeech(exchange.aiText) },
                        onCopy = {
                            copyToClipboard(context, exchange.aiText)
                            onShowMessage(copiedToast)
                        },
                        onRetry = onRetryLast
                    )
                } else {
                    WelcomeCard(archetype = personaSettings.archetype.title, sarcasm = personaSettings.sarcasmLevel.label)
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Quick Voice Command Chips
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(QUICK_PROMPTS) { prompt ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = ObsidianSurfaceHigh,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { onQuickPromptClick(prompt) }
                                .testTag("quick_prompt_${prompt.lowercase().replace(' ', '_')}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = AmethystBright,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            // Bottom Docked Input + Voice Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.inputText,
                    onValueChange = onInputChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.hint_command_input),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ObsidianSurface,
                        unfocusedContainerColor = ObsidianSurface,
                        focusedBorderColor = AmethystPrimary,
                        unfocusedBorderColor = ObsidianBorder,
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

                if (uiState.inputText.isNotBlank()) {
                    FilledIconButton(
                        onClick = { onSendText(uiState.inputText) },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = AmethystPrimary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("send_command_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send_command),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    val isActive = uiState.status == AssistantStatus.LISTENING || uiState.status == AssistantStatus.SPEAKING
                    FilledIconButton(
                        onClick = {
                            if (isActive) onStopClick() else onMicClick()
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (isActive) CrimsonSecondary else AmethystPrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("voice_mic_button")
                    ) {
                        Icon(
                            imageVector = if (isActive) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = stringResource(
                                if (isActive) R.string.cd_stop_voice else R.string.cd_voice_mic
                            ),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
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
            .padding(horizontal = 8.dp, vertical = 3.dp)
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
            color = dotColor
        )
    }
}

@Composable
private fun WelcomeCard(archetype: String, sarcasm: String) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(AmethystPrimary.copy(alpha = 0.45f), ObsidianBorder)
                ),
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = AmethystBright,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "G.E.M.E • PROTOCOLO ATIVO",
                    style = MaterialTheme.typography.labelMedium,
                    color = AmethystBright
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Pronta para resolver o que sua mente humana ainda não deu conta. Toque no núcleo, fale um comando ou peça uma skill.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Arquétipo: $archetype  •  Sarcasmo: $sarcasm",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ResponseCard(
    entry: ChatEntry,
    onReplaySpeech: () -> Unit,
    onCopy: () -> Unit,
    onRetry: () -> Unit
) {
    val borderColor = if (entry.isError) CrimsonSecondary.copy(alpha = 0.65f) else AmethystPrimary.copy(alpha = 0.50f)

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(20.dp))
            .testTag("ai_response_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${entry.modality.label} • VOCÊ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!entry.skillCode.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AbyssalCyan.copy(alpha = 0.16f))
                            .border(1.dp, AbyssalCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${entry.skillCode} • ${entry.skillLabel.orEmpty()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AbyssalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                    .background(ObsidianBorder)
            )

            Text(
                text = if (entry.isStreaming && entry.aiText.isBlank()) {
                    "Invocando resposta da IA das Trevas…"
                } else {
                    entry.aiText
                },
                style = MaterialTheme.typography.bodyLarge,
                color = if (entry.isError) CrimsonBright else MaterialTheme.colorScheme.onSurface
            )

            if (!entry.isStreaming && entry.aiText.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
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
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("IA das Trevas", text))
}
