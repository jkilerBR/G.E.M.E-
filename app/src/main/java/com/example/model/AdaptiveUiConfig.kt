package com.example.model

import androidx.compose.ui.graphics.Color
import org.json.JSONObject

/**
 * Curated high-contrast dark palettes that GEME can apply dynamically at runtime
 * with full reversibility and zero Dynamic Code Loading.
 */
enum class UiThemePreset(
    val label: String,
    val primary: Color,
    val primaryBright: Color,
    val primaryContainer: Color,
    val secondary: Color,
    val secondaryContainer: Color,
    val accent: Color,
    val accentContainer: Color,
    val backgroundTint: Color,
    val borderColor: Color
) {
    NEURAL_BLUE(
        label = "Azul Neural",
        primary = Color(0xFF2563EB),
        primaryBright = Color(0xFF60A5FA),
        primaryContainer = Color(0xFF102A5C),
        secondary = Color(0xFF8B5CF6),
        secondaryContainer = Color(0xFF1F1642),
        accent = Color(0xFF00E5FF),
        accentContainer = Color(0xFF062B3D),
        backgroundTint = Color(0xFF071530),
        borderColor = Color(0xFF1E3A5F)
    ),
    CYAN_MATRIX(
        label = "Ciano Orbital",
        primary = Color(0xFF0891B2),
        primaryBright = Color(0xFF22D3EE),
        primaryContainer = Color(0xFF083344),
        secondary = Color(0xFF38BDF8),
        secondaryContainer = Color(0xFF0C2D48),
        accent = Color(0xFF67E8F9),
        accentContainer = Color(0xFF052E3A),
        backgroundTint = Color(0xFF051A26),
        borderColor = Color(0xFF155E75)
    ),
    EMERALD_BIO(
        label = "Esmeralda Bio",
        primary = Color(0xFF059669),
        primaryBright = Color(0xFF34D399),
        primaryContainer = Color(0xFF064E3B),
        secondary = Color(0xFF14B8A6),
        secondaryContainer = Color(0xFF0A3835),
        accent = Color(0xFF5EEAD4),
        accentContainer = Color(0xFF042F2E),
        backgroundTint = Color(0xFF041F1A),
        borderColor = Color(0xFF145A4A)
    ),
    VIOLET_CORE(
        label = "Violeta Núcleo",
        primary = Color(0xFF7C3AED),
        primaryBright = Color(0xFFA78BFA),
        primaryContainer = Color(0xFF2E1065),
        secondary = Color(0xFFC084FC),
        secondaryContainer = Color(0xFF32135A),
        accent = Color(0xFF38BDF8),
        accentContainer = Color(0xFF172554),
        backgroundTint = Color(0xFF130B2E),
        borderColor = Color(0xFF4C1D95)
    ),
    AMBER_SOLAR(
        label = "Âmbar Solar",
        primary = Color(0xFFD97706),
        primaryBright = Color(0xFFFBBF24),
        primaryContainer = Color(0xFF451A03),
        secondary = Color(0xFFF59E0B),
        secondaryContainer = Color(0xFF3B1E08),
        accent = Color(0xFFFDE68A),
        accentContainer = Color(0xFF3A2408),
        backgroundTint = Color(0xFF1E1305),
        borderColor = Color(0xFF78350F)
    ),
    CRIMSON_EDGE(
        label = "Carmesim Foco",
        primary = Color(0xFFDC2626),
        primaryBright = Color(0xFFF87171),
        primaryContainer = Color(0xFF450A0A),
        secondary = Color(0xFFFB7185),
        secondaryContainer = Color(0xFF3D0C1D),
        accent = Color(0xFFFCA5A5),
        accentContainer = Color(0xFF3A1216),
        backgroundTint = Color(0xFF20070B),
        borderColor = Color(0xFF7F1D1D)
    )
}

enum class HoloScaleOption(val label: String, val multiplier: Float) {
    COMPACT("Compacto", 0.84f),
    STANDARD("Padrão", 1.00f),
    LARGE("Amplo", 1.12f)
}

enum class UiDensityOption(val label: String, val verticalSpacingDp: Int, val horizontalPaddingDp: Int) {
    SPACIOUS("Espaçoso", 14, 18),
    BALANCED("Equilibrado", 10, 16),
    COMPACT("Compacto", 6, 12)
}

/**
 * Runtime-modifiable, validated, and reversible UI configuration for GEME.
 * Persisted safely in DataStore as JSON; never modifies compiled code or security rules.
 */
data class AdaptiveUiConfig(
    val themePreset: UiThemePreset = UiThemePreset.NEURAL_BLUE,
    val holoScale: HoloScaleOption = HoloScaleOption.STANDARD,
    val density: UiDensityOption = UiDensityOption.BALANCED,
    val showOrbitalRings: Boolean = true,
    val showScanline: Boolean = true,
    val autoApplyUiAdjustments: Boolean = true,
    val lastAdjustedBy: String = "Padrão do sistema",
    val lastAdjustmentReason: String = "Configuração inicial",
    val lastAdjustedAtMs: Long = 0L
) {
    fun toJsonString(): String = JSONObject().apply {
        put("themePreset", themePreset.name)
        put("holoScale", holoScale.name)
        put("density", density.name)
        put("showOrbitalRings", showOrbitalRings)
        put("showScanline", showScanline)
        put("autoApplyUiAdjustments", autoApplyUiAdjustments)
        put("lastAdjustedBy", lastAdjustedBy.take(60))
        put("lastAdjustmentReason", lastAdjustmentReason.take(200))
        put("lastAdjustedAtMs", lastAdjustedAtMs)
    }.toString()

    fun summaryLine(): String = buildString {
        append(themePreset.label)
        append(" • Holograma ")
        append(holoScale.label.lowercase())
        append(" • ")
        append(density.label.lowercase())
    }

    companion object {
        fun fromJsonString(raw: String?): AdaptiveUiConfig? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val preset = UiThemePreset.entries.find { it.name == obj.optString("themePreset") }
                    ?: UiThemePreset.NEURAL_BLUE
                val scale = HoloScaleOption.entries.find { it.name == obj.optString("holoScale") }
                    ?: HoloScaleOption.STANDARD
                val density = UiDensityOption.entries.find { it.name == obj.optString("density") }
                    ?: UiDensityOption.BALANCED
                AdaptiveUiConfig(
                    themePreset = preset,
                    holoScale = scale,
                    density = density,
                    showOrbitalRings = obj.optBoolean("showOrbitalRings", true),
                    showScanline = obj.optBoolean("showScanline", true),
                    autoApplyUiAdjustments = obj.optBoolean("autoApplyUiAdjustments", true),
                    lastAdjustedBy = obj.optString("lastAdjustedBy", "Padrão do sistema").take(60),
                    lastAdjustmentReason = obj.optString("lastAdjustmentReason", "Configuração inicial").take(200),
                    lastAdjustedAtMs = obj.optLong("lastAdjustedAtMs", 0L).coerceAtLeast(0L)
                )
            }.getOrNull()
        }
    }
}

/** Parsed, validated UI self-adjustment directive emitted by GEME during chat. */
data class UiAdjustmentPatch(
    val themePreset: UiThemePreset? = null,
    val holoScale: HoloScaleOption? = null,
    val density: UiDensityOption? = null,
    val showOrbitalRings: Boolean? = null,
    val showScanline: Boolean? = null,
    val resetToDefault: Boolean = false,
    val reason: String = "Ajuste visual adaptativo sugerido pelo ASSISTENTE."
) {
    fun hasChanges(): Boolean =
        resetToDefault ||
            themePreset != null ||
            holoScale != null ||
            density != null ||
            showOrbitalRings != null ||
            showScanline != null

    fun applyTo(current: AdaptiveUiConfig, sourceLabel: String): AdaptiveUiConfig {
        if (resetToDefault) {
            return AdaptiveUiConfig(
                autoApplyUiAdjustments = current.autoApplyUiAdjustments,
                lastAdjustedBy = sourceLabel,
                lastAdjustmentReason = reason.take(200),
                lastAdjustedAtMs = System.currentTimeMillis()
            )
        }
        return current.copy(
            themePreset = themePreset ?: current.themePreset,
            holoScale = holoScale ?: current.holoScale,
            density = density ?: current.density,
            showOrbitalRings = showOrbitalRings ?: current.showOrbitalRings,
            showScanline = showScanline ?: current.showScanline,
            lastAdjustedBy = sourceLabel,
            lastAdjustmentReason = reason.take(200),
            lastAdjustedAtMs = System.currentTimeMillis()
        )
    }

    fun describeChanges(): String {
        if (resetToDefault) return "Restaurar aparência padrão"
        val parts = mutableListOf<String>()
        themePreset?.let { parts.add("tema ${it.label}") }
        holoScale?.let { parts.add("holograma ${it.label.lowercase()}") }
        density?.let { parts.add("densidade ${it.label.lowercase()}") }
        showOrbitalRings?.let { parts.add(if (it) "anéis ativados" else "anéis ocultos") }
        showScanline?.let { parts.add(if (it) "scanline ativada" else "scanline oculta") }
        return parts.joinToString(", ").ifBlank { "ajuste de interface" }
    }
}

enum class MaintenanceActionType {
    DIAGNOSTIC,
    CLEAN_CACHE,
    CHECK_UPDATES
}

enum class HealthCheckSeverity {
    OK,
    WARNING,
    ISSUE
}

data class HealthCheckItem(
    val id: String,
    val title: String,
    val detail: String,
    val statusLabel: String,
    val severity: HealthCheckSeverity
)

data class MaintenanceReport(
    val checks: List<HealthCheckItem>,
    val cacheBytesBefore: Long,
    val cacheBytesFreed: Long,
    val repairedItemsCount: Int,
    val executedAtMs: Long,
    val summary: String
) {
    val overallHealthy: Boolean get() = checks.none { it.severity == HealthCheckSeverity.ISSUE }
    val warningCount: Int get() = checks.count { it.severity == HealthCheckSeverity.WARNING }
    val issueCount: Int get() = checks.count { it.severity == HealthCheckSeverity.ISSUE }
}
