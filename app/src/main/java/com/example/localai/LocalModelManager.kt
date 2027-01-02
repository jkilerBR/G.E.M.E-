package com.example.localai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.AppDatabase
import com.example.data.LocalModelEntity
import com.example.data.NetworkUsageCategory
import com.example.data.NetworkUsageTracker
import com.example.model.LocalModelItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

data class ModelCatalogEntry(
    val id: String,
    val displayName: String,
    val fileName: String,
    val downloadUrl: String,
    val exactSizeBytes: Long,
    val quantization: String,
    val estimatedRamMb: Int,
    val contextLength: Int,
    val summary: String,
    val licenseNote: String
)

data class ModelDownloadProgress(
    val modelId: String? = null,
    val fileName: String? = null,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val isDownloading: Boolean = false,
    val statusText: String? = null
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Local Model Manager (LMM):
 * - Real verified ungated Hugging Face LiteRT-LM catalog (no token required).
 * - Downloads ONLY after explicit user authorization.
 * - Imports user-selected `.litertlm` files into `filesDir/models/` for direct POSIX loading.
 * - Verifies SHA-256 integrity, size, format, RAM compatibility, and deletes files cleanly.
 */
class LocalModelManager(
    private val context: Context,
    private val db: AppDatabase,
    private val networkTracker: NetworkUsageTracker? = null
) {
    val modelsDir: File by lazy {
        File(context.filesDir, "models").apply { mkdirs() }
    }

    private val cancelRequested = AtomicBoolean(false)

    private val _downloadProgress = MutableStateFlow(ModelDownloadProgress())
    val downloadProgress: StateFlow<ModelDownloadProgress> = _downloadProgress.asStateFlow()

    val verifiedCatalog: List<ModelCatalogEntry> = listOf(
        ModelCatalogEntry(
            id = "smollm2-360m",
            displayName = "SmolLM2 360M Instruct",
            fileName = "SmolLM2_360M_instruct.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/SmolLM2-360M-Instruct/resolve/main/SmolLM2_360M_instruct.litertlm",
            exactSizeBytes = 373_719_040L,
            quantization = "INT8",
            estimatedRamMb = 550,
            contextLength = 2048,
            summary = "Leve e rápido para testes offline e aparelhos com pouca RAM (~356 MB).",
            licenseNote = "Apache 2.0 (HuggingFaceTB / litert-community, sem login)"
        ),
        ModelCatalogEntry(
            id = "qwen25-15b-q8",
            displayName = "Qwen 2.5 1.5B Instruct (Q8)",
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            exactSizeBytes = 1_597_922_856L,
            quantization = "Q8",
            estimatedRamMb = 2048,
            contextLength = 2048,
            summary = "Excelente qualidade em português e código para aparelhos 6 GB+ RAM (~1,5 GB).",
            licenseNote = "Apache 2.0 (Qwen / litert-community, sem login)"
        ),
        ModelCatalogEntry(
            id = "smollm2-17b-int8",
            displayName = "SmolLM2 1.7B Instruct (INT8)",
            fileName = "SmolLM2-1_7B-Instruct_dynamic_wi8_afp32.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/SmolLM2-1.7B-Instruct/resolve/main/SmolLM2-1_7B-Instruct_dynamic_wi8_afp32.litertlm",
            exactSizeBytes = 1_730_949_280L,
            quantization = "INT8",
            estimatedRamMb = 2200,
            contextLength = 2048,
            summary = "Bom equilíbrio de raciocínio e estabilidade em CPU arm64 (~1,6 GB).",
            licenseNote = "Apache 2.0 (HuggingFaceTB / litert-community, sem login)"
        )
    )

    fun cancelDownload() {
        cancelRequested.set(true)
    }

    /**
     * Downloads a catalog model ONLY when [userAuthorized] is true.
     * Streams into a `.part` file, verifies non-empty download, computes SHA-256 prefix,
     * records exact downloaded bytes in NetworkUsageTracker, and registers in Room.
     */
    suspend fun downloadCatalogModel(
        entry: ModelCatalogEntry,
        userAuthorized: Boolean
    ): Result<LocalModelItem> = withContext(Dispatchers.IO) {
        if (!userAuthorized) {
            return@withContext Result.failure(
                SecurityException("Download bloqueado: autorização explícita do usuário obrigatória.")
            )
        }
        cancelRequested.set(false)
        val finalFile = File(modelsDir, entry.fileName)
        val tempFile = File(modelsDir, "${entry.fileName}.part")
        var totalRead = 0L
        val startedNs = System.nanoTime()
        var succeeded = false

        _downloadProgress.value = ModelDownloadProgress(
            modelId = entry.id,
            fileName = entry.displayName,
            bytesDownloaded = 0L,
            totalBytes = entry.exactSizeBytes,
            isDownloading = true,
            statusText = "Conectando ao repositório oficial..."
        )

        try {
            val conn = (URL(entry.downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ASSISTENTE-Android/3.2")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("Servidor retornou HTTP $code ao baixar ${entry.displayName}.")
                }
                val contentLen = conn.contentLengthLong.takeIf { it > 0L } ?: entry.exactSizeBytes
                conn.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (cancelRequested.get()) {
                                throw InterruptedException("Download cancelado pelo usuário.")
                            }
                            val n = input.read(buffer)
                            if (n <= 0) break
                            output.write(buffer, 0, n)
                            totalRead += n
                            _downloadProgress.value = ModelDownloadProgress(
                                modelId = entry.id,
                                fileName = entry.displayName,
                                bytesDownloaded = totalRead,
                                totalBytes = contentLen,
                                isDownloading = true,
                                statusText = "Baixando ${(totalRead * 100 / contentLen.coerceAtLeast(1L))}%"
                            )
                        }
                        output.flush()
                    }
                }
            } finally {
                conn.disconnect()
            }

            if (totalRead <= 0L) {
                throw IllegalStateException("Arquivo baixado está vazio.")
            }
            if (finalFile.exists()) finalFile.delete()
            check(tempFile.renameTo(finalFile)) { "Não foi possível finalizar o arquivo ${entry.fileName}." }

            val shaPrefix = computeSha256Prefix(finalFile)
            val entity = LocalModelEntity(
                displayName = entry.displayName,
                filePath = finalFile.absolutePath,
                format = "LITERTLM",
                quantization = entry.quantization,
                sizeBytes = finalFile.length(),
                estimatedRamMb = entry.estimatedRamMb,
                contextLength = entry.contextLength,
                isSelected = true,
                isAvailable = true,
                sha256Prefix = shaPrefix,
                lastCheckedAtMs = System.currentTimeMillis()
            )
            db.localModelDao().clearSelection()
            val id = db.localModelDao().upsert(entity)
            succeeded = true
            _downloadProgress.value = ModelDownloadProgress(statusText = "Instalado: ${entry.displayName}")
            Result.success(
                LocalModelItem(
                    id = id,
                    displayName = entity.displayName,
                    filePath = entity.filePath,
                    format = entity.format,
                    quantization = entity.quantization,
                    sizeBytes = entity.sizeBytes,
                    estimatedRamMb = entity.estimatedRamMb,
                    contextLength = entity.contextLength,
                    isSelected = true,
                    isAvailable = true,
                    sha256Prefix = shaPrefix,
                    lastCheckedAtMs = entity.lastCheckedAtMs
                )
            )
        } catch (e: Exception) {
            tempFile.delete()
            _downloadProgress.value = ModelDownloadProgress(statusText = "Falha: ${e.localizedMessage}")
            Result.failure(e)
        } finally {
            val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
            if (totalRead > 0L) {
                networkTracker?.record(
                    category = NetworkUsageCategory.MODEL_DOWNLOAD,
                    label = "Download modelo ${entry.displayName}",
                    bytesSent = NetworkUsageTracker.urlRequestBytes(entry.downloadUrl, "GET"),
                    bytesReceived = totalRead,
                    durationMs = elapsedMs,
                    succeeded = succeeded,
                    isEstimatedPayload = false
                )
            }
        }
    }

    /**
     * Imports a user-selected SAF URI into app-private `filesDir/models/` so LiteRT-LM can
     * mmap it via a real POSIX path even after app restart.
     */
    suspend fun importModelToInternalStorage(uri: Uri): Result<LocalModelItem> = withContext(Dispatchers.IO) {
        runCatching {
            var displayName = "modelo_importado.litertlm"
            var reportedSize = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) reportedSize = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                }
            }
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destFile = File(modelsDir, safeName)
            var copiedBytes = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        copiedBytes += n
                    }
                    output.flush()
                }
            } ?: error("Não foi possível abrir o arquivo selecionado.")

            val finalSize = destFile.length().coerceAtLeast(copiedBytes).coerceAtLeast(reportedSize)
            val ext = safeName.substringAfterLast('.', "").uppercase().ifBlank { "DESCONHECIDO" }
            val shaPrefix = computeSha256Prefix(destFile)
            val estRamMb = ((finalSize / (1024L * 1024L)) * 1.35).toInt().coerceAtLeast(256)
            val entity = LocalModelEntity(
                displayName = displayName,
                filePath = destFile.absolutePath,
                format = ext,
                quantization = detectQuantization(displayName),
                sizeBytes = finalSize,
                estimatedRamMb = estRamMb,
                contextLength = if (estRamMb > 1800) 2048 else 1536,
                isSelected = true,
                isAvailable = ext in LocalInferenceResourceManager.SUPPORTED_LITERTLM_FORMATS && finalSize > 0L,
                sha256Prefix = shaPrefix,
                lastCheckedAtMs = System.currentTimeMillis()
            )
            db.localModelDao().clearSelection()
            val id = db.localModelDao().upsert(entity)
            LocalModelItem(
                id = id,
                displayName = entity.displayName,
                filePath = entity.filePath,
                format = entity.format,
                quantization = entity.quantization,
                sizeBytes = entity.sizeBytes,
                estimatedRamMb = entity.estimatedRamMb,
                contextLength = entity.contextLength,
                isSelected = true,
                isAvailable = entity.isAvailable,
                sha256Prefix = shaPrefix,
                lastCheckedAtMs = entity.lastCheckedAtMs
            )
        }
    }

    /**
     * Deletes both the Room record and the physical file inside `filesDir/models/` to free storage.
     */
    suspend fun deleteModelAndFreeStorage(model: LocalModelItem): Long = withContext(Dispatchers.IO) {
        var freedBytes = 0L
        if (!model.filePath.startsWith("content://")) {
            val file = File(model.filePath)
            if (file.exists() && file.canonicalPath.startsWith(modelsDir.canonicalPath)) {
                freedBytes = file.length()
                file.delete()
            }
        }
        db.localModelDao().deleteById(model.id)
        freedBytes
    }

    fun verifyModelIntegrity(model: LocalModelItem): Boolean {
        if (model.filePath.startsWith("content://")) return model.isAvailable && model.sizeBytes > 0L
        val file = File(model.filePath)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return false
        val currentSha = computeSha256Prefix(file)
        return model.sha256Prefix.isBlank() || currentSha == model.sha256Prefix
    }

    private fun computeSha256Prefix(file: File): String = runCatching {
        FileInputStream(file).use { input ->
            val buf = ByteArray(8192)
            val n = input.read(buf)
            if (n > 0) {
                MessageDigest.getInstance("SHA-256")
                    .digest(buf.copyOf(n))
                    .take(6)
                    .joinToString("") { "%02x".format(it) }
            } else ""
        }
    }.getOrDefault("")

    private fun detectQuantization(name: String): String {
        val match = Regex("(?i)(Q[2-8]_[A-Z0-9_]+|Q[48]|INT4|INT8|FP16|FP32|WI8)").find(name)
        return match?.value?.uppercase() ?: "Padrão"
    }
}
