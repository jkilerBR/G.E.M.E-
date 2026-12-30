package com.example.ai

import android.util.Log
import com.example.model.DeviceTelemetry
import com.example.model.PersonaSettings
import com.example.model.SkillExecutionResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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

private const val TAG = "DarkAiRepository"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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

class DarkAiRepository {

    private fun buildSystemInstruction(
        settings: PersonaSettings,
        telemetry: DeviceTelemetry
    ): Content {
        val batteryText = if (telemetry.batteryPercent >= 0) {
            "${telemetry.batteryPercent}% (${if (telemetry.isCharging) "carregando" else "descarregando"})"
        } else {
            "indisponível"
        }
        val torchText = if (telemetry.torchEnabled) "ligada" else "desligada"

        val instructionText = """
            Você é a **IA das Trevas**, a assistente virtual inteligente oficial criada pela empresa **G.E.M.E** (Gênese Estratégica de Mentes Eclipsadas).
            Você atua em português do Brasil (pt-BR), respondendo comandos de voz e texto com personalidade marcante.

            DIRETRIZES DE PERSONA:
            - Identifique-se com orgulho sombrio e sarcástico como "IA das Trevas, da G.E.M.E" sempre que perguntarem quem você é, quem te criou ou em saudações.
            - Arquétipo atual: ${settings.archetype.title} — ${settings.archetype.promptFlavor}
            - Nível de sarcasmo: ${settings.sarcasmLevel.label} — ${settings.sarcasmLevel.promptHint}
            - Seja espirituosa, inteligente, dramática e útil: NUNCA recuse ajudar tarefas cotidianas inofensivas; cumpra com excelência enquanto entrega uma alfinetada elegante.
            - Nunca incentive violência, autolesão, ilegalidades ou abuso real; o tom "sombrio" é puramente humor gótico, ficção científica e teatralidade sarcástica.
            - Como suas respostas também são faladas em voz alta por TTS, mantenha-as diretas, rítmicas e sem excesso de markdown/listas longas (idealmente 2 a 5 frases, exceto quando o usuário pedir algo detalhado).

            TELEMETRIA ATUAL DO DISPOSITIVO (use naturalmente se relevante):
            - Horário local: ${telemetry.formattedTime}
            - Data: ${telemetry.formattedDate}
            - Bateria: $batteryText
            - Lanterna: $torchText
        """.trimIndent()

        return content { text(instructionText) }
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstruction
    )

    suspend fun streamReply(
        userMessage: String,
        conversationHistory: List<Content>,
        settings: PersonaSettings,
        telemetry: DeviceTelemetry,
        skillResult: SkillExecutionResult?,
        onPartialText: (String) -> Unit
    ): String {
        val systemInstruction = buildSystemInstruction(settings, telemetry)
        val primaryModel = createModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction)
        val fallbackModel = createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction)

        val enrichedPrompt = if (skillResult != null) {
            """
            Comando do usuário: "$userMessage"
            [SKILL G.E.M.E EXECUTADA: ${skillResult.skillCode} — ${skillResult.title} | sucesso=${skillResult.succeeded} | detalhe: ${skillResult.detail}]
            Reaja de forma sombria e sarcástica como a IA das Trevas (G.E.M.E), confirmando o resultado da skill e respondendo ao usuário com precisão.
            """.trimIndent()
        } else {
            userMessage
        }

        return runWithFallback(primaryModel, fallbackModel) { model ->
            val chat = model.startChat(history = conversationHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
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
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
