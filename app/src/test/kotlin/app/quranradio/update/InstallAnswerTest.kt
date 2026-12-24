// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import app.quranradio.eventually
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.radio.RadioService
import app.quranradio.testContext
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Starts with what an earlier process left: a session that Android still asks about, and the note for the radio. */
class RestartedApp : UpdatingApp() {
    var session = 0

    override fun onCreate() {
        session = packageManager.packageInstaller
            .createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        val using = Job()
        val file = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + using)) {
            preferencesDataStoreFile("update")
        }
        runBlocking {
            file.edit { // these names must stay: the old version writes them, and the new one reads them
                it[longPreferencesKey("installAt")] = Instant.now().toEpochMilli()
                it[booleanPreferencesKey("radioWasOn")] = true
                it[intPreferencesKey("session")] = session
            }
            using.cancelAndJoin() // only one may use the file at a time
        }
        super.onCreate()
    }
}

/** What Android says to a process that is not the one that asked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = RestartedApp::class)
class InstallAnswerTest {
    private val context = testContext()
    private val app = shadowOf(context as Application)
    private val session = (context as RestartedApp).session

    private fun answer(id: Int, status: Int, to: Context = context) = InstallReceiver().onReceive(
        to,
        Intent().putExtra(PackageInstaller.EXTRA_SESSION_ID, id).putExtra(PackageInstaller.EXTRA_STATUS, status)
            .putExtra(Intent.EXTRA_INTENT, Intent("example.QUESTION")),
    )

    private fun log() = onMain { context.graph.log.read() }
    private fun radioGoesOn() = onMain { context.graph.updates!!.onReplaced() }

    @Test fun aCancelledInstallationForgetsTheRadio() {
        answer(session, PackageInstaller.STATUS_FAILURE_ABORTED)
        eventually { "Update installation: CANCELLED" in log() }
        assertFalse(radioGoesOn())
    }

    /** Android tells of an abandoned session some time later, when the next one may already run. */
    @Test fun aLateAnswerOfAnotherSessionChangesNothing() {
        answer(session + 1, PackageInstaller.STATUS_FAILURE_ABORTED)
        onMain { context.graph.load() }
        assertFalse("Update installation" in log())
        assertTrue(radioGoesOn())
    }

    private fun isBlocked() {
        eventually { "Update installation: BLOCKED" in log() }
        eventually { context.packageManager.packageInstaller.mySessions.isEmpty() }
        assertFalse(radioGoesOn())
    }

    @Test fun aCarWithoutAnInstallPageIsNoCrash() {
        app.checkActivities(true)
        answer(session, PackageInstaller.STATUS_PENDING_USER_ACTION)
        isBlocked()
    }

    @Test fun aCarThatForbidsItsInstallPageIsNoCrash() {
        val forbidding = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent) = throw SecurityException("not exported")
        }
        answer(session, PackageInstaller.STATUS_PENDING_USER_ACTION, to = forbidding)
        isBlocked()
    }

    @Test fun theRadioGoesOnAfterTheUpdateIfItWasOn() {
        ReplacedReceiver().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        onMain { context.graph.redrawWidgets().join() }
        var started: Intent? = null
        eventually { app.nextStartedService?.also { started = it } != null }
        assertEquals(RadioService::class.java.name, started!!.component!!.className)
        assertNull(app.nextStartedService)
    }
}
