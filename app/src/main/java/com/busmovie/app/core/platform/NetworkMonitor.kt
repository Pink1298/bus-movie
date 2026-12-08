package com.busmovie.app.core.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NetworkTransport(val label: String) {
    ETHERNET("LAN"),
    WIFI("Wi-Fi"),
    CELLULAR("Di động"),
    OTHER("Mạng"),
    OFFLINE("Mất mạng")
}

data class NetworkState(
    val isConnected: Boolean = false,
    val isMetered: Boolean = false,
    val transport: NetworkTransport = NetworkTransport.OFFLINE,
    val downstreamKbps: Int = 0
) {
    val isMeteredCellular: Boolean
        get() = isConnected && (transport == NetworkTransport.CELLULAR || isMetered)
}

class NetworkMonitor(context: Context) {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _networkState = MutableStateFlow(inspectCurrentNetwork())
    val networkState: StateFlow<NetworkState> = _networkState.asStateFlow()

    private val _isConnected = MutableStateFlow(_networkState.value.isConnected)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshState()
        }

        override fun onLost(network: Network) {
            refreshState()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            if (network == cm.activeNetwork) {
                updateFromCapabilities(networkCapabilities)
            } else {
                refreshState()
            }
        }
    }

    init {
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
        }
    }

    private fun refreshState() {
        val next = inspectCurrentNetwork()
        _networkState.value = next
        _isConnected.value = next.isConnected
    }

    private fun updateFromCapabilities(caps: NetworkCapabilities) {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) {
            _networkState.value = NetworkState()
            _isConnected.value = false
            return
        }
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            else -> NetworkTransport.OTHER
        }
        val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val downstream = caps.linkDownstreamBandwidthKbps.coerceAtLeast(0)
        val next = NetworkState(
            isConnected = true,
            isMetered = isMetered,
            transport = transport,
            downstreamKbps = downstream
        )
        _networkState.value = next
        _isConnected.value = true
    }

    private fun inspectCurrentNetwork(): NetworkState {
        val active = cm.activeNetwork ?: return NetworkState()
        val caps = cm.getNetworkCapabilities(active) ?: return NetworkState()
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return NetworkState()
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            else -> NetworkTransport.OTHER
        }
        val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val downstream = caps.linkDownstreamBandwidthKbps.coerceAtLeast(0)
        return NetworkState(
            isConnected = true,
            isMetered = isMetered,
            transport = transport,
            downstreamKbps = downstream
        )
    }
}
