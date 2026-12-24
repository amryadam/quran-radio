// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.Application
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkInfo.DetailedState
import android.os.Looper
import app.quranradio.TestApp
import app.quranradio.boot.BootTrigger
import app.quranradio.eventually
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.StartKind
import app.quranradio.testContext
import java.io.File
import java.io.IOException
import java.net.URL
import java.net.URLConnection
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo
import org.robolectric.util.ReflectionHelpers

/** The app as it will be with a repository, which answers nothing and counts the questions. */
open class UpdatingApp : TestApp() {
    val checks = AtomicInteger()
    private val source = object : UpdateSource {
        override fun manifest(open: (URL) -> URLConnection): String {
            checks.incrementAndGet()
            throw IOException("no internet")
        }
        override fun apk(
            into: File, found: UpdateManifest, open: (URL) -> URLConnection, progress: (Long) -> Unit,
        ) = throw IOException("no internet")
    }

    override fun newGraph() = graph(updateRepository = "example/example", source)
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = UpdatingApp::class)
class UpdateJobTest {
    private val context = testContext()
    private val scheduler = context.getSystemService(JobScheduler::class.java)

    @Before fun goOffline() {
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
        onMain { context.graph.load() }
    }

    private fun jobs() = scheduler.allPendingJobs

    @Test fun aCarStartWithoutTheRadioLeavesOneJobThatNeedsWifi() {
        context.graph.settings.update { it.copy(startWithCar = false) }
        BootTrigger.entries.forEach { trigger -> onMain { context.graph.bootStart.onTrigger(trigger) } }
        val job = jobs().single()
        val network = job.requiredNetwork!!
        assertTrue(network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
        listOf(NetworkCapabilities.NET_CAPABILITY_INTERNET, NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .forEach { assertTrue(network.hasCapability(it)) }
        assertFalse("it ends with this car start", job.isPersisted)
        assertFalse("it cannot go round in circles", job.isPeriodic)
    }

    @Test fun theRunningRadioNeedsNoJobAndAStoppedOneLeavesIt() {
        onMain { context.graph.controller.play(StartKind.AUTOMATIC) }
        assertTrue(jobs().isEmpty())
        context.graph.controller.stop()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, jobs().size)
        onMain { context.graph.controller.play(StartKind.DRIVER) }
        assertTrue("the radio listens itself again", jobs().isEmpty())
        context.graph.controller.stop()
    }

    private fun goOnline(type: Int, transport: Int) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        shadowOf(connectivity).setDefaultNetworkActive(true)
        shadowOf(connectivity).setActiveNetworkInfo(ShadowNetworkInfo.newInstance(DetailedState.CONNECTED, type, 0, true, true))
        val network = ShadowNetworkCapabilities.newInstance()
        shadowOf(network).addTransportType(transport)
        shadowOf(connectivity).setNetworkCapabilities(connectivity.activeNetwork, network)
    }

    private fun goOnWifi() = goOnline(ConnectivityManager.TYPE_WIFI, NetworkCapabilities.TRANSPORT_WIFI)

    private val checks get() = (context as UpdatingApp).checks.get()
    private fun failures() = onMain { context.graph.log.read() }.split("Update check failed").size - 1

    @Test fun theOpenedAppChecksOnceOnWifi() {
        goOnWifi()
        context.graph.screenOpen.value = true
        eventually { failures() == 1 }
        assertEquals(1, checks)
    }

    @Test fun theOpenedAppNeverChecksOverMobileData() {
        goOnline(ConnectivityManager.TYPE_MOBILE, NetworkCapabilities.TRANSPORT_CELLULAR)
        context.graph.screenOpen.value = true
        repeat(20) {
            Thread.sleep(5)
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals(0, checks)
    }

    /** Android starts the job at once then. Without it, nobody would check in this car start. */
    @Test fun aWifiThatIsAlreadyThereNeedsTheJobToo() {
        goOnWifi()
        context.graph.settings.update { it.copy(startWithCar = false) }
        onMain { context.graph.bootStart.onTrigger(BootTrigger.BOOT_COMPLETED) }
        assertEquals(1, jobs().size)
    }

    /** Without a network the job can only fail, which is what this test needs. */
    @Test fun theJobStartsNoServiceAndIsNotRepeated() {
        val app = shadowOf(context as Application)
        app.clearStartedServices()
        val service = Robolectric.buildService(UpdateJob::class.java).create()
        val params = ReflectionHelpers.newInstance(JobParameters::class.java)
        assertTrue("it goes on in the background", service.get().onStartJob(params))
        onMain { context.graph.load() }
        val finished = shadowOf(service.get())
        assertTrue(finished.isJobFinished && !finished.isRescheduleNeeded)
        assertNull(app.nextStartedService)
        assertNull(app.nextStartedActivity)
        assertTrue(jobs().isEmpty())
    }

    @Test fun theJobChecksOnItsWifiAndThenEnds() {
        val service = Robolectric.buildService(UpdateJob::class.java).create()
        val params = ReflectionHelpers.newInstance(JobParameters::class.java)
        ReflectionHelpers.setField(params, "network", ShadowNetwork.newInstance(1))
        assertTrue(service.get().onStartJob(params))
        eventually { shadowOf(service.get()).isJobFinished }
        assertEquals(1, checks)
        assertFalse(shadowOf(service.get()).isRescheduleNeeded)
    }

    @Test fun aJobThatLostItsWifiIsStillOwed() {
        val service = Robolectric.buildService(UpdateJob::class.java).create()
        assertTrue(service.get().onStopJob(ReflectionHelpers.newInstance(JobParameters::class.java)))
    }

    /** Sound comes first: a check that never ends does not hold the radio back. */
    @Test fun theRadioStartsWithoutWaitingForACheck() {
        onMain { context.graph.controller.play(StartKind.AUTOMATIC) }
        context.graph.updates!!.checkByItself { Thread.sleep(60_000); throw IOException() }
        context.graph.controller.dispatch(RadioEvent.NetworkAvailable)
        assertEquals(listOf("connect"), (context as UpdatingApp).player.calls)
        context.graph.controller.stop()
    }
}
