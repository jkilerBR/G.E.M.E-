package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AdaptiveUiConfig
import com.example.model.DeviceTelemetry
import com.example.model.DynamicSkillModule
import com.example.model.EvolutionApprovalStatus
import com.example.model.EvolutionTestStatus
import com.example.model.ExecutionLogItem
import com.example.model.ExecutionPhase
import com.example.model.HoloScaleOption
import com.example.model.MaintenanceReport
import com.example.model.SkillDefinition
import com.example.model.SkillEvolutionItem
import com.example.model.UiAdjustmentPatch
import com.example.model.UiDensityOption
import com.example.model.UiThemePreset
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.DeepSpaceVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloBorderSubtle
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloCyanContainer
import com.example.ui.theme.HoloViolet
import com.example.ui.theme.HoloVioletBright
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class EvolutionTab(val label: String) {
    SKILLS("Skills"),
    LOG("Evoluções"),
    MAINTENANCE("Diagnóstico")
}

@Composable
fun EvolutionScreen(
    telemetry: DeviceTelemetry,
    skills: List<SkillDefinition>,
    dynamicSkills: List<DynamicSkillModule> = emptyList(),
    onToggleDynamicSkill: (String, Boolean) -> Unit = { _, _ -> },
    evolutions: List<SkillEvolutionItem>,
    isGeneratingProposal: Boolean,
    proposalFeedback: String?,
    onRefreshTelemetry: () -> Unit,
    onToggleTorch: () -> Unit,
    onExecuteSkill: (SkillDefinition) -> Unit,
    onGenerateProposal: (SkillDefinition, String) -> Unit,
    onRunEvolutionTest: (Long) -> Unit,
    onAuthorizeAndApply: (Long) -> Unit,
    onRollbackEvolution: (Long) -> Unit,
    uiConfig: AdaptiveUiConfig = AdaptiveUiConfig(),
    canRollbackUi: Boolean = false,
    pendingUiAdjustment: UiAdjustmentPatch? = null,
    maintenanceReport: MaintenanceReport? = null,
    isRunningMaintenance: Boolean = false,
    maintenanceFeedback: String? = null,
    onSelectTheme: (UiThemePreset) -> Unit = {},
    onSelectHoloScale: (HoloScaleOption) -> Unit = {},
    onSelectDensity: (UiDensityOption) -> Unit = {},
    onToggleOrbitalRings: (Boolean) -> Unit = {},
    onToggleScanline: (Boolean) -> Unit = {},
    onToggleAutoApplyUi: (Boolean) -> Unit = {},
    onApplyPendingUi: () -> Unit = {},
    onDismissPendingUi: () -> Unit = {},
    onRollbackUi: () -> Unit = {},
    onResetUiDefault: () -> Unit = {},
    onRunDiagnostics: () -> Unit = {},
    onRunAutoMaintenance: () -> Unit = {},
    onCleanCache: () -> Unit = {},
    executionLogs: List<ExecutionLogItem> = emptyList(),
    runtimeAvailable: Boolean = false,
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableStateOf(EvolutionTab.SKILLS) }
    var selectedSkillId by rememberSaveable { mutableStateOf(skills.firstOrNull()?.id.orEmpty()) }
    var goalHint by rememberSaveable { mutableStateOf("") }
    var showDssExpanded by rememberSaveable { mutableStateOf(false) }

    val selectedSkill = remember(skills, selectedSkillId) {
        skills.find { it.id == selectedSkillId } ?: skills.first()
    }

    val appliedCount = evolutions.count { it.approvalStatus == EvolutionApprovalStatus.APPLIED }
    val testedCount = evolutions.count { it.testStatus == EvolutionTestStatus.PASSED }
    val proposedCount = evolutions.count { it.approvalStatus == EvolutionApprovalStatus.PROPOSED }

    val availableDssCount = dynamicSkills.size
    val activeDssCount = dynamicSkills.count { it.enabled }
    val unavailableDssCount = remember(dynamicSkills, runtimeAvailable) {
        dynamicSkills.count { mod ->
            !mod.enabled || (mod.id == "offline_knowledge" && !runtimeAvailable)
        }
    }
    val failureCount = remember(executionLogs, evolutions) {
        executionLogs.count { it.phase == ExecutionPhase.FAILED } +
            evolutions.count { it.testStatus == EvolutionTestStatus.FAILED }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF071329),
                        0.26f to Color(0xFF050B16),
                        1.0f to DeepSpaceVoid
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.Center)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "DSS • SIA • ASSISTENTE 2.0",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoloCyan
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
                            .background(HoloCyanContainer)
                            .border(1.dp, HoloCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$activeDssCount/$availableDssCount DSS • $appliedCount aplic.",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoloCyan
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    EvolutionTab.entries.forEachIndexed { idx, tab ->
                        val isSel = activeTab == tab
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(idx, EvolutionTab.entries.size),
                            selected = isSel,
                            onClick = { activeTab = tab },
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = ElectricBlueContainer,
                                activeContentColor = HoloCyan,
                                inactiveContainerColor = DeepSpaceSurface,
                                inactiveContentColor = TextSecondary,
                                activeBorderColor = HoloCyan.copy(alpha = 0.6f),
                                inactiveBorderColor = HoloBorder
                            ),
                            modifier = Modifier.testTag("evolution_tab_${tab.name.lowercase()}")
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            when (activeTab) {
                EvolutionTab.SKILLS -> LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 4 Real Status Summary Indicators
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricMiniTile("Disponíveis", "$availableDssCount", ElectricBlueBright, Modifier.weight(1f))
                            MetricMiniTile("Ativas", "$activeDssCount", EmeraldOnline, Modifier.weight(1f))
                            MetricMiniTile("Indispon.", "$unavailableDssCount", AmberWarning, Modifier.weight(1f))
                            MetricMiniTile("Falhas", "$failureCount", ErrorCoral, Modifier.weight(1f))
                        }
                    }

                    // Section 1: Modular Cognitive Skills (DSS)
                    if (dynamicSkills.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "SKILLS COGNITIVAS MODULARES (DSS)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HoloCyan
                                )
                                OutlinedButton(
                                    onClick = { showDssExpanded = !showDssExpanded },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(
                                        text = if (showDssExpanded) "Recolher" else "Ver todas (${dynamicSkills.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoloCyan
                                    )
                                }
                            }
                        }

                        if (!showDssExpanded) {
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(dynamicSkills, key = { it.id }) { mod ->
                                        val lastExecMs = remember(executionLogs, mod.id) {
                                            executionLogs
                                                .filter { it.skillId.equals(mod.id, ignoreCase = true) || it.skillId.equals(mod.codeName, ignoreCase = true) }
                                                .maxOfOrNull { it.timestampMs }
                                        }
                                        DssSkillCard(
                                            module = mod,
                                            runtimeAvailable = runtimeAvailable,
                                            lastExecutionMs = lastExecMs,
                                            onToggle = { onToggleDynamicSkill(mod.id, it) },
                                            modifier = Modifier.width(274.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            items(dynamicSkills, key = { "full_${it.id}" }) { mod ->
                                val lastExecMs = remember(executionLogs, mod.id) {
                                    executionLogs
                                        .filter { it.skillId.equals(mod.id, ignoreCase = true) || it.skillId.equals(mod.codeName, ignoreCase = true) }
                                        .maxOfOrNull { it.timestampMs }
                                }
                                DssSkillCard(
                                    module = mod,
                                    runtimeAvailable = runtimeAvailable,
                                    lastExecutionMs = lastExecMs,
                                    onToggle = { onToggleDynamicSkill(mod.id, it) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }

                    // Section 2: Device Commands (clearly separated from DSS)
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(HoloBorderSubtle)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "COMANDOS DO DISPOSITIVO",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlueBright
                            )
                            Text(
                                text = "Ações locais e atalhos reais do Android (lanterna, apps, relógio, estúdio visual).",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }

                    item {
                        SkillsScreen(
                            telemetry = telemetry,
                            skills = skills,
                            onRefreshTelemetry = onRefreshTelemetry,
                            onToggleTorch = onToggleTorch,
                            onExecuteSkill = onExecuteSkill,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(560.dp)
                        )
                    }
                }

                EvolutionTab.MAINTENANCE -> MaintenanceSection(
                    uiConfig = uiConfig,
                    canRollbackUi = canRollbackUi,
                    pendingUiAdjustment = pendingUiAdjustment,
                    maintenanceReport = maintenanceReport,
                    isRunningMaintenance = isRunningMaintenance,
                    maintenanceFeedback = maintenanceFeedback,
                    onSelectTheme = onSelectTheme,
                    onSelectHoloScale = onSelectHoloScale,
                    onSelectDensity = onSelectDensity,
                    onToggleOrbitalRings = onToggleOrbitalRings,
                    onToggleScanline = onToggleScanline,
                    onToggleAutoApplyUi = onToggleAutoApplyUi,
                    onApplyPendingUi = onApplyPendingUi,
                    onDismissPendingUi = onDismissPendingUi,
                    onRollbackUi = onRollbackUi,
                    onResetUiDefault = onResetUiDefault,
                    onRunDiagnostics = onRunDiagnostics,
                    onRunAutoMaintenance = onRunAutoMaintenance,
                    onCleanCache = onCleanCache,
                    modifier = Modifier.weight(1f)
                )

                EvolutionTab.LOG -> LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricMiniTile("Propostas", "$proposedCount", HoloVioletBright, Modifier.weight(1f))
                            MetricMiniTile("Testadas", "$testedCount", HoloCyan, Modifier.weight(1f))
                            MetricMiniTile("Aplicadas", "$appliedCount", EmeraldOnline, Modifier.weight(1f))
                            MetricMiniTile("Falhas", "$failureCount", ErrorCoral, Modifier.weight(1f))
                        }
                    }

                    item {
                        Surface(
                            color = DeepSpaceSurface.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    Brush.linearGradient(
                                        listOf(HoloCyan.copy(alpha = 0.42f), HoloViolet.copy(alpha = 0.40f))
                                    ),
                                    RoundedCornerShape(20.dp)
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = HoloCyan,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Text(
                                        text = "Motor de Proposta Evolutiva",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "Selecione uma skill e descreva um objetivo. A IA gera uma proposta estruturada que passa por checagem de segurança, teste real e autorização explícita antes de ser aplicada.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(skills, key = { it.id }) { skill ->
                                        val isSel = skill.id == selectedSkill.id
                                        OutlinedButton(
                                            onClick = { selectedSkillId = skill.id },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (isSel) ElectricBlueContainer else DeepSpaceSurfaceHigh,
                                                contentColor = if (isSel) HoloCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        ) {
                                            Text(skill.title, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = goalHint,
                                    onValueChange = { goalHint = it },
                                    placeholder = {
                                        Text(
                                            text = "Ex.: melhorar clareza ao reportar falhas…",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = DeepSpaceSurfaceHigh,
                                        unfocusedContainerColor = DeepSpaceSurfaceHigh,
                                        focusedBorderColor = HoloCyan,
                                        unfocusedBorderColor = HoloBorder
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        onGenerateProposal(selectedSkill, goalHint)
                                        goalHint = ""
                                    },
                                    enabled = !isGeneratingProposal,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("generate_evolution_proposal_button")
                                ) {
                                    if (isGeneratingProposal) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.evolution_propose_cta))
                                }
                                if (!proposalFeedback.isNullOrBlank()) {
                                    Text(
                                        text = proposalFeedback,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = HoloCyan
                                    )
                                }
                            }
                        }
                    }

                    items(evolutions, key = { it.id }) { evo ->
                        EvolutionCard(
                            item = evo,
                            onRunTest = { onRunEvolutionTest(evo.id) },
                            onApply = { onAuthorizeAndApply(evo.id) },
                            onRollback = { onRollbackEvolution(evo.id) }
                        )
                    }

                    item {
                        Text(
                            text = "Nota de transparência: alterações aplicadas registram versionamento no banco Room local e não alteram código compilado do APK nem pesos do modelo Gemini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DssSkillCard(
    module: DynamicSkillModule,
    runtimeAvailable: Boolean,
    lastExecutionMs: Long?,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val isPartialOffline = module.id == "offline_knowledge" && !runtimeAvailable && module.enabled
    val (statusLabel, statusColor) = when {
        !module.enabled -> "Desativada" to TextMuted
        isPartialOffline -> "Parcial (sem LLM local)" to AmberWarning
        else -> "Ativa" to EmeraldOnline
    }
    val lastExecLabel = remember(lastExecutionMs) {
        if (lastExecutionMs != null) {
            SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR")).format(Date(lastExecutionMs))
        } else {
            "Sem registros"
        }
    }

    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.border(
            1.dp,
            when {
                isPartialOffline -> AmberWarning.copy(alpha = 0.42f)
                module.enabled -> HoloCyan.copy(alpha = 0.38f)
                else -> HoloBorderSubtle
            },
            RoundedCornerShape(16.dp)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = module.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(statusColor.copy(alpha = 0.14f))
                            .border(1.dp, statusColor.copy(alpha = 0.38f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            maxLines = 1
                        )
                    }
                }
                Switch(
                    checked = module.enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = HoloCyan,
                        checkedThumbColor = Color.Black,
                        uncheckedTrackColor = DeepSpaceSurfaceHigh,
                        uncheckedBorderColor = HoloBorder
                    ),
                    modifier = Modifier.testTag("dss_toggle_${module.id}")
                )
            }

            Text(
                text = module.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(DeepSpaceSurfaceHigh)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Ferramentas: ${module.tools.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = HoloCyan.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Permissões: ${module.requiredPermissions.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = lastExecLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                Text(
                    text = "${module.executionCount} exec.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricBlueBright
                )
            }
        }
    }
}

@Composable
private fun MetricMiniTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EvolutionCard(
    item: SkillEvolutionItem,
    onRunTest: () -> Unit,
    onApply: () -> Unit,
    onRollback: () -> Unit
) {
    val statusColor = when (item.approvalStatus) {
        EvolutionApprovalStatus.APPLIED -> EmeraldOnline
        EvolutionApprovalStatus.APPROVED -> HoloCyan
        EvolutionApprovalStatus.ROLLED_BACK -> AmberWarning
        EvolutionApprovalStatus.REJECTED -> ErrorCoral
        EvolutionApprovalStatus.PROPOSED -> ElectricBlueBright
    }

    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = HoloCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${item.skillId} • v${item.version}",
                        style = MaterialTheme.typography.labelMedium,
                        color = HoloCyan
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
                        text = item.approvalStatus.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                }
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Justificativa: ${item.justification}",
                style = MaterialTheme.typography.bodySmall,
                color = ElectricBlueBright.copy(alpha = 0.9f)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = if (item.safetyCheckPassed) EmeraldOnline else ErrorCoral,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (item.safetyCheckPassed) "Segurança OK" else "Bloqueada",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.safetyCheckPassed) EmeraldOnline else ErrorCoral
                    )
                }
                Text(
                    text = "Teste: ${item.testStatus.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = when (item.testStatus) {
                        EvolutionTestStatus.PASSED -> EmeraldOnline
                        EvolutionTestStatus.FAILED -> ErrorCoral
                        EvolutionTestStatus.PENDING -> AmberWarning
                    }
                )
                Text(
                    text = item.riskLevel.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (item.approvalStatus == EvolutionApprovalStatus.PROPOSED) {
                    OutlinedButton(
                        onClick = onRunTest,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Testar", maxLines = 1)
                    }
                    Button(
                        onClick = onApply,
                        enabled = item.safetyCheckPassed && item.testStatus == EvolutionTestStatus.PASSED,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Autorizar", maxLines = 1)
                    }
                } else if (item.approvalStatus == EvolutionApprovalStatus.APPLIED) {
                    OutlinedButton(
                        onClick = onRollback,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reverter versão")
                    }
                }
            }
        }
    }
}
