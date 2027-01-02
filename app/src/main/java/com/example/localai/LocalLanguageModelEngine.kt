package com.example.localai

import android.content.Context
import android.net.Uri
import com.example.model.LocalModelItem
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

enum class LocalEngineStatus(val label: String) {
    UNLOADED("Descarregado"),
    LOADING("Carregando modelo..."),
    READY("Pronto (Offline)"),
    GENERATING("Gerando resposta..."),
    ERROR("Erro")
}

sealed interface LocalStreamResult {
    data class Success(
        val fullText: String,
        val modelName: String,
        val firstTokenMs: Long,
        val totalMs: Long
    ) : LocalStreamResult

    data class Cancelled(val partialText: String) : LocalStreamResult
    data class Unavailable(val reason: String) : LocalStreamResult
    data class Failure(val message: String) : LocalStreamResult
}

/**
 * Local Language Model Engine (LLME) backed by Google AI Edge LiteRT-LM 0.21.0.
 *
 * - Runs strictly on a dedicated single-thread executor to satisfy native thread affinity.
 * - Supports genuine token streaming via Conversation.sendMessageAsync(prompt).
 * - Supports live cancellation via Conversation.cancelProcess().
 * - Releases native memory cleanly via close() / unload().
 * - Never produces canned or simulated LLM text.
 */
class LocalLanguageModelEngine(
    private val context: Context,
    private val resourceManager: LocalInferenceResourceManager
) {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "LiteRT-LM-Engine").apply { isDaemon = true }
    }
    private val dispatcher: CoroutineDispatcher = executor.asCoroutineDispatcher()

    private val _status = MutableStateFlow(LocalEngineStatus.UNLOADED)
    val status: StateFlow<LocalEngineStatus> = _status.asStateFlow()

    private val _loadedModelName = MutableStateFlow<String?>(null)
    val loadedModelName: StateFlow<String?> = _loadedModelName.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    @Volatile
    private var engine: Engine? = null

    @Volatile
    private var activeConversation: Conversation? = null

    @Volatile
    private var loadedModelPath: String? = null

    val isRuntimeLinked: Boolean = runCatching {
        javaClass.classLoader?.getResource("com/google/ai/edge/litertlm/Engine.class") != null
    }.getOrDefault(false)

    val runtimeLabel: String
        get() = if (isRuntimeLinked) {
            "LiteRT-LM 0.21.0 (nativo Android arm64-v8a / x86_64)"
        } else {
            "Runtime LiteRT-LM ausente neste ambiente."
        }

    suspend fun loadModel(model: LocalModelItem): Result<Unit> = withContext(dispatcher) {
        val check = resourceManager.evaluateModelLoad(model)
        if (!check.allowed) {
            val msg = check.reason ?: "Modelo incompatível com os recursos atuais."
            _lastError.value = msg
            _status.value = LocalEngineStatus.ERROR
            return@withContext Result.failure(IllegalStateException(msg))
        }

        val resolvedPath = resolveFilePath(model.filePath)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Caminho de arquivo local inacessível para '${model.displayName}'. Importe o modelo para a pasta interna.")
            )

        if (loadedModelPath == resolvedPath && engine != null && _status.value == LocalEngineStatus.READY) {
            return@withContext Result.success(Unit)
        }

        unloadInternal()
        _status.value = LocalEngineStatus.LOADING
        _lastError.value = null

        return@withContext runCatching {
            val cpuThreads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)
            val cacheDir = File(context.cacheDir, "litertlm_cache").apply { mkdirs() }
            val engineConfig = EngineConfig(
                modelPath = resolvedPath,
                backend = Backend.CPU(threadCount = cpuThreads),
                maxNumTokens = model.contextLength.coerceIn(512, 2048),
                cacheDir = cacheDir.absolutePath
            )
            val created = Engine(engineConfig)
            created.initialize()
            engine = created
            loadedModelPath = resolvedPath
            _loadedModelName.value = model.displayName
            _status.value = LocalEngineStatus.READY
            resourceManager.resetFailureCounter()
        }.onFailure { err ->
            val msg = err.localizedMessage ?: err::class.simpleName ?: "Falha ao inicializar LiteRT-LM."
            _lastError.value = msg
            _status.value = LocalEngineStatus.ERROR
            resourceManager.recordInferenceFailure()
            unloadInternal()
        }
    }

    suspend fun generateStreaming(
        model: LocalModelItem,
        systemInstruction: String,
        userPrompt: String,
        temperature: Double = 0.65,
        onTokenChunk: (String) -> Unit = {}
    ): LocalStreamResult = withContext(dispatcher) {
        if (!isRuntimeLinked) {
            return@withContext LocalStreamResult.Unavailable(runtimeLabel)
        }

        val safetyBefore = resourceManager.captureSnapshot()
        if (safetyBefore.shouldUnloadForSafety) {
            unloadInternal()
            return@withContext LocalStreamResult.Unavailable(
                safetyBefore.safetyReason ?: "Recursos insuficientes para inferência local."
            )
        }

        val ensureLoaded = loadModel(model)
        if (ensureLoaded.isFailure) {
            return@withContext LocalStreamResult.Failure(
                ensureLoaded.exceptionOrNull()?.message ?: "Não foi possível carregar o modelo local."
            )
        }

        val activeEngine = engine
            ?: return@withContext LocalStreamResult.Failure("Motor LiteRT-LM não inicializado.")

        val startedMs = System.currentTimeMillis()
        var firstTokenMs = 0L
        val buffer = StringBuilder()

        _status.value = LocalEngineStatus.GENERATING
        _lastError.value = null

        var conversation: Conversation? = null
        return@withContext try {
            val convConfig = ConversationConfig(
                systemInstruction = if (systemInstruction.isNotBlank()) Contents.of(systemInstruction) else null,
                samplerConfig = SamplerConfig(
                    topK = 40,
                    topP = 0.90,
                    temperature = temperature.coerceIn(0.0, 1.5),
                    seed = 0
                )
            )
            conversation = activeEngine.createConversation(convConfig)
            activeConversation = conversation

            conversation.sendMessageStream(userPrompt).collect { msg ->
                val chunk = extractText(msg)
                if (chunk.isNotEmpty()) {
                    if (firstTokenMs == 0L) {
                        firstTokenMs = System.currentTimeMillis() - startedMs
                    }
                    buffer.append(chunk)
                    onTokenChunk(buffer.toString())
                }
            }

            val totalMs = System.currentTimeMillis() - startedMs
            resourceManager.recordInferenceSuccess(totalMs)
            _status.value = LocalEngineStatus.READY
            LocalStreamResult.Success(
                fullText = buffer.toString().trim(),
                modelName = model.displayName,
                firstTokenMs = if (firstTokenMs == 0L) totalMs else firstTokenMs,
                totalMs = totalMs
            )
        } catch (_: CancellationException) {
            runCatching { conversation?.cancelProcess() }
            _status.value = LocalEngineStatus.READY
            LocalStreamResult.Cancelled(buffer.toString().trim())
        } catch (t: Throwable) {
            resourceManager.recordInferenceFailure()
            val msg = t.localizedMessage ?: t::class.simpleName ?: "Erro durante geração local."
            _lastError.value = msg
            _status.value = LocalEngineStatus.ERROR
            if (resourceManager.captureSnapshot().shouldUnloadForSafety) {
                unloadInternal()
            }
            LocalStreamResult.Failure(msg)
        } finally {
            activeConversation = null
            runCatching { conversation?.close() }
        }
    }

    fun cancelActiveGeneration() {
        runCatching { activeConversation?.cancelProcess() }
    }

    suspend fun unload() = withContext(dispatcher) {
        unloadInternal()
    }

    fun shutdown() {
        cancelActiveGeneration()
        runCatching { activeConversation?.close() }
        runCatching { engine?.close() }
        activeConversation = null
        engine = null
        loadedModelPath = null
        _loadedModelName.value = null
        _status.value = LocalEngineStatus.UNLOADED
        runCatching { executor.shutdown() }
    }

    private fun unloadInternal() {
        runCatching { activeConversation?.cancelProcess() }
        runCatching { activeConversation?.close() }
        runCatching { engine?.close() }
        activeConversation = null
        engine = null
        loadedModelPath = null
        _loadedModelName.value = null
        if (_status.value != LocalEngineStatus.ERROR) {
            _status.value = LocalEngineStatus.UNLOADED
        }
    }

    private fun resolveFilePath(rawPath: String): String? {
        if (rawPath.startsWith("content://")) {
            // LiteRT-LM requires a POSIX absolute file path; copy only if explicitly imported via LocalModelManager.
            return runCatching {
                val uri = Uri.parse(rawPath)
                if (uri.scheme == "file") uri.path else null
            }.getOrNull()
        }
        val f = File(rawPath)
        return if (f.exists() && f.isFile && f.length() > 0L) f.absolutePath else null
    }

    private fun extractText(message: Message): String {
        val textParts = runCatching {
            message.contents.contents
                .filterIsInstance<Content.Text>()
                .joinToString("") { it.text }
        }.getOrDefault("")
        return textParts.ifEmpty { message.toString() }
    }
}
