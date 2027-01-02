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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AdaptiveUiConfig
import com.example.model.HealthCheckItem
import com.example.model.HealthCheckSeverity
import com.example.model.HoloScaleOption
import com.example.model.MaintenanceReport
import com.example.model.UiAdjustmentPatch
import com.example.model.UiDensityOption
import com.example.model.UiThemePreset
import com.example.skills.SystemMaintenanceEngine
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder

@Composable
fun MaintenanceSection(
    uiConfig: AdaptiveUiConfig,
    canRollbackUi: Boolean,
    pendingUiAdjustment: UiAdjustmentPatch?,
    maintenanceReport: MaintenanceReport?,
    isRunningMaintenance: Boolean,
    maintenanceFeedback: String?,
    onSelectTheme: (UiThemePreset) -> Unit,
    onSelectHoloScale: (HoloScaleOption) -> Unit,
    onSelectDensity: (UiDensityOption) -> Unit,
    onToggleOrbitalRings: (Boolean) -> Unit,
    onToggleScanline: (Boolean) -> Unit,
    onToggleAutoApplyUi: (Boolean) -> Unit,
    onApplyPendingUi: () -> Unit,
    onDismissPendingUi: () -> Unit,
    onRollbackUi: () -> Unit,
    onResetUiDefault: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onRunAutoMaintenance: () -> Unit,
    onCleanCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        if (maintenanceReport == null) {
            onRunDiagnostics()
        }
    }

    val accent = MaterialTheme.colorScheme.tertiary
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Pending AI visual adjustment approval card
        if (pendingUiAdjustment != null) {
            item {
                Surface(
                    color = primaryContainer.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
                            Text(
                                text = "Proposta Visual do ASSISTENTE",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${pendingUiAdjustment.describeChanges()} — ${pendingUiAdjustment.reason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismissPendingUi,
                                modifier = Modifier.weight(1f).testTag("dismiss_pending_ui_button")
                            ) {
                                Text("Descartar", maxLines = 1)
                            }
                            Button(
                                onClick = onApplyPendingUi,
                                colors = ButtonDefaults.buttonColors(containerColor = primary),
                                modifier = Modifier.weight(1f).testTag("apply_pending_ui_button")
                            ) {
                                Text("Aplicar", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Dynamic Self-Adjusting UI Card
        item {
            Surface(
                color = DeepSpaceSurface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        Brush.linearGradient(listOf(accent.copy(alpha = 0.45f), HoloBorder, primary.copy(alpha = 0.45f))),
                        RoundedCornerShape(20.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Interface Adaptativa",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Último ajuste: ${uiConfig.lastAdjustedBy}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Auto-apply switch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(DeepSpaceSurfaceHigh)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Permitir auto-ajustes pelo ASSISTENTE",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (uiConfig.autoApplyUiAdjustments) {
                                    "A IA pode adaptar tema, escala e efeitos automaticamente."
                                } else {
                                    "Alterações visuais sugeridas exigem sua aprovação."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = uiConfig.autoApplyUiAdjustments,
                            onCheckedChange = onToggleAutoApplyUi,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = accent,
                                checkedThumbColor = Color.Black,
                                uncheckedTrackColor = DeepSpaceSurface,
                                uncheckedBorderColor = HoloBorder
                            ),
                            modifier = Modifier.testTag("auto_adjust_ui_switch")
                        )
                    }

                    // Theme Swatch Presets
                    Text(
                        text = "Paleta ativa",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(UiThemePreset.entries) { preset ->
                            val selected = uiConfig.themePreset == preset
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) preset.primaryContainer else DeepSpaceSurfaceHigh)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) preset.accent else HoloBorder,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelectTheme(preset) }
                                    .padding(horizontal = 11.dp, vertical = 10.dp)
                                    .testTag("ui_theme_${preset.name.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(preset.accent)
                                )
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Hologram Scale
                    Text(
                        text = "Escala do holograma",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        HoloScaleOption.entries.forEachIndexed { idx, opt ->
                            val selected = uiConfig.holoScale == opt
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(idx, HoloScaleOption.entries.size),
                                selected = selected,
                                onClick = { onSelectHoloScale(opt) },
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = primaryContainer,
                                    activeContentColor = accent,
                                    inactiveContainerColor = DeepSpaceSurfaceHigh,
                                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    activeBorderColor = accent.copy(alpha = 0.65f),
                                    inactiveBorderColor = HoloBorder
                                ),
                                modifier = Modifier.testTag("ui_scale_${opt.name.lowercase()}")
                            ) {
                                Text(opt.label, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    // Layout Density
                    Text(
                        text = "Densidade da interface",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        UiDensityOption.entries.forEachIndexed { idx, opt ->
                            val selected = uiConfig.density == opt
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(idx, UiDensityOption.entries.size),
                                selected = selected,
                                onClick = { onSelectDensity(opt) },
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = primaryContainer,
                                    activeContentColor = accent,
                                    inactiveContainerColor = DeepSpaceSurfaceHigh,
                                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    activeBorderColor = accent.copy(alpha = 0.65f),
                                    inactiveBorderColor = HoloBorder
                                ),
                                modifier = Modifier.testTag("ui_density_${opt.name.lowercase()}")
                            ) {
                                Text(opt.label, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    // Visual effect toggles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TogglePill(
                            label = "Anéis orbitais",
                            checked = uiConfig.showOrbitalRings,
                            onToggle = onToggleOrbitalRings,
                            modifier = Modifier.weight(1f).testTag("toggle_orbital_rings")
                        )
                        TogglePill(
                            label = "Scanline",
                            checked = uiConfig.showScanline,
                            onToggle = onToggleScanline,
                            modifier = Modifier.weight(1f).testTag("toggle_scanline")
                        )
                    }

                    // Rollback & Reset Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRollbackUi,
                            enabled = canRollbackUi,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("rollback_ui_button")
                        ) {
                            Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reverter", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onResetUiDefault,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("reset_ui_button")
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Padrão", maxLines = 1)
                        }
                    }
                }
            }
        }

        // System Health & Safe Auto-Maintenance Card
        item {
            val report = maintenanceReport
            val statusColor = when {
                report == null -> accent
                report.overallHealthy && report.warningCount == 0 -> EmeraldOnline
                report.overallHealthy -> AmberWarning
                else -> ErrorCoral
            }

            Surface(
                color = DeepSpaceSurface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Saúde & Auto-Manutenção",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(statusColor.copy(alpha = 0.14f))
                                .border(1.dp, statusColor.copy(alpha = 0.40f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = when {
                                    isRunningMaintenance -> "VERIFICANDO"
                                    report == null -> "AGUARDANDO"
                                    report.overallHealthy && report.warningCount == 0 -> "ÍNTEGRO"
                                    report.overallHealthy -> "ATENÇÃO"
                                    else -> "FALHA"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor
                            )
                        }
                    }

                    if (!maintenanceFeedback.isNullOrBlank()) {
                        Text(
                            text = maintenanceFeedback,
                            style = MaterialTheme.typography.bodySmall,
                            color = accent
                        )
                    }

                    Button(
                        onClick = onRunAutoMaintenance,
                        enabled = !isRunningMaintenance,
                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_auto_maintenance_button")
                    ) {
                        if (isRunningMaintenance) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Executar auto-manutenção segura", maxLines = 1)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRunDiagnostics,
                            enabled = !isRunningMaintenance,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("run_diagnostics_button")
                        ) {
                            Text("Diagnóstico", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onCleanCache,
                            enabled = !isRunningMaintenance,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("clean_cache_button")
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Limpar cache", maxLines = 1)
                        }
                    }

                    report?.checks?.forEach { check ->
                        HealthCheckRow(check)
                    }

                    if (report != null && report.cacheBytesFreed > 0L) {
                        Text(
                            text = "Última limpeza liberou ${SystemMaintenanceEngine.formatBytes(report.cacheBytesFreed)}.",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOnline
                        )
                    }
                }
            }
        }

        // Honest Android / Play Policy Transparency Footer
        item {
            Text(
                text = "Transparência: o ASSISTENTE pode ajustar dinamicamente sua interface (cores, escala, densidade e efeitos), validar configurações, limpar cache temporário e verificar atualizações no GitHub com reversão. Por segurança do Android e política da Play Store, ele não recompila nem baixa código executável (APK/DEX) em segundo plano.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun TogglePill(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.tertiary
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else DeepSpaceSurfaceHigh)
            .border(1.dp, if (checked) accent.copy(alpha = 0.55f) else HoloBorder, RoundedCornerShape(12.dp))
            .clickable { onToggle(!checked) }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (checked) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (checked) accent else HoloBorder)
        )
    }
}

@Composable
private fun HealthCheckRow(item: HealthCheckItem) {
    val (icon, tint) = when (item.severity) {
        HealthCheckSeverity.OK -> Icons.Rounded.CheckCircle to EmeraldOnline
        HealthCheckSeverity.WARNING -> Icons.Rounded.WarningAmber to AmberWarning
        HealthCheckSeverity.ISSUE -> Icons.Rounded.ErrorOutline to ErrorCoral
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DeepSpaceSurfaceHigh)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = item.statusLabel,
            style = MaterialTheme.typography.labelSmall,
            color = tint
        )
    }
}
