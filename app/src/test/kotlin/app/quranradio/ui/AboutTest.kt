// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.quranradio.prayer.Position
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w1200dp-h480dp-land")
class AboutTest {
    @get:Rule val compose = createComposeRule()
    private val done = mutableListOf<String>()
    private val texts = RadioTexts.of(testContext(), AppLanguage.ENGLISH, ZoneId.of("Asia/Riyadh"))
    private val version = UpdateCard("Version 1.1", null, null, null, tap = null, strong = false, showHelp = false)
    private var card by mutableStateOf(version)
    private var lastPosition by mutableStateOf<Position?>(null)

    private fun show() = compose.setContent {
        RadioTheme(texts, Palette(testContext())) {
            AboutScreen(
                "1.1", card, lastPosition,
                AboutActions(
                    tapUpdate = { done += it.name }, openInstallPage = { done += "page" },
                    readLog = { "first\nsecond" }, clearLog = { done += "clear" },
                    sourceAddress = "https://example.invalid/source", readLicence = { "text of ${it.label}" },
                    back = { done += "back" },
                ),
            )
        }
    }

    private fun button(text: String) = compose.onNode(hasClickAction() and hasText(text))

    @Test fun oneButtonDoesWhatItSays() {
        show()
        mapOf(
            UpdateTap.CHECK to "Check now", UpdateTap.DOWNLOAD to "Download", UpdateTap.CANCEL to "Cancel",
            UpdateTap.INSTALL to "Install",
        ).forEach { (tap, word) ->
            card = version.copy(line = "A line", tap = tap)
            compose.onNodeWithText("A line").assertIsDisplayed()
            button(word).assertHeightIsAtLeast(76.dp).performClick()
        }
        assertEquals(listOf("CHECK", "DOWNLOAD", "CANCEL", "INSTALL"), done)
    }

    @Test fun withoutAButtonOnlyTheVersionIsShown() {
        show()
        compose.onNodeWithText("Version 1.1").assertIsDisplayed()
        listOf("Check now", "Download", "Cancel", "Install").forEach { button(it).assertDoesNotExist() }
    }

    @Test fun aCarThatBlocksInstallingGetsTheCommand() {
        card = version.copy(showHelp = true)
        show()
        compose.onNodeWithText(INSTALL_COMMAND).performScrollTo().assertIsDisplayed()
        button("Open the car's settings").performScrollTo().performClick()
        assertEquals(listOf("page"), done)
        card = version
        compose.onNodeWithText(INSTALL_COMMAND).assertDoesNotExist()
    }

    @Test fun theLogAndTheLicencesOpen() {
        show()
        button("Event log").performClick()
        compose.onNode(hasClickAction() and hasText("Clear")).performScrollTo().assertIsDisplayed()
        button("Event log").performScrollTo().performClick()
        button("Sources and licences").performScrollTo().performClick()
        compose.onNodeWithText("no warranty", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Source code: https://example.invalid/source").performScrollTo().assertIsDisplayed()
        button("GPL-3.0").performScrollTo().performClick()
        compose.onNodeWithText("text of GPL-3.0").performScrollTo().assertIsDisplayed()
        assertTrue(done.isEmpty())
    }

    @Test fun theSourcesNameTheServiceAndTheCity() {
        lastPosition = Position(24.71, 46.68, Instant.parse("2026-12-24T10:00:00Z"), approximate = true, city = "Riyadh")
        show()
        button("Sources and licences").performScrollTo().performClick()
        compose.onNodeWithText("geojs.io", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Riyadh", substring = true).performScrollTo().assertIsDisplayed()
        lastPosition = null
        compose.onNodeWithText("Last position", substring = true).assertDoesNotExist()
    }

    @Test fun everyLicenceIsInsideTheApp() {
        fun text(licence: Licence) =
            testContext().assets.open("licences/${licence.file}").bufferedReader().use { it.readText() }
        assertTrue("GNU GENERAL PUBLIC LICENSE" in text(Licence.GPL) && "END OF TERMS AND CONDITIONS" in text(Licence.GPL))
        assertTrue("Apache License" in text(Licence.APACHE))
        assertTrue("Batoul Apps" in text(Licence.MIT))
        assertTrue("Google Inc." in text(Licence.BSD))
        assertTrue("SIL OPEN FONT LICENSE" in text(Licence.OFL))
    }
}
