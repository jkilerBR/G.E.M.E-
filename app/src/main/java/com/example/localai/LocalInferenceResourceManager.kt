package com.example.localai

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import com.example.model.LocalModelItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

data class LocalResourceSnapshot(
    val totalRamMb: Long = 0L,
    val availableRamMb: Long = 0L,
    val isLowMemory: Boolean = false,
    val freeStorageMb: Long = 0L,
    val cpuCores: Int = 1,
    val primaryAbi: String = "desconhecido",
    val supportsNativeLiteRt: Boolean = false,
    val thermalStatusCode: Int = 0,
    val thermalStatusLabel: String = "Normal",
    val batteryPercent: Int = -1,
    val batteryTempCelsius: Float = 0f,
    val lastLatencyMs: Long = 0L,
    val consecutiveFailures: Int = 0,
    val shouldUnloadForSafety: Boolean = false,
    val safetyReason: String? = null
)

data class ModelLoadCheckResult(
    val allowed: Boolean,
    val reason: String? = null
)

/**
 * Monitors real device hardware telemetry (RAM, storage, thermal state, battery,
 * ABI compatibility, inference latency and error rate) to prevent loading
 * incompatible local LLM weights or freezing the UI.
 */
class LocalInferenceResourceManager(
    private val context: Context
) {
    private val _snapshot = MutableStateFlow(LocalResourceSnapshot())
    val snapshot: StateFlow<LocalResourceSnapshot> = _snapshot.asStateFlow()

    init {
        captureSnapshot()
    }

    private var lastLatencyMs: Long = 0L
    private var consecutiveFailures: Int = 0

    fun captureSnapshot(): LocalResourceSnapshot {
        val am = context.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(memInfo) }
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)

        val freeStorageMb = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
        }.getOrDefault(0L)

        val abis = Build.SUPPORTED_ABIS.orEmpty().toList()
        val primaryAbi = abis.firstOrNull().orEmpty().ifBlank { "desconhecido" }
        val abiSupported = abis.any { it == "arm64-v8a" || it == "x86_64" }

        val thermalCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(PowerManager::class.java)
            runCatching { pm?.currentThermalStatus }.getOrDefault(PowerManager.THERMAL_STATUS_NONE) ?: 0
        } else 0
        val thermalLabel = when (thermalCode) {
            0 -> "Normal"
            1 -> "Aquecimento leve"
            2 -> "Moderado"
            3 -> "Elevado"
            4 -> "Crítico"
            5 -> "Emergência"
            else -> "Normal"
        }

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else -1
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempCelsius = if (tempTenths > 0) tempTenths / 10f else 0f

        val (shouldUnload, safetyReason) = when {
            memInfo.lowMemory -> true to "Sistema em memória baixa (lowMemory)."
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalCode >= PowerManager.THERMAL_STATUS_SEVERE ->
                true to "Temperatura elevada ($thermalLabel): descarregando modelo por segurança."
            consecutiveFailures >= MAX_CONSECUTIVE_FAILURES ->
                true to "Falhas consecutivas de inferência ($consecutiveFailures): descarregando motor."
            else -> false to null
        }

        return LocalResourceSnapshot(
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            isLowMemory = memInfo.lowMemory,
            freeStorageMb = freeStorageMb,
            cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            primaryAbi = primaryAbi,
            supportsNativeLiteRt = abiSupported,
            thermalStatusCode = thermalCode,
            thermalStatusLabel = thermalLabel,
            batteryPercent = pct,
            batteryTempCelsius = tempCelsius,
            lastLatencyMs = lastLatencyMs,
            consecutiveFailures = consecutiveFailures,
            shouldUnloadForSafety = shouldUnload,
            safetyReason = safetyReason
        ).also { _snapshot.value = it }
    }

    fun evaluateModelLoad(model: LocalModelItem): ModelLoadCheckResult {
        val snap = captureSnapshot()
        if (!snap.supportsNativeLiteRt) {
            return ModelLoadCheckResult(
                allowed = false,
                reason = "Arquitetura ${snap.primaryAbi} não suportada pelo runtime nativo LiteRT-LM (requer arm64-v8a ou x86_64)."
            )
        }
        val ext = model.format.uppercase()
        if (ext !in SUPPORTED_LITERTLM_FORMATS) {
            return ModelLoadCheckResult(
                allowed = false,
                reason = "Formato .$ext incompatível com LiteRT-LM. Use arquivos .litertlm."
            )
        }
        val fileExists = model.filePath.startsWith("content://") || File(model.filePath).let { it.exists() && it.length() > 0L }
        if (!model.isAvailable || !fileExists) {
            return ModelLoadCheckResult(
                allowed = false,
                reason = "Arquivo do modelo '${model.displayName}' ausente ou inválido."
            )
        }
        if (snap.isLowMemory) {
            return ModelLoadCheckResult(
                allowed = false,
                reason = "RAM insuficiente no momento (${snap.availableRamMb} MB livres; alerta lowMemory do Android)."
            )
        }
        if (snap.availableRamMb > 0L && model.estimatedRamMb > (snap.availableRamMb * 0.85)) {
            return ModelLoadCheckResult(
                allowed = false,
                reason = "O modelo requer ~${model.estimatedRamMb} MB de RAM, mas há apenas ${snap.availableRamMb} MB livres."
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && snap.thermalStatusCode >= PowerManager.THERMAL_STATUS_SEVERE) {
            return ModelLoadCheckResult(
                allowed = false,
                reason = "Dispositivo com estado térmico '${snap.thermalStatusLabel}'. Aguarde esfriar para carregar o modelo."
            )
        }
        return ModelLoadCheckResult(allowed = true)
    }

    fun recordInferenceSuccess(latencyMs: Long) {
        lastLatencyMs = latencyMs
        consecutiveFailures = 0
        captureSnapshot()
    }

    fun recordInferenceFailure() {
        consecutiveFailures++
        captureSnapshot()
    }

    fun resetFailureCounter() {
        consecutiveFailures = 0
        captureSnapshot()
    }

    companion object {
        val SUPPORTED_LITERTLM_FORMATS = setOf("LITERTLM", "TASK")
        const val MAX_CONSECUTIVE_FAILURES = 3
    }
}
