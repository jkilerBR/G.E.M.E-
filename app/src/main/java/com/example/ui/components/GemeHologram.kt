package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AssistantStatus
import com.example.model.HologramReaction
import com.example.voice.ActiveListeningState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val CORE_DEEP_BLUE = Color(0xFF0A1D3B)
private val CORE_GRAPHITE = Color(0xFF0C121D)
private val CORE_CYAN = Color(0xFF22D3EE)
private val CORE_VIOLET = Color(0xFF7C5CFF)

/**
 * Refined abstract holographic core for GEME.
 * Deliberately does NOT render a primitive geometric humanoid or fake 2D substitute:
 * serves as a clean, honest, voice-reactive neural core while a licensed professional
 * GLB/GLTF 3D humanoid avatar asset is pending integration.
 */
@Composable
fun GemeHologram(
    status: AssistantStatus,
    rmsDb: Float,
    reducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stageHeight: Dp = 300.dp,
    reaction: HologramReaction = HologramReaction.NEUTRAL,
    showOrbitalRings: Boolean = true,
    showScanline: Boolean = true,
    isOffline: Boolean = false,
    activeListeningState: ActiveListeningState = ActiveListeningState.DISABLED
) {
    val compact = stageHeight < 185.dp
    val effectiveReaction = when {
        reaction != HologramReaction.NEUTRAL -> reaction
        status == AssistantStatus.ERROR || activeListeningState == ActiveListeningState.ERROR -> HologramReaction.ANGRY
        status == AssistantStatus.THINKING || activeListeningState == ActiveListeningState.PROCESSING -> HologramReaction.THINKING
        else -> HologramReaction.NEUTRAL
    }

    val targetPrimary = when {
        status == AssistantStatus.ERROR || activeListeningState == ActiveListeningState.ERROR -> Color(0xFFF87171)
        activeListeningState == ActiveListeningState.WAKE_WORD_DETECTED -> Color(0xFF67E8F9)
        isOffline && status == AssistantStatus.IDLE && activeListeningState == ActiveListeningState.DISABLED -> Color(0xFFFBBF24)
        status == AssistantStatus.LISTENING || activeListeningState == ActiveListeningState.LISTENING_COMMAND -> Color(0xFF22D3EE)
        activeListeningState == ActiveListeningState.WAITING_FOR_WAKE_WORD -> Color(0xFF38BDF8)
        status == AssistantStatus.SPEAKING || activeListeningState == ActiveListeningState.RESPONDING -> Color(0xFF60A5FA)
        effectiveReaction == HologramReaction.NEUTRAL -> CORE_CYAN
        else -> lerp(CORE_CYAN, effectiveReaction.secondaryColor, 0.72f)
    }
    val targetAccent = when {
        status == AssistantStatus.ERROR || activeListeningState == ActiveListeningState.ERROR -> Color(0xFFEF4444)
        activeListeningState == ActiveListeningState.WAKE_WORD_DETECTED -> Color(0xFF22D3EE)
        isOffline && status == AssistantStatus.IDLE && activeListeningState == ActiveListeningState.DISABLED -> Color(0xFF64748B)
        status == AssistantStatus.THINKING || activeListeningState == ActiveListeningState.PROCESSING -> Color(0xFF8B5CF6)
        status == AssistantStatus.SPEAKING || activeListeningState == ActiveListeningState.RESPONDING -> Color(0xFF2563EB)
        effectiveReaction == HologramReaction.NEUTRAL -> CORE_VIOLET
        else -> lerp(CORE_VIOLET, effectiveReaction.accentColor, 0.65f)
    }

    val primaryColor by animateColorAsState(targetPrimary, tween(380), label = "core_primary")
    val accentColor by animateColorAsState(targetAccent, tween(380), label = "core_accent")

    val breath: Float
    val orbit: Float
    val pulse: Float

    if (reducedMotion) {
        breath = 0.5f
        orbit = 28f
        pulse = 0.2f
    } else {
        val infinite = rememberInfiniteTransition(label = "assistente_neural_core")
        val bState by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when {
                        activeListeningState == ActiveListeningState.WAKE_WORD_DETECTED -> 600
                        status == AssistantStatus.SPEAKING || activeListeningState == ActiveListeningState.RESPONDING -> 880
                        status == AssistantStatus.EXECUTING -> 1200
                        status == AssistantStatus.THINKING || activeListeningState == ActiveListeningState.PROCESSING -> 1600
                        activeListeningState == ActiveListeningState.WAITING_FOR_WAKE_WORD -> 2800
                        isOffline && status == AssistantStatus.IDLE -> 5200
                        else -> 3600
                    },
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "core_breath"
        )
        val oState by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when {
                        status == AssistantStatus.EXECUTING -> 3800
                        status == AssistantStatus.THINKING || activeListeningState == ActiveListeningState.PROCESSING -> 4600
                        isOffline && status == AssistantStatus.IDLE -> 22000
                        else -> 15000
                    },
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "core_orbit"
        )
        val pState by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when {
                        activeListeningState == ActiveListeningState.WAKE_WORD_DETECTED -> 750
                        status == AssistantStatus.LISTENING || activeListeningState == ActiveListeningState.LISTENING_COMMAND -> 1250
                        activeListeningState == ActiveListeningState.WAITING_FOR_WAKE_WORD -> 3400
                        else -> 2900
                    },
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "core_pulse"
        )
        breath = bState
        orbit = oState
        pulse = pState
    }

    val stateDesc = if (isOffline && status == AssistantStatus.IDLE) "OFFLINE" else status.name
    val cd = "${stringResource(R.string.orb_content_description)} Estado: $stateDesc."

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(stageHeight.coerceAtMost(320.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, color = primaryColor),
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = cd }
            .testTag("dark_ai_orb")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val minDim = size.minDimension
            val breathWave = sin(breath * 2.0 * PI).toFloat()
            val voiceBoost = when {
                activeListeningState == ActiveListeningState.WAKE_WORD_DETECTED -> 0.16f
                status == AssistantStatus.LISTENING || activeListeningState == ActiveListeningState.LISTENING_COMMAND ->
                    (rmsDb * 0.15f).coerceIn(0f, 0.15f)
                status == AssistantStatus.SPEAKING || activeListeningState == ActiveListeningState.RESPONDING ->
                    abs(breathWave) * 0.10f
                activeListeningState == ActiveListeningState.WAITING_FOR_WAKE_WORD -> 0.03f
                status == AssistantStatus.EXECUTING -> 0.08f
                else -> 0f
            }

            // 1. Subtle deep atmospheric ambient halo (restrained, zero exaggerated bloom)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to primaryColor.copy(alpha = 0.18f + voiceBoost * 0.45f),
                        0.42f to accentColor.copy(alpha = 0.08f),
                        0.75f to CORE_DEEP_BLUE.copy(alpha = 0.04f),
                        1.0f to Color.Transparent
                    ),
                    center = center,
                    radius = minDim * 0.50f
                ),
                radius = minDim * 0.50f,
                center = center
            )

            // 2. Acoustic ripples for wake-word standby, wake expansion, listening, speaking, executing
            val showRipples = status == AssistantStatus.LISTENING ||
                status == AssistantStatus.SPEAKING ||
                status == AssistantStatus.EXECUTING ||
                activeListeningState == ActiveListeningState.WAITING_FOR_WAKE_WORD ||
                activeListeningState == ActiveListeningState.WAKE_WORD_DETECTED ||
                activeListeningState == ActiveListeningState.LISTENING_COMMAND ||
                activeListeningState == ActiveListeningState.RESPONDING
            if (!reducedMotion && showRipples) {
                val ringCount = when {
                    compact -> 1
                    activeListeningState == ActiveListeningState.WAITING_FOR_WAKE_WORD -> 1
                    else -> 2
                }
                val alphaScale = if (activeListeningState == ActiveListeningState.WAITING_FOR_WAKE_WORD) 0.16f else 0.28f
                for (i in 0 until ringCount) {
                    val rp = (pulse + i * 0.5f) % 1f
                    drawCircle(
                        color = primaryColor.copy(alpha = (1f - rp) * (alphaScale + voiceBoost)),
                        radius = minDim * (0.21f + rp * (0.26f + voiceBoost * 0.42f)),
                        center = center,
                        style = Stroke(width = (1.3f - rp * 0.7f).dp.toPx())
                    )
                }
            }

            // 3. Precision gyroscopic rings (minimalist, hairline elegance)
            if (showOrbitalRings) {
                val outerR = minDim * 0.36f
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = outerR,
                    center = center,
                    style = Stroke(width = 0.8.dp.toPx())
                )
                rotate(degrees = orbit, pivot = center) {
                    drawArc(
                        color = primaryColor.copy(alpha = 0.55f),
                        startAngle = 0f,
                        sweepAngle = 68f,
                        useCenter = false,
                        topLeft = Offset(center.x - outerR, center.y - outerR),
                        size = Size(outerR * 2f, outerR * 2f),
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = accentColor.copy(alpha = 0.38f),
                        startAngle = 190f,
                        sweepAngle = 48f,
                        useCenter = false,
                        topLeft = Offset(center.x - outerR, center.y - outerR),
                        size = Size(outerR * 2f, outerR * 2f),
                        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Inclined elliptical subtle gyro ring
                val midRx = minDim * 0.31f
                val midRy = minDim * 0.12f
                rotate(degrees = -22f, pivot = center) {
                    drawOval(
                        color = primaryColor.copy(alpha = 0.18f),
                        topLeft = Offset(center.x - midRx, center.y - midRy),
                        size = Size(midRx * 2f, midRy * 2f),
                        style = Stroke(width = 0.9.dp.toPx())
                    )
                    val nodeAngle = (orbit * 1.4f) * (PI / 180.0)
                    val nodePos = Offset(
                        center.x + (cos(nodeAngle) * midRx).toFloat(),
                        center.y + (sin(nodeAngle) * midRy).toFloat()
                    )
                    drawCircle(primaryColor.copy(alpha = 0.35f), 4.5.dp.toPx(), nodePos)
                    drawCircle(Color.White.copy(alpha = 0.92f), 1.6.dp.toPx(), nodePos)
                }
            }

            // 4. Central dark sapphire glass lens core
            val coreR = minDim * (0.195f + breathWave * 0.008f + voiceBoost * 0.08f)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to lerp(CORE_DEEP_BLUE, primaryColor, 0.28f),
                        0.58f to CORE_GRAPHITE,
                        0.90f to Color(0xFF060B15),
                        1.0f to Color(0xFF04070D)
                    ),
                    center = center + Offset(-coreR * 0.18f, -coreR * 0.22f),
                    radius = coreR * 1.15f
                ),
                radius = coreR,
                center = center
            )

            // Subtle crisp hairline bezel around core glass
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(
                        primaryColor.copy(alpha = 0.48f),
                        Color.White.copy(alpha = 0.14f),
                        accentColor.copy(alpha = 0.32f),
                        Color.White.copy(alpha = 0.08f),
                        primaryColor.copy(alpha = 0.48f)
                    ),
                    center = center
                ),
                radius = coreR,
                center = center,
                style = Stroke(width = 1.25.dp.toPx())
            )

            // Delicate top glass specular crescent reflection
            val specR = coreR * 0.78f
            drawArc(
                color = Color.White.copy(alpha = 0.20f),
                startAngle = 212f,
                sweepAngle = 76f,
                useCenter = false,
                topLeft = Offset(center.x - specR, center.y - specR),
                size = Size(specR * 2f, specR * 2f),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            )

            // 5. Inner precision iris aperture / luminous point
            val irisR = coreR * (0.28f + abs(breathWave) * 0.04f + voiceBoost * 0.35f)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.92f),
                        0.38f to primaryColor.copy(alpha = 0.72f),
                        0.72f to accentColor.copy(alpha = 0.16f),
                        1.0f to Color.Transparent
                    ),
                    center = center,
                    radius = irisR * 2.1f
                ),
                radius = irisR * 2.1f,
                center = center
            )

            // Optional delicate horizontal scan bar inside the glass lens
            if (showScanline && !reducedMotion) {
                val scanOffset = sin(breath * 2.0 * PI).toFloat() * (coreR * 0.62f)
                val sy = center.y + scanOffset
                val halfLen = coreR * 0.56f
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, primaryColor.copy(alpha = 0.36f), Color.Transparent),
                        startX = center.x - halfLen,
                        endX = center.x + halfLen
                    ),
                    start = Offset(center.x - halfLen, sy),
                    end = Offset(center.x + halfLen, sy),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }
    }
}
