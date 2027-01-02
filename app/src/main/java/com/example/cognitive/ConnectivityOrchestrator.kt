package com.example.cognitive

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.model.ConnectivitySnapshot
import com.example.model.ConnectivityStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Automatic Connectivity Orchestrator (ACO).
 * Monitors real Android ConnectivityManager state (ONLINE / LIMITED / RECONNECTING / OFFLINE)
 * and publishes transitions cleanly without losing ongoing conversation state.
 */
class ConnectivityOrchestrator(context: Context) {

    private val connectivityManager: ConnectivityManager? =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    private val _snapshot = MutableStateFlow(readCurrentSnapshot())
    val snapshot: StateFlow<ConnectivitySnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val prev = _snapshot.value.status
            if (prev == ConnectivityStatus.OFFLINE) {
                _snapshot.value = _snapshot.value.copy(
                    status = ConnectivityStatus.RECONNECTING,
                    lastTransitionAtMs = System.currentTimeMillis()
                )
            }
            refresh()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _snapshot.value = snapshotFromCapabilities(
                capabilities = networkCapabilities,
                pendingCount = _snapshot.value.pendingSyncCount
            )
        }

        override fun onLost(network: Network) {
            refresh()
        }
    }

    fun start() {
        if (registered) return
        val cm = connectivityManager ?: return
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
            registered = true
        }
        refresh()
    }

    fun stop() {
        if (!registered) return
        val cm = connectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(callback) }
        registered = false
    }

    fun refresh(): ConnectivitySnapshot {
        val next = readCurrentSnapshot().copy(pendingSyncCount = _snapshot.value.pendingSyncCount)
        _snapshot.value = next
        return next
    }

    fun updatePendingSyncCount(count: Int) {
        _snapshot.value = _snapshot.value.copy(pendingSyncCount = count.coerceAtLeast(0))
    }

    private fun readCurrentSnapshot(): ConnectivitySnapshot {
        val cm = connectivityManager ?: return ConnectivitySnapshot(status = ConnectivityStatus.OFFLINE, isValidated = false)
        val activeNetwork = runCatching { cm.activeNetwork }.getOrNull()
            ?: return ConnectivitySnapshot(status = ConnectivityStatus.OFFLINE, isValidated = false)
        val caps = runCatching { cm.getNetworkCapabilities(activeNetwork) }.getOrNull()
            ?: return ConnectivitySnapshot(status = ConnectivityStatus.OFFLINE, isValidated = false)
        return snapshotFromCapabilities(caps, pendingCount = _snapshot.valueOrZero())
    }

    private fun MutableStateFlow<ConnectivitySnapshot>?.valueOrZero(): Int =
        this?.value?.pendingSyncCount ?: 0

    companion object {
        fun resolveStatus(
            hasInternet: Boolean,
            isValidated: Boolean,
            downstreamKbps: Int
        ): ConnectivityStatus = when {
            !hasInternet -> ConnectivityStatus.OFFLINE
            !isValidated -> ConnectivityStatus.LIMITED
            downstreamKbps in 1..250 -> ConnectivityStatus.LIMITED
            else -> ConnectivityStatus.ONLINE
        }

        private fun snapshotFromCapabilities(
            capabilities: NetworkCapabilities,
            pendingCount: Int
        ): ConnectivitySnapshot {
            val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val isMetered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            val downstream = capabilities.linkDownstreamBandwidthKbps
            return ConnectivitySnapshot(
                status = resolveStatus(hasInternet, isValidated, downstream),
                isMetered = isMetered,
                isValidated = isValidated,
                downstreamKbps = downstream,
                lastTransitionAtMs = System.currentTimeMillis(),
                pendingSyncCount = pendingCount
            )
        }
    }
}
