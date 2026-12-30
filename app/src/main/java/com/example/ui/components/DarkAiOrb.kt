package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AssistantStatus
import com.example.ui.theme.AbyssalCyan
import com.example.ui.theme.AmethystBright
import com.example.ui.theme.AmethystGlow
import com.example.ui.theme.AmethystPrimary
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun DarkAiOrb(
    status: AssistantStatus,
    rmsDb: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 184.dp
) {
    val infinite = rememberInfiniteTransition(label = "dark_orb_pulse")

    val breathScale by infinite.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (status == AssistantStatus.THINKING) 820 else 2800,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_scale"
    )

    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (status == AssistantStatus.THINKING) 2100 else 12000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )

    val reverseOrbitAngle by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (status == AssistantStatus.THINKING) 3200 else 18000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "reverse_orbit_angle"
    )

    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1550, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val primaryGlow = when (status) {
        AssistantStatus.LISTENING -> CrimsonBright
        AssistantStatus.THINKING -> AbyssalCyan
        AssistantStatus.SPEAKING -> AmethystBright
        AssistantStatus.ERROR -> CrimsonSecondary
        AssistantStatus.IDLE -> AmethystPrimary
    }
    val secondaryGlow = when (status) {
        AssistantStatus.LISTENING -> AmethystPrimary
        AssistantStatus.THINKING -> AmethystBright
        AssistantStatus.SPEAKING -> CrimsonSecondary
        AssistantStatus.ERROR -> CrimsonBright
        AssistantStatus.IDLE -> CrimsonSecondary
    }
    val highlightGlow = when (status) {
        AssistantStatus.LISTENING -> CrimsonBright
        AssistantStatus.THINKING -> AbyssalCyan
        AssistantStatus.SPEAKING -> AmethystGlow
        AssistantStatus.ERROR -> CrimsonBright
        AssistantStatus.IDLE -> AmethystGlow
    }

    val cd = stringResource(R.string.orb_content_description)
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_dark_ai_orb)
    } else {
        null
    }

    val dynamicBoost = if (status == AssistantStatus.LISTENING) rmsDb * 0.14f else 0f
    val containerSize = orbSize + 88.dp

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(containerSize)
            .semantics { contentDescription = cd }
            .testTag("dark_ai_orb")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val orbRadius = (orbSize.toPx() / 2f)

            // Wide soft ambient aura blending orb into the obsidian background
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to primaryGlow.copy(
                            alpha = when (status) {
                                AssistantStatus.LISTENING -> 0.44f + rmsDb * 0.22f
                                AssistantStatus.SPEAKING -> 0.40f
                                AssistantStatus.THINKING -> 0.36f
                                AssistantStatus.ERROR -> 0.34f
                                AssistantStatus.IDLE -> 0.28f
                            }
                        ),
                        0.48f to primaryGlow.copy(alpha = 0.15f),
                        0.76f to secondaryGlow.copy(alpha = 0.06f),
                        1.0f to Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.50f
                ),
                radius = size.minDimension * 0.50f,
                center = center
            )

            // Fine static concentric telemetry ring with subtle tick dots
            val outerRingRadius = orbRadius + 24.dp.toPx()
            drawCircle(
                color = primaryGlow.copy(alpha = 0.14f),
                radius = outerRingRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            for (i in 0 until 12) {
                val angleRad = (i * 30.0) * PI / 180.0
                val isCardinal = i % 3 == 0
                val tickPos = Offset(
                    x = center.x + (outerRingRadius * cos(angleRad)).toFloat(),
                    y = center.y + (outerRingRadius * sin(angleRad)).toFloat()
                )
                drawCircle(
                    color = if (isCardinal) highlightGlow.copy(alpha = 0.55f) else primaryGlow.copy(alpha = 0.22f),
                    radius = if (isCardinal) 2.dp.toPx() else 1.2.dp.toPx(),
                    center = tickPos
                )
            }

            // Inner dashed counter-orbiting ring
            val innerOrbitRadius = orbRadius + 14.dp.toPx()
            val innerSize = Size(innerOrbitRadius * 2f, innerOrbitRadius * 2f)
            val innerTopLeft = Offset(center.x - innerOrbitRadius, center.y - innerOrbitRadius)
            drawArc(
                color = secondaryGlow.copy(alpha = if (status == AssistantStatus.THINKING) 0.72f else 0.28f),
                startAngle = reverseOrbitAngle,
                sweepAngle = 55f,
                useCenter = false,
                topLeft = innerTopLeft,
                size = innerSize,
                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = primaryGlow.copy(alpha = if (status == AssistantStatus.THINKING) 0.65f else 0.22f),
                startAngle = reverseOrbitAngle + 180f,
                sweepAngle = 42f,
                useCenter = false,
                topLeft = innerTopLeft,
                size = innerSize,
                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Reactive expanding audio waves during listening/speaking
            if (status == AssistantStatus.LISTENING || status == AssistantStatus.SPEAKING) {
                for (i in 0 until 2) {
                    val phase = (wavePhase + i * 0.5f) % 1f
                    val ringRadius = orbRadius + (10.dp.toPx() + phase * (44.dp.toPx() + dynamicBoost * 40.dp.toPx()))
                    val ringAlpha = (1f - phase) * if (status == AssistantStatus.LISTENING) 0.75f else 0.50f
                    drawCircle(
                        color = if (i == 0) primaryGlow.copy(alpha = ringAlpha) else secondaryGlow.copy(alpha = ringAlpha),
                        radius = ringRadius,
                        center = center,
                        style = Stroke(width = (2.8f - phase * 1.8f).dp.toPx())
                    )
                }
            }

            // Primary luminous orbital arc with satellite glow dot
            val arcRadius = outerRingRadius + 4.dp.toPx()
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
            val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)

            drawArc(
                color = primaryGlow.copy(alpha = if (status == AssistantStatus.THINKING) 0.92f else 0.52f),
                startAngle = orbitAngle,
                sweepAngle = if (status == AssistantStatus.THINKING) 118f else 82f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = secondaryGlow.copy(alpha = if (status == AssistantStatus.THINKING) 0.80f else 0.34f),
                startAngle = orbitAngle + 180f,
                sweepAngle = if (status == AssistantStatus.THINKING) 84f else 56f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )

            val rad = Math.toRadians(orbitAngle.toDouble())
            val dotPos = Offset(
                x = center.x + (arcRadius * cos(rad)).toFloat(),
                y = center.y + (arcRadius * sin(rad)).toFloat()
            )
            drawCircle(
                color = highlightGlow.copy(alpha = 0.28f),
                radius = 7.dp.toPx(),
                center = dotPos
            )
            drawCircle(
                color = highlightGlow.copy(alpha = 0.95f),
                radius = 3.dp.toPx(),
                center = dotPos
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(orbSize)
                .graphicsLayer {
                    val scale = breathScale + dynamicBoost
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = 22.dp,
                    shape = CircleShape,
                    ambientColor = primaryGlow,
                    spotColor = primaryGlow
                )
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.background)
                .border(
                    width = 1.5.dp,
                    brush = Brush.sweepGradient(
                        listOf(
                            primaryGlow.copy(alpha = 0.85f),
                            secondaryGlow.copy(alpha = 0.45f),
                            highlightGlow.copy(alpha = 0.72f),
                            primaryGlow.copy(alpha = 0.85f)
                        )
                    ),
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = primaryGlow),
                    role = Role.Button,
                    onClick = onClick
                )
        ) {
            AsyncImage(
                model = R.drawable.img_dark_ai_orb,
                contentDescription = cd,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Subtle zoom hides dark corner seams inside the circular mask.
                        scaleX = 1.16f
                        scaleY = 1.16f
                    }
            )
            // Delicate inner specular rim vignette blending the crystal edge
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.72f to Color.Transparent,
                                0.92f to MaterialTheme.colorScheme.background.copy(alpha = 0.28f),
                                1.0f to MaterialTheme.colorScheme.background.copy(alpha = 0.58f)
                            )
                        )
                    )
            )
        }
    }
}
