package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.DeviceTelemetry
import com.example.model.ImageAspectOption
import com.example.model.PersonaSettings
import com.example.model.SkillExecutionResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "DarkAiRepository"

// Latency-optimized routing: fast flash-lite first for real-time voice/text, hydrogen as fallback.
internal const val PRIMARY_MODEL = "gemini-3.5-flash-lite"
internal const val FALLBACK_MODEL = "gemini-4-hydrogen"
internal const val NANO_BANANA_IMAGE_MODEL = "gemini-nano-banana-2.1"

internal const val PRIMARY_TIMEOUT_MS = 12_000L
internal const val FALLBACK_TIMEOUT_MS = 25_000L
internal const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

private val SKILL_TAG_REGEX = Regex("\\[SKILL[^\\]]*]\\s*", RegexOption.IGNORE_CASE)
private val SK_CODE_REGEX = Regex("\\bSK-[A-Z0-9_-]+\\b\\s*[•\\-:—]?\\s*", RegexOption.IGNORE_CASE)
private val MULTI_SPACE_REGEX = Regex("[ \\t]{2,}")

data class AiReplyResult(
    val text: String,
    val modelUsed: String,
    val firstTokenMs: Long,
    val totalMs: Long
)

data class ImageGenerationResult(
    val bitmap: Bitmap,
    val elapsedMs: Long,
    val modelUsed: String
)

class DarkAiRepository {

    private val modelCache = ConcurrentHashMap<String, GenerativeModel>()
    private val imageModelCache = ConcurrentHashMap<ImageAspectOption, GenerativeModel>()

    internal fun buildSystemInstructionText(settings: PersonaSettings): String = """
        Você é a IA das Trevas, assistente virtual criada pela empresa GEME (Gênese Estratégica de Mentes Eclipsadas).
        Responda sempre em português do Brasil (pt-BR).

        REGRAS:
        - Identifique-se como "IA das Trevas, da GEME" quando perguntarem quem você é ou em saudações.
        - Arquétipo: ${settings.archetype.title} — ${settings.archetype.promptFlavor}
        - Sarcasmo: ${settings.sarcasmLevel.label} — ${settings.sarcasmLevel.promptHint}
        - Seja espirituosa, útil e direta: 2 a 4 frases naturais para leitura por voz (TTS), sem markdown pesado.
        - Nunca incentive violência, ilegalidades ou autolesão; o tom sombrio é apenas humor gótico e ficção científica.
        - NUNCA mencione, escreva ou repita códigos internos ou prefixos técnicos como "SK-", "SKILL EXECUTADA" ou códigos de solicitação na resposta.
    """.trimIndent()

    internal fun buildEnrichedPrompt(
        userMessage: String,
        telemetry: DeviceTelemetry,
        skillResult: SkillExecutionResult?
    ): String {
        val batteryText = if (telemetry.batteryPercent >= 0) {
            "${telemetry.batteryPercent}% (${if (telemetry.isCharging) "carregando" else "descarregando"})"
        } else {
            "indisponível"
        }
        val torchText = if (telemetry.torchEnabled) "ligada" else "desligada"
        val telemetryLine = "[Agora: ${telemetry.formattedTime}, ${telemetry.formattedDate}, bateria $batteryText, lanterna $torchText]"

        return if (skillResult != null) {
            """
            $telemetryLine
            Pedido: "$userMessage"
            Ação já executada no dispositivo: ${skillResult.title} (sucesso=${skillResult.succeeded}) — ${skillResult.detail}
            Confirme de forma natural e sarcástica como a IA das Trevas da GEME, sem incluir nenhum código técnico ou prefixo como "SK-".
            """.trimIndent()
        } else {
            "$telemetryLine\n$userMessage"
        }
    }

    private fun getOrCreateModel(
        modelName: String,
        level: ThinkingLevel,
        settings: PersonaSettings
    ): GenerativeModel {
        val key = "$modelName|${settings.archetype.name}|${settings.sarcasmLevel.name}"
        return modelCache.getOrPut(key) {
            Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    maxOutputTokens = 768
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = level
                    }
                },
                systemInstruction = content { text(buildSystemInstructionText(settings)) }
            )
        }
    }

    private fun getOrCreateImageModel(aspect: ImageAspectOption): GenerativeModel {
        return imageModelCache.getOrPut(aspect) {
            val sdkAspect = when (aspect) {
                ImageAspectOption.SQUARE -> AspectRatio.SQUARE_1x1
                ImageAspectOption.LANDSCAPE -> AspectRatio.LANDSCAPE_16x9
                ImageAspectOption.PORTRAIT -> AspectRatio.PORTRAIT_9x16
            }
            Firebase.ai.generativeModel(
                modelName = NANO_BANANA_IMAGE_MODEL,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.IMAGE)
                    imageConfig = ImageConfig.builder()
                        .setAspectRatio(sdkAspect)
                        .setImageSize(ImageSize.SIZE_1K)
                        .build()
                }
            )
        }
    }

    suspend fun streamReply(
        userMessage: String,
        conversationHistory: List<Content>,
        settings: PersonaSettings,
        telemetry: DeviceTelemetry,
        skillResult: SkillExecutionResult?,
        onPartialText: (String) -> Unit
    ): AiReplyResult {
        val primaryModel = getOrCreateModel(PRIMARY_MODEL, ThinkingLevel.MINIMAL, settings)
        val fallbackModel = getOrCreateModel(FALLBACK_MODEL, ThinkingLevel.LOW, settings)
        val enrichedPrompt = buildEnrichedPrompt(userMessage, telemetry, skillResult)
        val startedNs = System.nanoTime()

        return runWithFallback(
            primary = primaryModel,
            primaryName = PRIMARY_MODEL,
            fallback = fallbackModel,
            fallbackName = FALLBACK_MODEL
        ) { model, activeModelName ->
            val chat = model.startChat(history = conversationHistory)
            val buffer = StringBuilder()
            var firstTokenMs: Long? = null

            chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    if (firstTokenMs == null) {
                        firstTokenMs = (System.nanoTime() - startedNs) / 1_000_000L
                    }
                    buffer.append(delta)
                    val cleanPartial = stripInternalCodes(buffer.toString())
                    if (cleanPartial.isNotEmpty()) {
                        onPartialText(cleanPartial)
                    }
                }
            }

            val totalMs = (System.nanoTime() - startedNs) / 1_000_000L
            val finalClean = stripInternalCodes(buffer.toString())
            Log.d(
                TAG,
                "Reply finished model=$activeModelName ttftMs=${firstTokenMs ?: totalMs} totalMs=$totalMs chars=${finalClean.length}"
            )
            AiReplyResult(
                text = finalClean,
                modelUsed = activeModelName,
                firstTokenMs = firstTokenMs ?: totalMs,
                totalMs = totalMs
            )
        }
    }

    suspend fun generateImage(
        prompt: String,
        aspect: ImageAspectOption,
        referenceBitmap: Bitmap? = null
    ): ImageGenerationResult {
        val model = getOrCreateImageModel(aspect)
        val startedNs = System.nanoTime()
        val response = withTimeout(IMAGE_TIMEOUT_MS) {
            if (referenceBitmap != null) {
                model.generateContent(
                    content {
                        image(referenceBitmap)
                        text(prompt)
                    }
                )
            } else {
                model.generateContent(prompt)
            }
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        val bitmap = imagePart?.image
            ?: throw IllegalStateException("O modelo Gemini Nano Banana não retornou uma imagem para este pedido.")
        val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
        Log.d(TAG, "Image generated model=$NANO_BANANA_IMAGE_MODEL elapsedMs=$elapsedMs aspect=${aspect.label}")
        return ImageGenerationResult(
            bitmap = bitmap,
            elapsedMs = elapsedMs,
            modelUsed = NANO_BANANA_IMAGE_MODEL
        )
    }

    internal fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        primaryName: String,
        fallback: GenerativeModel,
        fallbackName: String,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, primaryName) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($primaryName) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $fallbackName", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($primaryName) hit transient error; falling back to $fallbackName", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, fallbackName) }
    }

    companion object {
        internal fun stripInternalCodes(raw: String): String {
            return raw
                .replace(SKILL_TAG_REGEX, "")
                .replace(SK_CODE_REGEX, "")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }

        internal fun formatLatency(ms: Long): String {
            return if (ms < 1_000L) {
                "${ms}ms"
            } else {
                String.format(java.util.Locale.forLanguageTag("pt-BR"), "%.1fs", ms / 1000.0)
            }
        }
    }
}
