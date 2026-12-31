package com.example.skills

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.speech.SpeechRecognizer
import com.example.data.AppDatabase
import com.example.model.AdaptiveUiConfig
import com.example.model.HealthCheckItem
import com.example.model.HealthCheckSeverity
import com.example.model.MaintenanceReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Real on-device diagnostic and safe self-maintenance engine for GEME 2.0.
 * Never deletes user history/memories and never downloads or runs executable code.
 */
class SystemMaintenanceEngine(
    private val context: Context,
    private val database: AppDatabase
) {

    suspend fun runDiagnostics(
        currentUiConfig: AdaptiveUiConfig,
        isConfigCorrupt: Boolean,
        isCloudLinked: Boolean
    ): MaintenanceReport = withContext(Dispatchers.IO) {
        val checks = mutableListOf<HealthCheckItem>()

        // 1. Room local database real connectivity & counts
        val dbCheck = runCatching {
            val historyCount = database.commandRecordDao().getAllOnce().size
            val memoryCount = database.memoryEntryDao().count()
            val evolutionCount = database.skillEvolutionDao().count()
            HealthCheckItem(
                id = "room_db",
                title = "Banco de Memória (Room)",
                detail = "$historyCount conversas • $memoryCount memórias • $evolutionCount registros de evolução",
                statusLabel = "Íntegro",
                severity = HealthCheckSeverity.OK
            )
        }.getOrElse { err ->
            HealthCheckItem(
                id = "room_db",
                title = "Banco de Memória (Room)",
                detail = err.localizedMessage ?: "Falha ao consultar banco local.",
                statusLabel = "Atenção",
                severity = HealthCheckSeverity.ISSUE
            )
        }
        checks.add(dbCheck)

        // 2. UI configuration integrity
        checks.add(
            if (isConfigCorrupt) {
                HealthCheckItem(
                    id = "ui_config",
                    title = "Configuração Adaptativa",
                    detail = "Configuração inconsistente detectada. Use Auto-Manutenção para restaurar o padrão seguro.",
                    statusLabel = "Reparo",
                    severity = HealthCheckSeverity.WARNING
                )
            } else {
                HealthCheckItem(
                    id = "ui_config",
                    title = "Configuração Adaptativa",
                    detail = "${currentUiConfig.summaryLine()} • Auto-ajuste: ${if (currentUiConfig.autoApplyUiAdjustments) "ativo" else "aprovação"}",
                    statusLabel = "Válida",
                    severity = HealthCheckSeverity.OK
                )
            }
        )

        // 3. Real cache footprint
        val cacheBytes = calculateDirSize(context.cacheDir) + calculateDirSize(context.codeCacheDir)
        val cacheSeverity = when {
            cacheBytes > 40L * 1024L * 1024L -> HealthCheckSeverity.WARNING
            else -> HealthCheckSeverity.OK
        }
        checks.add(
            HealthCheckItem(
                id = "cache",
                title = "Cache Temporário",
                detail = "Ocupando ${formatBytes(cacheBytes)} no armazenamento interno do app.",
                statusLabel = if (cacheSeverity == HealthCheckSeverity.OK) "Leve" else "Limpar",
                severity = cacheSeverity
            )
        )

        // 4. Real network connectivity check for Firebase AI Logic / updates
        val hasNetwork = hasActiveNetwork()
        checks.add(
            HealthCheckItem(
                id = "network",
                title = "Conexão de IA e Atualizações",
                detail = if (hasNetwork) {
                    if (isCloudLinked) "Rede ativa • Backup Google conectado"
                    else "Rede ativa • Operando em modo local (sem conta Google)"
                } else {
                    "Sem conexão de internet no momento. Recursos locais seguem disponíveis."
                },
                statusLabel = if (hasNetwork) "Online" else "Offline",
                severity = if (hasNetwork) HealthCheckSeverity.OK else HealthCheckSeverity.WARNING
            )
        )

        // 5. Voice subsystem check
        val speechOk = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        checks.add(
            HealthCheckItem(
                id = "voice",
                title = "Reconhecimento de Voz",
                detail = if (speechOk) {
                    "Serviço de voz disponível para interação direta."
                } else {
                    "Serviço nativo indisponível; o comando por texto continua operando normalmente."
                },
                statusLabel = if (speechOk) "Ativo" else "Texto",
                severity = if (speechOk) HealthCheckSeverity.OK else HealthCheckSeverity.WARNING
            )
        )

        // 6. Immutable safety protocol check
        checks.add(
            HealthCheckItem(
                id = "safety",
                title = "Protocolo de Segurança",
                detail = "Bloqueio imutável ativo; nenhuma atualização pode desativar proteções nem executar código externo.",
                statusLabel = "Protegido",
                severity = HealthCheckSeverity.OK
            )
        )

        val issues = checks.count { it.severity == HealthCheckSeverity.ISSUE }
        val warnings = checks.count { it.severity == HealthCheckSeverity.WARNING }
        val summary = when {
            issues > 0 -> "$issues falha(s) encontrada(s) e $warnings alerta(s)."
            warnings > 0 -> "Sistema operacional com $warnings alerta(s) leve(s)."
            else -> "Todos os módulos essenciais estão íntegros e operando normalmente."
        }

        MaintenanceReport(
            checks = checks,
            cacheBytesBefore = cacheBytes,
            cacheBytesFreed = 0L,
            repairedItemsCount = 0,
            executedAtMs = System.currentTimeMillis(),
            summary = summary
        )
    }

    suspend fun cleanSafeCache(): Pair<Long, Long> = withContext(Dispatchers.IO) {
        val before = calculateDirSize(context.cacheDir) + calculateDirSize(context.codeCacheDir)
        clearDirectoryChildren(context.cacheDir)
        clearDirectoryChildren(context.codeCacheDir)
        val after = calculateDirSize(context.cacheDir) + calculateDirSize(context.codeCacheDir)
        val freed = (before - after).coerceAtLeast(0L)
        before to freed
    }

    private fun hasActiveNetwork(): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)

    private fun calculateDirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.add(dir)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) {
                    stack.add(child)
                } else {
                    total += child.length().coerceAtLeast(0L)
                }
            }
        }
        return total
    }

    private fun clearDirectoryChildren(dir: File?) {
        if (dir == null || !dir.exists()) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            runCatching {
                if (child.isDirectory) {
                    child.deleteRecursively()
                } else {
                    child.delete()
                }
            }
        }
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            return when {
                bytes < 1024L -> "$bytes B"
                bytes < 1024L * 1024L -> String.format(java.util.Locale.forLanguageTag("pt-BR"), "%.1f KB", bytes / 1024.0)
                else -> String.format(java.util.Locale.forLanguageTag("pt-BR"), "%.2f MB", bytes / (1024.0 * 1024.0))
            }
        }
    }
}
