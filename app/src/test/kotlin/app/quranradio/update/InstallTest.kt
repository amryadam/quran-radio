// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.Application
import android.app.job.JobScheduler
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import app.quranradio.boot.BootTrigger
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.testContext
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowPackageInstaller

@Implements(PackageInstaller::class)
class ForbiddingInstaller : ShadowPackageInstaller() {
    @Implementation override fun createSession(params: PackageInstaller.SessionParams): Int =
        throw SecurityException("User restriction prevents installing")
}

@Implements(PackageInstaller::class)
class FullInstaller : ShadowPackageInstaller() {
    @Implementation override fun createSession(params: PackageInstaller.SessionParams): Int =
        throw IllegalStateException("Too many active sessions")
}

@Implements(PackageInstaller.Session::class)
class TakenBackSession : ShadowPackageInstaller.ShadowSession() {
    @Implementation override fun commit(statusReceiver: IntentSender) =
        throw SecurityException("commit not allowed after destruction")
}

/** The real app in a debug build, which has no repository. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class InstallTest {
    private val context = testContext()
    private val app = shadowOf(context as Application)

    @Before fun goOffline() {
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
    }

    @Test fun withoutARepositoryThereIsNoUpdateAndNoJob() {
        assertNull(context.graph.updates)
        onMain {
            context.graph.load()
            context.graph.settings.update { it.copy(startWithCar = false) }
            context.graph.bootStart.onTrigger(BootTrigger.BOOT_COMPLETED)
        }
        assertTrue(context.getSystemService(JobScheduler::class.java).allPendingJobs.isEmpty())
    }

    @Test fun androidsQuestionIsShownToTheDriver() {
        val question = Intent("example.QUESTION")
        InstallReceiver().onReceive(
            context,
            Intent().putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_PENDING_USER_ACTION)
                .putExtra(Intent.EXTRA_INTENT, question),
        )
        assertEquals("example.QUESTION", app.nextStartedActivity.action)
    }

    @Test fun androidsAnswersAreUnderstood() {
        assertEquals(
            listOf(
                InstallResult.INSTALLED, InstallResult.FAILED, InstallResult.BLOCKED, InstallResult.CANCELLED,
                InstallResult.FAILED, InstallResult.FAILED, InstallResult.NO_SPACE, InstallResult.FAILED,
            ),
            (0..7).map(InstallReceiver::resultOf),
        )
    }

    @Test fun theFileIsHandedToAndroidOnce() {
        val installer = SessionInstaller(context)
        val file = File(context.cacheDir, "a.apk").also { it.writeText("apk") }
        installer.install(installer.newSession(file), file)
        val session = installer.newSession(file) // the first session is given back
        installer.install(session, file)
        assertEquals(session, context.packageManager.packageInstaller.mySessions.single().sessionId)
        installer.abandon(session)
        assertTrue(context.packageManager.packageInstaller.mySessions.isEmpty())
    }

    private fun refused(): Throwable? {
        val file = File(context.cacheDir, "a.apk").also { it.writeText("apk") }
        return assertThrows(IOException::class.java) {
            val installer = SessionInstaller(context)
            installer.install(installer.newSession(file), file)
        }.cause
    }

    /** Android 9 answers both cases with an exception that would end the app and the radio with it. */
    @Test @Config(shadows = [ForbiddingInstaller::class])
    fun aCarThatForbidsInstallingIsAnOrdinaryFailure() = assertTrue(refused() is SecurityException)

    @Test @Config(shadows = [FullInstaller::class])
    fun tooManySessionsAreAnOrdinaryFailure() = assertTrue(refused() is IllegalStateException)

    @Test @Config(shadows = [TakenBackSession::class])
    fun aSessionThatIsTakenBackDuringTheCopyIsAnOrdinaryFailure() {
        assertTrue(refused() is SecurityException)
        assertTrue("nothing stays behind", context.packageManager.packageInstaller.mySessions.isEmpty())
    }

    @Test fun theNewVersionStartsNothingByItself() {
        ReplacedReceiver().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        onMain { context.graph.redrawWidgets().join() }
        assertTrue("App replaced" in onMain { context.graph.log.read() })
        assertNull(app.nextStartedService)
    }
}
