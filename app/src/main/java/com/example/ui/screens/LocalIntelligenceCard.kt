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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.cognitive.OfflineIntelligenceEngine
import com.example.localai.HybridRouterState
import com.example.localai.LocalEngineStatus
import com.example.localai.LocalResourceSnapshot
import com.example.localai.ModelCatalogEntry
import com.example.localai.ModelDownloadProgress
import com.example.model.LocalModelItem
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.DeepSpaceSurfaceHigh
import com.example.ui.theme.DeepSpaceSurfaceHighest
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.TextMuted

@Composable
fun LocalIntelligenceCard(
    routerState: HybridRouterState,
    engineStatus: LocalEngineStatus,
    loadedModelName: String?,
    lastEngineError: String?,
    resourceSnapshot: LocalResourceSnapshot,
    installedModels: List<LocalModelItem>,
    catalog: List<ModelCatalogEntry>,
    downloadProgress: ModelDownloadProgress,
    onInstallCatalogModel: (ModelCatalogEntry) -> Unit,
    onCancelDownload: () -> Unit,
    onImportModel: () -> Unit,
    onSelectModel: (Long) -> Unit,
    onDeleteModel: (LocalModelItem) -> Unit,
    onTestInference: () -> Unit,
    onUnloadEngine: () -> Unit
) {
    var pendingDownload by remember { mutableStateOf<ModelCatalogEntry?>(null) }

    val statusColor = when (engineStatus) {
        LocalEngineStatus.READY -> EmeraldOnline
        LocalEngineStatus.LOADING, LocalEngineStatus.GENERATING -> HoloCyan
        LocalEngineStatus.ERROR -> ErrorCoral
        LocalEngineStatus.UNLOADED -> TextMuted
    }

    pendingDownload?.let { entry ->
        val sizeMb = entry.exactSizeBytes / (1024L * 1024L)
        AlertDialog(
            onDismissRequest = { pendingDownload = null },
            containerColor = DeepSpaceSurface,
            title = { Text("Autorizar download do modelo?", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    "Modelo: ${entry.displayName}\nTamanho real: ${OfflineIntelligenceEngine.formatMb(sizeMb)}\nRAM estimada: ${entry.estimatedRamMb} MB\nFonte: Hugging Face (litert-community, Apache 2.0, sem login).\n\nO download usa internet e fica armazenado somente neste aparelho.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDownload = null
                        onInstallCatalogModel(entry)
                    },
                    modifier = Modifier.testTag("confirm_model_download_button")
                ) { Text("Autorizar e baixar") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDownload = null }) { Text("Cancelar") }
            }
        )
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
                        text = "Inteligência Local (LiteRT-LM)",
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
                    Text(engineStatus.label, style = MaterialTheme.typography.labelSmall, color = statusColor)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(DeepSpaceSurfaceHigh)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Modo ativo: ${routerState.label}", style = MaterialTheme.typography.labelMedium, color = HoloCyan)
                Text(
                    "Modelo carregado: ${loadedModelName ?: "Nenhum"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "RAM livre: ${OfflineIntelligenceEngine.formatMb(resourceSnapshot.availableRamMb)} / ${OfflineIntelligenceEngine.formatMb(resourceSnapshot.totalRamMb)} • Disco: ${OfflineIntelligenceEngine.formatMb(resourceSnapshot.freeStorageMb)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "CPU: ${resourceSnapshot.cpuCores} núcleos (${resourceSnapshot.primaryAbi}) • Térmico: ${resourceSnapshot.thermalStatusLabel} • LiteRT-LM nativo: ${if (resourceSnapshot.supportsNativeLiteRt) "compatível" else "incompatível"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (resourceSnapshot.supportsNativeLiteRt) EmeraldOnline else ErrorCoral
                )
                if (resourceSnapshot.lastLatencyMs > 0L) {
                    Text(
                        "Última inferência local: ${resourceSnapshot.lastLatencyMs} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }

            if (!lastEngineError.isNullOrBlank()) {
                Text(
                    text = "Erro do motor: $lastEngineError",
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorCoral
                )
            }

            if (downloadProgress.isDownloading) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = downloadProgress.statusText ?: "Baixando...",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoloCyan
                        )
                        TextButton(onClick = onCancelDownload) {
                            Text("Cancelar", color = ErrorCoral)
                        }
                    }
                    LinearProgressIndicator(
                        progress = { downloadProgress.fraction },
                        color = HoloCyan,
                        trackColor = DeepSpaceSurfaceHighest,
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onImportModel,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("local_ai_import_button")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Importar", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onTestInference,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("local_ai_test_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Testar", maxLines = 1)
                }
                if (engineStatus == LocalEngineStatus.READY || engineStatus == LocalEngineStatus.GENERATING) {
                    OutlinedButton(
                        onClick = onUnloadEngine,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("local_ai_unload_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Descarregar modelo", tint = AmberWarning)
                    }
                }
            }

            Text("Modelos disponíveis para instalar (requer autorização)", style = MaterialTheme.typography.labelMedium, color = HoloCyan)
            catalog.forEach { entry ->
                val sizeMb = entry.exactSizeBytes / (1024L * 1024L)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(DeepSpaceSurfaceHigh)
                        .border(1.dp, HoloBorder, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.displayName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "${OfflineIntelligenceEngine.formatMb(sizeMb)} • ${entry.quantization} • est. ${entry.estimatedRamMb} MB RAM",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    OutlinedButton(
                        onClick = { pendingDownload = entry },
                        enabled = !downloadProgress.isDownloading,
                        modifier = Modifier.height(48.dp).testTag("install_model_${entry.id}")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = "Instalar ${entry.displayName}", modifier = Modifier.size(18.dp))
                    }
                }
            }

            Text("Modelos instalados neste aparelho", style = MaterialTheme.typography.labelMedium, color = HoloCyan)
            if (installedModels.isEmpty()) {
                Text(
                    "Nenhum modelo instalado ainda. Instale ou importe um arquivo .litertlm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                installedModels.forEach { model ->
                    val sizeMb = model.sizeBytes / (1024L * 1024L)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(DeepSpaceSurfaceHigh)
                            .border(1.dp, if (model.isSelected) HoloCyan else HoloBorder, RoundedCornerShape(12.dp))
                            .clickable { onSelectModel(model.id) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (model.isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (model.isSelected) HoloCyan else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(model.displayName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "${model.format} • ${OfflineIntelligenceEngine.formatMb(sizeMb)} • RAM ~${model.estimatedRamMb} MB • SHA: ${model.sha256Prefix.ifBlank { "n/d" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteModel(model) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remover modelo", tint = ErrorCoral)
                        }
                    }
                }
            }
        }
    }
}
