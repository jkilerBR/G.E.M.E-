package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.example.R
import com.example.model.AssistantStatus
import com.example.model.HologramReaction
import com.example.voice.ActiveListeningState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive 3D holographic Neural Core for the Núcleo screen.
 *
 * Features:
 * - True 3D perspective projection for energetic gyroscopic rings and orbital particles
 *   with back/front hemisphere occlusion around the central sphere.
 * - Procedural AGSL RuntimeShader (API 33+) with seamless Canvas/Brush fallback (API 24–32 / ECO).
 * - Audio-reactive radial waves driven by microphone RMS (LISTENING) and TTS pulse (SPEAKING).
 * - Smooth state transitions across IDLE, LISTENING, PROCESSING, SPEAKING, and ERROR.
 * - Interactive touch drag-to-tilt with spring return and tap ripple/pulse feedback.
 * - Automatic quality tiering (HIGH / BALANCED / ECO), reduced-motion compliance,
 *   and automatic animation pause when the app moves to the background.
 */
@Composable
fun NeuralCore3D(
    status: AssistantStatus,
    rmsDb: Float,
    reducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stageHeight: Dp = 276.dp,
    reaction: HologramReaction = HologramReaction.NEUTRAL,
    showOrbitalRings: Boolean = true,
    showScanline: Boolean = true,
    isOffline: Boolean = false,
    activeListeningState: ActiveListeningState = ActiveListeningState.DISABLED,
    qualityOverride: NeuralCoreQuality? = null
) {
    val context = LocalContext.current
    val isCompact = stageHeight < 185.dp
    val coreState = resolveNeuralCoreState(status, activeListeningState)
    val quality = qualityOverride ?: remember(context, reducedMotion, isCompact) {
        resolveDeviceNeuralCoreQuality(context, reducedMotion, isCompact)
    }

    val targetPalette = resolveNeuralCorePalette(
        coreState = coreState,
        reaction = reaction,
        isOffline = isOffline,
        activeListeningState = activeListeningState
    )

    val colorAnimMs = if (reducedMotion) 0 else 420
    val primaryColor by animateColorAsState(targetPalette.primary, tween(colorAnimMs), label = "nc_primary")
    val secondaryColor by animateColorAsState(targetPalette.secondary, tween(colorAnimMs), label = "nc_secondary")
    val accentColor by animateColorAsState(targetPalette.accent, tween(colorAnimMs), label = "nc_accent")
    val coreCenterColor by animateColorAsState(targetPalette.coreCenter, tween(colorAnimMs), label = "nc_center")
    val coreEdgeColor by animateColorAsState(targetPalette.coreEdge, tween(colorAnimMs), label = "nc_edge")

    val smoothSpeed by animateFloatAsState(
        targetValue = targetPalette.rotationSpeed,
        animationSpec = tween(if (reducedMotion) 0 else 500),
        label = "nc_speed"
    )
    val smoothEnergy by animateFloatAsState(
        targetValue = targetPalette.energy,
        animationSpec = tween(if (reducedMotion) 0 else 380),
        label = "nc_energy"
    )
    val smoothGlow by animateFloatAsState(
        targetValue = targetPalette.glowAlpha,
        animationSpec = tween(if (reducedMotion) 0 else 420),
        label = "nc_glow"
    )

    val animatedPalette = NeuralCorePalette(
        primary = primaryColor,
        secondary = secondaryColor,
        accent = accentColor,
        coreCenter = coreCenterColor,
        coreEdge = coreEdgeColor,
        glowAlpha = smoothGlow,
        rotationSpeed = smoothSpeed,
        energy = smoothEnergy
    )

    // Lifecycle-aware pause: stops frame loop completely when app is in background
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val isLifecycleActive = lifecycleState.isAtLeast(Lifecycle.State.STARTED)

    var timeSeconds by remember { mutableFloatStateOf(0.8f) }
    var orbitPhase by remember { mutableFloatStateOf(0.5f) }
    var tapPulse by remember { mutableFloatStateOf(0f) }

    // Interactive drag tilt state (springs smoothly back to center on release)
    var rawTiltX by remember { mutableFloatStateOf(0f) }
    var rawTiltY by remember { mutableFloatStateOf(0f) }
    val tiltX by animateFloatAsState(
        targetValue = rawTiltX,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow),
        label = "nc_tilt_x"
    )
    val tiltY by animateFloatAsState(
        targetValue = rawTiltY,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow),
        label = "nc_tilt_y"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "nc_press_scale"
    )

    // Smooth single-source-of-truth animation loop (pauses in background & reducedMotion)
    LaunchedEffect(isLifecycleActive, reducedMotion, quality.targetFrameIntervalMs) {
        if (!isLifecycleActive || reducedMotion) return@LaunchedEffect
        var lastNanos = 0L
        val minStepNanos = quality.targetFrameIntervalMs * 1_000_000L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos == 0L) {
                    lastNanos = now
                    return@withFrameNanos
                }
                val elapsed = now - lastNanos
                if (elapsed < minStepNanos) return@withFrameNanos
                lastNanos = now
                // Clamp delta so resuming never causes jarring jumps
                val dt = (elapsed / 1_000_000_000f).coerceIn(0f, 0.05f)
                timeSeconds += dt
                orbitPhase += dt * smoothSpeed
                if (tapPulse > 0.001f) {
                    tapPulse = (tapPulse - dt * 1.9f).coerceAtLeast(0f)
                }
            }
        }
    }

    val audioLevel = NeuralCoreMath.computeAudioLevel(
        coreState = coreState,
        rmsDb = rmsDb,
        timeSeconds = timeSeconds,
        reducedMotion = reducedMotion
    )
    val smoothAudio by animateFloatAsState(
        targetValue = audioLevel,
        animationSpec = tween(if (reducedMotion) 0 else 110),
        label = "nc_audio"
    )

    val allParticles = remember { NeuralCoreMath.generateParticles(44) }
    val visibleParticles = remember(quality.particleCount) {
        allParticles.take(quality.particleCount)
    }
    val ringSpecs = remember(quality.ringCount) {
        NeuralCoreMath.ringSpecs.take(quality.ringCount)
    }
    val shaderController = rememberNeuralCoreShaderController(
        enabled = quality.useAgslShader
    )

    // Reusable buffers to avoid per-frame allocations inside Canvas
    val wavePath = remember { Path() }
    val backRingPath = remember { Path() }
    val frontRingPath = remember { Path() }

    val stateDesc = if (isOffline && coreState == NeuralCoreState.IDLE) "OFFLINE" else coreState.name
    val cd = "${stringResource(R.string.orb_content_description)} Estado: $stateDesc."

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .size(stageHeight.coerceIn(72.dp, 320.dp))
            .pointerInput(reducedMotion) {
                if (reducedMotion) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val startPos = down.position
                    val maxTilt = 0.52f
                    val sensitivity = (1f / size.width.coerceAtLeast(1)) * 1.9f
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            rawTiltX = 0f
                            rawTiltY = 0f
                            break
                        }
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        rawTiltX = (dx * sensitivity).coerceIn(-maxTilt, maxTilt)
                        rawTiltY = (-dy * sensitivity).coerceIn(-maxTilt, maxTilt)
                    }
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, color = primaryColor),
                role = Role.Button,
                onClick = {
                    if (!reducedMotion) tapPulse = 1f
                    onClick()
                }
            )
            .semantics { contentDescription = cd }
            .testTag("dark_ai_orb")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val fov = 2.6f
            val sceneScale = minDim * pressScale
            val breath = if (reducedMotion) 0f else sin(timeSeconds * 1.8f)
            val coreScale = when (coreState) {
                NeuralCoreState.SPEAKING -> 0.212f + smoothAudio * 0.026f + breath * 0.006f
                NeuralCoreState.LISTENING -> 0.210f + smoothAudio * 0.022f + breath * 0.005f
                NeuralCoreState.PROCESSING -> 0.205f + breath * 0.009f + smoothEnergy * 0.008f
                NeuralCoreState.ERROR -> 0.200f + breath * 0.004f
                NeuralCoreState.IDLE -> 0.205f + breath * 0.007f
            }
            val coreRadius = sceneScale * (coreScale + tapPulse * 0.014f)

            val ambientRotX = if (reducedMotion) 0.12f else sin(timeSeconds * 0.45f) * 0.10f
            val ambientRotY = if (reducedMotion) 0.22f else timeSeconds * 0.18f * smoothSpeed
            val rotX = ambientRotX + tiltY
            val rotY = ambientRotY + tiltX

            // 1. Moderate atmospheric Glow & Bloom (scaled by quality)
            val haloPasses = quality.bloomPasses
            for (p in haloPasses downTo 1) {
                val frac = p.toFloat() / haloPasses.toFloat()
                val haloR = minDim * (0.34f + frac * 0.16f + smoothAudio * 0.03f)
                val passAlpha = (smoothGlow * (0.28f + (1f - frac) * 0.55f) + smoothAudio * 0.07f)
                    .coerceIn(0f, 0.42f)
                val haloColor = if (p == 1) primaryColor else secondaryColor
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to haloColor.copy(alpha = passAlpha),
                            0.55f to accentColor.copy(alpha = passAlpha * 0.35f),
                            1.0f to Color.Transparent
                        ),
                        center = center,
                        radius = haloR
                    ),
                    radius = haloR,
                    center = center
                )
            }

            // 2. Expanding audio/state ripples
            if (!reducedMotion) {
                drawStateRipples(
                    center = center,
                    minDim = minDim,
                    coreState = coreState,
                    activeListeningState = activeListeningState,
                    timeSeconds = timeSeconds,
                    audioLevel = smoothAudio,
                    tapPulse = tapPulse,
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                    isCompact = isCompact
                )
            }

            // Precompute projected particles and split by depth (z < 0 back, z >= 0 front)
            val projectedParticles = ArrayList<Pair<OrbitalParticle, ProjectedPoint>>(visibleParticles.size)
            for (particle in visibleParticles) {
                val pos = NeuralCoreMath.particlePosition(
                    particle = particle,
                    timeRad = orbitPhase * 1.15f,
                    speedMultiplier = 1f + smoothAudio * 0.35f
                )
                val proj = NeuralCoreMath.project3D(pos, rotX, rotY, fov, center.x, center.y, sceneScale)
                projectedParticles.add(particle to proj)
            }

            // 3. Back hemisphere: 3D energetic rings & luminous particles behind the core
            if (showOrbitalRings) {
                draw3DEnergyRings(
                    rings = ringSpecs,
                    orbitPhase = orbitPhase,
                    rotX = rotX,
                    rotY = rotY,
                    fov = fov,
                    center = center,
                    scale = sceneScale,
                    isFrontPass = false,
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                    accentColor = accentColor,
                    energy = smoothEnergy,
                    pathBuffer = backRingPath
                )
            }
            drawOrbitalParticles(
                particles = projectedParticles,
                isFrontPass = false,
                primaryColor = primaryColor,
                accentColor = accentColor,
                drawHalos = quality.drawParticleHalos,
                energy = smoothEnergy,
                audioLevel = smoothAudio
            )

            // 4. Volumetric 3D holographic core sphere (AGSL shader on API 33+ or procedural fallback)
            drawNeuralCoreSphere(
                center = center,
                coreRadius = coreRadius,
                timeSeconds = timeSeconds,
                energy = smoothEnergy,
                audio = smoothAudio,
                tiltXRad = tiltX,
                tiltYRad = tiltY,
                palette = animatedPalette,
                quality = quality,
                shaderController = shaderController,
                showScanline = showScanline,
                reducedMotion = reducedMotion
            )

            // 5. Audio-reactive radial wave ring encircling the sphere
            drawAudioWaveRing(
                center = center,
                baseRadius = coreRadius * 1.19f,
                segments = quality.waveSegments,
                coreState = coreState,
                timeSeconds = timeSeconds,
                audioLevel = smoothAudio,
                primaryColor = primaryColor,
                secondaryColor = secondaryColor,
                reducedMotion = reducedMotion,
                pathBuffer = wavePath
            )

            // 6. Front hemisphere: 3D energetic rings & luminous particles in front of the core
            if (showOrbitalRings) {
                draw3DEnergyRings(
                    rings = ringSpecs,
                    orbitPhase = orbitPhase,
                    rotX = rotX,
                    rotY = rotY,
                    fov = fov,
                    center = center,
                    scale = sceneScale,
                    isFrontPass = true,
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                    accentColor = accentColor,
                    energy = smoothEnergy,
                    pathBuffer = frontRingPath
                )
            }
            drawOrbitalParticles(
                particles = projectedParticles,
                isFrontPass = true,
                primaryColor = primaryColor,
                accentColor = accentColor,
                drawHalos = quality.drawParticleHalos,
                energy = smoothEnergy,
                audioLevel = smoothAudio
            )
        }
    }
}

private fun DrawScope.drawStateRipples(
    center: Offset,
    minDim: Float,
    coreState: NeuralCoreState,
    activeListeningState: ActiveListeningState,
    timeSeconds: Float,
    audioLevel: Float,
    tapPulse: Float,
    primaryColor: Color,
    secondaryColor: Color,
    isCompact: Boolean
) {
    val shouldRipple = coreState == NeuralCoreState.LISTENING ||
        coreState == NeuralCoreState.SPEAKING ||
        coreState == NeuralCoreState.PROCESSING ||
        activeListeningState == ActiveListeningState.WAITING_FOR_WAKE_WORD

    if (shouldRipple) {
        val count = when {
            isCompact -> 1
            coreState == NeuralCoreState.LISTENING -> 3
            coreState == NeuralCoreState.SPEAKING -> 2
            else -> 1
        }
        val speed = when (coreState) {
            NeuralCoreState.LISTENING -> 0.85f
            NeuralCoreState.SPEAKING -> 1.05f
            NeuralCoreState.PROCESSING -> 0.72f
            else -> 0.32f
        }
        val baseAlpha = if (coreState == NeuralCoreState.IDLE) 0.16f else 0.34f
        for (i in 0 until count) {
            val phase = (timeSeconds * speed + i.toFloat() / count) % 1f
            val radius = minDim * (0.21f + phase * (0.25f + audioLevel * 0.06f))
            val alpha = ((1f - phase) * (baseAlpha + audioLevel * 0.18f)).coerceIn(0f, 0.50f)
            drawCircle(
                color = (if (i % 2 == 0) primaryColor else secondaryColor).copy(alpha = alpha),
                radius = radius,
                center = center,
                style = Stroke(width = (1.5f - phase * 0.85f).coerceAtLeast(0.6f).dp.toPx())
            )
        }
    }

    if (tapPulse > 0.01f) {
        val p = 1f - tapPulse
        drawCircle(
            color = primaryColor.copy(alpha = tapPulse * 0.48f),
            radius = minDim * (0.22f + p * 0.27f),
            center = center,
            style = Stroke(width = (2.2f * tapPulse + 0.6f).dp.toPx())
        )
    }
}

private fun DrawScope.draw3DEnergyRings(
    rings: List<EnergyRingSpec>,
    orbitPhase: Float,
    rotX: Float,
    rotY: Float,
    fov: Float,
    center: Offset,
    scale: Float,
    isFrontPass: Boolean,
    primaryColor: Color,
    secondaryColor: Color,
    accentColor: Color,
    energy: Float,
    pathBuffer: Path
) {
    val twoPi = (PI * 2.0).toFloat()
    val segments = 64
    for (ring in rings) {
        val ringColor = if (ring.useAccentColor) secondaryColor else primaryColor
        val spinOffset = orbitPhase * ring.speedFactor * 1.1f
        val startAngle = spinOffset
        val sweepRad = (ring.sweepDegrees / 360f) * twoPi
        val baseStroke = ring.strokeWidthDp.dp.toPx()

        // Subtle continuous wireframe track
        pathBuffer.reset()
        var started = false
        for (s in 0..segments) {
            val angle = (s.toFloat() / segments) * twoPi
            val pt3 = NeuralCoreMath.ringPoint(ring.radiusFactor, angle, ring.tiltXRad, ring.tiltZRad)
            val proj = NeuralCoreMath.project3D(pt3, rotX, rotY, fov, center.x, center.y, scale)
            val matchesHemisphere = if (isFrontPass) proj.z >= 0f else proj.z < 0f
            if (matchesHemisphere) {
                if (!started) {
                    pathBuffer.moveTo(proj.x, proj.y)
                    started = true
                } else {
                    pathBuffer.lineTo(proj.x, proj.y)
                }
            } else {
                started = false
            }
        }
        val trackAlpha = if (isFrontPass) 0.20f else 0.08f
        drawPath(
            path = pathBuffer,
            color = ringColor.copy(alpha = trackAlpha + energy * 0.06f),
            style = Stroke(width = (baseStroke * 0.55f).coerceAtLeast(0.7.dp.toPx()), cap = StrokeCap.Round)
        )

        // Bright energetic arc segment
        pathBuffer.reset()
        started = false
        val arcSteps = 40
        for (s in 0..arcSteps) {
            val t = s.toFloat() / arcSteps
            val angle = startAngle + t * sweepRad
            val pt3 = NeuralCoreMath.ringPoint(ring.radiusFactor, angle, ring.tiltXRad, ring.tiltZRad)
            val proj = NeuralCoreMath.project3D(pt3, rotX, rotY, fov, center.x, center.y, scale)
            val matchesHemisphere = if (isFrontPass) proj.z >= 0f else proj.z < 0f
            if (matchesHemisphere) {
                if (!started) {
                    pathBuffer.moveTo(proj.x, proj.y)
                    started = true
                } else {
                    pathBuffer.lineTo(proj.x, proj.y)
                }
            } else {
                started = false
            }
        }
        val arcAlpha = if (isFrontPass) (0.58f + energy * 0.28f).coerceAtMost(0.92f) else 0.22f
        drawPath(
            path = pathBuffer,
            color = ringColor.copy(alpha = arcAlpha),
            style = Stroke(
                width = if (isFrontPass) baseStroke * 1.15f else baseStroke * 0.85f,
                cap = StrokeCap.Round
            )
        )

        // Glowing orbital node at the leading edge of the arc
        if (ring.hasNode) {
            val headAngle = startAngle + sweepRad
            val head3 = NeuralCoreMath.ringPoint(ring.radiusFactor, headAngle, ring.tiltXRad, ring.tiltZRad)
            val headProj = NeuralCoreMath.project3D(head3, rotX, rotY, fov, center.x, center.y, scale)
            val nodeInPass = if (isFrontPass) headProj.z >= 0f else headProj.z < 0f
            if (nodeInPass) {
                val nodeScale = headProj.perspective.coerceIn(0.7f, 1.35f)
                val nodeR = 2.1.dp.toPx() * nodeScale
                val nodeAlpha = if (isFrontPass) 0.95f else 0.36f
                drawCircle(
                    color = accentColor.copy(alpha = nodeAlpha * 0.38f),
                    radius = nodeR * 2.8f,
                    center = Offset(headProj.x, headProj.y)
                )
                drawCircle(
                    color = Color.White.copy(alpha = nodeAlpha),
                    radius = nodeR,
                    center = Offset(headProj.x, headProj.y)
                )
            }
        }
    }
}

private fun DrawScope.drawOrbitalParticles(
    particles: List<Pair<OrbitalParticle, ProjectedPoint>>,
    isFrontPass: Boolean,
    primaryColor: Color,
    accentColor: Color,
    drawHalos: Boolean,
    energy: Float,
    audioLevel: Float
) {
    for ((particle, proj) in particles) {
        val inPass = if (isFrontPass) proj.z >= 0f else proj.z < 0f
        if (!inPass) continue

        val depthFactor = ((proj.z + 0.5f) / 1.0f).coerceIn(0.18f, 1f)
        val radiusPx = particle.baseSizeDp.dp.toPx() * proj.perspective.coerceIn(0.55f, 1.35f) *
            (1f + audioLevel * 0.25f)
        val alpha = (particle.brightness * depthFactor * (0.55f + energy * 0.40f))
            .coerceIn(0.10f, 0.96f)
        val color = if (particle.isAccent) accentColor else primaryColor
        val pos = Offset(proj.x, proj.y)

        if (drawHalos && isFrontPass && alpha > 0.35f) {
            drawCircle(
                color = color.copy(alpha = alpha * 0.28f),
                radius = radiusPx * 2.7f,
                center = pos
            )
        }
        drawCircle(
            color = if (isFrontPass) Color.White.copy(alpha = alpha * 0.85f) else color.copy(alpha = alpha),
            radius = radiusPx,
            center = pos
        )
    }
}

private fun DrawScope.drawAudioWaveRing(
    center: Offset,
    baseRadius: Float,
    segments: Int,
    coreState: NeuralCoreState,
    timeSeconds: Float,
    audioLevel: Float,
    primaryColor: Color,
    secondaryColor: Color,
    reducedMotion: Boolean,
    pathBuffer: Path
) {
    val ampFactor = when (coreState) {
        NeuralCoreState.LISTENING -> 0.14f + audioLevel * 0.26f
        NeuralCoreState.SPEAKING -> 0.10f + audioLevel * 0.20f
        NeuralCoreState.PROCESSING -> 0.08f
        NeuralCoreState.ERROR -> 0.03f
        NeuralCoreState.IDLE -> 0.025f
    }
    val freq1 = when (coreState) {
        NeuralCoreState.LISTENING -> 7f
        NeuralCoreState.SPEAKING -> 5f
        NeuralCoreState.PROCESSING -> 9f
        else -> 4f
    }
    val freq2 = freq1 + 4f
    val twoPi = (PI * 2.0).toFloat()

    pathBuffer.reset()
    for (i in 0..segments) {
        val theta = (i.toFloat() / segments) * twoPi
        val wave = if (reducedMotion) {
            0f
        } else {
            val h1 = sin(theta * freq1 + timeSeconds * 5.2f)
            val h2 = cos(theta * freq2 - timeSeconds * 3.8f) * 0.5f
            (h1 + h2) * 0.65f * ampFactor
        }
        val r = baseRadius * (1f + wave)
        val x = center.x + cos(theta) * r
        val y = center.y + sin(theta) * r
        if (i == 0) pathBuffer.moveTo(x, y) else pathBuffer.lineTo(x, y)
    }
    pathBuffer.close()

    val waveAlpha = when (coreState) {
        NeuralCoreState.LISTENING -> 0.58f + audioLevel * 0.34f
        NeuralCoreState.SPEAKING -> 0.50f + audioLevel * 0.32f
        NeuralCoreState.PROCESSING -> 0.42f
        NeuralCoreState.ERROR -> 0.28f
        NeuralCoreState.IDLE -> 0.22f
    }.coerceIn(0.15f, 0.92f)

    drawPath(
        path = pathBuffer,
        brush = Brush.sweepGradient(
            colors = listOf(
                primaryColor.copy(alpha = waveAlpha),
                secondaryColor.copy(alpha = waveAlpha * 0.68f),
                primaryColor.copy(alpha = waveAlpha)
            ),
            center = center
        ),
        style = Stroke(width = (1.15f + audioLevel * 1.15f).dp.toPx(), cap = StrokeCap.Round)
    )
}

/**
 * Small helper exposing wave amplitude sanity for tests.
 */
internal fun computeCoreWaveDisplacement(
    coreState: NeuralCoreState,
    audioLevel: Float,
    timeSeconds: Float,
    theta: Float
): Float {
    val ampFactor = when (coreState) {
        NeuralCoreState.LISTENING -> 0.14f + audioLevel * 0.26f
        NeuralCoreState.SPEAKING -> 0.10f + audioLevel * 0.20f
        NeuralCoreState.PROCESSING -> 0.08f
        NeuralCoreState.ERROR -> 0.03f
        NeuralCoreState.IDLE -> 0.025f
    }
    val h1 = sin(theta * 6f + timeSeconds * 5.2f)
    val h2 = cos(theta * 10f - timeSeconds * 3.8f) * 0.5f
    return abs((h1 + h2) * 0.65f * ampFactor)
}
