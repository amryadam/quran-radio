// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import app.quranradio.update.UpdateManifest
import app.quranradio.update.UpdateProblem
import app.quranradio.update.UpdateState
import app.quranradio.update.UpdateStep
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class UpdateModelTest {
    private val found = UpdateManifest(12, "1.2", 28, 6_100_000, "", "Better sound", "صوت أفضل")

    private fun texts(language: AppLanguage) = RadioTexts.of(testContext(), language, ZoneId.of("Asia/Riyadh"))

    private fun card(step: UpdateStep, problem: UpdateProblem? = null, language: AppLanguage = AppLanguage.ENGLISH) =
        updateCard(UpdateState(step, found, 3_700_000, problem), "1.1", texts(language))

    @Test fun theCardFollowsTheState() {
        mapOf(
            UpdateStep.CURRENT to listOf("Up to date", "Version 1.1", UpdateTap.CHECK),
            UpdateStep.AVAILABLE to listOf("Update 1.2 available", "6 MB from GitHub", UpdateTap.DOWNLOAD),
            UpdateStep.DOWNLOADING to listOf("Downloading 1.2", "3.7 of 6 MB", UpdateTap.CANCEL),
            UpdateStep.READY to listOf("Version 1.2 is ready", "Install when parked", UpdateTap.INSTALL),
            UpdateStep.INSTALLING to listOf("Installing 1.2", null, null),
        ).forEach { (step, words) -> assertEquals(words, card(step).let { listOf(it.title, it.line, it.tap) }) }
        assertEquals(0.6f, card(UpdateStep.DOWNLOADING).progress!!, 0.01f)
        assertNull("nothing to tap while it checks", card(UpdateStep.CHECKING).tap)
    }

    /** While the file is handed over there is nothing to take back yet. */
    @Test fun anInstallationCanBeCancelledOnceAndroidAsks() {
        val card = updateCard(UpdateState(UpdateStep.INSTALLING, found, androidAsks = true), "1.1", texts(AppLanguage.ENGLISH))
        assertEquals("Confirm on the car's screen", card.line)
        assertEquals(UpdateTap.CANCEL, card.tap)
    }

    /** The same file would be wrong again, so the only way on is a new manifest. */
    @Test fun afterAWrongFileTheDriverChecksAgain() =
        assertEquals(UpdateTap.CHECK, card(UpdateStep.AVAILABLE, UpdateProblem.WRONG_FILE).tap)

    @Test fun theArabicWordsAreThoseOfTheDrawing() {
        fun words(step: UpdateStep) = card(step, language = AppLanguage.ARABIC).let { listOf(it.title, it.line) }
        assertEquals(listOf("التطبيق محدّث", "الإصدار 1.1"), words(UpdateStep.CURRENT))
        assertEquals(listOf("يتوفر تحديث 1.2", "6 م.ب من GitHub"), words(UpdateStep.AVAILABLE))
        assertEquals(listOf("جارٍ تنزيل 1.2", "3.7 من 6 م.ب"), words(UpdateStep.DOWNLOADING))
        assertEquals(listOf("الإصدار 1.2 جاهز", "ثبّت التحديث والسيارة متوقفة"), words(UpdateStep.READY))
        assertEquals("صوت أفضل", card(UpdateStep.READY, language = AppLanguage.ARABIC).notes)
    }

    @Test fun withoutARepositoryOnlyTheVersionIsShown() {
        val card = updateCard(null, "1.1", texts(AppLanguage.ENGLISH))
        assertEquals("Version 1.1", card.title)
        assertNull(card.line)
        assertNull(card.tap)
    }

    @Test fun everyProblemIsSaidInWords() {
        fun line(step: UpdateStep, problem: UpdateProblem) = card(step, problem).line
        assertEquals("Check the internet connection", line(UpdateStep.CURRENT, UpdateProblem.NO_ANSWER))
        assertEquals("The download did not finish", line(UpdateStep.AVAILABLE, UpdateProblem.DOWNLOAD_BROKE))
        assertEquals("The file was not right and was deleted", line(UpdateStep.AVAILABLE, UpdateProblem.WRONG_FILE))
        assertEquals("Not enough space in the car", line(UpdateStep.READY, UpdateProblem.NO_SPACE))
        assertEquals("The car refused the file", line(UpdateStep.READY, UpdateProblem.NOT_INSTALLED))
        assertTrue("with the way to allow it", card(UpdateStep.READY, UpdateProblem.NOT_ALLOWED).showHelp)
    }
}
