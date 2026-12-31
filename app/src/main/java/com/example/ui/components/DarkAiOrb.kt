package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AssistantStatus

/**
 * Compact wrapper delegating to GemeHologram so overlays and existing call sites
 * automatically render the G.E.M.E. 2.0 holographic entity.
 */
@Composable
fun DarkAiOrb(
    status: AssistantStatus,
    rmsDb: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 184.dp,
    reducedMotion: Boolean = false,
    reaction: com.example.model.HologramReaction = com.example.model.HologramReaction.NEUTRAL
) {
    GemeHologram(
        status = status,
        rmsDb = rmsDb,
        reducedMotion = reducedMotion,
        onClick = onClick,
        modifier = modifier,
        stageHeight = orbSize + 36.dp,
        reaction = reaction
    )
}
