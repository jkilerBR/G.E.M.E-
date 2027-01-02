package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.agent.MultiAgentAutonomyMode
import com.example.agent.MultiAgentRunState
import com.example.agent.PersistentTaskState
import com.example.agent.PersistentTaskStatus
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.TextMuted

@Composable
fun MultiAgentPanelCard(
    state: MultiAgentRunState,
    persistentTasks: List<PersistentTaskState> = emptyList(),
    onSelectMode: (MultiAgentAutonomyMode) -> Unit,
    onRunOrchestration: () -> Unit,
    onCancel: () -> Unit,
    onResumeTask: (Long) -> Unit = {},
    onCancelTask: (Long) -> Unit = {}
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Hub, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Agentes Especializados (v4.2)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                val badgeColor = if (state.isRunning) HoloCyan else EmeraldOnline
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (state.isRunning) "Ativo" else "${state.agents.size} prontos",
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MultiAgentAutonomyMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.mode == mode,
                        onClick = { onSelectMode(mode) },
                        label = { Text(mode.label, maxLines = 1) },
                        modifier = Modifier.height(48.dp).testTag("agent_mode_${mode.name.lowercase()}")
                    )
                }
            }
            Text(state.mode.description, style = MaterialTheme.typography.bodySmall, color = TextMuted)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRunOrchestration,
                    enabled = !state.isRunning,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("multi_agent_run_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Orquestrar diagnóstico", maxLines = 1)
                }
                if (state.isRunning) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("multi_agent_cancel_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Interromper execução", tint = ErrorCoral)
                    }
                }
            }

            state.agents.forEach { agent ->
                val activeColor = when (agent.status) {
                    "Executando" -> HoloCyan
                    "Concluído" -> EmeraldOnline
                    "Falha" -> ErrorCoral
                    else -> TextMuted
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(DeepSpaceSurfaceHigh)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(agent.role.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text(agent.status, style = MaterialTheme.typography.labelSmall, color = activeColor)
                    }
                    Text(
                        "${agent.role.responsibility} • ${agent.permissionsLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!agent.lastTaskSummary.isNullOrBlank()) {
                        Text(agent.lastTaskSummary, style = MaterialTheme.typography.labelSmall, color = HoloCyan)
                    }
                    if (!agent.lastError.isNullOrBlank()) {
                        Text("Erro: ${agent.lastError}", style = MaterialTheme.typography.labelSmall, color = ErrorCoral)
                    }
                }
            }

            state.lastEvaluation?.let { eval ->
                val evalColor = if (eval.passed) EmeraldOnline else com.example.ui.theme.AmberWarning
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(evalColor.copy(alpha = 0.10f))
                        .border(1.dp, evalColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (eval.passed) "Autoavaliação: Aprovada" else "Autoavaliação: Pendente/Incompleta",
                        style = MaterialTheme.typography.labelLarge,
                        color = evalColor
                    )
                    Text(
                        text = eval.confidenceNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (persistentTasks.isNotEmpty()) {
                Text(
                    text = "Tarefas persistidas (${persistentTasks.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = HoloCyan
                )
                persistentTasks.take(4).forEach { task ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(DeepSpaceSurfaceHigh)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.objective,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = "${task.status.label} • ${task.currentStepIndex}/${task.planSteps.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        if (task.status == PersistentTaskStatus.PAUSED || task.status == PersistentTaskStatus.FAILED) {
                            OutlinedButton(
                                onClick = { onResumeTask(task.taskId) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(48.dp).testTag("resume_task_${task.taskId}")
                            ) {
                                Text("Retomar", maxLines = 1)
                            }
                        }
                        if (task.status == PersistentTaskStatus.RUNNING || task.status == PersistentTaskStatus.PAUSED) {
                            Spacer(Modifier.width(4.dp))
                            OutlinedButton(
                                onClick = { onCancelTask(task.taskId) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(48.dp).testTag("cancel_task_${task.taskId}")
                            ) {
                                Text("Cancelar", maxLines = 1, color = ErrorCoral)
                            }
                        }
                    }
                }
            }
        }
    }
}
