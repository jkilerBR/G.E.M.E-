package com.example.ui.components

import android.app.ActivityManager
import android.content.Context
import android.os.PowerManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.model.AssistantStatus
import com.example.model.HologramReaction
import com.example.voice.ActiveListeningState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Simplified visual state machine driving NeuralCore3D animations and palettes.
 */
enum class NeuralCoreState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    ERROR
}

/**
 * Adaptive rendering tier selected automatically from device capabilities,
 * battery saver status, reduced-motion preference, and compact layout mode.
 */
enum class NeuralCoreQuality(
    val label: String,
    val particleCount: Int,
    val ringCount: Int,
    val waveSegments: Int,
    val bloomPasses: Int,
    val useAgslShader: Boolean,
    val targetFrameIntervalMs: Long,
    val drawParticleHalos: Boolean,
    val drawLatitudeGrid: Boolean
) {
    HIGH(
        label = "Alta",
        particleCount = 44,
        ringCount = 3,
        waveSegments = 72,
        bloomPasses = 3,
        useAgslShader = true,
        targetFrameIntervalMs = 16L,
        drawParticleHalos = true,
        drawLatitudeGrid = true
    ),
    BALANCED(
        label = "Equilibrada",
        particleCount = 26,
        ringCount = 2,
        waveSegments = 48,
        bloomPasses = 2,
        useAgslShader = true,
        targetFrameIntervalMs = 20L,
        drawParticleHalos = true,
        drawLatitudeGrid = true
    ),
    ECO(
        label = "Econômica",
        particleCount = 12,
        ringCount = 1,
        waveSegments = 28,
        bloomPasses = 1,
        useAgslShader = false,
        targetFrameIntervalMs = 33L,
        drawParticleHalos = false,
        drawLatitudeGrid = false
    )
}

data class NeuralCorePalette(
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val coreCenter: Color,
    val coreEdge: Color,
    val glowAlpha: Float,
    val rotationSpeed: Float,
    val energy: Float
)

data class Vec3(
    val x: Float,
    val y: Float,
    val z: Float
)

data class ProjectedPoint(
    val x: Float,
    val y: Float,
    val z: Float,
    val perspective: Float
)

data class OrbitalParticle(
    val id: Int,
    val orbitRadius: Float,
    val inclinationRad: Float,
    val ascendingNodeRad: Float,
    val phaseRad: Float,
    val speedFactor: Float,
    val baseSizeDp: Float,
    val verticalBobAmp: Float,
    val isAccent: Boolean,
    val brightness: Float
)

data class EnergyRingSpec(
    val radiusFactor: Float,
    val tiltXRad: Float,
    val tiltZRad: Float,
    val speedFactor: Float,
    val strokeWidthDp: Float,
    val sweepDegrees: Float,
    val useAccentColor: Boolean,
    val hasNode: Boolean
)

fun resolveNeuralCoreState(
    status: AssistantStatus,
    activeListeningState: ActiveListeningState = ActiveListeningState.DISABLED
): NeuralCoreState = when {
    status == AssistantStatus.ERROR || activeListeningState == ActiveListeningState.ERROR ->
        NeuralCoreState.ERROR
    status == AssistantStatus.LISTENING ||
        activeListeningState == ActiveListeningState.LISTENING_COMMAND ||
        activeListeningState == ActiveListeningState.WAKE_WORD_DETECTED ->
        NeuralCoreState.LISTENING
    status == AssistantStatus.SPEAKING ||
        activeListeningState == ActiveListeningState.RESPONDING ->
        NeuralCoreState.SPEAKING
    status == AssistantStatus.THINKING ||
        status == AssistantStatus.EXECUTING ||
        activeListeningState == ActiveListeningState.PROCESSING ->
        NeuralCoreState.PROCESSING
    else -> NeuralCoreState.IDLE
}

/**
 * Pure, testable automatic quality selector.
 */
fun resolveNeuralCoreQuality(
    isLowRamDevice: Boolean,
    totalRamMb: Long,
    isPowerSaveMode: Boolean,
    reducedMotion: Boolean,
    isCompact: Boolean
): NeuralCoreQuality = when {
    reducedMotion || isLowRamDevice || isPowerSaveMode || (totalRamMb in 1L..3072L) ->
        NeuralCoreQuality.ECO
    isCompact || (totalRamMb in 3073L..5632L) ->
        NeuralCoreQuality.BALANCED
    else -> NeuralCoreQuality.HIGH
}

fun resolveDeviceNeuralCoreQuality(
    context: Context,
    reducedMotion: Boolean,
    isCompact: Boolean
): NeuralCoreQuality {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val isLowRam = activityManager?.isLowRamDevice ?: false
    val totalRamMb = runCatching {
        if (activityManager == null) {
            6144L
        } else {
            val info = ActivityManager.MemoryInfo()
            activityManager.getMemoryInfo(info)
            info.totalMem / (1024L * 1024L)
        }
    }.getOrDefault(6144L)
    val powerSave = runCatching { powerManager?.isPowerSaveMode ?: false }.getOrDefault(false)
    return resolveNeuralCoreQuality(
        isLowRamDevice = isLowRam,
        totalRamMb = totalRamMb,
        isPowerSaveMode = powerSave,
        reducedMotion = reducedMotion,
        isCompact = isCompact
    )
}

fun resolveNeuralCorePalette(
    coreState: NeuralCoreState,
    reaction: HologramReaction,
    isOffline: Boolean,
    activeListeningState: ActiveListeningState
): NeuralCorePalette {
    val base = when (coreState) {
        NeuralCoreState.IDLE -> if (isOffline && activeListeningState == ActiveListeningState.DISABLED) {
            NeuralCorePalette(
                primary = Color(0xFF60A5FA),
                secondary = Color(0xFFFBBF24),
                accent = Color(0xFF64748B),
                coreCenter = Color(0xFF172554),
                coreEdge = Color(0xFF04070D),
                glowAlpha = 0.16f,
                rotationSpeed = 0.28f,
                energy = 0.22f
            )
        } else if (activeListeningState == ActiveListeningState.WAITING_FOR_WAKE_WORD) {
            NeuralCorePalette(
                primary = Color(0xFF38BDF8),
                secondary = Color(0xFF22D3EE),
                accent = Color(0xFF2563EB),
                coreCenter = Color(0xFF0C2A52),
                coreEdge = Color(0xFF04070D),
                glowAlpha = 0.24f,
                rotationSpeed = 0.45f,
                energy = 0.36f
            )
        } else {
            NeuralCorePalette(
                primary = Color(0xFF3B82F6),
                secondary = Color(0xFF60A5FA),
                accent = Color(0xFF22D3EE),
                coreCenter = Color(0xFF0B234A),
                coreEdge = Color(0xFF04070D),
                glowAlpha = 0.22f,
                rotationSpeed = 0.35f,
                energy = 0.28f
            )
        }

        NeuralCoreState.LISTENING -> {
            val isWake = activeListeningState == ActiveListeningState.WAKE_WORD_DETECTED
            NeuralCorePalette(
                primary = if (isWake) Color(0xFF67E8F9) else Color(0xFF22D3EE),
                secondary = Color(0xFF38BDF8),
                accent = Color(0xFF06B6D4),
                coreCenter = Color(0xFF083344),
                coreEdge = Color(0xFF040912),
                glowAlpha = if (isWake) 0.42f else 0.34f,
                rotationSpeed = if (isWake) 1.35f else 0.92f,
                energy = if (isWake) 0.95f else 0.72f
            )
        }

        NeuralCoreState.PROCESSING -> NeuralCorePalette(
            primary = Color(0xFF60A5FA),
            secondary = Color(0xFF8B5CF6),
            accent = Color(0xFF22D3EE),
            coreCenter = Color(0xFF1E1B4B),
            coreEdge = Color(0xFF04070D),
            glowAlpha = 0.36f,
            rotationSpeed = 1.85f,
            energy = 0.90f
        )

        NeuralCoreState.SPEAKING -> NeuralCorePalette(
            primary = Color(0xFF60A5FA),
            secondary = Color(0xFF22D3EE),
            accent = Color(0xFF2563EB),
            coreCenter = Color(0xFF102C5E),
            coreEdge = Color(0xFF04070D),
            glowAlpha = 0.35f,
            rotationSpeed = 1.12f,
            energy = 0.80f
        )

        NeuralCoreState.ERROR -> NeuralCorePalette(
            primary = Color(0xFFF87171),
            secondary = Color(0xFFEF4444),
            accent = Color(0xFF991B1B),
            coreCenter = Color(0xFF3B0F14),
            coreEdge = Color(0xFF090406),
            glowAlpha = 0.22f,
            rotationSpeed = 0.25f,
            energy = 0.26f
        )
    }

    if (coreState == NeuralCoreState.ERROR || reaction == HologramReaction.NEUTRAL) {
        return base
    }
    val blend = if (coreState == NeuralCoreState.IDLE) 0.35f else 0.18f
    return base.copy(
        primary = lerp(base.primary, reaction.primaryColor, blend),
        secondary = lerp(base.secondary, reaction.secondaryColor, blend),
        accent = lerp(base.accent, reaction.accentColor, blend)
    )
}

object NeuralCoreMath {
    private const val TWO_PI = (PI * 2.0).toFloat()

    val ringSpecs: List<EnergyRingSpec> = listOf(
        EnergyRingSpec(
            radiusFactor = 0.35f,
            tiltXRad = 1.18f,
            tiltZRad = -0.34f,
            speedFactor = 1.0f,
            strokeWidthDp = 1.7f,
            sweepDegrees = 250f,
            useAccentColor = false,
            hasNode = true
        ),
        EnergyRingSpec(
            radiusFactor = 0.39f,
            tiltXRad = 0.92f,
            tiltZRad = 0.68f,
            speedFactor = -0.78f,
            strokeWidthDp = 1.3f,
            sweepDegrees = 195f,
            useAccentColor = true,
            hasNode = true
        ),
        EnergyRingSpec(
            radiusFactor = 0.435f,
            tiltXRad = 1.34f,
            tiltZRad = 1.42f,
            speedFactor = 0.56f,
            strokeWidthDp = 1.0f,
            sweepDegrees = 155f,
            useAccentColor = false,
            hasNode = false
        )
    )

    fun generateParticles(maxCount: Int = 44): List<OrbitalParticle> {
        val list = ArrayList<OrbitalParticle>(maxCount)
        var seed = 0x5EED1234L
        fun nextUnit(): Float {
            seed = seed * 6364136223846793005L + 1442695040888963407L
            val bits = ((seed ushr 33) and 0xFFFFFFL).toFloat()
            return bits / 0xFFFFFFL.toFloat()
        }
        for (i in 0 until maxCount) {
            val layer = i % 3
            val radius = when (layer) {
                0 -> 0.285f + nextUnit() * 0.065f
                1 -> 0.355f + nextUnit() * 0.07f
                else -> 0.425f + nextUnit() * 0.055f
            }
            val inclination = (nextUnit() * 1.4f - 0.7f) + if (layer == 2) 0.85f else -0.25f
            list.add(
                OrbitalParticle(
                    id = i,
                    orbitRadius = radius,
                    inclinationRad = inclination,
                    ascendingNodeRad = (i.toFloat() / maxCount) * TWO_PI + nextUnit() * 0.35f,
                    phaseRad = nextUnit() * TWO_PI,
                    speedFactor = (0.45f + nextUnit() * 1.15f) * if (i % 2 == 0) 1f else -1f,
                    baseSizeDp = 1.3f + nextUnit() * 1.8f,
                    verticalBobAmp = 0.012f + nextUnit() * 0.022f,
                    isAccent = i % 3 == 0,
                    brightness = 0.48f + nextUnit() * 0.52f
                )
            )
        }
        return list
    }

    /**
     * Rotates a 3D point by X (pitch) then Y (yaw) and projects it onto 2D canvas space
     * with true perspective foreshortening.
     */
    fun project3D(
        point: Vec3,
        rotXRad: Float,
        rotYRad: Float,
        fov: Float,
        cx: Float,
        cy: Float,
        scale: Float
    ): ProjectedPoint {
        val cosX = cos(rotXRad)
        val sinX = sin(rotXRad)
        val y1 = point.y * cosX - point.z * sinX
        val z1 = point.y * sinX + point.z * cosX

        val cosY = cos(rotYRad)
        val sinY = sin(rotYRad)
        val x2 = point.x * cosY + z1 * sinY
        val z2 = -point.x * sinY + z1 * cosY

        val denom = (fov + z2).coerceAtLeast(0.45f)
        val perspective = fov / denom
        return ProjectedPoint(
            x = cx + x2 * scale * perspective,
            y = cy + y1 * scale * perspective,
            z = z2,
            perspective = perspective
        )
    }

    fun particlePosition(
        particle: OrbitalParticle,
        timeRad: Float,
        speedMultiplier: Float
    ): Vec3 {
        val angle = particle.phaseRad + timeRad * particle.speedFactor * speedMultiplier
        val localX = cos(angle) * particle.orbitRadius
        val localZ = sin(angle) * particle.orbitRadius
        val localY = sin(angle * 2f + particle.phaseRad) * particle.verticalBobAmp

        val cosInc = cos(particle.inclinationRad)
        val sinInc = sin(particle.inclinationRad)
        val y1 = localY * cosInc - localZ * sinInc
        val z1 = localY * sinInc + localZ * cosInc

        val cosNode = cos(particle.ascendingNodeRad)
        val sinNode = sin(particle.ascendingNodeRad)
        val x2 = localX * cosNode + z1 * sinNode
        val z2 = -localX * sinNode + z1 * cosNode

        return Vec3(x2, y1, z2)
    }

    fun ringPoint(
        radius: Float,
        angleRad: Float,
        tiltXRad: Float,
        tiltZRad: Float
    ): Vec3 {
        val x0 = cos(angleRad) * radius
        val z0 = sin(angleRad) * radius
        // Tilt around X
        val cosX = cos(tiltXRad)
        val sinX = sin(tiltXRad)
        val y1 = -z0 * sinX
        val z1 = z0 * cosX
        // Tilt around Z
        val cosZ = cos(tiltZRad)
        val sinZ = sin(tiltZRad)
        val x2 = x0 * cosZ - y1 * sinZ
        val y2 = x0 * sinZ + y1 * cosZ
        return Vec3(x2, y2, z1)
    }

    /**
     * Computes normalized audio reactivity level (0f..1f) from mic RMS (LISTENING),
     * multi-harmonic speech envelope (SPEAKING), or calm breathing (other states).
     */
    fun computeAudioLevel(
        coreState: NeuralCoreState,
        rmsDb: Float,
        timeSeconds: Float,
        reducedMotion: Boolean
    ): Float = when (coreState) {
        NeuralCoreState.LISTENING -> {
            // Support both normalized (0..1) and raw Android SpeechRecognizer rmsdB (-2..12)
            val normalized = if (rmsDb <= 1.2f) rmsDb else (rmsDb + 2f) / 12f
            val baseFloor = if (reducedMotion) 0.15f else (0.14f + 0.08f * sin(timeSeconds * 4.2f))
            normalized.coerceIn(0f, 1f).coerceAtLeast(baseFloor)
        }
        NeuralCoreState.SPEAKING -> {
            if (reducedMotion) 0.35f else computeTtsPulse(timeSeconds)
        }
        NeuralCoreState.PROCESSING -> {
            if (reducedMotion) 0.25f else (0.28f + 0.18f * abs(sin(timeSeconds * 5.2f)))
        }
        NeuralCoreState.ERROR -> {
            if (reducedMotion) 0.08f else (0.06f + 0.06f * abs(sin(timeSeconds * 2.1f)))
        }
        NeuralCoreState.IDLE -> {
            if (reducedMotion) 0.05f else (0.05f + 0.04f * (0.5f + 0.5f * sin(timeSeconds * 1.4f)))
        }
    }

    /**
     * Smooth syllable-like cadence envelope for TTS speaking pulsation.
     */
    fun computeTtsPulse(timeSeconds: Float): Float {
        val syllable = abs(sin(timeSeconds * 6.8f))
        val phrasing = 0.5f + 0.5f * sin(timeSeconds * 2.3f + 0.6f)
        val overtone = 0.5f + 0.5f * sin(timeSeconds * 11.4f)
        return (0.22f + syllable * 0.44f + phrasing * 0.20f + overtone * 0.14f).coerceIn(0.15f, 1f)
    }

    fun normalizeRms(rmsDb: Float): Float {
        val raw = if (rmsDb <= 1.2f) rmsDb else (rmsDb + 2f) / 12f
        return raw.coerceIn(0f, 1f)
    }

    /**
     * Distance sanity helper for finite geometry checks.
     */
    fun isFinitePoint(p: ProjectedPoint): Boolean =
        p.x.isFinite() && p.y.isFinite() && p.z.isFinite() && p.perspective.isFinite() &&
            !p.x.isNaN() && !p.y.isNaN() && !p.z.isNaN() && sqrt(p.perspective * p.perspective) > 0f
}
