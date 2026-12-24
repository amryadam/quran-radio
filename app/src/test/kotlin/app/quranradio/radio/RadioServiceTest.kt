// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Notification
import android.content.Intent
import android.os.Looper
import android.provider.Settings
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.testContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The whole app without a network, so nothing reaches the live streams. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class RadioServiceTest {
    private val context = testContext()
    private val service = Robolectric.buildService(RadioService::class.java)
    private val controller get() = context.graph.controller

    @Before fun goOffline() {
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
        val connectivity = shadowOf(context.getSystemService(android.net.ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
        service.create()
    }

    @After fun stopRadio() = controller.stop()

    private fun start(intent: Intent?) = service.get().onStartCommand(intent, 0, 1).also { settle() }

    /** The saved values are read and written on another thread. */
    private fun settle() = onMain {
        context.graph.load()
        context.graph.store.saveBootHandled() // waits in line behind every earlier write
    }

    private fun play() = start(shadowOf(RadioService.playIntent(context)).savedIntent)

    private fun notification(): Notification = shadowOf(service.get()).lastForegroundNotification

    @Test fun playGoesToTheForegroundAndWaitsForInternet() {
        assertEquals(android.app.Service.START_STICKY, play())
        assertEquals(Phase.WAITING_FOR_INTERNET, controller.state.value.phase)
        assertEquals("Waiting for internet", notification().extras.getString(Notification.EXTRA_TEXT))
        assertEquals(listOf("Stop"), notification().actions.map { it.title })
    }

    /** The music plays before the internet comes, so the player is never opened. */
    private fun yieldToCarPlay() {
        play()
        controller.dispatch(RadioEvent.SessionsChanged(FakeRadio.access(carPlayPlaying = true)))
        controller.dispatch(RadioEvent.NetworkAvailable)
        assertEquals(Phase.YIELDED, controller.state.value.phase)
    }

    @Test fun whileWaitingForCarPlayTheNotificationOffersPlayAndStop() {
        yieldToCarPlay()
        assertEquals(listOf("Play", "Stop"), notification().actions.map { it.title })
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test fun theRadiosOwnMediaSessionIsOffWhileItWaits() {
        play()
        assertFalse(service.get().session.isActive)
        controller.stop()
        yieldToCarPlay()
        assertFalse("a pause key must reach CarPlay", service.get().session.isActive)
    }

    @Test fun stopLeavesTheForegroundAndEnds() {
        play()
        context.sendBroadcast(shadowOf(RadioService.stopIntent(context)).savedIntent)
        shadowOf(Looper.getMainLooper()).idle()
        settle()
        assertEquals(Phase.STOPPED, controller.state.value.phase)
        assertTrue(shadowOf(service.get()).isForegroundStopped)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test fun aRestartInTheSameBootStartsAutomatically() {
        onMain {
            context.graph.load()
            context.graph.store.saveStart()
        }
        start(null)
        assertTrue(controller.state.value.wanted)
        assertEquals(StartKind.AUTOMATIC, controller.state.value.start)
    }

    @Test fun aRestartAfterAnEarlierBootEnds() {
        onMain {
            context.graph.load()
            context.graph.store.saveStart()
        }
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 8)
        start(null)
        assertFalse(controller.state.value.wanted)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test fun playAndStopAreDifferentIntents() {
        assertTrue(shadowOf(RadioService.playIntent(context)).isForegroundService)
        assertTrue(shadowOf(RadioService.stopIntent(context)).isBroadcast)
        assertNotNull(shadowOf(RadioService.stopIntent(context)).savedIntent.component)
    }

    /** The service must be in the foreground at once, but it knows nothing yet. */
    @Test fun nothingIsDecidedBeforeTheSavedValuesAreKnown() {
        onMain {
            context.graph.load()
            context.graph.store.saveStart()
        }
        service.get().onStartCommand(null, 0, 1)
        assertNotNull(notification())
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
        settle()
        assertTrue(controller.state.value.wanted)
    }
}
