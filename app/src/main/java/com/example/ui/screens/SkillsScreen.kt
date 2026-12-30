package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DeviceTelemetry
import com.example.model.SkillCategory
import com.example.model.SkillDefinition
import com.example.ui.theme.AbyssalCyan
import com.example.ui.theme.AmethystBright
import com.example.ui.theme.AmethystContainer
import com.example.ui.theme.AmethystGlow
import com.example.ui.theme.AmethystPrimary
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianVoid

private enum class SkillFilterTab(val label: String, val category: SkillCategory?) {
    ALL("Todas", null),
    DEVICE("Sistema", SkillCategory.DEVICE),
    GOOGLE("Google", SkillCategory.GOOGLE),
    PERSONA("Persona", SkillCategory.PERSONA)
}

@Composable
fun SkillsScreen(
    telemetry: DeviceTelemetry,
    skills: List<SkillDefinition>,
    onRefreshTelemetry: () -> Unit,
    onToggleTorch: () -> Unit,
    onExecuteSkill: (SkillDefinition) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableStateOf(SkillFilterTab.ALL) }

    LaunchedEffect(Unit) {
        onRefreshTelemetry()
    }

    val visibleCategories = if (selectedTab.category != null) {
        listOf(selectedTab.category!!)
    } else {
        SkillCategory.entries
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF1A0D2B),
                        0.28f to Color(0xFF0E0916),
                        1.0f to ObsidianVoid
                    )
                )
            )
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.Center),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "ARSENAL DE COMANDOS",
                            style = MaterialTheme.typography.labelSmall,
                            color = AbyssalCyan
                        )
                        Text(
                            text = stringResource(R.string.nav_skills),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(AbyssalCyan.copy(alpha = 0.14f))
                            .border(1.dp, AbyssalCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${skills.size} ativas",
                            style = MaterialTheme.typography.labelSmall,
                            color = AbyssalCyan
                        )
                    }
                }
            }

            // Telemetry Panel
            item {
                TelemetryCard(
                    telemetry = telemetry,
                    onToggleTorch = onToggleTorch
                )
            }

            // Filter Chips
            item {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(SkillFilterTab.entries) { tab ->
                        val isSelected = selectedTab == tab
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedTab = tab },
                            label = {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmethystContainer,
                                selectedLabelColor = AmethystGlow,
                                containerColor = ObsidianSurface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = ObsidianBorder,
                                selectedBorderColor = AmethystPrimary
                            ),
                            modifier = Modifier.testTag("skill_filter_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            visibleCategories.forEach { category ->
                val group = skills.filter { it.category == category }
                if (group.isNotEmpty()) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 14.dp, height = 2.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(AmethystPrimary)
                            )
                            Text(
                                text = category.label.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = AmethystBright
                            )
                        }
                    }
                    items(group, key = { it.id }) { skill ->
                        SkillCard(
                            skill = skill,
                            onExecute = { onExecuteSkill(skill) }
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun TelemetryCard(
    telemetry: DeviceTelemetry,
    onToggleTorch: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurface.copy(alpha = 0.94f),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(AbyssalCyan.copy(alpha = 0.45f), ObsidianBorder, AmethystPrimary.copy(alpha = 0.40f))
                ),
                shape = RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.skills_telemetry_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(EmeraldOnline)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryTile(
                    icon = if (telemetry.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                    label = stringResource(R.string.skills_battery_label),
                    value = if (telemetry.batteryPercent >= 0) "${telemetry.batteryPercent}%" else "--",
                    tint = if (telemetry.batteryPercent in 0..20) CrimsonBright else EmeraldOnline,
                    isActiveHighlight = false,
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    icon = Icons.Rounded.Schedule,
                    label = stringResource(R.string.skills_time_label),
                    value = telemetry.formattedTime,
                    tint = AbyssalCyan,
                    isActiveHighlight = false,
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    icon = if (telemetry.torchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                    label = if (telemetry.torchEnabled) "Lanterna • ON" else "Toque aqui",
                    value = stringResource(if (telemetry.torchEnabled) R.string.skills_torch_on else R.string.skills_torch_off),
                    tint = if (telemetry.torchEnabled) AmethystGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                    isActiveHighlight = telemetry.torchEnabled,
                    onClick = onToggleTorch,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("telemetry_torch_toggle")
                )
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
    isActiveHighlight: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val bgColor = if (isActiveHighlight) AmethystContainer.copy(alpha = 0.72f) else ObsidianSurfaceHigh
    val borderColor = if (isActiveHighlight) AmethystPrimary.copy(alpha = 0.7f) else ObsidianBorder

    val baseMod = modifier
        .clip(RoundedCornerShape(14.dp))
        .background(bgColor)
        .border(1.dp, borderColor, RoundedCornerShape(14.dp))
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(vertical = 11.dp, horizontal = 6.dp)

    Column(
        modifier = baseMod,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isActiveHighlight) AmethystGlow else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SkillCard(
    skill: SkillDefinition,
    onExecute: () -> Unit
) {
    val (icon, accentColor) = when (skill.id) {
        "torch_toggle" -> Icons.Rounded.FlashlightOn to AmethystBright
        "battery_status" -> Icons.Rounded.BatteryStd to EmeraldOnline
        "time_readout" -> Icons.Rounded.Schedule to AbyssalCyan
        "set_alarm" -> Icons.Rounded.Alarm to AmethystBright
        "set_timer" -> Icons.Rounded.Timer to AbyssalCyan
        "open_settings" -> Icons.Rounded.Settings to AmethystBright
        "google_assistant" -> Icons.Rounded.AutoAwesome to AbyssalCyan
        "web_search" -> Icons.Rounded.Public to AbyssalCyan
        "open_maps" -> Icons.Rounded.Map to EmeraldOnline
        "identity_intro" -> Icons.Rounded.DarkMode to AmethystGlow
        "dark_roast" -> Icons.Rounded.Bolt to CrimsonBright
        "evil_plan" -> Icons.Rounded.Psychology to AmethystBright
        else -> Icons.Rounded.Bolt to AmethystBright
    }

    Surface(
        color = ObsidianSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(AmethystPrimary.copy(alpha = 0.30f), ObsidianBorder)
                ),
                shape = RoundedCornerShape(18.dp)
            )
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onExecute)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.14f))
                    .border(1.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = skill.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = skill.code,
                        style = MaterialTheme.typography.labelSmall,
                        color = AbyssalCyan.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = skill.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "“${skill.exampleCommand}”",
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = AmethystBright.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onExecute,
                modifier = Modifier.testTag("skill_execute_${skill.id}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(AmethystContainer)
                        .border(1.dp, AmethystPrimary.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.action_execute),
                        tint = AmethystGlow,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
