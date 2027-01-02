package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.TextMuted
import com.example.voice.ActiveListeningState
import com.example.voice.AvailableVoiceOption
import com.example.voice.VoiceAssistantSettings
import com.example.voice.VoiceAssistantTelemetry
import com.example.voice.VoiceSensitivity

@Composable
internal fun VoiceAssistantControlCard(
    voiceSettings: VoiceAssistantSettings,
    telemetry: VoiceAssistantTelemetry,
    availableVoices: List<AvailableVoiceOption>,
    isSpeaking: Boolean,
    onToggleActiveListening: (Boolean) -> Unit,
    onToggleBackgroundListening: (Boolean) -> Unit,
    onToggleOfflinePriority: (Boolean) -> Unit,
    onToggleActivationSound: (Boolean) -> Unit,
    onSelectSensitivity: (VoiceSensitivity) -> Unit,
    onSelectVoice: (String?) -> Unit,
    onInterruptVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stateColor = when (telemetry.state) {
        ActiveListeningState.DISABLED -> TextMuted
        ActiveListeningState.WAITING_FOR_WAKE_WORD -> HoloCyan
        ActiveListeningState.WAKE_WORD_DETECTED -> EmeraldOnline
        ActiveListeningState.LISTENING_COMMAND -> EmeraldOnline
        ActiveListeningState.PROCESSING -> Color(0xFFB388FF)
        ActiveListeningState.RESPONDING -> Color(0xFF60A5FA)
        ActiveListeningState.RETURNING_TO_STANDBY -> AmberWarning
        ActiveListeningState.ERROR -> ErrorCoral
    }

    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
            .testTag("voice_assistant_control_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Hearing,
                        contentDescription = null,
                        tint = HoloCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Assistente de Voz (“ASSISTENTE”)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = telemetry.state.label + if (telemetry.isMicActive) " • MIC ATIVO" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = stateColor,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                if (isSpeaking) {
                    OutlinedButton(
                        onClick = onInterruptVoice,
                        modifier = Modifier.testTag("interrupt_voice_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Parar")
                    }
                }
            }

            // Master opt-in switch (OFF by default)
            VoiceToggleRow(
                title = "Ativar escuta pela palavra “ASSISTENTE”",
                subtitle = "Opcional e desativada por padrão. Requer permissão de microfone.",
                checked = voiceSettings.activeListeningEnabled,
                onCheckedChange = onToggleActiveListening,
                testTag = "toggle_wake_word_listening"
            )

            VoiceToggleRow(
                title = "Reconhecimento offline prioritário",
                subtitle = "Exige motor local (API 31+); impede envio contínuo de áudio à nuvem.",
                checked = voiceSettings.preferOfflineRecognition,
                onCheckedChange = onToggleOfflinePriority,
                testTag = "toggle_offline_stt"
            )

            VoiceToggleRow(
                title = "Escuta em segundo plano",
                subtitle = "Usa serviço em primeiro plano com notificação fixa e botão parar.",
                checked = voiceSettings.backgroundListeningAllowed,
                onCheckedChange = onToggleBackgroundListening,
                testTag = "toggle_background_listening"
            )

            VoiceToggleRow(
                title = "Sinal sonoro ao detectar",
                subtitle = "Emite um bip breve quando reconhecer “ASSISTENTE”.",
                checked = voiceSettings.activationSoundEnabled,
                onCheckedChange = onToggleActivationSound,
                testTag = "toggle_activation_sound"
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Sensibilidade contra ativações falsas",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (sens in VoiceSensitivity.entries) {
                        FilterChip(
                            selected = voiceSettings.sensitivity == sens,
                            onClick = { onSelectSensitivity(sens) },
                            label = { Text(sens.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricBlueContainer,
                                selectedLabelColor = HoloCyan
                            ),
                            modifier = Modifier.testTag("voice_sensitivity_${sens.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = voiceSettings.sensitivity.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }

            if (availableVoices.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Voz em Português disponível",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (voice in availableVoices.take(4)) {
                            FilterChip(
                                selected = voiceSettings.selectedVoiceName == voice.name,
                                onClick = { onSelectVoice(voice.name) },
                                label = {
                                    Text(
                                        text = voice.displayLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlueContainer,
                                    selectedLabelColor = HoloCyan
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_option_${voice.name.hashCode()}")
                            )
                        }
                    }
                }
            }

            // Honest device capability report
            Surface(
                color = DeepSpaceSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (telemetry.capabilityReport.onDeviceRecognizerAvailable) {
                                Icons.Rounded.Mic
                            } else {
                                Icons.Rounded.Info
                            },
                            contentDescription = null,
                            tint = if (telemetry.capabilityReport.onDeviceRecognizerAvailable) EmeraldOnline else AmberWarning,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (telemetry.capabilityReport.onDeviceRecognizerAvailable) {
                                "Reconhecedor local (on-device) disponível"
                            } else {
                                "Reconhecedor local indisponível neste aparelho"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (telemetry.capabilityReport.summaryNote.isNotBlank()) {
                        Text(
                            text = telemetry.capabilityReport.summaryNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!telemetry.lastErrorMessage.isNullOrBlank()) {
                        Text(
                            text = telemetry.lastErrorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = ErrorCoral
                        )
                    }
                    Text(
                        text = "Ativações: ${telemetry.wakeDetectionCount} • Falsas rejeitadas: ${telemetry.falseRejectionCount} • DSP de tela apagada: restrito pelo Android",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = HoloCyan,
                checkedThumbColor = Color.Black,
                uncheckedTrackColor = DeepSpaceSurfaceHigh,
                uncheckedBorderColor = HoloBorder
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
