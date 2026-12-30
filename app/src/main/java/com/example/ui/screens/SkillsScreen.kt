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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DeviceTelemetry
import com.example.model.SkillCategory
import com.example.model.SkillDefinition
import com.example.ui.theme.AbyssalCyan
import com.example.ui.theme.AmethystBright
import com.example.ui.theme.AmethystContainer
import com.example.ui.theme.AmethystPrimary
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianVoid

@Composable
fun SkillsScreen(
    telemetry: DeviceTelemetry,
    skills: List<SkillDefinition>,
    onRefreshTelemetry: () -> Unit,
    onToggleTorch: () -> Unit,
    onExecuteSkill: (SkillDefinition) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        onRefreshTelemetry()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.Center),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(bottom = 2.dp)) {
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
            }

            item {
                TelemetryCard(
                    telemetry = telemetry,
                    onToggleTorch = onToggleTorch
                )
            }

            SkillCategory.entries.forEach { category ->
                val group = skills.filter { it.category == category }
                if (group.isNotEmpty()) {
                    item {
                        Text(
                            text = category.label.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = AmethystBright,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(group, key = { it.id }) { skill ->
                        SkillCard(
                            skill = skill,
                            onExecute = { onExecuteSkill(skill) }
                        )
                    }
                }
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
        color = ObsidianSurface,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(AbyssalCyan.copy(alpha = 0.5f), AmethystPrimary.copy(alpha = 0.4f))
                ),
                shape = RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.skills_telemetry_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TelemetryTile(
                    icon = if (telemetry.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                    label = stringResource(R.string.skills_battery_label),
                    value = if (telemetry.batteryPercent >= 0) "${telemetry.batteryPercent}%" else "--",
                    tint = if (telemetry.batteryPercent in 0..20) CrimsonBright else EmeraldOnline,
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    icon = Icons.Rounded.Schedule,
                    label = stringResource(R.string.skills_time_label),
                    value = telemetry.formattedTime,
                    tint = AbyssalCyan,
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    icon = if (telemetry.torchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                    label = stringResource(R.string.skills_torch_label),
                    value = stringResource(if (telemetry.torchEnabled) R.string.skills_torch_on else R.string.skills_torch_off),
                    tint = if (telemetry.torchEnabled) AmethystBright else MaterialTheme.colorScheme.onSurfaceVariant,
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
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val baseMod = modifier
        .clip(RoundedCornerShape(14.dp))
        .background(ObsidianSurfaceHigh)
        .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(vertical = 12.dp, horizontal = 8.dp)

    Column(
        modifier = baseMod,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SkillCard(
    skill: SkillDefinition,
    onExecute: () -> Unit
) {
    val icon = when (skill.id) {
        "torch_toggle" -> Icons.Rounded.FlashlightOn
        "battery_status" -> Icons.Rounded.BatteryStd
        "time_readout" -> Icons.Rounded.Schedule
        "set_alarm" -> Icons.Rounded.Alarm
        "set_timer" -> Icons.Rounded.Timer
        "open_settings" -> Icons.Rounded.Settings
        "google_assistant" -> Icons.Rounded.AutoAwesome
        "web_search" -> Icons.Rounded.Public
        "open_maps" -> Icons.Rounded.Map
        "identity_intro" -> Icons.Rounded.DarkMode
        "dark_roast" -> Icons.Rounded.Bolt
        "evil_plan" -> Icons.Rounded.Psychology
        else -> Icons.Rounded.Bolt
    }

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AmethystContainer)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AmethystBright,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = skill.code,
                    style = MaterialTheme.typography.labelSmall,
                    color = AbyssalCyan
                )
                Text(
                    text = skill.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = skill.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "“${skill.exampleCommand}”",
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = AmethystBright.copy(alpha = 0.85f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(
                onClick = onExecute,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = AmethystContainer,
                    contentColor = AmethystBright
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.testTag("skill_execute_${skill.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.action_execute),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
