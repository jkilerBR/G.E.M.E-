package com.example.model

import androidx.compose.ui.graphics.Color

/**
 * Expressive human-like reaction states for the full-body GEME hologram.
 * Each reaction defines both an articulated body/face animation and a distinct hologram color theme.
 */
enum class HologramReaction(
    val label: String,
    val statusCaption: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val accentHex: Long
) {
    NEUTRAL(
        label = "Neutro",
        statusCaption = "Postura serena e atenta",
        primaryHex = 0xFF3B82F6,   // Electric Blue
        secondaryHex = 0xFF22D3EE, // Holo Cyan
        accentHex = 0xFF818CF8     // Soft Indigo
    ),
    HAPPY(
        label = "Alegre",
        statusCaption = "Expressão acolhedora e positiva",
        primaryHex = 0xFF10B981,   // Emerald Mint
        secondaryHex = 0xFF34D399, // Bright Mint
        accentHex = 0xFF22D3EE     // Cyan Spark
    ),
    LAUGHING(
        label = "Risada",
        statusCaption = "Rindo de forma animada",
        primaryHex = 0xFFF59E0B,   // Solar Gold
        secondaryHex = 0xFFFDE047, // Bright Yellow
        accentHex = 0xFFFB923C     // Warm Amber
    ),
    ANGRY(
        label = "Raiva",
        statusCaption = "Energia tensa e postura firme",
        primaryHex = 0xFFEF4444,   // Crimson Red
        secondaryHex = 0xFFFF6B6B, // Bright Coral
        accentHex = 0xFFF97316     // Blaze Orange
    ),
    SURPRISED(
        label = "Surpresa",
        statusCaption = "Reação intensa de espanto",
        primaryHex = 0xFFFACC15,   // Electric Yellow
        secondaryHex = 0xFF38BDF8, // Flash Sky
        accentHex = 0xFFFB7185     // Pulse Rose
    ),
    CONFUSED(
        label = "Confusão",
        statusCaption = "Analisando algo inesperado",
        primaryHex = 0xFFA855F7,   // Spectral Violet
        secondaryHex = 0xFFE879F9, // Bright Orchid
        accentHex = 0xFF60A5FA     // Cool Blue
    ),
    WAVE(
        label = "Acenar",
        statusCaption = "Saudando o usuário",
        primaryHex = 0xFF06B6D4,   // Vivid Cyan
        secondaryHex = 0xFF67E8F9, // Ice Cyan
        accentHex = 0xFF60A5FA     // Sky Blue
    ),
    WALKING(
        label = "Caminhar",
        statusCaption = "Ciclo de marcha articulada",
        primaryHex = 0xFF14B8A6,   // Teal Pulse
        secondaryHex = 0xFF2DD4BF, // Bright Teal
        accentHex = 0xFF38BDF8     // Sky Glow
    ),
    THINKING(
        label = "Pensar",
        statusCaption = "Processando raciocínio profundo",
        primaryHex = 0xFF7C3AED,   // Deep Violet
        secondaryHex = 0xFF22D3EE, // Cyan Synapse
        accentHex = 0xFFC084FC     // Lavender Glow
    ),
    EMPATHY(
        label = "Empatia",
        statusCaption = "Atenção calorosa e cuidadosa",
        primaryHex = 0xFFEC4899,   // Holo Pink
        secondaryHex = 0xFFF472B6, // Soft Rose
        accentHex = 0xFFA78BFA     // Violet Mist
    );

    val primaryColor: Color get() = Color(primaryHex)
    val secondaryColor: Color get() = Color(secondaryHex)
    val accentColor: Color get() = Color(accentHex)
}

/**
 * Lightweight, deterministic emotion/reaction detection from user input and AI response.
 */
fun detectHologramReaction(userText: String, aiText: String = ""): HologramReaction {
    val combined = "${userText.lowercase()} ${aiText.lowercase()}"
    val user = userText.lowercase()

    fun hasAny(source: String, vararg terms: String): Boolean = terms.any { source.contains(it) }

    return when {
        hasAny(user, "caminh", "anda", "marcha", "passei", "corre", "correr") -> HologramReaction.WALKING
        hasAny(user, "acen", "tchau", "oi", "olá", "ola ", "bom dia", "boa tarde", "boa noite", "sauda") ->
            HologramReaction.WAVE
        hasAny(combined, "haha", "hehe", "kkkk", "rsrs", "engraçad", "piada", "rindo", "risada", "rir") ->
            HologramReaction.LAUGHING
        hasAny(combined, "raiva", "furios", "irritad", "ódio", "odio", "brav", "inaceit", "absurd", "odeio") ->
            HologramReaction.ANGRY
        hasAny(combined, "uau", "caramba", "surpres", "nossa", "chocad", "inacredit", "sério?", "serio?", "incrível!") ->
            HologramReaction.SURPRISED
        hasAny(combined, "confus", "não entendi", "nao entendi", "como assim", "dúvida", "duvida", "estranho", "hã?") ->
            HologramReaction.CONFUSED
        hasAny(combined, "obrigad", "agradeç", "amo você", "gosto de você", "gentil", "carinho", "abraço", "sentimento", "triste", "sinto muito", "empatia") ->
            HologramReaction.EMPATHY
        hasAny(combined, "parabéns", "parabens", "ótima", "excelente", "feliz", "alegre", "conseguimos", "legal", "maravilh", "perfeito") ->
            HologramReaction.HAPPY
        hasAny(user, "pensa", "analis", "planej", "estratégia", "estrategia", "arquitet", "calcul", "por que", "como funciona") ->
            HologramReaction.THINKING
        else -> HologramReaction.NEUTRAL
    }
}
