// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_DENIED
import android.location.LocationManager
import android.net.ConnectivityManager
import android.provider.Settings
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import app.quranradio.TestApp
import app.quranradio.eventually
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.picture.PictureStore
import app.quranradio.picture.jpeg
import app.quranradio.radio.RadioService
import app.quranradio.schedule.CairoTime
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.util.ReflectionHelpers

/** The real app without a network. */
@OptIn(ExperimentalTestApi::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w1200dp-h480dp-land-notnight")
class MainActivityTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = testContext()

    @Before fun goOffline() {
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
        onMain { context.graph.load() }
    }

    @Test fun playStartsTheServiceAndTheLanguageChangesAtOnce() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertTrue(context.graph.screenOpen.value)
            compose.onNodeWithText("Stopped").assertIsDisplayed()
            compose.onNodeWithText("Play").performClick()
            val started = shadowOf(context as android.app.Application).nextStartedService
            assertEquals(RadioService::class.java.name, started.component!!.className)
            context.graph.settings.update { it.copy(language = AppLanguage.ARABIC) }
            compose.onNodeWithText("متوقف").assertIsDisplayed()
            scenario.onActivity { it.finish() }
        }
        assertFalse(context.graph.screenOpen.value)
    }

    /** The list and the picture are both saved already, so nothing is asked of the internet. */
    @Test fun thePictureIsOnTheMainScreenOnly() {
        val address = "https://example.invalid/a.jpeg"
        val date = CairoTime.listDate(Instant.now())
        File(context.filesDir, "schedule").mkdirs()
        File(context.filesDir, "schedule/$date.json").writeText(
            """{"isSuccess":true,"data":[{"day":"$date","fromTime":"01:00 AM","toTime":"12:59 AM",
                "title":"أ","imageURL":"$address"}]}"""
        )
        File(context.cacheDir, "pictures").mkdirs()
        File(context.cacheDir, "pictures/${PictureStore.name(address)}").writeBytes(jpeg(1138, 640))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitUntilAtLeastOneExists(hasTestTag("picture"), 10_000)
            compose.onNodeWithText("Today").performClick()
            compose.onNodeWithTag("picture").assertDoesNotExist()
            scenario.onActivity { it.finish() }
        }
    }

    /** Taps the button and answers Android's question with no. Gives what the app opened then. */
    private fun refuse(scenario: ActivityScenario<MainActivity>, mayAskAgain: Boolean, hasPage: Boolean = true): Intent? {
        val application = shadowOf(context as Application)
        compose.onNodeWithText("Show prayer times").performClick()
        scenario.onActivity {
            val question = shadowOf(it).lastRequestedPermission
            val asked = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            asked.forEach { name -> shadowOf(context.packageManager).setShouldShowRequestPermissionRationale(name, mayAskAgain) }
            application.checkActivities(!hasPage) // then a missing page throws, as in a car
            while (application.nextStartedActivity != null) Unit
            ReflectionHelpers.setField(Activity::class.java, it, "mHasCurrentPermissionsRequest", false) // as Android does
            it.onRequestPermissionsResult(question.requestCode, asked, intArrayOf(PERMISSION_DENIED, PERMISSION_DENIED))
        }
        compose.waitForIdle()
        return application.nextStartedActivity
    }

    @Test fun afterDontAskAgainTheButtonOpensThePageOfTheApp() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertNull("no", refuse(scenario, mayAskAgain = true))
            assertNull("don't ask again", refuse(scenario, mayAskAgain = false))
            val page = refuse(scenario, mayAskAgain = false)
            assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, page?.action)
            assertEquals("package:${context.packageName}", page?.dataString)
            assertNull(refuse(scenario, mayAskAgain = false, hasPage = false))
            onMain { assertTrue("no page for the settings" in context.graph.log.read()) }
            compose.onNodeWithText("Show prayer times").assertIsDisplayed()
            scenario.onActivity { it.finish() }
        }
    }

    /** The car's window is 1760 x 656 dp, and the pages are drawn for 480 dp in height. */
    @Test @Config(qualifiers = "w1760dp-h656dp-land-mdpi") fun everyPageFillsTheWindowOfTheCar() {
        fun height(button: SemanticsMatcher) = compose.onNode(button).fetchSemanticsNode().size.height
        val back = hasClickAction() and hasContentDescription("Back")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertEquals(104, height(hasClickAction() and hasText("Today")))
            compose.onNodeWithText("Today").performClick()
            assertEquals(104, height(back))
            compose.onNode(back).performClick()
            compose.onNodeWithText("Settings").performClick()
            assertEquals(104, height(back))
            compose.onNodeWithText("About").performClick()
            assertEquals(104, height(back))
            scenario.onActivity { it.finish() }
        }
    }

    /** The car of the user: no GPS, and the internet comes a little later than the screen. */
    @Test fun withoutAGpsTheInternetGivesThePrayerTimes() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(context.getSystemService(LocationManager::class.java))
            .setProviderEnabled(LocationManager.GPS_PROVIDER, false)
        val zone = ZoneId.systemDefault().id
        (context as TestApp).place =
            { """{"city":"Riyadh","latitude":"24.7136","longitude":"46.6753","accuracy":20,"timezone":"$zone"}""" }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithText("Show prayer times").assertIsDisplayed()
            val callbacks = shadowOf(context.getSystemService(ConnectivityManager::class.java)).networkCallbacks
            scenario.onActivity { callbacks.toList().forEach { it.onAvailable(ShadowNetwork.newInstance(77)) } }
            eventually { context.graph.position.position.value != null }
            compose.onNodeWithText("Show prayer times").assertDoesNotExist()
            compose.onNodeWithText("in ", substring = true).assertIsDisplayed()
            assertTrue("after the answer nothing listens any longer", callbacks.isEmpty())
            scenario.onActivity { it.finish() }
        }
    }

    @Test fun aboutLeadsBackToTheSettings() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithText("Settings").performClick()
            compose.onNodeWithText("About").performScrollTo().performClick()
            compose.onNodeWithText("Sources and licences").assertIsDisplayed()
            compose.onNodeWithText("Check now").assertDoesNotExist() // no repository is set
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithText("Start with the car").assertIsDisplayed()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithText("Stopped").assertIsDisplayed()
            scenario.onActivity { it.finish() }
        }
    }
}
