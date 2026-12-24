// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.Looper
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import app.quranradio.TestApp
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.picture.PictureStore
import app.quranradio.picture.jpeg
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.StartKind
import app.quranradio.schedule.CairoTime
import app.quranradio.settings.Appearance
import app.quranradio.testContext
import java.io.File
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The car changes between day and night often, also in a tunnel. Only the colours may notice. */
@OptIn(ExperimentalTestApi::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w1200dp-h480dp-land-notnight")
class DayAndNightTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = testContext()
    private val app = context as TestApp
    private val audio = shadowOf(context.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
    private val day = Color(0xFFEDF3EF)
    private val night = Color(0xFF0A1512)
    private val picture = File(context.cacheDir, "pictures/${PictureStore.name(ADDRESS)}")
    private val activity by lazy { Robolectric.buildActivity(MainActivity::class.java).setup() }

    /** A list with a programme each half hour, and its picture, are already saved. */
    @Before fun play() {
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
        val date = CairoTime.listDate(Instant.now())
        val clock = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)
        val rows = (0 until 48).joinToString(",") {
            val start = LocalTime.of(1, 0).plusMinutes(30L * it)
            """{"day":"$date","fromTime":"${clock.format(start)}","toTime":"${clock.format(start.plusMinutes(29))}",
                "title":"برنامج $it","description":"وصف $it","imageURL":"$ADDRESS"}"""
        }
        File(context.filesDir, "schedule").mkdirs()
        File(context.filesDir, "schedule/$date.json").writeText("""{"isSuccess":true,"data":[$rows]}""")
        picture.parentFile!!.mkdirs()
        picture.writeBytes(jpeg(1138, 640))
        onMain {
            context.graph.load()
            context.graph.controller.play(StartKind.DRIVER)
        }
        context.graph.controller.dispatch(RadioEvent.NetworkAvailable)
        context.graph.controller.dispatch(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, context.graph.controller.state.value.phase)
    }

    @After fun close() {
        activity.pause().stop().destroy()
        context.graph.controller.stop()
    }

    private fun ground() = compose.onNode(isRoot()).captureToImage().toPixelMap()[2, 2]

    private fun switchTo(mode: Int) {
        val config = Configuration(activity.get().resources.configuration)
        config.uiMode = Configuration.UI_MODE_TYPE_NORMAL or mode
        app.onConfigurationChanged(config)
        activity.configurationChange(config)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Into a tunnel and out again, three times. */
    private fun tunnels(check: () -> Unit) {
        val opened = activity.get()
        val radio = context.graph.controller.state.value
        val calls = app.player.calls.toList()
        val focus = audio.lastAudioFocusRequest
        val list = context.graph.schedule.today.value
        shadowOf(app).clearStartedServices()
        repeat(3) {
            switchTo(Configuration.UI_MODE_NIGHT_YES)
            assertEquals(night, ground())
            check()
            switchTo(Configuration.UI_MODE_NIGHT_NO)
            assertEquals(day, ground())
            check()
        }
        assertSame("the activity did not restart", opened, activity.get())
        assertSame("the radio did not notice", radio, context.graph.controller.state.value)
        assertEquals(listOf("connect"), calls)
        assertEquals(calls, app.player.calls)
        assertSame("no new request for the sound", focus, audio.lastAudioFocusRequest)
        assertNull(audio.lastAbandonedAudioFocusRequest)
        assertNull(shadowOf(app).nextStartedService)
        assertSame("the list was not read again", list, context.graph.schedule.today.value)
    }

    @Test fun thePictureStaysWithoutBeingLoadedAgain() {
        activity
        compose.waitUntilAtLeastOneExists(hasTestTag("picture"), 10_000)
        picture.delete()
        tunnels { compose.onNodeWithTag("picture").assertIsDisplayed() }
    }

    @Test fun theProgrammeListKeepsItsPlaceAndItsOpenRow() {
        activity
        compose.waitUntilAtLeastOneExists(hasTestTag("picture"), 10_000)
        compose.onNodeWithText("Today").performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(30)
        compose.onNodeWithText("برنامج 31").performClick()
        val place = compose.onNodeWithText("وصف 31").getUnclippedBoundsInRoot()
        tunnels { assertEquals(place, compose.onNodeWithText("وصف 31").assertIsDisplayed().getUnclippedBoundsInRoot()) }
    }

    @Test fun theSettingsKeepTheirPlaceAndTheirOpenRow() {
        activity
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Appearance").performScrollTo().performClick()
        val place = compose.onNodeWithText("Dark").performScrollTo().getUnclippedBoundsInRoot()
        tunnels { assertEquals(place, compose.onNodeWithText("Dark").assertIsDisplayed().getUnclippedBoundsInRoot()) }
    }

    @Test fun aFixedChoiceWins() {
        activity
        context.graph.settings.update { it.copy(appearance = Appearance.LIGHT) }
        switchTo(Configuration.UI_MODE_NIGHT_YES)
        assertEquals(day, ground())
    }

    private companion object {
        const val ADDRESS = "https://example.invalid/a.jpeg"
    }
}
