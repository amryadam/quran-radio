// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.Manifest
import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import app.quranradio.audio.SessionAccessService
import app.quranradio.update.InstallReceiver
import app.quranradio.update.UpdateJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ManifestTest {
    private val context = testContext()

    @Test fun theAppAsksForTheseRightsAndNoOthers() {
        val asked = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
            .filterNot { it.endsWith("DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") } // added by AndroidX for itself
        assertEquals(
            setOf(
                Manifest.permission.INTERNET, Manifest.permission.ACCESS_NETWORK_STATE,
                Manifest.permission.WAKE_LOCK, Manifest.permission.FOREGROUND_SERVICE,
                "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
                Manifest.permission.RECEIVE_BOOT_COMPLETED,
                Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.REQUEST_INSTALL_PACKAGES,
            ),
            asked.toSet(),
        )
    }

    @Test fun noBackupAndOnlyAndroidMayBindTheListener() {
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
        val listener = context.packageManager.getServiceInfo(ComponentName(context, SessionAccessService::class.java), 0)
        assertEquals(Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE, listener.permission)
    }

    /** Without the first two Android never starts the job. Another app must not be able to invent an answer. */
    @Test fun androidStartsTheUpdateJobAndNobodyElseAnswersAboutAnInstallation() {
        val job = context.packageManager.getServiceInfo(ComponentName(context, UpdateJob::class.java), 0)
        assertEquals("android.permission.BIND_JOB_SERVICE", job.permission)
        assertTrue(job.exported)
        val answers = context.packageManager.getReceiverInfo(ComponentName(context, InstallReceiver::class.java), 0)
        assertFalse(answers.exported)
    }
}
