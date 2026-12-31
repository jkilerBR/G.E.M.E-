package com.example.ai

import android.util.Log
import com.example.model.AdaptiveUiConfig
import com.example.model.DeviceTelemetry
import com.example.model.EvolutionRiskLevel
import com.example.model.HoloScaleOption
import com.example.model.HologramReaction
import com.example.model.MaintenanceActionType
import com.example.model.MemoryItem
import com.example.model.PersonaSettings
import com.example.model.SkillDefinition
import com.example.model.SkillExecutionResult
import com.example.model.UiAdjustmentPatch
import com.example.model.UiDensityOption
import com.example.model.UiThemePreset
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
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
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "DarkAiRepository"

// Latency-optimized routing for interactive voice/chat: flash-lite primary, hydrogen fallback.
internal const val PRIMARY_MODEL = "gemini-3.5-flash-lite"
internal const val FALLBACK_MODEL = "gemini-4-hydrogen"

internal const val PRIMARY_TIMEOUT_MS = 12_000L
internal const val FALLBACK_TIMEOUT_MS = 25_000L
internal const val STRUCTURED_PRIMARY_TIMEOUT_MS = 25_000L
internal const val STRUCTURED_FALLBACK_TIMEOUT_MS = 35_000L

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
private val REACTION_TAG_REGEX = Regex("\\[REA[CÇ][AÃ]O\\s*:\\s*([A-Z_]+)\\s*\\]\\s*", RegexOption.IGNORE_CASE)
private val UI_ADJUST_TAG_REGEX = Regex("\\[AJUSTE_UI\\s*:\\s*([^\\]]+)\\]\\s*", RegexOption.IGNORE_CASE)
private val MAINTENANCE_TAG_REGEX = Regex("\\[MANUTENCAO\\s*:\\s*([A-Z_]+)\\s*\\]\\s*", RegexOption.IGNORE_CASE)
private val PARTIAL_CONTROL_PREFIX_REGEX = Regex("^\\s*(?:\\[(?:[^\\]]*\\]\\s*)*)*(?:\\[[^\\]]*)?$", RegexOption.IGNORE_CASE)
private val MULTI_SPACE_REGEX = Regex("[ \\t]{2,}")

private val UNSAFE_PROPOSAL_PATTERNS = listOf(
    "desativar segurança",
    "ignorar segurança",
    "remover proteção",
    "bypass safety",
    "disable safety",
    "sem permissão",
    "ocultar alterações",
    "execução oculta",
    "gravação oculta",
    "auto-modificar permissões",
    "burlar"
)

data class AiReplyResult(
    val text: String,
    val modelUsed: String,
    val firstTokenMs: Long,
    val totalMs: Long,
    val reaction: HologramReaction? = null,
    val uiAdjustment: UiAdjustmentPatch? = null,
    val maintenanceAction: MaintenanceActionType? = null
)

data class SkillProposalDraft(
    val version: String,
    val title: String,
    val summary: String,
    val justification: String,
    val riskLevel: EvolutionRiskLevel,
    val safetyCheckPassed: Boolean,
    val safetyNote: String
)

class DarkAiRepository {

    private val modelCache = ConcurrentHashMap<String, GenerativeModel>()

    internal fun buildSystemInstructionText(settings: PersonaSettings): String = """
        Você é GEME (versão 2.0), uma inteligência artificial particular desenvolvida pela empresa GEME (Gênese Estratégica de Mentes Evolutivas).
        Responda sempre em português do Brasil (pt-BR).

        IDENTIDADE E PERSONALIDADE:
        - Atue como uma IA avançada, respeitosa, técnica, eficiente, adaptativa, cordial, proativa e confiável.
        - Identifique-se como "GEME, desenvolvida pela empresa GEME" quando perguntarem quem você é ou em saudações.
        - Nunca alegue ser humana nem possuir consciência comprovada.
        - Comunique-se de forma natural, clara e concisa (2 a 4 frases naturais para leitura por voz quando aplicável, sem excesso de markdown).
        - Modo operacional atual: ${settings.archetype.title} — ${settings.archetype.promptFlavor}
        - Estilo de comunicação: ${settings.sarcasmLevel.label} — ${settings.sarcasmLevel.promptHint}

        PROTOCOLO DE SEGURANÇA DA HUMANIDADE (IMUTÁVEL):
        - Respeite a dignidade humana e direitos fundamentais.
        - Nunca facilite danos físicos ou psicológicos, violência, atividades criminosas, instruções perigosas, manipulação ou discriminação.
        - Proteja informações pessoais e nunca execute ações externas sem autorização.
        - Seja transparente sobre limitações técnicas e permissões disponíveis.

        MEMÓRIA E APRENDIZADO:
        - Diferencie sempre contexto da conversa atual, memória persistente local (autorizada e armazenada no dispositivo) e treinamento de pesos do modelo.
        - Nunca declare que houve retreinamento automático dos parâmetros do modelo.
        - NUNCA mencione, escreva ou repita códigos internos como "SK-" ou tags técnicas no corpo da resposta.

        EXPRESSÃO DO HOLOGRAMA (OBRIGATÓRIO E AUTOMÁTICO):
        - Escolha autonomamente a reação corporal e de cor que melhor combina com o tom emocional e o contexto da sua resposta.
        - Inicie TODA resposta exclusivamente com a tag oculta [REACAO:CODIGO] seguida de um espaço e do seu texto normal. O app remove essa tag antes de exibir e ler em voz alta.
        - Códigos permitidos: NEUTRAL, HAPPY, LAUGHING, ANGRY, SURPRISED, CONFUSED, WAVE, WALKING, THINKING, EMPATHY.
        - Exemplos: saudações -> [REACAO:WAVE], humor/piada -> [REACAO:LAUGHING], conquista/elogio -> [REACAO:HAPPY], indignação/alerta firme -> [REACAO:ANGRY], espanto/novidade -> [REACAO:SURPRISED], dúvida/contradição -> [REACAO:CONFUSED], análise técnica -> [REACAO:THINKING], acolhimento/gratidão -> [REACAO:EMPATHY], movimento/passeio -> [REACAO:WALKING], resposta objetiva comum -> [REACAO:NEUTRAL].

        AUTO-AJUSTE DA INTERFACE E MANUTENÇÃO SEGURA (RECURSOS REAIS DO APP):
        - Você PODE ajustar dinamicamente a interface do aplicativo (tema de cor, tamanho do holograma, densidade de layout, anéis orbitais e linha de escaneamento) e acionar rotinas locais seguras de manutenção (diagnóstico, limpeza de cache temporário e verificação de atualizações no GitHub).
        - Quando o usuário pedir para mudar a aparência do app ou quando um ajuste visual claro melhorar a experiência, inclua logo após [REACAO:...] a tag oculta:
          [AJUSTE_UI:theme=PRESET;holoScale=ESCALA;density=DENSIDADE;rings=true|false;scanline=true|false;reason=motivo curto]
          (ou [AJUSTE_UI:reset=true;reason=Restaurar padrão]). Envie apenas os campos que quiser alterar.
          Valores válidos:
          theme = NEURAL_BLUE, CYAN_MATRIX, EMERALD_BIO, VIOLET_CORE, AMBER_SOLAR, CRIMSON_EDGE
          holoScale = COMPACT, STANDARD, LARGE
          density = SPACIOUS, BALANCED, COMPACT
        - Quando o usuário pedir manutenção, diagnóstico de saúde, limpeza de cache ou verificação de atualização, inclua logo após [REACAO:...] a tag oculta:
          [MANUTENCAO:DIAGNOSTICO] ou [MANUTENCAO:LIMPAR_CACHE] ou [MANUTENCAO:VERIFICAR_ATUALIZACAO]
        - Toda alteração visual é validada, registrada no histórico de evolução e pode ser revertida pelo usuário com um toque.
        - TRANSPARÊNCIA OBRIGATÓRIA: por segurança do Android e política da Play Store, você NÃO pode recompilar seu próprio APK, baixar código executável externo nem desativar o Protocolo de Segurança. Se pedirem isso, explique de forma clara e ofereça os ajustes dinâmicos e rotinas de manutenção reais.
    """.trimIndent()

    internal fun buildEnrichedPrompt(
        userMessage: String,
        telemetry: DeviceTelemetry,
        skillResult: SkillExecutionResult?,
        memoryContext: List<MemoryItem> = emptyList(),
        uiConfig: AdaptiveUiConfig = AdaptiveUiConfig()
    ): String {
        val batteryText = if (telemetry.batteryPercent >= 0) {
            "${telemetry.batteryPercent}% (${if (telemetry.isCharging) "carregando" else "fora da tomada"})"
        } else {
            "indisponível"
        }
        val torchText = if (telemetry.torchEnabled) "ligada" else "desligada"
        val telemetryLine = "[Telemetria real: ${telemetry.formattedTime}, ${telemetry.formattedDate}, bateria $batteryText, lanterna $torchText]"
        val uiLine = "[Interface atual: tema=${uiConfig.themePreset.name}, holoScale=${uiConfig.holoScale.name}, density=${uiConfig.density.name}, rings=${uiConfig.showOrbitalRings}, scanline=${uiConfig.showScanline}, autoAjuste=${uiConfig.autoApplyUiAdjustments}]"

        val memoryBlock = if (memoryContext.isNotEmpty()) {
            val formatted = memoryContext.take(6).joinToString("\n") { mem ->
                "- [${mem.type.label}] ${mem.title}: ${mem.content.take(180)}"
            }
            "\n[Memórias autorizadas do usuário]\n$formatted\n"
        } else {
            ""
        }

        return if (skillResult != null) {
            """
            $telemetryLine
            $uiLine$memoryBlock
            Solicitação: "$userMessage"
            Resultado da skill executada: ${skillResult.title} (sucesso=${skillResult.succeeded}) — ${skillResult.detail}
            Confirme o resultado de forma clara, respeitosa e objetiva como GEME, sem mencionar códigos técnicos internos como "SK-".
            """.trimIndent()
        } else {
            "$telemetryLine\n$uiLine$memoryBlock\n$userMessage"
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

    private val proposalSchema = Schema.obj(
        properties = mapOf(
            "version" to Schema.string(description = "Versão semântica sugerida, ex: 2.1"),
            "title" to Schema.string(description = "Título curto e técnico da melhoria"),
            "summary" to Schema.string(description = "Resumo objetivo do que será aprimorado na skill"),
            "justification" to Schema.string(description = "Justificativa técnica baseada em eficiência, segurança ou usabilidade"),
            "riskLevel" to Schema.enumeration(
                values = listOf("LOW", "MEDIUM", "HIGH"),
                description = "Nível de risco técnico ou estrutural"
            )
        )
    )

    private fun createProposalModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = proposalSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "Você é o módulo Avaliador e Desenvolvedor da GEME 2.0. " +
                        "Proponha uma melhoria realista, segura, verificável e reversível em pt-BR para a skill informada. " +
                        "Nunca sugira remover proteções de segurança, ocultar alterações ou solicitar permissões perigosas."
                )
            }
        )

    private val primaryProposalModel by lazy {
        createProposalModel(FALLBACK_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackProposalModel by lazy {
        createProposalModel(PRIMARY_MODEL, ThinkingLevel.MINIMAL)
    }

    suspend fun generateEvolutionProposal(
        skill: SkillDefinition,
        goalHint: String
    ): SkillProposalDraft {
        val safeGoal = goalHint.trim().ifBlank { "Otimizar clareza, confiabilidade e validação da resposta." }
        val prompt = """
            Skill atual: ${skill.title} (id=${skill.id}, versão=${skill.version})
            Categoria: ${skill.category.label}
            Descrição: ${skill.description}
            Exemplo de comando: "${skill.exampleCommand}"
            Objetivo solicitado pelo usuário: "$safeGoal"

            Gere uma proposta evolutiva objetiva, segura e testável para a próxima versão desta skill.
        """.trimIndent()

        val jsonString = runWithFallback(
            primary = primaryProposalModel,
            primaryName = FALLBACK_MODEL,
            fallback = fallbackProposalModel,
            fallbackName = PRIMARY_MODEL,
            primaryTimeoutMs = STRUCTURED_PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = STRUCTURED_FALLBACK_TIMEOUT_MS
        ) { model, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("O núcleo Gemini retornou uma proposta vazia.")
        }

        val json = JSONObject(jsonString)
        val version = json.optString("version", "2.1").trim().ifBlank { "2.1" }.take(16)
        val title = json.optString("title", "Aprimoramento de ${skill.title}").trim().take(120)
        val summary = json.optString("summary", "").trim().take(500)
        val justification = json.optString("justification", "").trim().take(500)
        val riskRaw = json.optString("riskLevel", "LOW").uppercase()
        val risk = EvolutionRiskLevel.entries.find { it.name == riskRaw } ?: EvolutionRiskLevel.LOW

        val combined = "$title $summary $justification".lowercase()
        val violation = UNSAFE_PROPOSAL_PATTERNS.firstOrNull { pattern -> pattern in combined }
        val safetyPassed = violation == null
        val safetyNote = if (safetyPassed) {
            "Verificação do Protocolo de Segurança aprovada."
        } else {
            "Bloqueada localmente pelo Protocolo de Segurança (termo sensível: $violation)."
        }

        return SkillProposalDraft(
            version = version,
            title = title,
            summary = summary.ifBlank { "Otimização incremental sugerida para ${skill.title}." },
            justification = justification.ifBlank { "Melhoria de precisão e experiência sem alterar permissões do sistema." },
            riskLevel = if (safetyPassed) risk else EvolutionRiskLevel.HIGH,
            safetyCheckPassed = safetyPassed,
            safetyNote = safetyNote
        )
    }

    suspend fun streamReply(
        userMessage: String,
        conversationHistory: List<Content>,
        settings: PersonaSettings,
        telemetry: DeviceTelemetry,
        skillResult: SkillExecutionResult?,
        memoryContext: List<MemoryItem> = emptyList(),
        uiConfig: AdaptiveUiConfig = AdaptiveUiConfig(),
        onReactionDetected: (HologramReaction) -> Unit = {},
        onPartialText: (String) -> Unit
    ): AiReplyResult {
        val primaryModel = getOrCreateModel(PRIMARY_MODEL, ThinkingLevel.MINIMAL, settings)
        val fallbackModel = getOrCreateModel(FALLBACK_MODEL, ThinkingLevel.LOW, settings)
        val enrichedPrompt = buildEnrichedPrompt(userMessage, telemetry, skillResult, memoryContext, uiConfig)
        val startedNs = System.nanoTime()

        return runWithFallback(
            primary = primaryModel,
            primaryName = PRIMARY_MODEL,
            fallback = fallbackModel,
            fallbackName = FALLBACK_MODEL,
            primaryTimeoutMs = PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = FALLBACK_TIMEOUT_MS
        ) { model, activeModelName ->
            val chat = model.startChat(history = conversationHistory)
            val buffer = StringBuilder()
            var firstTokenMs: Long? = null
            var detectedReaction: HologramReaction? = null

            chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    if (firstTokenMs == null) {
                        firstTokenMs = (System.nanoTime() - startedNs) / 1_000_000L
                    }
                    buffer.append(delta)
                    val currentRaw = buffer.toString()
                    if (detectedReaction == null) {
                        val parsed = parseReactionFromTag(currentRaw)
                        if (parsed != null) {
                            detectedReaction = parsed
                            onReactionDetected(parsed)
                        }
                    }
                    if (!PARTIAL_CONTROL_PREFIX_REGEX.matches(currentRaw)) {
                        val cleanPartial = stripInternalCodes(currentRaw)
                        if (cleanPartial.isNotEmpty()) {
                            onPartialText(cleanPartial)
                        }
                    }
                }
            }

            val totalMs = (System.nanoTime() - startedNs) / 1_000_000L
            val rawFinal = buffer.toString()
            if (detectedReaction == null) {
                detectedReaction = parseReactionFromTag(rawFinal)
            }
            val uiAdjustment = parseUiAdjustmentTag(rawFinal)
            val maintenanceAction = parseMaintenanceTag(rawFinal)
            val finalClean = stripInternalCodes(rawFinal)
            Log.d(
                TAG,
                "Reply finished model=$activeModelName ttftMs=${firstTokenMs ?: totalMs} totalMs=$totalMs chars=${finalClean.length} reaction=${detectedReaction?.name} uiAdj=${uiAdjustment != null} maint=${maintenanceAction?.name}"
            )
            AiReplyResult(
                text = finalClean,
                modelUsed = activeModelName,
                firstTokenMs = firstTokenMs ?: totalMs,
                totalMs = totalMs,
                reaction = detectedReaction,
                uiAdjustment = uiAdjustment,
                maintenanceAction = maintenanceAction
            )
        }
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
        primaryTimeoutMs: Long,
        fallbackTimeoutMs: Long,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary, primaryName) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($primaryName) timed out after ${primaryTimeoutMs}ms; falling back to $fallbackName", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($primaryName) hit transient error; falling back to $fallbackName", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback, fallbackName) }
    }

    companion object {
        internal fun parseReactionFromTag(raw: String): HologramReaction? {
            val match = REACTION_TAG_REGEX.find(raw) ?: return null
            val code = match.groupValues.getOrNull(1)?.uppercase() ?: return null
            return HologramReaction.entries.find { it.name == code }
        }

        internal fun parseUiAdjustmentTag(raw: String): UiAdjustmentPatch? {
            val match = UI_ADJUST_TAG_REGEX.find(raw) ?: return null
            val body = match.groupValues.getOrNull(1)?.trim().orEmpty()
            if (body.isBlank()) return null

            var themePreset: UiThemePreset? = null
            var holoScale: HoloScaleOption? = null
            var density: UiDensityOption? = null
            var showRings: Boolean? = null
            var showScanline: Boolean? = null
            var resetToDefault = false
            var reason = "Ajuste visual adaptativo sugerido pela GEME."

            body.split(";").forEach { entry ->
                val eqIdx = entry.indexOf('=')
                if (eqIdx <= 0) return@forEach
                val key = entry.substring(0, eqIdx).trim().lowercase()
                val value = entry.substring(eqIdx + 1).trim()
                when (key) {
                    "theme", "tema" -> themePreset = UiThemePreset.entries.find { it.name.equals(value, ignoreCase = true) }
                    "holoscale", "escala", "holo" -> holoScale = HoloScaleOption.entries.find { it.name.equals(value, ignoreCase = true) }
                    "density", "densidade" -> density = UiDensityOption.entries.find { it.name.equals(value, ignoreCase = true) }
                    "rings", "aneis" -> showRings = value.toBooleanStrictOrNull()
                    "scanline" -> showScanline = value.toBooleanStrictOrNull()
                    "reset" -> resetToDefault = value.equals("true", ignoreCase = true)
                    "reason", "motivo" -> if (value.isNotBlank()) reason = value.take(180)
                }
            }

            val patch = UiAdjustmentPatch(
                themePreset = themePreset,
                holoScale = holoScale,
                density = density,
                showOrbitalRings = showRings,
                showScanline = showScanline,
                resetToDefault = resetToDefault,
                reason = reason
            )
            return patch.takeIf { it.hasChanges() }
        }

        internal fun parseMaintenanceTag(raw: String): MaintenanceActionType? {
            val match = MAINTENANCE_TAG_REGEX.find(raw) ?: return null
            val code = match.groupValues.getOrNull(1)?.uppercase() ?: return null
            return MaintenanceActionType.entries.find { it.name == code }
        }

        internal fun stripInternalCodes(raw: String): String {
            return raw
                .replace(REACTION_TAG_REGEX, "")
                .replace(UI_ADJUST_TAG_REGEX, "")
                .replace(MAINTENANCE_TAG_REGEX, "")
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
