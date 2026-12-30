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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.theme.AmethystPrimary
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonSecondary
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun DarkAiOrb(
    status: AssistantStatus,
    rmsDb: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 200.dp
) {
    val infinite = rememberInfiniteTransition(label = "dark_orb_pulse")

    val breathScale by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (status == AssistantStatus.THINKING) 850 else 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_scale"
    )

    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (status == AssistantStatus.THINKING) 2200 else 11000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )

    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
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

    val cd = stringResource(R.string.orb_content_description)
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_dark_ai_orb)
    } else {
        null
    }

    val dynamicBoost = if (status == AssistantStatus.LISTENING) rmsDb * 0.14f else 0f
    val containerSize = orbSize + 72.dp

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(containerSize)
            .semantics { contentDescription = cd }
            .testTag("dark_ai_orb")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.36f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryGlow.copy(alpha = when (status) {
                            AssistantStatus.LISTENING -> 0.42f + rmsDb * 0.25f
                            AssistantStatus.SPEAKING -> 0.38f
                            AssistantStatus.THINKING -> 0.34f
                            AssistantStatus.ERROR -> 0.32f
                            AssistantStatus.IDLE -> 0.22f
                        }),
                        secondaryGlow.copy(alpha = 0.08f),
                        primaryGlow.copy(alpha = 0f)
                    ),
                    center = center,
                    radius = baseRadius * 1.48f
                ),
                radius = baseRadius * 1.48f,
                center = center
            )

            if (status == AssistantStatus.LISTENING || status == AssistantStatus.SPEAKING) {
                for (i in 0 until 2) {
                    val phase = (wavePhase + i * 0.5f) % 1f
                    val ringRadius = baseRadius * (1.02f + phase * (0.36f + dynamicBoost))
                    val ringAlpha = (1f - phase) * if (status == AssistantStatus.LISTENING) 0.72f else 0.52f
                    drawCircle(
                        color = if (i == 0) primaryGlow.copy(alpha = ringAlpha) else secondaryGlow.copy(alpha = ringAlpha),
                        radius = ringRadius,
                        center = center,
                        style = Stroke(width = (3f - phase * 2f).dp.toPx())
                    )
                }
            }

            val outerOrbitRadius = baseRadius * 1.18f
            val arcSize = Size(outerOrbitRadius * 2f, outerOrbitRadius * 2f)
            val topLeft = Offset(center.x - outerOrbitRadius, center.y - outerOrbitRadius)

            drawArc(
                color = primaryGlow.copy(alpha = if (status == AssistantStatus.THINKING) 0.9f else 0.42f),
                startAngle = orbitAngle,
                sweepAngle = if (status == AssistantStatus.THINKING) 110f else 75f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = secondaryGlow.copy(alpha = if (status == AssistantStatus.THINKING) 0.85f else 0.30f),
                startAngle = orbitAngle + 180f,
                sweepAngle = if (status == AssistantStatus.THINKING) 90f else 55f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            val rad = Math.toRadians(orbitAngle.toDouble())
            val dotPos = Offset(
                x = center.x + (outerOrbitRadius * cos(rad)).toFloat(),
                y = center.y + (outerOrbitRadius * sin(rad)).toFloat()
            )
            drawCircle(
                color = primaryGlow.copy(alpha = 0.95f),
                radius = 3.5.dp.toPx(),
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
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.background)
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            primaryGlow.copy(alpha = 0.78f),
                            secondaryGlow.copy(alpha = 0.42f)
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
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
