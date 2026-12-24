// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import app.quranradio.FakeClocks
import app.quranradio.details.DetailsReader
import app.quranradio.details.FakeSchedule
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.schedule.NowAndNext
import app.quranradio.schedule.Programme
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class DialTest {
    private val clocks = FakeClocks(now = "2026-12-24T10:07:40Z") // 12:07 in Cairo, 13:07 in Riyadh
    private val schedule = FakeSchedule()
    private var position: Position? = null
    private val reader = DetailsReader(
        clocks.clocks, schedule, { position }, { PrayerMethod.AUTOMATIC }, LocalDate.parse("2026-12-24"),
    )

    @Before fun use24Hours() = ShadowSettings.set24HourTimeFormat(true)

    private fun dial() =
        dial(reader.read(), RadioTexts.of(testContext(), AppLanguage.ENGLISH, clocks.clocks.zone()))

    private fun programme(title: String, from: String, to: String) =
        Programme(title, null, LocalDateTime.parse("2026-12-$from"), LocalDateTime.parse("2026-12-$to"))

    private fun places() = dial()!!.blocks.map { Triple(it.title, it.from, it.to) }

    @Test fun theWindowGoesFrom20MinutesAgoTo80MinutesAhead() {
        // Programmes 11:30 to 12:10 and 12:30 to 13:00 in Cairo, seen from 11:47.
        assertEquals(listOf(Triple("أ", 0L, 23L), Triple("ب", 43L, 73L)), places())
        assertEquals(listOf(true, false), dial()!!.blocks.map { it.isNow })
        assertEquals("13:07", dial()!!.now)
        assertEquals(listOf("13:00", "13:15", "13:30", "13:45", "14:00", "14:15"), dial()!!.quarters.map { it.text })
        assertEquals(listOf(13L, 28L, 43L, 58L, 73L, 88L), dial()!!.quarters.map { it.at })
    }

    @Test fun aQuarterAtTheEdgeIsThere() {
        clocks.now = "2026-12-24T10:05:00Z"
        assertEquals(listOf(0L, 15L, 30L, 45L, 60L, 75L, 90L), dial()!!.quarters.map { it.at })
    }

    @Test fun aGapStaysEmptyAndTheLaterStartWins() {
        schedule.nearby = listOf(
            programme("أ", "24T11:30", "24T12:10"), programme("ب", "24T12:05", "24T12:15"),
            programme("ج", "24T12:40", "24T12:41"),
        )
        assertEquals(listOf(Triple("أ", 0L, 18L), Triple("ب", 18L, 28L), Triple("ج", 53L, 54L)), places())
    }

    @Test fun theListChangeAtOneInTheMorningLeavesNoHole() {
        clocks.now = "2026-12-24T22:59:30Z" // 00:59 in Cairo
        schedule.nearby = listOf(programme("ليل", "25T00:30", "25T01:00"), programme("صباح", "25T01:00", "25T01:27"))
        assertEquals(listOf(Triple("ليل", 0L, 21L), Triple("صباح", 21L, 48L)), places())
        clocks.now = "2026-12-24T23:01:00Z"
        assertEquals(listOf(Triple("ليل", 0L, 19L), Triple("صباح", 19L, 46L)), places())
    }

    @Test fun midnightIsAnOrdinaryQuarter() {
        clocks.now = "2026-12-24T20:50:00Z" // 23:50 in Riyadh
        schedule.nearby = listOf(programme("أ", "24T22:40", "24T23:20"))
        assertEquals(listOf("23:30", "23:45", "00:00", "00:15", "00:30", "00:45", "01:00"), dial()!!.quarters.map { it.text })
        assertEquals(listOf(Triple("أ", 10L, 50L)), places())
    }

    @Test fun theNextPrayerIsMarkedOnlyInsideTheScale() {
        position = Position(21.42, 39.83, Instant.EPOCH)
        val asr = reader.read().nextPrayer!!.at
        clocks.now = asr.minusSeconds(80 * 60).toString()
        assertEquals("Asr", dial()!!.prayer?.text)
        clocks.now = asr.minusSeconds(82 * 60).toString()
        assertNull(dial()!!.prayer)
    }

    @Test fun withoutAScheduleTheScaleStaysAndWithoutAClockNothingDoes() {
        schedule.nearby = emptyList()
        schedule.answer = NowAndNext(null, null)
        assertTrue(dial()!!.blocks.isEmpty())
        assertEquals(6, dial()!!.quarters.size)
        clocks.now = "2020-01-01T00:00:00Z"
        assertNull(dial())
    }

    @Test fun theScaleRunsFromTheStartSide() {
        val block = DialBlock(10, 30, "أ", isNow = true)
        DialScale(1_200f, rightToLeft = false).run {
            assertEquals(240f, x(20))
            assertEquals(120f, left(block))
        }
        DialScale(1_200f, rightToLeft = true).run {
            assertEquals(960f, x(20))
            assertEquals(840f, left(block))
        }
    }

    /** Every letter is 10 dp wide here, and a minute is 12 dp. */
    private val textWidth = { text: String -> text.length * 10f }

    private fun shown(prayer: DialMark?, quarters: List<DialMark>) = listOf(false, true).map { rightToLeft ->
        DialScale(1_200f, rightToLeft).labels(Dial("13:07", emptyList(), quarters, prayer), 4f, textWidth).map { it.text }
    }.also { (english, arabic) -> assertEquals("the same in both directions", english, arabic) }.first()

    @Test fun labelsNeverTouch() {
        val quarters = listOf(0L, 15L, 30L, 98L).map { DialMark(it, "00:%02d".format(it)) }
        assertEquals("the edges have no room", listOf("00:15", "00:30"), shown(null, quarters))
        assertEquals("the prayer wins over a quarter", listOf("Maghrib", "00:15"), shown(DialMark(32, "Maghrib"), quarters))
        assertEquals("the needle wins over the prayer", listOf("00:15", "00:30"), shown(DialMark(23, "Asr"), quarters))
        val nearNeedle = listOf(DialMark(17, "00:17"), DialMark(24, "00:24"), DialMark(25, "00:25"))
        assertEquals(listOf("00:25"), shown(null, nearNeedle))
    }

    @Test fun aTitleNeverTouchesTheNeedle() {
        fun room(from: Long, to: Long, rightToLeft: Boolean) =
            DialScale(1_200f, rightToLeft).roomFor(DialBlock(from, to, "أ", isNow = true), inset = 10f)
        assertEquals(Room(250f, 184f), room(9, 37, rightToLeft = false)) // the needle stands at 240
        assertEquals("the longer side", Room(10f, 220f), room(0, 25, rightToLeft = false))
        assertEquals(Room(766f, 184f), room(9, 37, rightToLeft = true)) // here it stands at 960
        assertEquals("nothing in the way", Room(490f, 100f), room(40, 50, rightToLeft = false))
        assertEquals("it begins at the needle", Room(250f, 100f), room(20, 30, rightToLeft = false))
    }

    @Test fun aTitleIsWholeOrNotThere() {
        assertEquals(listOf("one two"), titleLines("one two", 70f, 2, textWidth))
        assertEquals(listOf("one", "two"), titleLines("one\ntwo", 60f, 2, textWidth))
        assertEquals(emptyList<String>(), titleLines("one two three", 60f, 2, textWidth))
        assertEquals(emptyList<String>(), titleLines("one two", 60f, 1, textWidth))
        assertEquals("never cut in a word", emptyList<String>(), titleLines("programme", 60f, 2, textWidth))
    }
}
