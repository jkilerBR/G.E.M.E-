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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.agent.AgentRole
import com.example.agent.AgentRunReport
import com.example.agent.ImprovementProposal
import com.example.agent.ImprovementStatus
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.TextMuted

@Composable
internal fun AgentControlCard(
    lastReport: AgentRunReport?,
    proposals: List<ImprovementProposal>,
    toolCount: Int,
    onRunDiagnosticPlan: () -> Unit,
    onInspectImprovements: () -> Unit,
    onApplyProposal: (String) -> Unit,
    onRollbackProposal: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
            .testTag("agent_control_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Hub,
                    contentDescription = null,
                    tint = HoloCyan,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Agente Cognitivo 3.0 & Ferramentas",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$toolCount ferramentas reais • ${AgentRole.entries.size} papéis especializados",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Specialized roles sharing a single core model
            Text(
                text = AgentRole.entries.joinToString(" • ") { it.label },
                style = MaterialTheme.typography.labelSmall,
                color = HoloCyan
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRunDiagnosticPlan,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("run_agent_diagnostic_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Executar plano", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onInspectImprovements,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("inspect_improvements_button")
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Patches", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (lastReport != null) {
                Surface(
                    color = DeepSpaceSurfaceHigh,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Última execução (${lastReport.finalPhase.label} • ${lastReport.elapsedMs} ms)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = HoloCyan
                        )
                        Text(
                            text = lastReport.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        for (step in lastReport.steps.take(5)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val ok = step.status == "DONE"
                                Icon(
                                    imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = step.status,
                                    tint = if (ok) EmeraldOnline else AmberWarning,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "[${step.role.label}] ${step.toolName}: ${step.status}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (lastReport.citations.isNotEmpty()) {
                            Text(
                                text = "Referências RAG: ${lastReport.citations.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            if (proposals.isNotEmpty()) {
                HorizontalDivider(color = HoloBorder.copy(alpha = 0.6f))
                Text(
                    text = "Propostas de melhoria supervisionada",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                for (proposal in proposals.take(3)) {
                    Surface(
                        color = DeepSpaceSurfaceHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${proposal.title} (${proposal.status.label})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = proposal.testSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (proposal.testPassed) EmeraldOnline else ErrorCoral
                            )
                            Text(
                                text = proposal.unifiedDiff.lines().take(6).joinToString("\n"),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = TextMuted,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (proposal.status == ImprovementStatus.PROPOSED || proposal.status == ImprovementStatus.VERIFIED) {
                                    OutlinedButton(
                                        onClick = { onApplyProposal(proposal.id) },
                                        modifier = Modifier.testTag("apply_proposal_${proposal.id}")
                                    ) {
                                        Text("Aprovar e aplicar")
                                    }
                                }
                                if (proposal.status == ImprovementStatus.APPLIED) {
                                    OutlinedButton(
                                        onClick = { onRollbackProposal(proposal.id) },
                                        modifier = Modifier.testTag("rollback_proposal_${proposal.id}")
                                    ) {
                                        Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reverter")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
