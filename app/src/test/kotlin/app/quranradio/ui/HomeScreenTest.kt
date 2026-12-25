// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val DRAWN = "w1200dp-h480dp-land"        // the size that the pages are drawn for
private const val LOW = "w880dp-h360dp-land"           // the least height without scrolling
private const val LARGE = "w1840dp-h720dp-land"        // larger than drawn, without the scale

@GraphicsMode(GraphicsMode.Mode.NATIVE) // real font sizes
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = DRAWN)
class HomeScreenTest {
    @get:Rule val compose = createComposeRule()
    private val done = mutableListOf<String>()
    private val picture: ImageBitmap by lazy {
        Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    private fun show(language: AppLanguage = AppLanguage.ENGLISH, screen: @Composable () -> Unit) {
        val texts = RadioTexts.of(testContext(), language, ZoneId.of("Asia/Riyadh"))
        compose.setContent { RadioTheme(texts, Palette(testContext()), screen) }
    }

    private val actions = HomeActions(
        play = { done += "play" }, stop = { done += "stop" }, showPrayerTimes = { done += "prayer times" },
        openToday = { done += "today" }, openSettings = { done += "settings" },
    )

    private fun button(text: String) = compose.onNode(hasClickAction() and hasText(text))
    private fun dial() = compose.onNodeWithContentDescription("Scheduled now", substring = true)

    private fun SemanticsNodeInteraction.isInside(): SemanticsNodeInteraction {
        val screen = RuntimeEnvironment.getApplication().resources.configuration
        val bounds = assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("$bounds", bounds.top >= 0.dp && bounds.bottom <= screen.screenHeightDp.dp)
        assertTrue("$bounds", bounds.left >= 0.dp && bounds.right <= screen.screenWidthDp.dp)
        return this
    }

    private val always = listOf(
        "Live", "Official stream · 42 min · about 111 MB", "Today", "Settings", "Stop", "Scheduled now",
        "حديث المساء", "\u206614:09 – 14:36\u2069", "17 min left", "Thu 24 December", "15 Rajab 1448", "Asr",
        "14:51", "Next prayer", "31 min left", "From the broadcaster's schedule", "Next", "14:37", "جولة في كتاب",
    )

    private fun allFits(texts: List<String>) {
        show { HomeScreen(fullHome, actions, picture) }
        texts.forEach { compose.onNodeWithText(it).isInside() }
        dial().isInside()
    }

    @Test fun everythingFitsAsDrawn() {
        allFits(always + fullHome.programmeDescription!!)
        val bounds = compose.onNodeWithTag("picture").isInside().getUnclippedBoundsInRoot()
        assertEquals(320f, (bounds.right - bounds.left).value, 1f)
    }

    @Test @Config(qualifiers = LARGE) fun everythingFitsOnALargeScreen() = allFits(always + fullHome.programmeDescription!!)

    /** The description goes first, then the date of the car, then the picture. */
    @Test @Config(qualifiers = LOW) fun onALowScreenTheLessImportantPartsGo() {
        allFits(always - "Thu 24 December")
        compose.onNodeWithText("Thu 24 December").assertDoesNotExist()
        compose.onNodeWithTag("picture").assertDoesNotExist()
    }

    private fun longTextsFit(low: Boolean) {
        show { HomeScreen(longHome.copy(offersStayStopped = true, offersPlay = true), actions, picture) }
        button("Play").isInside().assertHeightIsAtLeast(96.dp).assertWidthIsAtLeast(96.dp)
        button("Stay stopped").isInside().assertHeightIsAtLeast(76.dp)
        listOf(longHome.state, longHome.programmeTitle!!, longHome.sourceNote!!, "1 h 17 min left", "10:51 PM", "10 h 42 min left", "Next prayer")
            .forEach { compose.onNodeWithText(it).isInside() }
        dial().isInside()
        if (low) compose.onNodeWithText(longHome.hijri!!).isInside()
    }

    @Test fun aLongTitleDoesNotPushTheButtonOut() = longTextsFit(low = false)

    @Test @Config(qualifiers = LOW) fun norDoesItOnALowScreen() = longTextsFit(low = true)

    @Test @Config(qualifiers = LOW) fun withVeryLargeTextEverythingCanStillBeReached() {
        RuntimeEnvironment.setFontScale(1.6f)
        show { HomeScreen(fullHome, actions) }
        button("Stop").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("31 min left").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("From the broadcaster's schedule").performScrollTo().assertIsDisplayed()
        assertEquals(listOf("stop"), done)
    }

    @Test fun buttonsAreLargeAndDoWhatTheySay() {
        show { HomeScreen(fullHome.copy(offersPlay = true, offersStayStopped = true), actions) }
        button("Play").assertHeightIsAtLeast(96.dp).performClick()
        listOf("Stay stopped", "Today", "Settings").forEach { button(it).assertHeightIsAtLeast(76.dp).performClick() }
        assertEquals(listOf("play", "stop", "today", "settings"), done)
    }

    @Test fun afterTheAdhanThePanelSaysIqama() {
        show { HomeScreen(fullHome.copy(prayerTitle = "Iqama", prayer = Labelled("Asr", "15:11")), actions, picture) }
        listOf("Iqama", "Asr", "15:11").forEach { compose.onNodeWithText(it).isInside() }
        compose.onNodeWithText("Next prayer").assertDoesNotExist()
    }

    @Test fun stopStops() {
        show { HomeScreen(fullHome, actions) }
        button("Stop").performClick()
        assertEquals(listOf("stop"), done)
    }

    @Test fun withoutAPictureTheTextMovesOver() {
        show { HomeScreen(fullHome, actions) }
        assertEquals(232f, compose.onNodeWithText("Scheduled now").getUnclippedBoundsInRoot().left.value, 1f)
    }

    @Test @Config(qualifiers = LOW) fun withoutAPositionOneButtonAsksForIt() {
        val panel = fullHome.copy(
            prayerPanel = PrayerPanel.ASK, prayer = null, prayerLeft = null,
        )
        show { HomeScreen(panel, actions) }
        button("Show prayer times").isInside().performClick()
        assertEquals(listOf("prayer times"), done)
    }

    @Test fun withoutAScheduleTheDialStays() {
        val empty = fullHome.copy(
            programmeTitle = null, programmeNote = "Loading the schedule", dial = fullHome.dial!!.copy(blocks = emptyList()),
            next = null, sourceNote = null, dialDescription = "Schedule not available",
        )
        show { HomeScreen(empty, actions) }
        compose.onNodeWithText("Quran Radio").isInside()
        compose.onNodeWithText("Loading the schedule").isInside()
        compose.onNodeWithContentDescription("Schedule not available").isInside()
    }

    @Test fun inArabicTheSidesSwap() {
        show(AppLanguage.ARABIC) { HomeScreen(fullHome, actions, picture) }
        val button = button("إيقاف").getUnclippedBoundsInRoot()
        val picture = compose.onNodeWithTag("picture").getUnclippedBoundsInRoot()
        val date = compose.onNodeWithText("15 Rajab 1448").getUnclippedBoundsInRoot()
        assertTrue(button.left > picture.left && picture.left > date.left)
    }

    @Test @Config(qualifiers = "w400dp-h800dp-port") fun aNarrowWindowStacksAndScrolls() {
        show { HomeScreen(fullHome, actions, picture) }
        compose.onNodeWithText("From the broadcaster's schedule").performScrollTo().assertIsDisplayed()
    }

    /** The needle is amber, a fifth of the way from the start side. */
    @Test fun theDialIsDrawnFromTheStartSide() {
        var arabic by mutableStateOf(false)
        val palette = Palette(testContext())
        compose.setContent {
            val language = if (arabic) AppLanguage.ARABIC else AppLanguage.ENGLISH
            RadioTheme(RadioTexts.of(testContext(), language, ZoneId.of("Asia/Riyadh")), palette) {
                Box(Modifier.requiredSize(1_000.dp, 200.dp)) {
                    DialView(fullHome.dial!!, HomeSizes.of(1_200f, 480f, 1f), "dial")
                }
            }
        }
        fun amberAt(x: Int) =
            compose.onNodeWithContentDescription("dial").captureToImage().toPixelMap()[x, 2] == palette.time
        assertTrue(amberAt(200) && !amberAt(800))
        arabic = true
        compose.waitForIdle()
        assertTrue(amberAt(800) && !amberAt(200))
    }
}
