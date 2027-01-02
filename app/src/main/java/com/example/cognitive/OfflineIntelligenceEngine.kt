package com.example.cognitive

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.provider.OpenableColumns
import com.example.data.AppDatabase
import com.example.data.LocalModelEntity
import com.example.model.DeviceResourceProfile
import com.example.model.LocalModelCompatibility
import com.example.model.LocalModelItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Result of attempting inference on an installed local model.
 * Never fabricates LLM responses when no real local runtime is linked.
 */
sealed interface LocalInferenceResult {
    data class Success(val text: String, val modelName: String, val latencyMs: Long) : LocalInferenceResult
    data class RuntimeUnavailable(val reason: String) : LocalInferenceResult
    data class Error(val message: String) : LocalInferenceResult
}

interface LocalInferenceEngine {
    val isRuntimeAvailable: Boolean
    val runtimeDescription: String
    suspend fun generate(prompt: String, model: LocalModelItem): LocalInferenceResult
}

/**
 * Honest runtime adapter reporting whether a native quantized inference library
 * (e.g., llama.cpp / MediaPipe LLM Inference / LiteRT-LM) is actually bundled in this APK.
 */
class AndroidLocalInferenceAdapter : LocalInferenceEngine {
    override val isRuntimeAvailable: Boolean = runCatching {
        javaClass.classLoader?.getResource("com/google/ai/edge/litertlm/Engine.class") != null
    }.getOrDefault(false)

    override val runtimeDescription: String
        get() = if (isRuntimeAvailable) {
            "Runtime LiteRT-LM 0.21.0 integrado (suporta modelos .litertlm arm64-v8a / x86_64 sem internet)."
        } else {
            "Nenhum motor nativo de inferência LLM (LiteRT-LM / llama.cpp / MediaPipe GenAI) está empacotado neste ambiente. " +
                "O gerenciamento de arquivos de modelo e a recuperação de memória local funcionam integralmente offline."
        }

    override suspend fun generate(prompt: String, model: LocalModelItem): LocalInferenceResult {
        if (!isRuntimeAvailable) {
            return LocalInferenceResult.RuntimeUnavailable(runtimeDescription)
        }
        return LocalInferenceResult.RuntimeUnavailable(
            "Use LocalLanguageModelEngine.generateStreaming() com o arquivo .litertlm instalado para '${model.displayName}'."
        )
    }
}

/**
 * Offline Intelligence Mode (OIM) resource profiler and local model manager.
 */
class OfflineIntelligenceEngine(
    private val context: Context,
    private val db: AppDatabase,
    val inferenceEngine: LocalInferenceEngine = AndroidLocalInferenceAdapter()
) {
    private val modelsDir: File by lazy {
        File(context.filesDir, "models").apply { mkdirs() }
    }

    fun profileDevice(): DeviceResourceProfile {
        val am = context.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(memInfo) }
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availableRamMb = memInfo.availMem / (1024L * 1024L)

        val freeStorageMb = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
        }.getOrDefault(0L)

        val thermalLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(PowerManager::class.java)
            when (runCatching { pm?.currentThermalStatus }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)) {
                PowerManager.THERMAL_STATUS_NONE -> "Normal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Aquecimento leve"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderado"
                PowerManager.THERMAL_STATUS_SEVERE -> "Elevado"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Crítico"
                else -> "Normal"
            }
        } else {
            "Normal"
        }

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempCelsius = if (tempTenths > 0) tempTenths / 10f else 0f

        val recommendedMaxMb = (availableRamMb * 0.45).toInt().coerceIn(0, 4096)

        return DeviceResourceProfile(
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            isLowMemory = memInfo.lowMemory,
            freeStorageMb = freeStorageMb,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "desconhecido" },
            thermalStatusLabel = thermalLabel,
            batteryTempCelsius = tempCelsius,
            recommendedMaxModelMb = recommendedMaxMb,
            runtimeEngineAvailable = inferenceEngine.isRuntimeAvailable,
            runtimeStatusMessage = inferenceEngine.runtimeDescription
        )
    }

    fun evaluateCompatibility(model: LocalModelItem, profile: DeviceResourceProfile): LocalModelCompatibility {
        if (!model.isAvailable || model.sizeBytes <= 0L) return LocalModelCompatibility.INVALID_FILE
        return when {
            profile.availableRamMb > 0 && model.estimatedRamMb > profile.availableRamMb * 0.85 ->
                LocalModelCompatibility.INSUFFICIENT_RAM
            profile.availableRamMb > 0 && model.estimatedRamMb > profile.availableRamMb * 0.55 ->
                LocalModelCompatibility.TIGHT_RAM
            else -> LocalModelCompatibility.COMPATIBLE
        }
    }

    /**
     * Registers metadata for a user-selected local model file (SAF URI) without copying huge
     * multi-GB weights into RAM. Validates extension & header bytes when readable.
     */
    suspend fun registerModelFromUri(uri: Uri): Result<LocalModelItem> = withContext(Dispatchers.IO) {
        runCatching {
            var displayName = "modelo_local.gguf"
            var sizeBytes = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                }
            }

            val ext = displayName.substringAfterLast('.', "").uppercase()
            val format = when (ext) {
                "GGUF" -> "GGUF"
                "TASK" -> "TASK"
                "TFLITE" -> "TFLITE"
                "ONNX" -> "ONNX"
                "BIN" -> "BIN"
                else -> "DESCONHECIDO"
            }

            var headerShaPrefix = ""
            var headerMagicOk = true
            context.contentResolver.openInputStream(uri)?.use { input ->
                val sample = ByteArray(4096)
                val read = input.read(sample)
                if (read > 0) {
                    val slice = sample.copyOf(read)
                    if (format == "GGUF" && read >= 4) {
                        headerMagicOk = slice[0] == 'G'.code.toByte() &&
                            slice[1] == 'G'.code.toByte() &&
                            slice[2] == 'U'.code.toByte() &&
                            slice[3] == 'F'.code.toByte()
                    }
                    headerShaPrefix = MessageDigest.getInstance("SHA-256")
                        .digest(slice)
                        .take(6)
                        .joinToString("") { "%02x".format(it) }
                }
            }

            val quant = detectQuantization(displayName)
            val estRamMb = ((sizeBytes / (1024L * 1024L)) * 1.25).toInt().coerceAtLeast(256)
            val entity = LocalModelEntity(
                displayName = displayName,
                filePath = uri.toString(),
                format = format,
                quantization = quant,
                sizeBytes = sizeBytes,
                estimatedRamMb = estRamMb,
                contextLength = if (estRamMb > 1500) 4096 else 2048,
                isSelected = true,
                isAvailable = headerMagicOk && format != "DESCONHECIDO",
                sha256Prefix = headerShaPrefix,
                lastCheckedAtMs = System.currentTimeMillis()
            )
            db.localModelDao().clearSelection()
            val id = db.localModelDao().upsert(entity)
            entity.copy(id = id).toDomain()
        }
    }

    suspend fun scanBundledModelsDirectory(): Int = withContext(Dispatchers.IO) {
        val files = modelsDir.listFiles().orEmpty()
        var found = 0
        for (file in files) {
            if (!file.isFile) continue
            val ext = file.extension.uppercase()
            if (ext !in setOf("GGUF", "TASK", "TFLITE", "ONNX", "BIN")) continue
            val prefix = runCatching {
                FileInputStream(file).use { input ->
                    val buf = ByteArray(4096)
                    val n = input.read(buf)
                    if (n > 0) {
                        MessageDigest.getInstance("SHA-256")
                            .digest(buf.copyOf(n))
                            .take(6)
                            .joinToString("") { "%02x".format(it) }
                    } else ""
                }
            }.getOrDefault("")
            val estRamMb = ((file.length() / (1024L * 1024L)) * 1.25).toInt().coerceAtLeast(256)
            db.localModelDao().upsert(
                LocalModelEntity(
                    displayName = file.name,
                    filePath = file.absolutePath,
                    format = ext,
                    quantization = detectQuantization(file.name),
                    sizeBytes = file.length(),
                    estimatedRamMb = estRamMb,
                    contextLength = if (estRamMb > 1500) 4096 else 2048,
                    isSelected = false,
                    isAvailable = true,
                    sha256Prefix = prefix,
                    lastCheckedAtMs = System.currentTimeMillis()
                )
            )
            found++
        }
        found
    }

    companion object {
        fun detectQuantization(name: String): String {
            val match = Regex("(?i)(Q[2-8]_[A-Z0-9_]+|INT4|INT8|FP16|FP32)").find(name)
            return match?.value?.uppercase() ?: "Padrão"
        }

        fun formatMb(mb: Long): String =
            if (mb >= 1024L) String.format("%.1f GB", mb / 1024.0) else "$mb MB"
    }
}

fun LocalModelEntity.toDomain(): LocalModelItem = LocalModelItem(
    id = id,
    displayName = displayName,
    filePath = filePath,
    format = format,
    quantization = quantization,
    sizeBytes = sizeBytes,
    estimatedRamMb = estimatedRamMb,
    contextLength = contextLength,
    isSelected = isSelected,
    isAvailable = isAvailable,
    sha256Prefix = sha256Prefix,
    lastCheckedAtMs = lastCheckedAtMs
)
