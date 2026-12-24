// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.app.Application
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class SetupTest {
    @Test fun testsRunOnTheCarsAndroid() {
        assertEquals(28, Build.VERSION.SDK_INT)
        assertEquals("app.quranradio", BuildConfig.APPLICATION_ID)
        assertTrue(BuildConfig.BUILD_EPOCH_DAY > 20_000)
    }
}
