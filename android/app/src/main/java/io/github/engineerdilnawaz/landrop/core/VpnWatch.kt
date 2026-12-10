package io.github.engineerdilnawaz.landrop.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Whether this phone is on a VPN. A VPN takes everything the phone sends down its tunnel, LANDrop's
 * announcements included, so devices stop finding each other while one is on. Android says so plainly: the
 * network carrying the app's traffic is a VPN when it is missing NOT_VPN. It follows the phone, so turning a
 * VPN on or off shows at once.
 */
class VpnWatch(context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            _on.value = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        }

        // No network at all is not a VPN: the connection bar has that case.
        override fun onLost(network: Network) { _on.value = false }
    }

    fun start() = runCatching { manager.registerDefaultNetworkCallback(callback) }.let { }

    fun stop() = runCatching { manager.unregisterNetworkCallback(callback) }.let { }
}
