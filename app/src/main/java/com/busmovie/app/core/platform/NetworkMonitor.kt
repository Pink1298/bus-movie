package com.busmovie.app.core.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class NetworkTransport(val label: String) {
    ETHERNET("LAN"),
    WIFI("Wi-Fi"),
    CELLULAR("Di động"),
    OTHER("Mạng"),
    OFFLINE("Mất mạng")
}

enum class NetworkHealthLevel(val label: String) {
    GOOD("Tốt"),
    MODERATE("Trung bình"),
    SLOW("Mạng chậm"),
    OFFLINE("Mất mạng")
}

object NetworkSpeedFormatter {
    fun formatBytesPerSec(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        if (bytesPerSec < 1024L * 1024L) {
            val kb = (bytesPerSec / 1024L).coerceAtLeast(1L)
            return "$kb KB/s"
        }
        return String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
    }
}

object NetworkHealthPolicy {
    fun evaluate(
        isConnected: Boolean,
        isBuffering: Boolean,
        consecutiveBufferingSec: Int,
        bufferedAheadMs: Long,
        liveDownloadBytesPerSec: Long,
        reportedDownstreamKbps: Int
    ): NetworkHealthLevel {
        if (!isConnected) return NetworkHealthLevel.OFFLINE
        val slowByStall = isBuffering && consecutiveBufferingSec >= 4
        val slowByThroughput = isBuffering && liveDownloadBytesPerSec in 1L until 250_000L
        val slowByLowBufferAndSpeed =
            bufferedAheadMs in 1L until 2_500L && liveDownloadBytesPerSec in 1L until 300_000L
        if (slowByStall || slowByThroughput || slowByLowBufferAndSpeed) {
            return NetworkHealthLevel.SLOW
        }
        if (isBuffering || bufferedAheadMs in 1L until 6_000L || reportedDownstreamKbps in 1 until 3_000) {
            return NetworkHealthLevel.MODERATE
        }
        return NetworkHealthLevel.GOOD
    }
}

data class NetworkState(
    val isConnected: Boolean = false,
    val isMetered: Boolean = false,
    val transport: NetworkTransport = NetworkTransport.OFFLINE,
    val downstreamKbps: Int = 0,
    val signalStrengthDbm: Int? = null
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
        val signalDbm = extractSignalStrengthDbm(caps)
        val next = NetworkState(
            isConnected = true,
            isMetered = isMetered,
            transport = transport,
            downstreamKbps = downstream,
            signalStrengthDbm = signalDbm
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
            downstreamKbps = downstream,
            signalStrengthDbm = extractSignalStrengthDbm(caps)
        )
    }

    private fun extractSignalStrengthDbm(caps: NetworkCapabilities): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val strength = caps.signalStrength
        return if (strength != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED) strength else null
    }

    fun sampleAppRxBytes(): Long {
        val uidBytes = runCatching { TrafficStats.getUidRxBytes(Process.myUid()) }.getOrDefault(-1L)
        if (uidBytes >= 0L) return uidBytes
        val totalBytes = runCatching { TrafficStats.getTotalRxBytes() }.getOrDefault(-1L)
        return totalBytes.coerceAtLeast(0L)
    }
}
