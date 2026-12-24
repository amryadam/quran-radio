// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.boot

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.os.UserManager
import android.provider.Settings
import app.quranradio.eventually
import app.quranradio.radio.RadioService
import app.quranradio.testContext
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    /** Other apps wait for the end of this broadcast, so a slow disk may hold it for 5 s and no longer. */
    @Test fun aSlowDiskHoldsTheBroadcastForFiveSecondsAndTheRadioStillStarts() {
        val slow = CompletableDeferred<Unit>()
        val busy = List(64) { CoroutineScope(Dispatchers.IO).launch { runBlocking { slow.await() } } } // all its threads
        var ended = false
        val end = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                ended = true
            }
        }
        try {
            context.sendOrderedBroadcast(
                Intent(Intent.ACTION_BOOT_COMPLETED).setPackage(context.packageName), null, end, null, 0, null, null,
            )
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(4_999))
            assertFalse("the work is not done", ended)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1))
            eventually { ended }
            assertNull(startedService())
        } finally {
            slow.complete(Unit)
        }
        assertTheRadioStarts()
        runBlocking { busy.joinAll() }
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
