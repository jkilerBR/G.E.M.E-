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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.NetworkUsageCategory
import com.example.data.NetworkUsageEntry
import com.example.data.NetworkUsageSnapshot
import com.example.data.NetworkUsageTracker
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.TextMuted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun NetworkUsageCard(
    snapshot: NetworkUsageSnapshot,
    onClearLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showRecentLog by rememberSaveable { mutableStateOf(false) }
    var showConfirmClear by rememberSaveable { mutableStateOf(false) }

    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            containerColor = DeepSpaceSurfaceHigh,
            title = {
                Text(
                    text = "Limpar registro de consumo?",
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "Os totais acumulados e a lista de requisições recentes serão zerados neste dispositivo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmClear = false
                        onClearLog()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorCoral),
                    modifier = Modifier.testTag("confirm_clear_network_usage_button")
                ) {
                    Text("Limpar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClear = false }) {
                    Text("Cancelar", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    Surface(
        color = DeepSpaceSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, HoloBorder, RoundedCornerShape(20.dp))
            .testTag("network_usage_card")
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
                        imageVector = Icons.Rounded.DataUsage,
                        contentDescription = null,
                        tint = HoloCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Consumo de Internet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val subtitle = if (snapshot.sinceTimestampMs > 0L) {
                            "Desde ${formatDateShort(snapshot.sinceTimestampMs)} • ${snapshot.totalRequests} req."
                        } else {
                            "Nenhuma requisição registrada ainda"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = NetworkUsageTracker.formatBytes(snapshot.totalBytes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = HoloCyan,
                    modifier = Modifier.testTag("network_usage_total_text")
                )
            }

            // Summary pills: Received vs Sent vs Requests
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UsageMetricPill(
                    icon = Icons.Rounded.ArrowDownward,
                    label = "Recebido",
                    value = NetworkUsageTracker.formatBytes(snapshot.totalReceivedBytes),
                    accent = EmeraldOnline,
                    modifier = Modifier.weight(1f)
                )
                UsageMetricPill(
                    icon = Icons.Rounded.ArrowUpward,
                    label = "Enviado",
                    value = NetworkUsageTracker.formatBytes(snapshot.totalSentBytes),
                    accent = ElectricBlueBright,
                    modifier = Modifier.weight(1f)
                )
            }

            // Category breakdown
            val activeCategories = NetworkUsageCategory.entries.filter {
                (snapshot.categoryTotals[it]?.requests ?: 0) > 0
            }
            if (activeCategories.isNotEmpty()) {
                val maxTotal = snapshot.totalBytes.coerceAtLeast(1L).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (category in activeCategories) {
                        val totals = snapshot.categoryTotals[category] ?: continue
                        val fraction = (totals.totalBytes.toFloat() / maxTotal).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = buildString {
                                        append(category.label)
                                        if (category.isEstimatedPayload) append(" (payload*)")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${NetworkUsageTracker.formatBytes(totals.totalBytes)} • ${totals.requests}x",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { fraction },
                                color = categoryAccent(category),
                                trackColor = DeepSpaceSurfaceHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }

            // Expandable recent log entries
            if (snapshot.recentEntries.isNotEmpty()) {
                HorizontalDivider(color = HoloBorder.copy(alpha = 0.6f))
                TextButton(
                    onClick = { showRecentLog = !showRecentLog },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("toggle_network_usage_history")
                ) {
                    Text(
                        text = if (showRecentLog) {
                            "Ocultar registro recente"
                        } else {
                            "Ver últimas requisições (${snapshot.recentEntries.size})"
                        },
                        color = HoloCyan,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showRecentLog) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showRecentLog) "Ocultar lista" else "Mostrar lista",
                        tint = HoloCyan
                    )
                }

                if (showRecentLog) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (entry in snapshot.recentEntries.take(12)) {
                            NetworkUsageEntryRow(entry = entry)
                        }
                    }
                }
            }

            Text(
                text = "* Pesquisas web, imagens e GitHub medem os bytes exatos trafegados. Gemini IA e Firestore registram o tamanho UTF-8 real do conteúdo enviado/recebido (sem cabeçalhos TLS/HTTP ocultos pelo SDK).",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = { showConfirmClear = true },
                    enabled = snapshot.totalRequests > 0,
                    modifier = Modifier.testTag("clear_network_usage_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Limpar registro")
                }
            }
        }
    }
}

@Composable
private fun UsageMetricPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = DeepSpaceSurfaceHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NetworkUsageEntryRow(entry: NetworkUsageEntry) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DeepSpaceSurfaceHigh.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (entry.succeeded) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = if (entry.succeeded) "Concluída" else "Falha",
            tint = if (entry.succeeded) EmeraldOnline else ErrorCoral,
            modifier = Modifier.size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${formatTimeShort(entry.timestampMs)} • ${entry.category.label} • ${entry.durationMs} ms",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = NetworkUsageTracker.formatBytes(entry.totalBytes),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = if (entry.isEstimatedPayload) MaterialTheme.colorScheme.onSurfaceVariant else HoloCyan
            )
            Text(
                text = "↓${NetworkUsageTracker.formatBytes(entry.bytesReceived)}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}

private fun categoryAccent(category: NetworkUsageCategory): Color = when (category) {
    NetworkUsageCategory.GEMINI_AI -> HoloCyan
    NetworkUsageCategory.WEB_SEARCH -> EmeraldOnline
    NetworkUsageCategory.IMAGE_GEN -> ElectricBlueBright
    NetworkUsageCategory.CLOUD_SYNC -> Color(0xFFB388FF)
    NetworkUsageCategory.UPDATES -> Color(0xFFFFB74D)
    NetworkUsageCategory.MODEL_DOWNLOAD -> Color(0xFF4DD0E1)
}

private fun formatDateShort(tsMs: Long): String {
    val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR"))
    return fmt.format(Date(tsMs))
}

private fun formatTimeShort(tsMs: Long): String {
    val fmt = SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR"))
    return fmt.format(Date(tsMs))
}
