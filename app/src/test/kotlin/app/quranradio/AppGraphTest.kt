// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.app.AlarmManager
import android.app.job.JobScheduler
import android.content.Intent
import android.location.LocationManager
import android.net.ConnectivityManager
import android.os.Looper
import android.os.StrictMode
import app.quranradio.radio.Phase
import app.quranradio.radio.StartKind
import app.quranradio.schedule.CairoTime
import java.io.File
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class AppGraphTest {
    private val context = testContext()

    @Test fun aClockThatIsSetLateIsNoticed() {
        val before = context.graph.clockChanges.value
        context.sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED))
        context.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(before + 2, context.graph.clockChanges.value)
    }

    @Test fun savedProgrammesAreReadWhileTheRadioWaitsForInternet() {
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
        val date = CairoTime.listDate(Instant.now())
        File(context.filesDir, "schedule").mkdirs()
        File(context.filesDir, "schedule/$date.json").writeText(
            """{"isSuccess":true,"data":[{"day":"$date","fromTime":"01:00 AM","toTime":"12:59 AM","title":"أ"}]}"""
        )
        onMain {
            context.graph.load()
            context.graph.controller.play(StartKind.AUTOMATIC)
        }
        assertEquals(Phase.WAITING_FOR_INTERNET, context.graph.controller.state.value.phase)
        val until = System.nanoTime() + 5_000_000_000 // the file is read on another thread
        while (context.graph.schedule.today.value == null && System.nanoTime() < until) {
            Thread.sleep(10)
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals("أ", context.graph.schedule.today.value?.items?.single()?.title)
        context.graph.controller.stop()
    }

    /** Also not while the graph is made: the saved values are read on another thread. */
    @Test fun theAppDoesNoDiskWorkOnTheMainThread() {
        assertTrue("debug builds watch for it", StrictMode.getThreadPolicy().toString() != StrictMode.ThreadPolicy.LAX.toString())
        val found = mutableListOf<String>()
        val rules = StrictMode.getThreadPolicy()
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork()
                .penaltyListener({ it.run() }) { found += it.stackTraceToString() }.build()
        )
        try {
            val graph = context.graph
            onMain { graph.load() }
            graph.log.add("a line")
            graph.settings.update { it.copy(steadyVolume = false) }
            graph.usage.update()
            graph.schedule.nextCheck(Instant.now())
            graph.details.read()
            graph.redrawWidgets()
            onMain { graph.controller.play(StartKind.AUTOMATIC) }
            shadowOf(Looper.getMainLooper()).idle()
            graph.controller.stop()
        } finally {
            StrictMode.setThreadPolicy(rules)
        }
        assertEquals(emptyList<String>(), found.filter { "app.quranradio" in it })
    }

    /** The budget of a stopped radio: nothing of this app may go on working. */
    @Test fun aStoppedRadioLeavesNothingRunning() {
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        onMain {
            context.graph.load()
            context.graph.controller.play(StartKind.AUTOMATIC)
        }
        assertEquals("while it runs it listens to the network", 1, connectivity.networkCallbacks.size)
        context.graph.controller.stop()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(connectivity.networkCallbacks.isEmpty())
        assertTrue(shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.isEmpty())
        assertTrue(context.getSystemService(JobScheduler::class.java).allPendingJobs.isEmpty())
        val sensors = shadowOf(context.getSystemService(LocationManager::class.java))
        assertTrue(sensors.getLocationUpdateListeners(LocationManager.GPS_PROVIDER).isEmpty())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5)) // Media3 lets its locks go a second later
        eventually { shadowOf(Looper.getMainLooper()).nextScheduledTaskTime == Duration.ZERO } // a timer would stay
    }
}
