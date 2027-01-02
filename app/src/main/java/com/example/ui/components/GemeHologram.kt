package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AssistantStatus
import com.example.model.HologramReaction
import com.example.voice.ActiveListeningState

/**
 * Refined 3D holographic core wrapper for GEME preserving the existing API surface
 * across the Núcleo screen and floating overlay call sites.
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
    activeListeningState: ActiveListeningState = ActiveListeningState.DISABLED,
    qualityOverride: NeuralCoreQuality? = null
) {
    NeuralCore3D(
        status = status,
        rmsDb = rmsDb,
        reducedMotion = reducedMotion,
        onClick = onClick,
        modifier = modifier,
        stageHeight = stageHeight,
        reaction = reaction,
        showOrbitalRings = showOrbitalRings,
        showScanline = showScanline,
        isOffline = isOffline,
        activeListeningState = activeListeningState,
        qualityOverride = qualityOverride
    )
}
