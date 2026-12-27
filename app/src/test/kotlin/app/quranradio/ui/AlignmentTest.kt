// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.quranradio.R
import app.quranradio.prayer.PrayerMethod
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.SettingsValues
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val CAR = "w1760dp-h656dp-land-mdpi"     // what the car reports, without its bars
private const val DRAWN = "w1200dp-h480dp-land-mdpi"
private const val TABLET = "w1280dp-h800dp-land-mdpi"
private const val PHONE = "w400dp-h800dp-port-mdpi"

/** Edges that belong together stand on one line. At mdpi a pixel is a dp. */
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real font sizes
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = CAR)
class AlignmentTest(private val language: AppLanguage, private val fontScale: Float, private val stay: Boolean) {
    @get:Rule val compose = createComposeRule()
    private val arabic = language == AppLanguage.ARABIC
    private val texts by lazy { RadioTexts.of(testContext(), language, ZoneId.of("Asia/Riyadh")) }
    private val picture by lazy { Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888).asImageBitmap() }
    private val screen get() = RuntimeEnvironment.getApplication().resources.configuration

    private fun show(page: @Composable () -> Unit) {
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent { PageFrame(texts, Palette(testContext()), page) }
    }

    private fun showHome() = show {
        HomeScreen(
            fullHome.copy(offersPlay = stay, offersStayStopped = stay, prayerTitle = texts[R.string.next_prayer]), HomeActions({}, {}, {}, {}, {}), picture,
        )
    }

    private fun bounds(node: SemanticsMatcher): Rect = compose.onNode(node).fetchSemanticsNode().let {
        val place = it.positionInRoot // also of what is scrolled out of sight
        Rect(place.x, place.y, place.x + it.size.width, place.y + it.size.height)
    }

    private fun text(id: Int) = bounds(hasText(texts[id]))
    private fun button(id: Int) = bounds(hasClickAction() and hasText(texts[id]))
    private fun dial() = bounds(hasContentDescription(fullHome.dialDescription))

    /** Distances from the side where reading starts, so that both languages have the same rules. */
    private val Rect.start get() = if (arabic) screen.screenWidthDp - right else left
    private val Rect.end get() = if (arabic) left else screen.screenWidthDp - right

    private fun same(what: String, expected: Float, actual: Float) = assertEquals(what, expected, actual, 1f)

    private fun theMiddleRowIsOneBand() {
        showHome()
        val large = button(if (stay) R.string.play else R.string.stop)
        val last = if (stay) button(R.string.stay_stopped) else large
        val picture = bounds(hasTestTag("picture"))
        same("top of the picture", large.top, picture.top)
        same("bottom of the picture", last.bottom, picture.bottom)
        same("top of the programme", large.top, text(R.string.scheduled_now).top)
        same("top of the prayer", large.top, text(R.string.next_prayer).top)
        if (stay) same("sides of the buttons", large.start, last.start)

        val side = HomeSizes.SIDE
        same("start of the button", side, large.start)
        same("start of the last line", side, text(R.string.next).start)
        same("start of the header", side + 36, bounds(hasText(fullHome.state)).start) // after the dot
        same("end of the header", side, button(R.string.settings).end)
        same("end of the prayer", side, bounds(hasText(fullHome.prayer!!.value)).end)
        same("end of the last line", side, bounds(hasText(fullHome.sourceNote!!)).end)
    }

    @Test fun oneBandInTheCar() = theMiddleRowIsOneBand()
    @Test @Config(qualifiers = DRAWN) fun oneBandAsDrawn() = theMiddleRowIsOneBand()
    @Test @Config(qualifiers = TABLET) fun oneBandOnATablet() = theMiddleRowIsOneBand()

    @Test fun theBandStandsInTheMiddleInTheCar() {
        assumeTrue(fontScale == 1f)
        showHome()
        val picture = bounds(hasTestTag("picture"))
        val above = picture.top - button(R.string.settings).bottom
        same("the same space above and below", above, dial().top - picture.bottom)
        same("the height of the band", HomeSizes.FULL_BODY, picture.height)
        val end = screen.screenHeightDp - bounds(hasText(fullHome.sourceNote!!)).bottom
        assertTrue("at the end: $end", end in 0f..16f)
    }

    /** The driver found larger ones too large. */
    @Test fun theButtonsKeepTheirSizeInTheCar() {
        assumeTrue(fontScale == 1f)
        showHome()
        same("height", 76f, button(R.string.settings).height)
        same("width", HomeSizes.BUTTON, button(if (stay) R.string.play else R.string.stop).width)
    }

    @Test fun theLongestTextsStayInTheirPlaceInTheCar() {
        assumeTrue(fontScale == 1f)
        show {
            HomeScreen(
                longHome.copy(offersPlay = stay, offersStayStopped = stay, prayerTitle = texts[R.string.next_prayer]),
                HomeActions({}, {}, {}, {}, {}), picture,
            )
        }
        val dial = dial().top
        listOf(longHome.programmeLeft!!, longHome.hijri!!).forEach {
            assertTrue(it, bounds(hasText(it)).bottom <= dial + 1)
        }
        val end = screen.screenWidthDp - bounds(hasText(longHome.programmeLeft!!)).end
        assertTrue("beside the prayer", end <= text(R.string.next_prayer).start)
        assertTrue(bounds(hasText(longHome.sourceNote!!)).bottom <= screen.screenHeightDp)
    }

    @Test @Config(qualifiers = PHONE) fun onAPhoneEverythingStandsInOneColumn() {
        showHome()
        val large = button(if (stay) R.string.play else R.string.stop)
        val rows = listOfNotNull(
            large, if (stay) button(R.string.stay_stopped) else null, bounds(hasTestTag("picture")),
        )
        rows.forEach {
            same("start", 29f, it.start)
            same("end", 29f, it.end)
        }
        rows.zip(rows.drop(1)).forEach { (above, below) -> same("between", 16f, below.top - above.bottom) }
        same("height", 120f, large.height)
        same("start of the programme", 29f, text(R.string.scheduled_now).start)
        same("start of the header", 29f, button(R.string.today).start)
    }

    /** Every target of a page is at least 76 dp, and all of them share the two edges. */
    private fun theTargetsAreLargeAndAligned(edges: Boolean) {
        val targets = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.boundsInRoot to it.size }
        val whole = targets.filter { (seen, size) -> seen.height >= size.height - 1 }.map { it.first }
        assertTrue(whole.size >= 3)
        whole.forEach {
            assertTrue("$it", it.width >= 75 && it.height >= 75)
            assertTrue("$it", it.left >= 0 && it.right <= screen.screenWidthDp)
        }
        same("start", HomeSizes.SIDE, whole.minOf { it.start })
        if (edges) same("end", HomeSizes.SIDE, whole.minOf { it.end })
    }

    @Test fun theTargetsOfTheMainScreen() {
        showHome()
        theTargetsAreLargeAndAligned(edges = true)
    }

    @Test fun theProgrammeList() {
        assumeTrue(!stay)
        show { TodayScreen(fullToday) {} }
        theTargetsAreLargeAndAligned(edges = true)
        same("the times", HomeSizes.SIDE, bounds(hasText("18:41")).end)
    }

    @Test fun theSettingsStandOnOnePage() {
        assumeTrue(!stay)
        show {
            SettingsScreen(
                SettingsState(SettingsValues(), PrayerMethod.UMM_AL_QURA, accessGranted = true, updateAvailable = true),
                SettingsActions({}, {}, {}, {}),
            )
        }
        theTargetsAreLargeAndAligned(edges = true)
        if (fontScale == 1f) assertTrue(button(R.string.about).bottom <= screen.screenHeightDp)
    }

    @Test fun about() {
        assumeTrue(!stay)
        val card = UpdateCard("Version 1.2 is ready", "Install it when parked", null, null, UpdateTap.INSTALL, true, false)
        show { AboutScreen("1.1", card, null, AboutActions({}, {}, { "" }, {}, "", { "" }, {})) }
        theTargetsAreLargeAndAligned(edges = true)
        if (fontScale == 1f) assertTrue(text(R.string.hijri_note).bottom <= screen.screenHeightDp)
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}, text {1}, stay stopped {2}")
        fun cases() = listOf(AppLanguage.ENGLISH, AppLanguage.ARABIC).flatMap { language ->
            listOf(1f, 1.3f).flatMap { text -> listOf(false, true).map { arrayOf<Any>(language, text, it) } }
        }
    }
}
