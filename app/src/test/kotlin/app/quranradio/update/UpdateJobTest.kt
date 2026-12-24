// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.Application
import android.app.job.JobScheduler
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkInfo.DetailedState
import android.os.Looper
import app.quranradio.TestApp
import app.quranradio.boot.BootTrigger
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.StartKind
import app.quranradio.testContext
import java.io.IOException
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
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo

/** The app as it will be with a repository. No test reaches it: the car is offline. */
open class UpdatingApp : TestApp() {
    override fun newGraph() = graph(updateRepository = "example/example")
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

    /** Android starts the job at once then. Without it, nobody would check in this car start. */
    @Test fun aWifiThatIsAlreadyThereNeedsTheJobToo() {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        shadowOf(connectivity).setDefaultNetworkActive(true)
        shadowOf(connectivity).setActiveNetworkInfo(ShadowNetworkInfo.newInstance(DetailedState.CONNECTED, ConnectivityManager.TYPE_WIFI, 0, true, true))
        val wifi = ShadowNetworkCapabilities.newInstance()
        shadowOf(wifi).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        shadowOf(connectivity).setNetworkCapabilities(connectivity.activeNetwork, wifi)
        context.graph.settings.update { it.copy(startWithCar = false) }
        onMain { context.graph.bootStart.onTrigger(BootTrigger.BOOT_COMPLETED) }
        assertEquals(1, jobs().size)
    }

    /** Without a network the job can only fail, which is what this test needs. */
    @Test fun theJobStartsNoServiceAndIsNotRepeated() {
        val app = shadowOf(context as Application)
        app.clearStartedServices()
        val service = Robolectric.buildService(UpdateJob::class.java).create()
        val params = org.robolectric.util.ReflectionHelpers.newInstance(android.app.job.JobParameters::class.java)
        assertTrue("it goes on in the background", service.get().onStartJob(params))
        onMain { context.graph.load() }
        val finished = shadowOf(service.get())
        assertTrue(finished.isJobFinished && !finished.isRescheduleNeeded)
        assertNull(app.nextStartedService)
        assertNull(app.nextStartedActivity)
        assertTrue(jobs().isEmpty())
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
