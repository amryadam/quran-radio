// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import app.quranradio.prayer.PrayerMethod
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.Appearance
import app.quranradio.settings.SettingsValues
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE) // real font sizes
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w880dp-h360dp-land")
class TodayAndSettingsTest {
    @get:Rule val compose = createComposeRule()
    private val done = mutableListOf<String>()

    private fun show(language: AppLanguage = AppLanguage.ENGLISH, screen: @Composable () -> Unit) {
        val texts = RadioTexts.of(testContext(), language, ZoneId.of("Asia/Riyadh"))
        compose.setContent { RadioTheme(texts, Palette(testContext()), screen) }
    }

    private fun button(text: String) = compose.onNode(hasClickAction() and hasText(text))
    private fun back() = compose.onNode(hasClickAction() and hasContentDescription("Back"))

    @Test fun theListOpensAtNowAndARowOpensItsDescription() {
        show { TodayScreen(fullToday, back = { done += "back" }) }
        compose.onNodeWithText("Now").assertIsDisplayed()
        compose.onNodeWithText("From the broadcaster's schedule").assertIsDisplayed()
        listOf("Fajr", "06:35", "Isha").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("وصف 20").assertDoesNotExist()
        button("برنامج 20").assertHeightIsAtLeast(76.dp).performClick()
        compose.onNodeWithText("وصف 20").assertIsDisplayed()
        back().assertHeightIsAtLeast(76.dp).performClick()
        assertEquals(listOf("back"), done)
    }

    @Test fun aListThatArrivesLaterGoesToNowOnce() {
        var model by mutableStateOf(fullToday.copy(rows = emptyList()))
        show { TodayScreen(model, back = {}) }
        model = fullToday
        compose.onNodeWithText("Now").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        model = fullToday.copy(rows = fullToday.rows.mapIndexed { index, row -> row.copy(isNow = index == 21) })
        compose.onNodeWithText("برنامج 0").assertIsDisplayed()
    }

    private var values = SettingsValues()

    private fun settings(granted: Boolean, update: Boolean = false) = show {
        SettingsScreen(
            SettingsState(values, PrayerMethod.UMM_AL_QURA, granted, updateAvailable = update),
            SettingsActions(
                update = { values = it(values) }, openAccessPage = { done += "access" },
                openAbout = { done += "about" }, back = { done += "back" },
            ),
        )
    }

    @Test fun settingsChangeTheirValues() {
        settings(granted = false)
        button("Start with the car").performScrollTo().performClick()
        assertEquals(SettingsValues(startWithCar = false), values)
        button("Resume after CarPlay music").performScrollTo().performClick()
        assertEquals(SettingsValues(startWithCar = false, resumeAfterCarPlay = false), values)
    }

    @Test fun choicesOpenUnderTheirRow() {
        settings(granted = false)
        button("Language").performScrollTo().performClick()
        button("العربية").performScrollTo().assertHeightIsAtLeast(76.dp).performClick()
        assertEquals(AppLanguage.ARABIC, values.language)
        button("Appearance").performScrollTo().performClick()
        button("Dark").performScrollTo().performClick()
        assertEquals(Appearance.DARK, values.appearance)
        button("Prayer time method").performScrollTo().performClick()
        button("Automatic · Umm al-Qura").performScrollTo().assertIsDisplayed()
        button("Egyptian").performScrollTo().performClick()
        assertEquals(PrayerMethod.EGYPTIAN, values.prayerMethod)
    }

    @Test fun missingAccessIsExplained() {
        settings(granted = false)
        compose.onNodeWithText(ACCESS_COMMAND).assertDoesNotExist()
        button("Notification access").performScrollTo().performClick()
        compose.onNodeWithText(ACCESS_COMMAND).performScrollTo().assertIsDisplayed()
        button("Open the car's settings").performScrollTo().performClick()
        assertEquals(listOf("access"), done)
    }

    @Test fun anUpdateIsNamedInTheAboutRowOnly() {
        settings(granted = true, update = true)
        button("About").performScrollTo().performClick()
        compose.onNode(hasText("About") and hasText("Update available")).assertIsDisplayed()
        assertEquals(listOf("about"), done)
    }

    @Test fun grantedAccessNeedsNoHelp() {
        settings(granted = true)
        button("Notification access").performScrollTo().performClick()
        compose.onNodeWithText("Lets the radio see", substring = true).performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText(ACCESS_COMMAND).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
    }

    private fun rowOf(text: String) = button(text).performScrollTo().assertHeightIsAtLeast(76.dp).getUnclippedBoundsInRoot()

    @Test fun theRowsStandInTwoColumns() {
        settings(granted = true)
        assertEquals(rowOf("Start with the car").top, rowOf("Resume after CarPlay music").top)
    }

    @Test @Config(qualifiers = "w400dp-h800dp-port") fun aNarrowWindowHasOneColumn() {
        settings(granted = true)
        assertTrue(rowOf("Start with the car").bottom <= rowOf("Resume after CarPlay music").top)
        compose.onNodeWithText("Version, event log").performScrollTo().assertIsDisplayed()
    }
}
