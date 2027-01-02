package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.cognitive.OfflineIntelligenceEngine
import com.example.model.AdaptivePersonalityProfile
import com.example.model.AutonomyLevel
import com.example.model.ConnectivitySnapshot
import com.example.model.ConnectivityStatus
import com.example.model.DeviceResourceProfile
import com.example.model.LocalModelCompatibility
import com.example.model.LocalModelItem
import com.example.model.PreferredOperationMode
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.DeepSpaceSurfaceHighest
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.TextMuted
import kotlin.math.roundToInt

@Composable
fun HybridModeControlCard(
    connectivity: ConnectivitySnapshot,
    profile: AdaptivePersonalityProfile,
    onSelectOperationMode: (PreferredOperationMode) -> Unit,
    onSelectAutonomy: (AutonomyLevel) -> Unit,
    showAutonomy: Boolean = true
) {
    val isOnline = connectivity.status == ConnectivityStatus.ONLINE
    val statusColor = when (connectivity.status) {
        ConnectivityStatus.ONLINE -> EmeraldOnline
        ConnectivityStatus.LIMITED, ConnectivityStatus.RECONNECTING -> AmberWarning
        ConnectivityStatus.OFFLINE -> ErrorCoral
    }

    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, statusColor.copy(alpha = 0.40f), RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    Icon(
                        imageVector = if (isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Inteligência Híbrida (HIE)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusColor.copy(alpha = 0.14f))
                        .border(1.dp, statusColor.copy(alpha = 0.42f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = connectivity.status.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                }
            }

            if (connectivity.pendingSyncCount > 0) {
                Text(
                    text = "${connectivity.pendingSyncCount} registro(s) aguardando reconexão para sincronização autorizada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberWarning
                )
            }

            Text(
                text = "Modo de operação preferido",
                style = MaterialTheme.typography.labelMedium,
                color = HoloCyan
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                PreferredOperationMode.entries.forEachIndexed { idx, mode ->
                    val isSel = profile.preferredMode == mode
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(idx, PreferredOperationMode.entries.size),
                        selected = isSel,
                        onClick = { onSelectOperationMode(mode) },
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = ElectricBlueContainer,
                            activeContentColor = HoloCyan,
                            inactiveContainerColor = DeepSpaceSurfaceHigh,
                            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            activeBorderColor = HoloCyan,
                            inactiveBorderColor = HoloBorder
                        ),
                        modifier = Modifier.testTag("hie_mode_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = when (mode) {
                                PreferredOperationMode.AUTO_HYBRID -> "Auto"
                                PreferredOperationMode.ONLINE_ONLY -> "Online"
                                PreferredOperationMode.OFFLINE_ONLY -> "Offline"
                            },
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Text(
                text = profile.preferredMode.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (showAutonomy) {
                AutonomySelectorContent(profile = profile, onSelectAutonomy = onSelectAutonomy)
            }
        }
    }
}

@Composable
fun AutonomyControlCard(
    profile: AdaptivePersonalityProfile,
    onSelectAutonomy: (AutonomyLevel) -> Unit
) {
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AdminPanelSettings,
                    contentDescription = null,
                    tint = ElectricBlueBright,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Autonomia Supervisionada (ATEE)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            AutonomySelectorContent(profile = profile, onSelectAutonomy = onSelectAutonomy)
        }
    }
}

@Composable
private fun AutonomySelectorContent(
    profile: AdaptivePersonalityProfile,
    onSelectAutonomy: (AutonomyLevel) -> Unit
) {
    Text(
        text = "Nível de autonomia operacional",
        style = MaterialTheme.typography.labelMedium,
        color = HoloCyan
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        AutonomyLevel.entries.forEachIndexed { idx, level ->
            val isSel = profile.autonomyLevel == level
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(idx, AutonomyLevel.entries.size),
                selected = isSel,
                onClick = { onSelectAutonomy(level) },
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = ElectricBlueContainer,
                    activeContentColor = HoloCyan,
                    inactiveContainerColor = DeepSpaceSurfaceHigh,
                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    activeBorderColor = HoloCyan,
                    inactiveBorderColor = HoloBorder
                ),
                modifier = Modifier.testTag("autonomy_${level.name.lowercase()}")
            ) {
                Text(
                    text = when (level) {
                        AutonomyLevel.MANUAL -> "Manual"
                        AutonomyLevel.SUPERVISED -> "Superv."
                        AutonomyLevel.ASSISTED -> "Assistida"
                    },
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
    Text(
        text = profile.autonomyLevel.description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
fun AdaptivePersonalityCard(
    profile: AdaptivePersonalityProfile,
    onUpdateProfile: (AdaptivePersonalityProfile) -> Unit,
    onResetProfile: () -> Unit
) {
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Icon(Icons.Rounded.Psychology, contentDescription = null, tint = ElectricBlueBright, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Personalidade Adaptativa (APE)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "${profile.evolutionCount} evol.",
                    style = MaterialTheme.typography.labelSmall,
                    color = HoloCyan
                )
            }
            Text(
                text = profile.lastEvolutionNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            TraitSlider("Formalidade", profile.formality) { onUpdateProfile(profile.copy(formality = it)) }
            TraitSlider("Humor sutil", profile.humor) { onUpdateProfile(profile.copy(humor = it)) }
            TraitSlider("Profundidade", profile.depth) { onUpdateProfile(profile.copy(depth = it)) }
            TraitSlider("Criatividade", profile.creativity) { onUpdateProfile(profile.copy(creativity = it)) }
            TraitSlider("Objetividade", profile.objectivity) { onUpdateProfile(profile.copy(objectivity = it)) }
            TraitSlider("Estilo técnico", profile.technicalStyle) { onUpdateProfile(profile.copy(technicalStyle = it)) }

            OutlinedButton(
                onClick = onResetProfile,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("reset_personality_button")
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Redefinir personalidade padrão")
            }
        }
    }
}

@Composable
private fun TraitSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = HoloCyan)
        }
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            colors = SliderDefaults.colors(
                thumbColor = HoloCyan,
                activeTrackColor = ElectricBlue,
                inactiveTrackColor = DeepSpaceSurfaceHighest
            )
        )
    }
}

@Composable
fun OfflineIntelligenceCard(
    deviceProfile: DeviceResourceProfile,
    localModels: List<LocalModelItem>,
    onRefreshProfile: () -> Unit,
    onPickModelSaf: () -> Unit,
    onScanModels: () -> Unit,
    onSelectModel: (Long) -> Unit,
    onDeleteModel: (Long) -> Unit
) {
    val usedRamMb = (deviceProfile.totalRamMb - deviceProfile.availableRamMb).coerceAtLeast(0L)
    val ramUsageFraction = if (deviceProfile.totalRamMb > 0L) {
        (usedRamMb.toFloat() / deviceProfile.totalRamMb.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val ramAccent = when {
        deviceProfile.isLowMemory || ramUsageFraction > 0.85f -> ErrorCoral
        ramUsageFraction > 0.68f -> AmberWarning
        else -> HoloCyan
    }

    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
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
                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Recursos & Modelos Locais (OIM)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = onRefreshProfile) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Atualizar recursos", tint = HoloCyan)
                }
            }

            // Real device resource metrics + RAM bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(DeepSpaceSurfaceHigh)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "RAM em uso: ${OfflineIntelligenceEngine.formatMb(usedRamMb)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${(ramUsageFraction * 100).roundToInt()}% • Livre: ${OfflineIntelligenceEngine.formatMb(deviceProfile.availableRamMb)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ramAccent
                    )
                }
                LinearProgressIndicator(
                    progress = { ramUsageFraction },
                    color = ramAccent,
                    trackColor = DeepSpaceSurfaceHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Text(
                    text = "Armazenamento livre: ${OfflineIntelligenceEngine.formatMb(deviceProfile.freeStorageMb)} • CPU: ${deviceProfile.cpuCores} núcleos (${deviceProfile.abi})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Térmico: ${deviceProfile.thermalStatusLabel} • Limite sugerido: ${deviceProfile.recommendedMaxModelMb} MB",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }

            // Honest runtime availability status
            Surface(
                color = (if (deviceProfile.runtimeEngineAvailable) EmeraldOnline else AmberWarning).copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        (if (deviceProfile.runtimeEngineAvailable) EmeraldOnline else AmberWarning).copy(alpha = 0.40f),
                        RoundedCornerShape(12.dp)
                    )
            ) {
                Text(
                    text = deviceProfile.runtimeStatusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPickModelSaf,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pick_local_model_button")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Selecionar modelo", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onScanModels,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("scan_local_models_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Varrer pasta", maxLines = 1)
                }
            }

            if (localModels.isEmpty()) {
                Text(
                    text = "Nenhum arquivo de modelo registrado (.gguf, .task, .tflite, .onnx, .bin).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                localModels.forEach { model ->
                    val compat = when {
                        !model.isAvailable || model.sizeBytes <= 0L -> LocalModelCompatibility.INVALID_FILE
                        deviceProfile.availableRamMb > 0 && model.estimatedRamMb > deviceProfile.availableRamMb * 0.85 -> LocalModelCompatibility.INSUFFICIENT_RAM
                        deviceProfile.availableRamMb > 0 && model.estimatedRamMb > deviceProfile.availableRamMb * 0.55 -> LocalModelCompatibility.TIGHT_RAM
                        else -> LocalModelCompatibility.COMPATIBLE
                    }
                    val compatColor = when (compat) {
                        LocalModelCompatibility.COMPATIBLE -> EmeraldOnline
                        LocalModelCompatibility.TIGHT_RAM -> AmberWarning
                        LocalModelCompatibility.INSUFFICIENT_RAM, LocalModelCompatibility.INVALID_FILE -> ErrorCoral
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(DeepSpaceSurfaceHigh)
                            .border(
                                1.dp,
                                if (model.isSelected) HoloCyan else HoloBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectModel(model.id) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (model.isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (model.isSelected) HoloCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = model.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${model.format} • ${model.quantization} • est. ${model.estimatedRamMb} MB RAM",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = compat.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = compatColor
                            )
                        }
                        IconButton(onClick = { onDeleteModel(model.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remover modelo", tint = ErrorCoral)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacyAndPermissionsCard(
    profile: AdaptivePersonalityProfile,
    onToggleAutoWeb: (Boolean) -> Unit,
    onToggleCloudSync: (Boolean) -> Unit
) {
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Public, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(20.dp))
                Text(
                    text = "Internet e Privacidade",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pesquisa automática na web (IWAS)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Permite buscar fontes atualizadas quando conectado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = profile.allowAutoWebSearch,
                    onCheckedChange = onToggleAutoWeb,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = HoloCyan,
                        checkedThumbColor = Color.Black,
                        uncheckedTrackColor = DeepSpaceSurfaceHigh,
                        uncheckedBorderColor = HoloBorder
                    ),
                    modifier = Modifier.testTag("toggle_auto_web_search")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sincronização em nuvem autorizada",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Quando desligada, nenhuma leitura, escrita ou listener de nuvem é executado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = profile.allowCloudSync,
                    onCheckedChange = onToggleCloudSync,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = HoloCyan,
                        checkedThumbColor = Color.Black,
                        uncheckedTrackColor = DeepSpaceSurfaceHigh,
                        uncheckedBorderColor = HoloBorder
                    ),
                    modifier = Modifier.testTag("toggle_cloud_sync")
                )
            }
        }
    }
}
