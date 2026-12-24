// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.boot

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.os.UserManager
import android.provider.Settings
import app.quranradio.eventually
import app.quranradio.radio.RadioService
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class BootReceiverTest {
    private val context = testContext()
    private val users = shadowOf(context.getSystemService(UserManager::class.java))

    @Before fun setBootCount() {
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
    }

    private fun send(action: String) {
        context.sendBroadcast(Intent(action))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun startedService() = shadowOf(context as Application).nextStartedService?.component?.className

    /** The saved values are read on another thread first. */
    private fun assertTheRadioStarts() {
        var started: String? = null
        eventually { startedService().also { started = it } != null }
        assertEquals(RadioService::class.java.name, started)
    }

    @Test fun anUnlockedUserStartsAtOnceAndOnlyOnce() {
        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertTheRadioStarts()
        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNull(startedService())
    }

    /** The radio starts in the background. The car's own screen or CarPlay stays in front. */
    @Test fun noScreenEverOpensByItself() {
        listOf(Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED).forEach {
            BootReceiver().onReceive(context, Intent(it))
        }
        assertTheRadioStarts()
        assertNull(shadowOf(context as Application).nextStartedActivity)
    }

    @Test fun aLockedUserStartsAfterTheUnlock() {
        users.setUserUnlocked(false)
        BootReceiver().onReceive(context, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertNull(startedService())
        users.setUserUnlocked(true)
        send(Intent.ACTION_USER_UNLOCKED)
        assertTheRadioStarts()
    }

    @Test fun nothingTouchesNormalStorageBeforeTheUnlock() {
        users.setUserUnlocked(false)
        BootReceiver().onReceive(context, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertEquals(emptyList<String>(), context.filesDir.walk().filter { it.isFile }.map { it.name }.toList())
    }

    @Test fun otherBroadcastsAreIgnored() {
        BootReceiver().onReceive(context, Intent(Intent.ACTION_TIME_TICK))
        assertNull(startedService())
    }
}
