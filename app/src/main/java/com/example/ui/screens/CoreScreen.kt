package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Public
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.example.R
import com.example.agent.OperationalTrace
import com.example.agent.PipelineStage
import com.example.model.AssistantStatus
import com.example.model.ChatEntry
import com.example.model.ConnectivityStatus
import com.example.model.HologramReaction
import com.example.model.PersonaSettings
import com.example.model.UiAdjustmentPatch
import com.example.model.WebSourceLink
import com.example.ui.CoreUiState
import com.example.ui.components.GemeHologram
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
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloCyanSoft
import com.example.ui.theme.HoloViolet
import com.example.ui.theme.HoloVioletBright
import com.example.ui.theme.LocalAdaptiveUiConfig
import com.example.voice.ActiveListeningState
import com.example.voice.VoiceAssistantTelemetry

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
    onOpenImageStudio: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onOpenWebUrl: ((String) -> Unit)? = null,
    onReplaySpeech: (String) -> Unit,
    onRetryLast: () -> Unit,
    onDismissExchange: () -> Unit,
    onDismissBanner: () -> Unit,
    onShowMessage: (String) -> Unit,
    canRollbackUi: Boolean = false,
    pendingUiAdjustment: UiAdjustmentPatch? = null,
    onApplyPendingUi: () -> Unit = {},
    onDismissPendingUi: () -> Unit = {},
    onRollbackUi: () -> Unit = {},
    recentHistory: List<ChatEntry> = emptyList(),
    activeModelLabel: String = "Gemini Online",
    availableRamLabel: String = "",
    voiceTelemetry: VoiceAssistantTelemetry = VoiceAssistantTelemetry(),
    operationalTrace: OperationalTrace? = null,
    onOpenHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiConfig = LocalAdaptiveUiConfig.current
    val context = LocalContext.current
    val copiedToast = stringResource(R.string.voice_copied)
    val hasExchange = uiState.latestExchange != null
    val isOffline = uiState.connectivityStatus == ConnectivityStatus.OFFLINE
    val activeReaction = uiState.currentReaction
    val reactionGlow by animateColorAsState(
        targetValue = when {
            uiState.status == AssistantStatus.ERROR -> ErrorCoral
            isOffline && uiState.status == AssistantStatus.IDLE -> AmberWarning
            else -> activeReaction.primaryColor
        },
        animationSpec = tween(if (personaSettings.reducedMotion) 0 else 420),
        label = "core_reaction_glow"
    )
    val reactionAccent by animateColorAsState(
        targetValue = activeReaction.secondaryColor,
        animationSpec = tween(if (personaSettings.reducedMotion) 0 else 420),
        label = "core_reaction_accent"
    )

    val backdropTint by animateColorAsState(
        targetValue = uiConfig.themePreset.backgroundTint,
        animationSpec = tween(if (personaSettings.reducedMotion) 0 else 420),
        label = "core_backdrop_tint"
    )
    val themeAccent = MaterialTheme.colorScheme.tertiary
    val wakeState = voiceTelemetry.state
    val executionStateLabel = when {
        uiState.status == AssistantStatus.ERROR || wakeState == ActiveListeningState.ERROR -> "ERRO"
        wakeState == ActiveListeningState.WAKE_WORD_DETECTED -> "ATIVADO"
        uiState.status == AssistantStatus.LISTENING || wakeState == ActiveListeningState.LISTENING_COMMAND -> "OUVINDO"
        uiState.status == AssistantStatus.THINKING || uiState.status == AssistantStatus.EXECUTING || wakeState == ActiveListeningState.PROCESSING -> "PROCESSANDO"
        uiState.status == AssistantStatus.SPEAKING || wakeState == ActiveListeningState.RESPONDING -> "RESPONDENDO"
        wakeState == ActiveListeningState.RETURNING_TO_STANDBY -> "RETORNANDO"
        wakeState == ActiveListeningState.WAITING_FOR_WAKE_WORD -> "AGUARDANDO “ASSISTENTE”"
        isOffline -> "OFFLINE"
        else -> "REPOUSO"
    }
    val executionStateColor = when (executionStateLabel) {
        "ERRO" -> ErrorCoral
        "ATIVADO", "OUVINDO" -> HoloCyan
        "PROCESSANDO" -> HoloVioletBright
        "RESPONDENDO" -> ElectricBlueBright
        "AGUARDANDO “ASSISTENTE”" -> EmeraldOnline
        "RETORNANDO", "OFFLINE" -> AmberWarning
        else -> EmeraldOnline
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to backdropTint,
                        0.45f to DeepSpaceVoid,
                        1.0f to Color(0xFF03060B)
                    )
                )
            )
    ) {
        // Keep neural core compact whenever a response is open so messages remain fully readable
        val baseHoloHeight = when {
            maxHeight < 440.dp -> if (hasExchange) 104.dp else 164.dp
            maxHeight < 560.dp -> if (hasExchange) 118.dp else 208.dp
            maxHeight < 700.dp -> if (hasExchange) 136.dp else 248.dp
            else -> if (hasExchange) 148.dp else 276.dp
        }
        val targetHoloHeight = (baseHoloHeight * uiConfig.holoScale.multiplier)
            .coerceIn(96.dp, (maxHeight - 200.dp).coerceAtLeast(136.dp))
        val adaptiveHoloHeight by animateDpAsState(
            targetValue = targetHoloHeight,
            animationSpec = if (personaSettings.reducedMotion) {
                tween(0)
            } else {
                spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
            },
            label = "neural_core_stage_height"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            reactionGlow.copy(alpha = 0.06f),
                            reactionAccent.copy(alpha = 0.02f),
                            Color.Transparent
                        ),
                        radius = 740f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.Center)
                .padding(horizontal = uiConfig.density.horizontalPaddingDp.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimalist Premium Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    val logoModifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, HoloCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    if (LocalInspectionMode.current) {
                        Image(
                            painter = painterResource(R.drawable.img_geme_logo_2_1798753534207),
                            contentDescription = stringResource(R.string.geme_emblem_content_description),
                            contentScale = ContentScale.Crop,
                            modifier = logoModifier
                        )
                    } else {
                        AsyncImage(
                            model = R.drawable.img_geme_logo_2_1798753534207,
                            contentDescription = stringResource(R.string.geme_emblem_content_description),
                            contentScale = ContentScale.Crop,
                            modifier = logoModifier
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(executionStateColor)
                            )
                            Text(
                                text = executionStateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = executionStateColor,
                                maxLines = 1
                            )
                            if (uiState.activeMemoryHits > 0) {
                                Text(
                                    text = "• ${uiState.activeMemoryHits} mem.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HoloCyanSoft,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    HeaderGlassIconButton(
                        icon = Icons.Rounded.Public,
                        contentDescription = stringResource(R.string.cd_open_browser),
                        tint = HoloCyanSoft,
                        borderTint = Color.Transparent,
                        onClick = onOpenBrowser,
                        testTag = "open_browser_button"
                    )
                    HeaderGlassIconButton(
                        icon = Icons.Rounded.Image,
                        contentDescription = stringResource(R.string.nav_image),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        borderTint = Color.Transparent,
                        onClick = onOpenImageStudio,
                        testTag = "open_image_studio_button"
                    )
                    HeaderGlassIconButton(
                        icon = Icons.Rounded.PictureInPictureAlt,
                        contentDescription = stringResource(R.string.cd_open_overlay),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        borderTint = Color.Transparent,
                        onClick = onOpenOverlay,
                        testTag = "open_overlay_button"
                    )
                    HeaderGlassIconButton(
                        icon = Icons.Rounded.AutoAwesome,
                        contentDescription = stringResource(R.string.cd_open_assistant),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        borderTint = Color.Transparent,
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
                        tint = if (personaSettings.autoSpeak) HoloCyanSoft else MaterialTheme.colorScheme.onSurfaceVariant,
                        borderTint = Color.Transparent,
                        onClick = { onToggleAutoSpeak(!personaSettings.autoSpeak) },
                        testTag = "toggle_tts_button"
                    )
                }
            }

            // Discreet Telemetry Strip: Modelo • Conectividade • RAM livre
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(DeepSpaceSurface.copy(alpha = 0.72f))
                    .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = activeModelLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                ConnectivityModePill(status = uiState.connectivityStatus)
                if (availableRamLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = availableRamLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = HoloCyanSoft.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }
            }

            // Permission & Info Banners
            AnimatedVisibility(visible = !hasMicPermission) {
                Surface(
                    color = DeepSpaceSurfaceHigh,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .border(1.dp, ElectricBlue.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = HoloCyan,
                            modifier = Modifier.size(19.dp)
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
                            Text(text = "Permitir", color = HoloCyan)
                        }
                    }
                }
            }

            AnimatedVisibility(visible = pendingUiAdjustment != null) {
                pendingUiAdjustment?.let { patch ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .border(1.dp, themeAccent.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Ajuste visual: ${patch.describeChanges()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(onClick = onDismissPendingUi) {
                                Text("Não", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = onApplyPendingUi) {
                                Text("Aplicar", color = themeAccent)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = !uiState.bannerMessage.isNullOrBlank()) {
                uiState.bannerMessage?.let { msg ->
                    Surface(
                        color = DeepSpaceSurfaceHigh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .border(1.dp, HoloBorder, RoundedCornerShape(14.dp))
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
                            if (canRollbackUi && msg.contains("Interface ajustada", ignoreCase = true)) {
                                TextButton(onClick = onRollbackUi) {
                                    Text("Reverter", color = themeAccent)
                                }
                            }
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

            // Centerpiece Hologram Stage
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (hasExchange) Arrangement.Top else Arrangement.Center
            ) {
                if (hasExchange) {
                    Spacer(modifier = Modifier.height(4.dp))
                }

                GemeHologram(
                    status = uiState.status,
                    rmsDb = uiState.rmsDb,
                    reducedMotion = personaSettings.reducedMotion,
                    stageHeight = adaptiveHoloHeight,
                    reaction = activeReaction,
                    showOrbitalRings = uiConfig.showOrbitalRings,
                    showScanline = uiConfig.showScanline,
                    isOffline = isOffline,
                    activeListeningState = wakeState,
                    onClick = {
                        if (uiState.status == AssistantStatus.LISTENING ||
                            uiState.status == AssistantStatus.SPEAKING ||
                            uiState.status == AssistantStatus.THINKING
                        ) {
                            onStopClick()
                        } else {
                            onMicClick()
                        }
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                AnimatedContent(
                    targetState = Triple(uiState.status, uiState.partialTranscript, Pair(uiState.searchStatusLabel, wakeState)),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "holo_subtitle"
                ) { (status, partial, extra) ->
                    val (searchStatus, activeWake) = extra
                    val subtitleText = when {
                        status == AssistantStatus.LISTENING && partial.isNotBlank() -> "“$partial”"
                        status == AssistantStatus.LISTENING || activeWake == ActiveListeningState.LISTENING_COMMAND -> "Ouvindo comando…"
                        activeWake == ActiveListeningState.WAKE_WORD_DETECTED -> "“ASSISTENTE” detectado!"
                        status == AssistantStatus.THINKING && !searchStatus.isNullOrBlank() -> searchStatus
                        status == AssistantStatus.THINKING || activeWake == ActiveListeningState.PROCESSING -> "Processando…"
                        status == AssistantStatus.EXECUTING -> "Executando…"
                        status == AssistantStatus.SPEAKING || activeWake == ActiveListeningState.RESPONDING -> "Respondendo…"
                        activeWake == ActiveListeningState.RETURNING_TO_STANDBY -> "Retornando ao repouso…"
                        activeWake == ActiveListeningState.WAITING_FOR_WAKE_WORD -> "Diga “ASSISTENTE” • MIC ATIVO"
                        status == AssistantStatus.ERROR -> "Não foi possível responder agora."
                        isOffline -> "Modo offline • memória local disponível"
                        else -> "Toque no núcleo para falar"
                    }
                    Text(
                        text = subtitleText,
                        style = if (status == AssistantStatus.LISTENING && partial.isNotBlank()) {
                            MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic)
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        color = when {
                            status == AssistantStatus.LISTENING -> reactionAccent
                            status == AssistantStatus.ERROR -> ErrorCoral
                            status == AssistantStatus.THINKING -> HoloVioletBright
                            isOffline && status == AssistantStatus.IDLE -> AmberWarning
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = stringResource(R.string.hologram_honesty_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.52f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp)
                )

                if (operationalTrace != null && operationalTrace.stage != PipelineStage.IDLE) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OperationalExecutionPanel(trace = operationalTrace)
                }

                uiState.latestExchange?.let { exchange ->
                    Spacer(modifier = Modifier.height(10.dp))
                    ResponseCard(
                        entry = exchange,
                        onOpenUrl = { url ->
                            if (onOpenWebUrl != null) {
                                onOpenWebUrl(url)
                            } else {
                                openSafeWebUrl(context, url, onShowMessage)
                            }
                        },
                        onReplaySpeech = { onReplaySpeech(exchange.aiText) },
                        onCopy = {
                            copyToClipboard(context, exchange.aiText)
                            onShowMessage(copiedToast)
                        },
                        onRetry = onRetryLast,
                        onDismiss = onDismissExchange
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                val historyToShow = remember(recentHistory, uiState.latestExchange?.id) {
                    recentHistory.filter { it.id != uiState.latestExchange?.id }.take(3)
                }
                if (historyToShow.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CONVERSAS RECENTES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onOpenHistory) {
                            Text("Ver todas", color = HoloCyan, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        historyToShow.forEach { entry ->
                            Surface(
                                color = DeepSpaceSurface.copy(alpha = 0.68f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
                                    .clickable { onOpenHistory() }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = entry.userText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.aiText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            // Minimalist Graphite Glass Input Console
            val isActive = uiState.status == AssistantStatus.LISTENING ||
                uiState.status == AssistantStatus.SPEAKING ||
                uiState.status == AssistantStatus.THINKING ||
                uiState.status == AssistantStatus.EXECUTING
            Surface(
                color = DeepSpaceSurface.copy(alpha = 0.90f),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 14.dp)
                    .border(
                        width = 1.dp,
                        color = if (isActive) HoloCyan.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.08f),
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
                            cursorColor = HoloCyan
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

                    val actionGlow = if (isActive) HoloCyan else ElectricBlue
                    val buttonBrush = if (isActive) {
                        Brush.linearGradient(listOf(HoloCyan, ElectricBlue))
                    } else {
                        Brush.linearGradient(listOf(ElectricBlueBright, ElectricBlue, HoloViolet))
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
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
fun StatusPill(status: AssistantStatus) {
    val (labelRes, dotColor) = when (status) {
        AssistantStatus.IDLE -> R.string.status_idle to EmeraldOnline
        AssistantStatus.LISTENING -> R.string.status_listening to HoloCyan
        AssistantStatus.THINKING -> R.string.status_thinking to HoloVioletBright
        AssistantStatus.SPEAKING -> R.string.status_speaking to ElectricBlueBright
        AssistantStatus.EXECUTING -> R.string.status_executing to AmberWarning
        AssistantStatus.ERROR -> R.string.status_error to ErrorCoral
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
fun ConnectivityModePill(status: ConnectivityStatus) {
    val (label, color) = when (status) {
        ConnectivityStatus.ONLINE -> "ONLINE" to EmeraldOnline
        ConnectivityStatus.LIMITED -> "LIMITADA" to AmberWarning
        ConnectivityStatus.RECONNECTING -> "RECONECTANDO" to HoloCyan
        ConnectivityStatus.OFFLINE -> "OFFLINE" to ErrorCoral
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .testTag("connectivity_mode_pill")
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun ResponseCard(
    entry: ChatEntry,
    onOpenUrl: (String) -> Unit,
    onReplaySpeech: () -> Unit,
    onCopy: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val borderBrush = if (entry.isError) {
        Brush.linearGradient(listOf(ErrorCoral.copy(alpha = 0.72f), HoloBorder))
    } else {
        Brush.linearGradient(listOf(HoloCyan.copy(alpha = 0.55f), ElectricBlue.copy(alpha = 0.38f), HoloViolet.copy(alpha = 0.32f)))
    }

    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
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
                    text = buildString {
                        append(entry.modality.label)
                        append("  •  ")
                        append(if (entry.isOfflineResponse) "OFFLINE" else "USUÁRIO")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.isOfflineResponse) AmberWarning else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.weight(1f))
                if (!entry.skillLabel.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 175.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(HoloCyan.copy(alpha = 0.14f))
                            .border(1.dp, HoloCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = entry.skillLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = HoloCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (!entry.isStreaming && !entry.isError && entry.totalResponseMs != null) {
                    val latencyLabel = com.example.ai.DarkAiRepository.formatLatency(entry.totalResponseMs)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ElectricBlueContainer.copy(alpha = 0.72f))
                            .border(1.dp, ElectricBlueBright.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = latencyLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = HoloCyanSoft,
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
                            listOf(HoloBorder, HoloCyan.copy(alpha = 0.45f), HoloBorder)
                        )
                    )
            )

            if (entry.isStreaming && entry.aiText.isBlank()) {
                Text(
                    text = "Processando resposta do ASSISTENTE…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = HoloCyan,
                    trackColor = DeepSpaceSurfaceHigh
                )
            } else {
                Text(
                    text = entry.aiText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (entry.isError) ErrorCoral else MaterialTheme.colorScheme.onSurface
                )
            }

            if (!entry.isStreaming && !entry.isError &&
                (entry.webSources.isNotEmpty() || !entry.groundedAtLabel.isNullOrBlank())
            ) {
                Spacer(modifier = Modifier.height(12.dp))
                VerifiedSourcesSection(
                    sources = entry.webSources,
                    queries = entry.webSearchQueries,
                    engineLabel = entry.searchEngineLabel,
                    groundedAtLabel = entry.groundedAtLabel,
                    onOpenUrl = onOpenUrl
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
                            colors = ButtonDefaults.buttonColors(containerColor = ErrorCoral),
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
                                tint = HoloCyan,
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

@Composable
private fun VerifiedSourcesSection(
    sources: List<WebSourceLink>,
    queries: List<String>,
    engineLabel: String?,
    groundedAtLabel: String?,
    onOpenUrl: (String) -> Unit
) {
    Surface(
        color = DeepSpaceLowest.copy(alpha = 0.72f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .testTag("web_sources_section")
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = HoloCyan,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = buildString {
                        append(engineLabel ?: stringResource(R.string.web_sources_title))
                        if (!groundedAtLabel.isNullOrBlank()) {
                            append(" • ")
                            append(groundedAtLabel)
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = HoloCyanSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (queries.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.web_sources_queries_prefix, queries.joinToString(" · ")),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            sources.take(5).forEachIndexed { index, source ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DeepSpaceSurfaceHigh.copy(alpha = 0.65f))
                        .clickable { onOpenUrl(source.uri) }
                        .padding(horizontal = 10.dp)
                        .testTag("web_source_item_$index")
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = source.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(source.displayHost())
                                if (!source.publishedAt.isNullOrBlank()) {
                                    append(" • ")
                                    append(source.publishedAt)
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = stringResource(R.string.cd_open_source_link),
                        tint = HoloCyanSoft,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

private fun openSafeWebUrl(context: Context, rawUrl: String, onError: (String) -> Unit) {
    if (!WebSourceLink.isSafeWebUrl(rawUrl)) {
        onError(context.getString(R.string.web_source_invalid_url))
        return
    }
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, rawUrl.trim().toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        onError(context.getString(R.string.web_source_open_error))
    }
}

private fun copyToClipboard(context: Context, text: String) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("ASSISTENTE", text))
    }
}

@Composable
private fun OperationalExecutionPanel(
    trace: OperationalTrace,
    modifier: Modifier = Modifier
) {
    val accentColor = when {
        trace.stage == PipelineStage.ERROR || !trace.errorMessage.isNullOrBlank() -> ErrorCoral
        trace.isOffline -> AmberWarning
        trace.stage == PipelineStage.MEMORY_UPDATE || trace.stage == PipelineStage.RESPONSE -> EmeraldOnline
        else -> HoloCyan
    }
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .border(1.dp, accentColor.copy(alpha = 0.38f), RoundedCornerShape(12.dp))
            .testTag("core_execution_panel")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Etapa: ${trace.stage.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val modeTag = if (trace.isOffline) "OFFLINE" else "ONLINE"
                Text(
                    text = buildString {
                        if (trace.modelLabel.isNotBlank()) append("${trace.modelLabel} • ")
                        append(modeTag)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!trace.activeTool.isNullOrBlank()) {
                Text(
                    text = "Ferramenta: ${trace.activeTool}",
                    style = MaterialTheme.typography.labelSmall,
                    color = HoloCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trace.memoryCitations.isNotEmpty()) {
                Text(
                    text = "Memórias: ${trace.memoryCitations.take(4).joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!trace.resultSummary.isNullOrBlank()) {
                Text(
                    text = trace.resultSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!trace.errorMessage.isNullOrBlank()) {
                Text(
                    text = "Erro: ${trace.errorMessage}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ErrorCoral,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

