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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.cloud.AppUpdateUiState
import com.example.cloud.CloudAccountState
import com.example.cloud.GITHUB_REPO_URL
import com.example.model.ModuleDiagnostic
import com.example.model.PersonaArchetype
import com.example.model.PersonaSettings
import com.example.model.SarcasmLevel
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Hub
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
import com.example.ui.theme.ObsidianSurfaceHighest
import com.example.ui.theme.ObsidianVoid
import java.util.Locale

@Composable
fun PersonaScreen(
    settings: PersonaSettings,
    cloudAccount: CloudAccountState,
    isSyncingCloud: Boolean,
    hasOverlayPermission: Boolean,
    isBubbleActive: Boolean,
    onSelectSarcasm: (SarcasmLevel) -> Unit,
    onSelectArchetype: (PersonaArchetype) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit = {},
    moduleDiagnostics: List<ModuleDiagnostic> = emptyList(),
    onChangePitch: (Float) -> Unit,
    onChangeRate: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onLinkGoogleAccount: () -> Unit,
    onSyncCloudNow: () -> Unit,
    onUnlinkGoogleAccount: () -> Unit,
    onToggleFloatingBubble: (Boolean) -> Unit,
    onOpenOverlayNow: () -> Unit,
    onPinHomeWidget: () -> Unit,
    currentVersionName: String,
    updateState: AppUpdateUiState,
    onCheckUpdates: () -> Unit,
    onOpenUpdateUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val emblemPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_geme_logo_2_1798753534207)
    } else {
        null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF071329),
                        0.28f to Color(0xFF050C1A),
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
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

            // Unified GEME Identity + Engine Card
            item {
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(AmethystPrimary.copy(alpha = 0.58f), ObsidianBorder, AbyssalCyan.copy(alpha = 0.30f))
                            ),
                            shape = RoundedCornerShape(22.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = R.drawable.img_geme_logo_2_1798753534207,
                            contentDescription = stringResource(R.string.geme_emblem_content_description),
                            placeholder = emblemPreview,
                            error = emblemPreview,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, AbyssalCyan.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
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
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.brand_company_full),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(AbyssalCyan.copy(alpha = 0.14f))
                                    .border(1.dp, AbyssalCyan.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Gemini • Firebase AI Logic",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AbyssalCyan,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Humanity Safety Protocol Card (Immutable)
            item {
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, EmeraldOnline.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = EmeraldOnline,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.safety_protocol_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = stringResource(R.string.safety_protocol_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Reduced Motion / Performance Accessibility Toggle
            item {
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(22.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = AbyssalCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.persona_low_perf_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.persona_low_perf_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = settings.reducedMotion,
                            onCheckedChange = onToggleReducedMotion,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = AbyssalCyan,
                                checkedThumbColor = Color.Black,
                                uncheckedTrackColor = ObsidianSurfaceHigh,
                                uncheckedBorderColor = ObsidianBorder
                            ),
                            modifier = Modifier.testTag("reduced_motion_switch")
                        )
                    }
                }
            }

            // Real Logical Modules Diagnostic Card
            if (moduleDiagnostics.isNotEmpty()) {
                item {
                    Surface(
                        color = ObsidianSurface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(22.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Hub,
                                    contentDescription = null,
                                    tint = AbyssalCyan,
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = "Módulos Lógicos (Estado Real)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            moduleDiagnostics.forEach { mod ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ObsidianSurfaceHigh)
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mod.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = mod.role,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = mod.statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (mod.isActive) EmeraldOnline else CrimsonBright
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Optional Google Account & Cloud Sync Card
            item {
                GoogleAccountSyncCard(
                    account = cloudAccount,
                    isSyncing = isSyncingCloud,
                    onLink = onLinkGoogleAccount,
                    onSyncNow = onSyncCloudNow,
                    onUnlink = onUnlinkGoogleAccount
                )
            }

            // Overlay & Home Screen Widget Shortcut Card
            item {
                OverlayShortcutCard(
                    hasOverlayPermission = hasOverlayPermission,
                    isBubbleActive = isBubbleActive,
                    onToggleBubble = onToggleFloatingBubble,
                    onOpenOverlayNow = onOpenOverlayNow,
                    onPinHomeWidget = onPinHomeWidget
                )
            }

            // Combined Personality Card (Sarcasm + Archetypes)
            item {
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SectionAccentLabel(text = "PERSONALIDADE")

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.persona_section_sarcasm),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SarcasmLevel.entries.forEachIndexed { idx, level ->
                                    val isSelected = settings.sarcasmLevel == level
                                    SegmentedButton(
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = idx,
                                            count = SarcasmLevel.entries.size
                                        ),
                                        onClick = { onSelectSarcasm(level) },
                                        selected = isSelected,
                                        colors = SegmentedButtonDefaults.colors(
                                            activeContainerColor = AmethystContainer,
                                            activeContentColor = AmethystGlow,
                                            inactiveContainerColor = ObsidianSurfaceHigh,
                                            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            activeBorderColor = AmethystPrimary,
                                            inactiveBorderColor = ObsidianBorder
                                        ),
                                        modifier = Modifier.testTag("sarcasm_${level.name.lowercase()}")
                                    ) {
                                        Text(
                                            text = level.label,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Text(
                                text = settings.sarcasmLevel.shortDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = CrimsonBright.copy(alpha = 0.92f)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(ObsidianBorder)
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.persona_section_archetype),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            PersonaArchetype.entries.forEach { archetype ->
                                val selected = settings.archetype == archetype
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) AmethystContainer.copy(alpha = 0.58f) else ObsidianSurfaceHigh
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) AmethystPrimary else ObsidianBorder,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable { onSelectArchetype(archetype) }
                                        .padding(horizontal = 12.dp, vertical = 12.dp)
                                        .testTag("archetype_${archetype.name.lowercase()}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (selected) AmethystBright else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(21.dp)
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
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (selected) AmethystPrimary.copy(alpha = 0.25f) else ObsidianSurface
                                            )
                                            .border(
                                                width = 1.dp,
                                                color = if (selected) AmethystPrimary.copy(alpha = 0.65f) else ObsidianBorder,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = if (selected) "ATIVA" else "MODO",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) AmethystGlow else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Voice Synthesis Card (fixed obsidian slider tracks!)
            item {
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(AmethystContainer)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = AmethystBright,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.persona_section_voice),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianSurfaceHigh)
                                .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.persona_auto_speak),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = settings.autoSpeak,
                                onCheckedChange = onToggleAutoSpeak,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = AmethystPrimary,
                                    checkedThumbColor = Color.White,
                                    uncheckedTrackColor = ObsidianSurface,
                                    uncheckedBorderColor = ObsidianBorder,
                                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = String.format(Locale.US, "%.2fx", settings.voicePitch),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmethystGlow
                                )
                            }
                            Slider(
                                value = settings.voicePitch,
                                onValueChange = onChangePitch,
                                valueRange = 0.55f..1.35f,
                                colors = SliderDefaults.colors(
                                    thumbColor = AmethystGlow,
                                    activeTrackColor = AmethystPrimary,
                                    inactiveTrackColor = ObsidianSurfaceHighest,
                                    activeTickColor = Color.Transparent,
                                    inactiveTickColor = Color.Transparent
                                ),
                                modifier = Modifier.testTag("voice_pitch_slider")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Grave", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Agudo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.persona_rate_label),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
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
                                    activeTrackColor = AbyssalCyan,
                                    inactiveTrackColor = ObsidianSurfaceHighest,
                                    activeTickColor = Color.Transparent,
                                    inactiveTickColor = Color.Transparent
                                ),
                                modifier = Modifier.testTag("voice_rate_slider")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Lenta", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Rápida", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Button(
                            onClick = onTestVoice,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmethystPrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("test_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_test_voice))
                        }
                    }
                }
            }

            // GitHub App Updates Card (Play-policy compliant external link)
            item {
                AppUpdatesCard(
                    currentVersionName = currentVersionName,
                    updateState = updateState,
                    onCheckUpdates = onCheckUpdates,
                    onOpenUrl = onOpenUpdateUrl
                )
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun SectionAccentLabel(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 14.dp, height = 2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(AmethystPrimary)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = AmethystBright
        )
    }
}

@Composable
private fun GoogleAccountSyncCard(
    account: CloudAccountState,
    isSyncing: Boolean,
    onLink: () -> Unit,
    onSyncNow: () -> Unit,
    onUnlink: () -> Unit
) {
    val badgeColor = if (account.isSignedIn) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        color = ObsidianSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (account.isSignedIn) EmeraldOnline.copy(alpha = 0.45f) else ObsidianBorder,
                shape = RoundedCornerShape(22.dp)
            )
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
                    Icon(
                        imageVector = if (account.isSignedIn) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = if (account.isSignedIn) EmeraldOnline else AmethystBright,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.persona_section_account),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .border(1.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (account.isSignedIn) R.string.account_synced_badge else R.string.account_local_badge
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        maxLines = 1
                    )
                }
            }

            if (account.isSignedIn) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianSurfaceHigh)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = null,
                        tint = AbyssalCyan,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.displayName ?: "Conta Google",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = account.email ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onSyncNow,
                        enabled = !isSyncing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmethystPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("sync_cloud_button")
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.account_sync_now),
                            maxLines = 1
                        )
                    }

                    TextButton(
                        onClick = onUnlink,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("unlink_google_button")
                    ) {
                        Text(
                            text = stringResource(R.string.account_unlink_button),
                            color = CrimsonBright
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.account_optional_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onLink,
                    enabled = !account.isConnecting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmethystContainer,
                        contentColor = AmethystGlow
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .border(1.dp, AmethystPrimary.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .testTag("link_google_button")
                ) {
                    if (account.isConnecting) {
                        CircularProgressIndicator(
                            color = AmethystGlow,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.account_link_button))
                }
            }
        }
    }
}

@Composable
private fun OverlayShortcutCard(
    hasOverlayPermission: Boolean,
    isBubbleActive: Boolean,
    onToggleBubble: (Boolean) -> Unit,
    onOpenOverlayNow: () -> Unit,
    onPinHomeWidget: () -> Unit
) {
    Surface(
        color = ObsidianSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianBorder, RoundedCornerShape(22.dp))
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
                    imageVector = Icons.Rounded.PictureInPictureAlt,
                    contentDescription = null,
                    tint = AbyssalCyan,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.persona_section_overlay),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianSurfaceHigh)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.overlay_toggle_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            if (hasOverlayPermission) {
                                R.string.overlay_toggle_desc
                            } else {
                                R.string.overlay_permission_prompt
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isBubbleActive,
                    onCheckedChange = onToggleBubble,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = AmethystPrimary,
                        checkedThumbColor = Color.White,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("floating_bubble_switch")
                )
            }

            Button(
                onClick = onOpenOverlayNow,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmethystContainer,
                    contentColor = AmethystGlow
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .border(1.dp, AmethystPrimary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .testTag("persona_open_overlay_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureInPictureAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.overlay_open_sheet_button))
            }

            OutlinedButton(
                onClick = onPinHomeWidget,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pin_home_widget_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Widgets,
                    contentDescription = null,
                    tint = AbyssalCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.overlay_pin_widget_button),
                    color = AbyssalCyan
                )
            }
        }
    }
}

@Composable
private fun AppUpdatesCard(
    currentVersionName: String,
    updateState: AppUpdateUiState,
    onCheckUpdates: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val isChecking = updateState is AppUpdateUiState.Checking
    val badgeText = when (updateState) {
        is AppUpdateUiState.UpdateAvailable -> "NOVA"
        is AppUpdateUiState.UpToDate -> "ATUAL"
        else -> "v$currentVersionName"
    }
    val badgeColor = when (updateState) {
        is AppUpdateUiState.UpdateAvailable -> AbyssalCyan
        is AppUpdateUiState.UpToDate -> EmeraldOnline
        is AppUpdateUiState.Error -> CrimsonBright
        else -> AmethystGlow
    }

    Surface(
        color = ObsidianSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (updateState is AppUpdateUiState.UpdateAvailable) {
                    AbyssalCyan.copy(alpha = 0.55f)
                } else {
                    ObsidianBorder
                },
                shape = RoundedCornerShape(22.dp)
            )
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
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(AbyssalCyan.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = AbyssalCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.persona_section_updates),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .border(1.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        maxLines = 1
                    )
                }
            }

            Text(
                text = stringResource(R.string.updates_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            when (updateState) {
                is AppUpdateUiState.UpdateAvailable -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianSurfaceHigh)
                            .border(1.dp, AbyssalCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${updateState.title} (${updateState.latestVersion})",
                            style = MaterialTheme.typography.titleSmall,
                            color = AbyssalCyan
                        )
                        if (updateState.publishedDate.isNotBlank()) {
                            Text(
                                text = "Publicado em ${updateState.publishedDate}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = updateState.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Button(
                        onClick = { onOpenUrl(updateState.downloadOrPageUrl) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AbyssalCyan.copy(alpha = 0.18f),
                            contentColor = AbyssalCyan
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .border(1.dp, AbyssalCyan.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .testTag("open_update_github_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.updates_open_github))
                    }
                }

                is AppUpdateUiState.UpToDate -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianSurfaceHigh)
                            .border(1.dp, EmeraldOnline.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Versão instalada: v${updateState.currentVersion} • ${updateState.latestRefLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOnline
                        )
                        Text(
                            text = updateState.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                is AppUpdateUiState.Error -> {
                    Text(
                        text = updateState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonBright
                    )
                }

                else -> Unit
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCheckUpdates,
                    enabled = !isChecking,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmethystContainer,
                        contentColor = AmethystGlow
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .border(1.dp, AmethystPrimary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .testTag("check_updates_button")
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            color = AmethystGlow,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.updates_checking), maxLines = 1)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.updates_check_button), maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = { onOpenUrl(GITHUB_REPO_URL) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("open_github_repo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = stringResource(R.string.updates_open_repo),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = stringResource(R.string.updates_policy_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            )
        }
    }
}
