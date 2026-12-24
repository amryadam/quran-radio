// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class NetworkWatchTest {
    private val connectivity = testContext().getSystemService(ConnectivityManager::class.java)
    private val events = mutableListOf<RadioEvent>()
    private val wifis = mutableListOf<Network>()
    private val watch = AndroidNetworkWatch(connectivity, Handler(Looper.getMainLooper()), { wifis += it }) { events += it }
    private val other: Network = ShadowNetwork.newInstance(77)

    private fun callback() = shadowOf(connectivity).networkCallbacks.single()

    @Test fun thePresentNetworkIsReportedAtOnceAndOnlyOnce() {
        watch.start()
        assertEquals(listOf<RadioEvent>(RadioEvent.NetworkAvailable), events)
        callback().onAvailable(connectivity.activeNetwork!!) // Android repeats it after the registration
        assertEquals(1, events.size)
    }

    @Test fun noNetworkIsReportedAtOnce() {
        shadowOf(connectivity).setDefaultNetworkActive(false)
        shadowOf(connectivity).setActiveNetworkInfo(null)
        watch.start()
        assertEquals(listOf<RadioEvent>(RadioEvent.NetworkLost), events)
    }

    @Test fun aChangedNetworkIsReportedAndTheOldOnesEndIsNot() {
        watch.start()
        val old = connectivity.activeNetwork!!
        events.clear()
        callback().onAvailable(other)
        callback().onLost(old)
        assertEquals(listOf<RadioEvent>(RadioEvent.NetworkAvailable), events)
        callback().onLost(other)
        assertEquals(RadioEvent.NetworkLost, events.last())
    }

    @Test fun stopEndsTheCallback() {
        watch.start()
        watch.stop()
        assertTrue(shadowOf(connectivity).networkCallbacks.isEmpty())
    }

    private fun can(transport: Int, validated: Boolean) = ShadowNetworkCapabilities.newInstance().also {
        shadowOf(it).addTransportType(transport)
        if (validated) shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    @Test fun eachWifiIsToldAndMobileDataIsNot() {
        watch.start()
        val wifi = connectivity.activeNetwork!!
        callback().onCapabilitiesChanged(wifi, can(NetworkCapabilities.TRANSPORT_CELLULAR, validated = true))
        assertTrue(wifis.isEmpty())
        repeat(3) { callback().onCapabilitiesChanged(wifi, can(NetworkCapabilities.TRANSPORT_WIFI, validated = false)) }
        assertEquals(listOf(wifi), wifis)
        repeat(3) { callback().onCapabilitiesChanged(wifi, can(NetworkCapabilities.TRANSPORT_WIFI, validated = true)) }
        assertEquals("once more with internet", listOf(wifi, wifi), wifis)
        callback().onLost(wifi)
        callback().onAvailable(other)
        callback().onCapabilitiesChanged(other, can(NetworkCapabilities.TRANSPORT_WIFI, validated = true))
        assertEquals(listOf(wifi, wifi, other), wifis)
        assertTrue("the radio hears nothing of it", events.none { it.toString().contains("ifi") })
    }
}
