package com.example.cognitive

import com.example.model.ActiveMemorySnapshot
import com.example.model.ConnectivityStatus
import com.example.model.PreferredOperationMode
import com.example.model.WebSourceLink
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Cognitive Orchestration Engine (COE) routing & honest offline response builder.
 * Never fabricates LLM responses when offline without a local inference runtime.
 */
object CognitiveOrchestrator {

    enum class RouteDecision {
        ONLINE_REMOTE,
        OFFLINE_LOCAL_MODEL,
        OFFLINE_MEMORY_ONLY
    }

    fun decideRoute(
        connectivity: ConnectivityStatus,
        preferredMode: PreferredOperationMode,
        hasReadyLocalModel: Boolean
    ): RouteDecision {
        val networkUsable = connectivity == ConnectivityStatus.ONLINE || connectivity == ConnectivityStatus.LIMITED
        return when (preferredMode) {
            PreferredOperationMode.OFFLINE_ONLY -> {
                if (hasReadyLocalModel) RouteDecision.OFFLINE_LOCAL_MODEL else RouteDecision.OFFLINE_MEMORY_ONLY
            }
            PreferredOperationMode.ONLINE_ONLY -> {
                if (networkUsable) RouteDecision.ONLINE_REMOTE else RouteDecision.OFFLINE_MEMORY_ONLY
            }
            PreferredOperationMode.AUTO_HYBRID -> {
                when {
                    networkUsable -> RouteDecision.ONLINE_REMOTE
                    hasReadyLocalModel -> RouteDecision.OFFLINE_LOCAL_MODEL
                    else -> RouteDecision.OFFLINE_MEMORY_ONLY
                }
            }
        }
    }

    fun requiresFreshWebData(rawQuery: String): Boolean {
        val norm = Normalizer.normalize(rawQuery, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
        val keywords = listOf(
            "hoje", "agora", "atual", "atualizad", "ultim", "recente", "noticia",
            "previsao do tempo", "clima", "temperatura", "dolar", "euro", "bitcoin",
            "cotac", "placar", "resultado", "mega", "loteria", "bolsa", "selic",
            "pesquise", "pesquisar", "buscar na web", "internet"
        )
        return keywords.any { norm.contains(it) }
    }

    /**
     * Produces a transparent, honest offline answer using ONLY real records from
     * HCMS (Layer 1 full history, Layer 2 consolidated memories) and WKCE (cached web knowledge).
     * Never simulates a language model with canned conversational filler.
     */
    fun buildHonestOfflineReport(
        query: String,
        activeMemory: ActiveMemorySnapshot,
        skillResultDetail: String?,
        runtimeUnavailableReason: String,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<String, List<WebSourceLink>> {
        val sb = StringBuilder()
        val needsFresh = requiresFreshWebData(query)
        val dateFmt = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale.forLanguageTag("pt-BR"))

        sb.append("MODO OFFLINE ativo. ")
        if (needsFresh) {
            sb.append("Não posso verificar informações atuais ou em tempo real sem conexão com a internet. ")
        }
        if (!skillResultDetail.isNullOrBlank()) {
            sb.append("\n\nFerramenta local executada:\n• ").append(skillResultDetail)
        }

        if (activeMemory.totalMatched > 0) {
            sb.append("\n\nRegistros locais reais encontrados na memória:")
            if (activeMemory.relevantMemories.isNotEmpty()) {
                sb.append("\n• Memória Consolidada:")
                activeMemory.relevantMemories.forEach { m ->
                    sb.append("\n  - ${m.title}: ${m.content}")
                    if (m.sourceRecordIds.isNotEmpty()) {
                        sb.append(" [ref. #${m.sourceRecordIds.joinToString(",")}]")
                    }
                }
            }
            if (activeMemory.relatedHistory.isNotEmpty()) {
                sb.append("\n• Histórico de Conversas:")
                activeMemory.relatedHistory.forEach { h ->
                    sb.append("\n  - (${dateFmt.format(Date(h.timestampMs))}) \"${h.userText.take(120)}\" → ${h.aiText.take(180)}")
                }
            }
            if (activeMemory.relevantWebKnowledge.isNotEmpty()) {
                sb.append("\n• Conhecimento Web Salvo (pode estar desatualizado):")
                activeMemory.relevantWebKnowledge.forEach { w ->
                    val statusTag = if (w.isStale(nowMs)) " [desatualizado]" else " [recente]"
                    sb.append("\n  - ${w.title} (${dateFmt.format(Date(w.consultedAtMs))})$statusTag: ${w.summary.take(180)}")
                }
            }
            if (activeMemory.activeProjects.isNotEmpty()) {
                sb.append("\n• Projetos:")
                activeMemory.activeProjects.forEach { p ->
                    sb.append("\n  - ${p.name} (${p.primaryLanguage}): ${p.description.take(140)}")
                }
            }
        } else {
            sb.append("\n\nNenhum registro correspondente foi encontrado na memória local para esta consulta.")
        }

        sb.append("\n\nLimitação técnica: ").append(runtimeUnavailableReason)

        val offlineSources = activeMemory.relevantWebKnowledge.map { w ->
            WebSourceLink(
                title = "${w.title} (salvo offline)",
                uri = w.url,
                domain = w.domain,
                publishedAt = dateFmt.format(Date(w.consultedAtMs))
            )
        }
        return sb.toString() to offlineSources
    }
}
