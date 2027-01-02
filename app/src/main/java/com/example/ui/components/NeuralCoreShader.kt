package com.example.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Procedural AGSL shader for API 33+ delivering a volumetric 3D holographic plasma sphere
 * with Fresnel rim scatter, rotating internal energy filaments, and audio-driven pulse.
 */
private const val NEURAL_CORE_AGSL_SOURCE = """
uniform float2 uCenter;
uniform float uRadius;
uniform float uTime;
uniform float uEnergy;
uniform float uAudio;
uniform float2 uTilt;
uniform half4 uPrimary;
uniform half4 uSecondary;
uniform half4 uAccent;
uniform half4 uCoreCenter;

float field(float3 p, float t) {
    float a = sin(p.x * 3.1 + t * 0.9) * cos(p.y * 2.8 - t * 0.7);
    float b = sin(p.z * 3.6 + t * 1.15) * cos(p.x * 2.4 + p.y * 2.1 + t * 0.55);
    float c = sin((p.x - p.z) * 4.4 - t * 1.35) * 0.45;
    return (a + b + c) * 0.36;
}

half4 main(float2 fragCoord) {
    float2 uv = (fragCoord - uCenter) / max(uRadius, 1.0);
    float r2 = dot(uv, uv);
    if (r2 > 1.0) {
        return half4(0.0);
    }

    float z = sqrt(max(1.0 - r2, 0.0));
    float3 n = float3(uv.x, uv.y, z);

    // Subtle 3D tilt rotation from touch drag & ambient motion
    float cy = cos(uTilt.x);
    float sy = sin(uTilt.x);
    float cx = cos(uTilt.y);
    float sx = sin(uTilt.y);

    float3 p = float3(n.x * cy + n.z * sy, n.y, -n.x * sy + n.z * cy);
    p = float3(p.x, p.y * cx - p.z * sx, p.y * sx + p.z * cx);

    // Layered procedural plasma swirl
    float swirl = field(p * (1.25 + uAudio * 0.25), uTime);
    float detail = field(p * 2.75 + float3(swirl * 1.4), -uTime * 1.25);
    float filaments = smoothstep(0.06, 0.58, abs(swirl + detail * 0.6));

    // Volumetric center nucleus & radial falloff
    float r = sqrt(r2);
    float innerCore = exp(-r2 * (5.8 - uAudio * 2.1));
    float fresnel = pow(max(1.0 - z, 0.0), 2.35);

    // Specular reflection top-left
    float3 lightDir = normalize(float3(-0.48, -0.58, 0.66));
    float spec = pow(max(dot(n, lightDir), 0.0), 18.0) * 0.36;

    // Compose colors cleanly (moderate glow, crisp obsidian-sapphire depth)
    half3 baseCol = mix(uCoreCenter.rgb, uPrimary.rgb * 0.42, half(smoothstep(0.15, 0.92, r)));
    half3 plasmaCol = mix(uSecondary.rgb, uAccent.rgb, half(0.5 + 0.5 * sin(uTime * 0.8 + p.y * 2.5)));
    half3 col = baseCol;
    col += plasmaCol * half(filaments * (0.34 + uEnergy * 0.44 + uAudio * 0.28));
    col += mix(uPrimary.rgb, half3(0.95, 0.99, 1.0), half(0.68)) * half(innerCore * (0.62 + uAudio * 0.42));
    col += mix(uPrimary.rgb, uSecondary.rgb, half(0.35)) * half(fresnel * (0.58 + uEnergy * 0.35));
    col += half3(1.0) * half(spec);

    // Soft anti-aliased edge
    float alpha = smoothstep(1.0, 0.94, r);
    return half4(col * half(alpha), half(alpha));
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class NeuralCoreRuntimeShaderHolder {
    val shader: RuntimeShader = RuntimeShader(NEURAL_CORE_AGSL_SOURCE)
    val brush: ShaderBrush = ShaderBrush(shader)
}

/**
 * Safely instantiates and caches the AGSL shader on API 33+.
 * Returns null on API < 33, ECO tier, or headless JVM/Robolectric environments.
 */
@Composable
fun rememberNeuralCoreShaderController(
    enabled: Boolean
): NeuralCoreShaderController? {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return null
    }
    return remember {
        runCatching {
            NeuralCoreShaderController(NeuralCoreRuntimeShaderHolder())
        }.getOrNull()
    }
}

class NeuralCoreShaderController internal constructor(
    private val holder: Any
) {
    fun updateAndGetBrush(
        center: Offset,
        radius: Float,
        timeSeconds: Float,
        energy: Float,
        audio: Float,
        tiltX: Float,
        tiltY: Float,
        palette: NeuralCorePalette
    ): Brush? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return runCatching {
            val typed = holder as NeuralCoreRuntimeShaderHolder
            val s = typed.shader
            s.setFloatUniform("uCenter", center.x, center.y)
            s.setFloatUniform("uRadius", radius.coerceAtLeast(1f))
            s.setFloatUniform("uTime", timeSeconds)
            s.setFloatUniform("uEnergy", energy.coerceIn(0f, 1.5f))
            s.setFloatUniform("uAudio", audio.coerceIn(0f, 1.2f))
            s.setFloatUniform("uTilt", tiltX, tiltY)
            s.setColorUniform("uPrimary", android.graphics.Color.valueOf(
                palette.primary.red, palette.primary.green, palette.primary.blue, 1f
            ))
            s.setColorUniform("uSecondary", android.graphics.Color.valueOf(
                palette.secondary.red, palette.secondary.green, palette.secondary.blue, 1f
            ))
            s.setColorUniform("uAccent", android.graphics.Color.valueOf(
                palette.accent.red, palette.accent.green, palette.accent.blue, 1f
            ))
            s.setColorUniform("uCoreCenter", android.graphics.Color.valueOf(
                palette.coreCenter.red, palette.coreCenter.green, palette.coreCenter.blue, 1f
            ))
            typed.brush
        }.getOrNull()
    }
}

/**
 * Draws the central 3D volumetric holographic sphere using AGSL when available,
 * seamlessly falling back to layered procedural Canvas gradients and plasma arcs.
 */
fun DrawScope.drawNeuralCoreSphere(
    center: Offset,
    coreRadius: Float,
    timeSeconds: Float,
    energy: Float,
    audio: Float,
    tiltXRad: Float,
    tiltYRad: Float,
    palette: NeuralCorePalette,
    quality: NeuralCoreQuality,
    shaderController: NeuralCoreShaderController?,
    showScanline: Boolean,
    reducedMotion: Boolean
) {
    val shaderBrush = shaderController?.updateAndGetBrush(
        center = center,
        radius = coreRadius,
        timeSeconds = timeSeconds,
        energy = energy,
        audio = audio,
        tiltX = tiltXRad,
        tiltY = tiltYRad,
        palette = palette
    )

    if (shaderBrush != null) {
        drawCircle(
            brush = shaderBrush,
            radius = coreRadius,
            center = center
        )
    } else {
        // High-craft procedural 3D glass sphere fallback (API 24–32, ECO, Robolectric)
        val lightOffset = Offset(
            x = -coreRadius * (0.24f + sin(tiltXRad) * 0.14f),
            y = -coreRadius * (0.28f + sin(tiltYRad) * 0.14f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to lerp(palette.coreCenter, palette.primary, 0.42f + audio * 0.18f),
                    0.46f to palette.coreCenter,
                    0.82f to lerp(palette.coreEdge, palette.secondary, 0.16f),
                    1.0f to palette.coreEdge
                ),
                center = center + lightOffset,
                radius = coreRadius * 1.25f
            ),
            radius = coreRadius,
            center = center
        )

        // Internal swirling harmonic plasma pockets
        val swirlCount = if (quality == NeuralCoreQuality.ECO) 2 else 3
        for (i in 0 until swirlCount) {
            val angle = timeSeconds * (0.85f + i * 0.4f) + i * (2f * PI.toFloat() / swirlCount)
            val pocketOffset = Offset(
                cos(angle) * coreRadius * 0.34f,
                sin(angle * 1.2f) * coreRadius * 0.28f
            )
            val pocketColor = if (i % 2 == 0) palette.secondary else palette.accent
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        pocketColor.copy(alpha = (0.18f + energy * 0.16f + audio * 0.12f).coerceAtMost(0.45f)),
                        Color.Transparent
                    ),
                    center = center + pocketOffset,
                    radius = coreRadius * 0.56f
                ),
                radius = coreRadius * 0.56f,
                center = center + pocketOffset
            )
        }
    }

    // Subtle 3D latitude/longitude hologram mesh inside the sphere
    if (quality.drawLatitudeGrid) {
        val gridAlpha = (0.11f + energy * 0.10f).coerceAtMost(0.24f)
        val meridians = if (quality == NeuralCoreQuality.HIGH) 3 else 2
        val strokePx = 0.85.dp.toPx()
        for (m in 0 until meridians) {
            val phase = timeSeconds * 0.52f + m * (PI.toFloat() / meridians)
            val widthFactor = absCos(phase).coerceAtLeast(0.12f)
            drawOval(
                color = palette.primary.copy(alpha = gridAlpha * (0.55f + 0.45f * widthFactor)),
                topLeft = Offset(center.x - coreRadius * widthFactor, center.y - coreRadius * 0.96f),
                size = androidx.compose.ui.geometry.Size(coreRadius * 2f * widthFactor, coreRadius * 1.92f),
                style = Stroke(width = strokePx)
            )
        }
        // Subtle tilted equatorial arc inside sphere
        val eqRy = coreRadius * (0.28f + 0.12f * sin(tiltYRad)).coerceIn(0.14f, 0.46f)
        drawOval(
            color = palette.secondary.copy(alpha = gridAlpha * 0.85f),
            topLeft = Offset(center.x - coreRadius * 0.95f, center.y - eqRy),
            size = androidx.compose.ui.geometry.Size(coreRadius * 1.90f, eqRy * 2f),
            style = Stroke(width = strokePx)
        )
    }

    // Luminous inner iris / neural nucleus
    val nucleusRadius = coreRadius * (0.24f + audio * 0.24f + energy * 0.08f)
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.90f),
                0.30f to palette.primary.copy(alpha = 0.72f),
                0.68f to palette.secondary.copy(alpha = 0.20f),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = nucleusRadius * 2.15f
        ),
        radius = nucleusRadius * 2.15f,
        center = center
    )

    // Crisp Fresnel rim bezel
    drawCircle(
        brush = Brush.sweepGradient(
            colors = listOf(
                palette.primary.copy(alpha = 0.62f),
                Color.White.copy(alpha = 0.18f),
                palette.secondary.copy(alpha = 0.42f),
                palette.accent.copy(alpha = 0.28f),
                palette.primary.copy(alpha = 0.62f)
            ),
            center = center
        ),
        radius = coreRadius,
        center = center,
        style = Stroke(width = 1.4.dp.toPx())
    )

    // Delicate top glass specular crescent reflection
    val specR = coreRadius * 0.80f
    drawArc(
        color = Color.White.copy(alpha = 0.22f),
        startAngle = 210f,
        sweepAngle = 72f,
        useCenter = false,
        topLeft = Offset(center.x - specR, center.y - specR),
        size = androidx.compose.ui.geometry.Size(specR * 2f, specR * 2f),
        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
    )

    // Optional soft holographic scanline inside glass lens
    if (showScanline && !reducedMotion && quality != NeuralCoreQuality.ECO) {
        val scanY = center.y + sin(timeSeconds * 1.9f) * (coreRadius * 0.58f)
        val dy = scanY - center.y
        val chordHalf = sqrt((coreRadius * coreRadius - dy * dy).coerceAtLeast(0f)) * 0.88f
        if (chordHalf > 4f) {
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, palette.primary.copy(alpha = 0.34f), Color.Transparent),
                    startX = center.x - chordHalf,
                    endX = center.x + chordHalf
                ),
                start = Offset(center.x - chordHalf, scanY),
                end = Offset(center.x + chordHalf, scanY),
                strokeWidth = 1.dp.toPx()
            )
        }
    }
}

private fun absCos(x: Float): Float {
    val v = cos(x)
    return if (v < 0f) -v else v
}
