package com.example.localai

import com.example.model.ConnectivityStatus
import com.example.model.PreferredOperationMode

/**
 * Explicit Hybrid Model Router states required by ASSISTENTE AI 3.2.
 */
enum class HybridRouterState(val label: String) {
    ONLINE_REMOTE("ONLINE (Remoto)"),
    OFFLINE_LOCAL("OFFLINE (Modelo Local)"),
    OFFLINE_MEMORY_ONLY("OFFLINE (Apenas Memória)"),
    MODEL_UNAVAILABLE("Modelo Indisponível")
}

data class HybridRouteDecision(
    val state: HybridRouterState,
    val reason: String,
    val allowsRemoteNetwork: Boolean
)

/**
 * Decides honestly between remote Gemini inference, on-device LiteRT-LM inference,
 * memory-only offline lookup, or unavailable model state.
 * Never routes to remote APIs when operating in OFFLINE_ONLY mode or when connectivity is offline.
 */
object HybridModelRouter {

    fun route(
        connectivity: ConnectivityStatus,
        preferredMode: PreferredOperationMode,
        runtimeAvailable: Boolean,
        hasCompatibleLocalModel: Boolean,
        resourceLoadAllowed: Boolean = true
    ): HybridRouteDecision {
        val networkUsable = connectivity == ConnectivityStatus.ONLINE || connectivity == ConnectivityStatus.LIMITED
        val localReady = runtimeAvailable && hasCompatibleLocalModel && resourceLoadAllowed

        return when (preferredMode) {
            PreferredOperationMode.OFFLINE_ONLY -> {
                if (localReady) {
                    HybridRouteDecision(
                        state = HybridRouterState.OFFLINE_LOCAL,
                        reason = "Modo offline ativo com modelo local compatível pronto.",
                        allowsRemoteNetwork = false
                    )
                } else {
                    HybridRouteDecision(
                        state = if (!runtimeAvailable || !resourceLoadAllowed) HybridRouterState.MODEL_UNAVAILABLE else HybridRouterState.OFFLINE_MEMORY_ONLY,
                        reason = when {
                            !runtimeAvailable -> "Motor nativo LiteRT-LM indisponível neste dispositivo."
                            !hasCompatibleLocalModel -> "Nenhum modelo .litertlm compatível instalado. Consulta restrita à memória local."
                            else -> "Recursos insuficientes no momento para carregar o modelo local."
                        },
                        allowsRemoteNetwork = false
                    )
                }
            }
            PreferredOperationMode.ONLINE_ONLY -> {
                if (networkUsable) {
                    HybridRouteDecision(
                        state = HybridRouterState.ONLINE_REMOTE,
                        reason = "Conexão ativa; usando modelo remoto conforme preferência.",
                        allowsRemoteNetwork = true
                    )
                } else {
                    HybridRouteDecision(
                        state = HybridRouterState.MODEL_UNAVAILABLE,
                        reason = "Modo somente online selecionado, mas sem conexão com a internet.",
                        allowsRemoteNetwork = false
                    )
                }
            }
            PreferredOperationMode.AUTO_HYBRID -> {
                when {
                    networkUsable -> HybridRouteDecision(
                        state = HybridRouterState.ONLINE_REMOTE,
                        reason = "Conexão ativa; utilizando modelo remoto configurado.",
                        allowsRemoteNetwork = true
                    )
                    localReady -> HybridRouteDecision(
                        state = HybridRouterState.OFFLINE_LOCAL,
                        reason = "Sem internet; alternado automaticamente para modelo local real.",
                        allowsRemoteNetwork = false
                    )
                    hasCompatibleLocalModel && !resourceLoadAllowed -> HybridRouteDecision(
                        state = HybridRouterState.MODEL_UNAVAILABLE,
                        reason = "Sem internet e recursos insuficientes para carregar o modelo local.",
                        allowsRemoteNetwork = false
                    )
                    else -> HybridRouteDecision(
                        state = HybridRouterState.OFFLINE_MEMORY_ONLY,
                        reason = "Sem internet e sem modelo local instalado. Apenas consulta à memória está disponível.",
                        allowsRemoteNetwork = false
                    )
                }
            }
        }
    }
}
