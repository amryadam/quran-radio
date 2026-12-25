// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import app.quranradio.FakeClocks
import app.quranradio.details.DetailsReader
import app.quranradio.details.FakeSchedule
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.radio.Focus
import app.quranradio.radio.Gate
import app.quranradio.radio.PlayerPhase
import app.quranradio.radio.RadioState
import app.quranradio.schedule.NowAndNext
import app.quranradio.schedule.ScheduleStatus
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import app.quranradio.usage.Usage
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class HomeModelTest {
    private val clocks = FakeClocks()
    private val schedule = FakeSchedule()
    private var position: Position? = Position(21.42, 39.83, Instant.EPOCH)
    private var search = PositionSearch(allowed = false, searching = false, asked = false)
    private val reader = DetailsReader(
        clocks.clocks, schedule, { position }, { PrayerMethod.AUTOMATIC }, LocalDate.parse("2026-12-24"),
    )
    private val playing = RadioState(wanted = true, online = true, focus = Focus.HELD, player = PlayerPhase.PLAYING)

    private fun model(radio: RadioState = playing) = homeModel(
        HomeState(radio, reader.read(), Usage(2_520, 111_000_000, 1_000_000_000), search),
        RadioTexts.of(testContext(), AppLanguage.ENGLISH, clocks.clocks.zone()),
    )

    @Test fun playing() {
        val model = model()
        assertEquals("Live", model.state)
        assertEquals("Official stream · 42 min · about 111 MB", model.stateLine)
        assertTrue(model.live)
        assertEquals("أ", model.programmeTitle)
        assertEquals("From the broadcaster's schedule", model.sourceNote)
        assertEquals("ب", model.next!!.value)
        assertFalse(model.offersStayStopped)
    }

    @Test fun stoppedShowsTheScheduleButNoSession() {
        val model = model(RadioState())
        assertEquals("أ", model.programmeTitle)
        assertEquals("About 1 GB this month", model.stateLine)
        assertFalse(model.live)
    }

    @Test fun aShortPauseKeepsTheSessionInView() {
        assertTrue(model(playing.copy(focus = Focus.LOST_FOR_NOW)).stateLine.startsWith("Official stream · "))
        assertFalse(model(playing.copy(focus = Focus.LOST_FOR_NOW)).live)
    }

    @Test fun minutesLeftAndMinutesUntilPrayer() {
        // The programme ends at 12:10 in Cairo.
        clocks.now = "2026-12-24T09:53:00Z"
        assertEquals("17 min left", model().programmeLeft)
        clocks.now = "2026-12-24T09:53:30Z"
        assertEquals("a started minute counts", "17 min left", model().programmeLeft)
        val prayer = reader.read().nextPrayer!!.at
        clocks.now = prayer.minusSeconds(31 * 60).toString()
        assertEquals("31 min left", model().prayerLeft)
        clocks.now = prayer.minusSeconds(102 * 60).toString()
        assertEquals("1 h 42 min left", model().prayerLeft)
    }

    @Test fun afterTheAdhanItCountsToTheIqamaAndThenToTheNextPrayer() {
        fun shown(at: Instant): List<String?> {
            clocks.now = at.toString()
            return model().let { listOf(it.prayerTitle, it.prayer!!.label, it.prayerLeft) }
        }
        val asr = reader.read().prayers!!.asr
        val asrIqama = asr.plusSeconds(20 * 60)
        assertEquals(listOf("Next prayer", "Asr", "1 min left"), shown(asr.minusSeconds(1)))
        assertEquals(listOf("Iqama", "Asr", "20 min left"), shown(asr))
        val texts = RadioTexts.of(testContext(), AppLanguage.ENGLISH, clocks.clocks.zone())
        assertEquals("the time of the iqama", texts.time(asrIqama), model().prayer!!.value)
        assertEquals(listOf("Iqama", "Asr", "1 min left"), shown(asrIqama.minusSeconds(1)))
        assertEquals(listOf("Next prayer", "Maghrib"), shown(asrIqama).take(2))
    }

    @Test fun thePictureBelongsToTheProgrammeOfNow() {
        val address = "https://example.invalid/a.jpeg"
        schedule.answer = NowAndNext(schedule.first.copy(pictureUrl = address), schedule.second)
        assertEquals(address, model().pictureUrl)
        schedule.answer = NowAndNext(null, schedule.second.copy(pictureUrl = address))
        assertNull(model().pictureUrl)
    }

    /** The dial is a picture, so its words are said too. */
    @Test fun theDialIsDescribedWithNowAndNext() {
        assertTrue(model().dialDescription.matches(Regex("Scheduled now: أ, .+\\. Next programme: ب, .+")))
    }

    @Test fun waitingForCarPlayOffersPlayAndStayStopped() {
        val model = model(RadioState(wanted = true, online = true, gate = Gate.CARPLAY_MUSIC))
        assertTrue(model.offersPlay)
        assertTrue(model.offersStayStopped)
        assertEquals("The radio comes back by itself", model.stateLine)
    }

    /** Play and Stay stopped again, because the large button cannot be Stop at the same time. */
    @Test fun aLossThatOnlyTheDriverCanEndOffersBothToo() {
        val model = model(RadioState(wanted = true, online = true, focus = Focus.LOST_FOR_NOW, needsTap = true))
        assertEquals("Paused. Tap Play to go on", model.state)
        assertTrue(model.offersPlay)
        assertTrue(model.offersStayStopped)
    }

    @Test fun aGapIsNamedAndTheNextProgrammeStays() {
        schedule.answer = NowAndNext(null, schedule.second)
        assertEquals("No programme listed for this time", model().programmeNote)
        assertTrue("ب" in model().dialDescription)
        assertEquals("the dial still has its blocks", "From the broadcaster's schedule", model().sourceNote)
        assertEquals("ب", model().next!!.value)
    }

    @Test fun aMissingListSaysWhy() {
        schedule.today.value = null
        schedule.answer = NowAndNext(null, null)
        schedule.nearby = emptyList()
        mapOf(
            ScheduleStatus.LOADING to "Loading the schedule",
            ScheduleStatus.NOT_AVAILABLE to "Schedule not available",
            ScheduleStatus.NOT_PUBLISHED to "The broadcaster has not published this day yet",
        ).forEach { (status, words) ->
            schedule.status.value = status
            assertEquals(words, model().programmeNote)
            assertNull(model().sourceNote)
            assertEquals(words, model().dialDescription)
        }
    }

    @Test fun theAdhanNoteIsShownOutsideCairoOnly() {
        schedule.answer = NowAndNext(schedule.first.copy(title = "أذان الظهر"), null)
        assertEquals("Adhan at Cairo's time, not yours", model().adhanNote)
        clocks.zone = "Africa/Cairo"
        assertNull(model().adhanNote)
        schedule.answer = NowAndNext(schedule.first.copy(title = "أذانان"), null)
        clocks.zone = "Asia/Riyadh"
        assertNull(model().adhanNote)
    }

    @Test fun theProgrammePanelWithoutAPosition() {
        position = null
        assertEquals(PrayerPanel.ASK, model().prayerPanel)
        search = PositionSearch(allowed = true, searching = true, asked = true)
        assertEquals(PrayerPanel.SEARCHING, model().prayerPanel)
        search = PositionSearch(allowed = true, searching = false, asked = true)
        assertEquals(PrayerPanel.NOT_AVAILABLE, model().prayerPanel)
    }

    @Test fun aClockThatIsNotSetHidesTheDetails() {
        clocks.now = "2020-01-01T00:00:00Z"
        val model = model()
        assertNull(model.programmeTitle)
        assertNull(model.programmeNote)
        assertNull(model.date)
        assertNull(model.dial)
        assertNull(model.sourceNote)
        assertEquals(PrayerPanel.HIDDEN, model.prayerPanel)
    }

    /** Google: at most 120 characters of one text beside a driving person. */
    @Test fun aLongTextIsCutBetweenTwoWords() {
        assertEquals("قصير", glance("قصير"))
        val cut = glance("كلمة ".repeat(60))
        assertTrue("${cut.length}", cut.length in 100..120)
        assertTrue(cut.endsWith("كلمة…"))
    }

    @Test fun theListMarksNowAndTheNextPrayer() {
        val texts = RadioTexts.of(testContext(), AppLanguage.ENGLISH, clocks.clocks.zone())
        val today = todayModel(reader.read(), texts)
        assertEquals(listOf(true, false), today.rows.map { it.isNow })
        assertEquals(listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"), today.prayers.map { it.name })
        assertEquals("Asr", today.prayers.single { it.isNext }.name)
        assertNull(today.note)
        clocks.now = reader.read().prayers!!.isha.toString()
        assertTrue("the next one is tomorrow's", todayModel(reader.read(), texts).prayers.none { it.isNext })
        schedule.today.value = null
        schedule.status.value = ScheduleStatus.NOT_AVAILABLE
        assertEquals("Schedule not available", todayModel(reader.read(), texts).note)
    }
}
