// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.app.Application
import android.content.ComponentName
import android.provider.Settings
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class SessionAccessServiceTest {
    private val context = testContext()

    @Test fun itAsksToBeDisconnectedAndReadsNothing() {
        val service = Robolectric.setupService(SessionAccessService::class.java)
        service.onListenerConnected()
        assertEquals(1, shadowOf(service).unbindRequestCount)
        // Android passes real notifications here. The service must not even look at them.
        service.onNotificationPosted(null)
        service.onNotificationRemoved(null)
    }

    @Test fun grantedFollowsAndroidsList() {
        assertFalse(SessionAccessService.granted(context))
        Settings.Secure.putString(
            context.contentResolver, "enabled_notification_listeners",
            SessionAccessService.component(context).flattenToString(),
        )
        assertTrue(SessionAccessService.granted(context))
    }

    @Test fun theNameMatchesTheAdbCommand() =
        assertEquals(
            ComponentName("app.quranradio", "app.quranradio.audio.SessionAccessService"),
            SessionAccessService.component(context),
        )
}
