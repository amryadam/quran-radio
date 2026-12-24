// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler

interface NetworkWatch {
    fun start() // reports the present state at once
    fun stop()
}

/** Follows the default network. Android's "validated" flag is not used: the car has no Google services. */
class AndroidNetworkWatch(
    private val connectivity: ConnectivityManager,
    private val handler: Handler,
    private val onWifi: (Network) -> Unit,
    private val emit: (RadioEvent) -> Unit,
) : NetworkWatch {
    private var current: Network? = null
    private var wifi: Pair<Network, Boolean>? = null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (network == current) return
            current = network
            emit(RadioEvent.NetworkAvailable)
        }

        override fun onLost(network: Network) {
            if (network != current) return
            current = null
            wifi = null
            emit(RadioEvent.NetworkLost)
        }

        /** Told for each new Wi-Fi, and once more if Android then finds internet behind it. */
        override fun onCapabilitiesChanged(network: Network, can: NetworkCapabilities) {
            val now = (network to can.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                .takeIf { can.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }
            if (now == wifi) return
            val better = now != null && (now.first != wifi?.first || now.second)
            wifi = now
            if (better) onWifi(network)
        }
    }

    override fun start() {
        current = connectivity.activeNetwork
        emit(if (current == null) RadioEvent.NetworkLost else RadioEvent.NetworkAvailable)
        connectivity.registerDefaultNetworkCallback(callback, handler)
    }

    override fun stop() {
        connectivity.unregisterNetworkCallback(callback)
        wifi = null
    }
}
