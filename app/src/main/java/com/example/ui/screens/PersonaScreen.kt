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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.PersonaArchetype
import com.example.model.PersonaSettings
import com.example.model.SarcasmLevel
import com.example.ui.theme.AbyssalCyan
import com.example.ui.theme.AmethystBright
import com.example.ui.theme.AmethystContainer
import com.example.ui.theme.AmethystPrimary
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianVoid
import java.util.Locale

@Composable
fun PersonaScreen(
    settings: PersonaSettings,
    onSelectSarcasm: (SarcasmLevel) -> Unit,
    onSelectArchetype: (PersonaArchetype) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onChangePitch: (Float) -> Unit,
    onChangeRate: (Float) -> Unit,
    onTestVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val emblemPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_geme_emblem)
    } else {
        null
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "CALIBRAÇÃO NEURAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmethystBright
                    )
                    Text(
                        text = stringResource(R.string.nav_persona),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // G.E.M.E Identity Card
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AmethystPrimary.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = R.drawable.img_geme_emblem,
                            contentDescription = stringResource(R.string.geme_emblem_content_description),
                            placeholder = emblemPreview,
                            error = emblemPreview,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, AmethystPrimary.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.brand_company),
                                style = MaterialTheme.typography.labelMedium,
                                color = AmethystBright
                            )
                            Text(
                                text = stringResource(R.string.persona_about_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.brand_company_full),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Sarcasm Level Selector
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.persona_section_sarcasm),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SarcasmLevel.entries.forEachIndexed { idx, level ->
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = SarcasmLevel.entries.size
                                ),
                                onClick = { onSelectSarcasm(level) },
                                selected = settings.sarcasmLevel == level,
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = AmethystContainer,
                                    activeContentColor = AmethystBright,
                                    inactiveContainerColor = ObsidianSurface,
                                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    activeBorderColor = AmethystPrimary,
                                    inactiveBorderColor = ObsidianBorder
                                ),
                                modifier = Modifier.testTag("sarcasm_${level.name.lowercase()}")
                            ) {
                                Text(level.label)
                            }
                        }
                    }
                    Text(
                        text = settings.sarcasmLevel.shortDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonBright.copy(alpha = 0.9f)
                    )
                }
            }

            // Archetypes
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.persona_section_archetype),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    PersonaArchetype.entries.forEach { archetype ->
                        val selected = settings.archetype == archetype
                        Surface(
                            color = if (selected) AmethystContainer.copy(alpha = 0.55f) else ObsidianSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = 1.dp,
                                    color = if (selected) AmethystPrimary else ObsidianBorder,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectArchetype(archetype) }
                                .testTag("archetype_${archetype.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (selected) AmethystBright else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = archetype.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = archetype.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(ObsidianSurfaceHigh)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = if (selected) "ATIVA" else "MODO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) AmethystBright else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // TTS Voice Settings
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = AmethystBright,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.persona_section_voice),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.persona_auto_speak),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = settings.autoSpeak,
                                onCheckedChange = onToggleAutoSpeak,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = AmethystPrimary,
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("auto_speak_switch")
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.persona_pitch_label),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = String.format(Locale.US, "%.2fx", settings.voicePitch),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmethystBright
                                )
                            }
                            Slider(
                                value = settings.voicePitch,
                                onValueChange = onChangePitch,
                                valueRange = 0.55f..1.35f,
                                colors = SliderDefaults.colors(
                                    thumbColor = AmethystBright,
                                    activeTrackColor = AmethystPrimary
                                ),
                                modifier = Modifier.testTag("voice_pitch_slider")
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.persona_rate_label),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = String.format(Locale.US, "%.2fx", settings.voiceRate),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AbyssalCyan
                                )
                            }
                            Slider(
                                value = settings.voiceRate,
                                onValueChange = onChangeRate,
                                valueRange = 0.65f..1.45f,
                                colors = SliderDefaults.colors(
                                    thumbColor = AbyssalCyan,
                                    activeTrackColor = AbyssalCyan
                                ),
                                modifier = Modifier.testTag("voice_rate_slider")
                            )
                        }

                        Button(
                            onClick = onTestVoice,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmethystPrimary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_test_voice))
                        }
                    }
                }
            }

            // About G.E.M.E & Engine Card
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.persona_engine_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = AbyssalCyan
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.persona_about_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
