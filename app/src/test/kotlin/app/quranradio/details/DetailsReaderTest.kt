// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.details

import app.quranradio.FakeClocks
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.schedule.NowAndNext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailsReaderTest {
    private val clocks = FakeClocks()
    private val schedule = FakeSchedule()
    private var position: Position? = Position(21.42, 39.83, Instant.EPOCH)
    private val reader = DetailsReader(
        clocks.clocks, schedule, { position }, { PrayerMethod.AUTOMATIC }, LocalDate.parse("2026-12-24"),
    )

    @Test fun nextPrayerSkipsSunriseAndGoesOnToTomorrowsFajr() {
        val day = reader.read().prayers!!
        fun nextAt(at: Instant): Prayer {
            clocks.now = at.toString()
            return reader.read().nextPrayer!!.prayer
        }
        assertEquals(Prayer.FAJR, nextAt(day.fajr.minusSeconds(1)))
        assertEquals(Prayer.DHUHR, nextAt(day.fajr))
        assertEquals(Prayer.DHUHR, nextAt(day.sunrise.plusSeconds(1)))
        assertEquals(Prayer.ISHA, nextAt(day.maghrib))
        assertEquals(Prayer.FAJR, nextAt(day.isha))
        assertEquals(LocalDate.parse("2026-12-25"), reader.read().nextPrayer!!.at.atZone(clocks.clocks.zone()).toLocalDate())
    }

    @Test fun withoutAPositionThereAreNoTimes() {
        position = null
        assertNull(reader.read().prayers)
        assertNull(reader.read().nextPrayer)
    }

    @Test fun aPlaceWithoutSunsetHasNoTimesAndDoesNotCrash() {
        position = Position(89.0, 0.0, Instant.EPOCH)
        assertNull(reader.read().prayers)
    }

    @Test fun aClockThatIsNotSetHidesEverythingThatNeedsIt() {
        clocks.now = "2020-01-01T00:00:00Z"
        val details = reader.read()
        assertNull(details.date)
        assertNull(details.prayers)
        assertNull(details.list)
        assertTrue(details.nearby.isEmpty())
        assertEquals(NowAndNext(null, null), details.programme)
    }

    @Test fun theNextChangeIsTheEarliestOne() {
        val end = LocalDateTime.parse("2026-12-24T12:10")
        assertEquals(Instant.parse("${end.minusHours(2)}:00Z"), reader.nextChange(reader.read()))
        schedule.answer = NowAndNext(null, null)
        assertEquals(reader.read().nextPrayer!!.at, reader.nextChange(reader.read()))
        position = null
        assertEquals("midnight", Instant.parse("2026-12-24T21:00:00Z"), reader.nextChange(reader.read()))
    }

    @Test fun thePrayerWidgetChangesAtTheNextPrayerOrAtMidnight() {
        val day = reader.read()
        assertEquals(day.nextPrayer!!.at, day.nextPrayerChange)
        clocks.now = day.prayers!!.isha.toString()
        assertEquals("midnight", Instant.parse("2026-12-24T21:00:00Z"), reader.read().nextPrayerChange)
    }

    @Test fun aScreenIsToldAtLeastEvery30SecondsAndAtEachChange() = runTest {
        val changes = MutableStateFlow(0)
        var told = 0
        val watching = backgroundScope.launch { reader.watch(changes).collect { told++ } }
        runCurrent()
        assertEquals(1, told)
        advanceTimeBy(60_001)
        assertEquals(3, told)
        changes.value++
        runCurrent()
        assertEquals(4, told)
        clocks.now = "2026-12-24T10:09:50Z" // the programme ends in 10 seconds
        changes.value++
        runCurrent()
        advanceTimeBy(10_001)
        assertEquals(6, told)
        watching.cancel()
        advanceTimeBy(600_000)
        assertEquals("nobody looks any more", 6, told)
    }
}
