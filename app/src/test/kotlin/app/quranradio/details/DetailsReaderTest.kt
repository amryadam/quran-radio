// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.details

import app.quranradio.FakeClocks
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.schedule.NowAndNext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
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
    private var buildDay = LocalDate.parse("2026-12-24")
    private val reader by lazy {
        DetailsReader(clocks.clocks, schedule, { position }, { PrayerMethod.AUTOMATIC }, buildDay)
    }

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

    private fun readAt(moment: Instant): Details {
        clocks.now = moment.toString()
        return reader.read()
    }

    /** The minutes from each adhan to its iqama on the day of the clock, 0 where the app says nothing. */
    private fun iqamaMinutes(day: String): List<Long> = readAt(Instant.parse("${day}T09:00:00Z")).prayers!!.five.map { adhan ->
        val iqama = readAt(adhan.at).iqama ?: return@map 0
        assertEquals(adhan, iqama.adhan)
        Duration.between(adhan.at, iqama.at).toMinutes()
    }

    @Test fun fromTheAdhanToTheIqamaItWaitsForTheIqama() {
        val asr = reader.read().prayers!!.five[2]
        val iqama = Iqama(asr, asr.at.plusSeconds(20 * 60))
        assertNull(readAt(asr.at.minusSeconds(1)).iqama)
        assertEquals(iqama, readAt(asr.at).iqama)
        assertEquals("the widget is drawn again then", iqama.at, reader.read().nextPrayerChange)
        assertEquals("the prayer after it stays known", Prayer.MAGHRIB, reader.read().nextPrayer!!.prayer)
        assertEquals(iqama, readAt(iqama.at.minusSeconds(1)).iqama)
        assertNull(readAt(iqama.at).iqama)
    }

    @Test fun theMinutesAreThoseOfTheSaudiMosques() {
        assertEquals("Thursday", listOf(25L, 20, 20, 10, 20), iqamaMinutes("2026-12-24"))
        assertEquals("Friday, when the sermon comes first", listOf(25L, 0, 20, 10, 20), iqamaMinutes("2026-12-25"))
        assertEquals("in Ramadan", listOf(15L, 20, 20, 10, 15), iqamaMinutes("2027-02-10"))
    }

    @Test fun elsewhereEachMosqueDecidesSoNothingIsSaid() {
        clocks.zone = "Africa/Cairo"
        assertEquals(listOf(0L, 0, 0, 0, 0), iqamaMinutes("2026-12-24"))
        clocks.zone = "Europe/Madrid"
        assertEquals(listOf(0L, 0, 0, 0, 0), iqamaMinutes("2026-12-24"))
    }

    @Test fun theIqamaOfIshaCanBeAfterMidnight() {
        position = Position(43.37, -8.40, Instant.EPOCH) // A Coruña
        clocks.zone = "Europe/Madrid"
        val saudi = DetailsReader(
            clocks.clocks, schedule, { position }, { PrayerMethod.UMM_AL_QURA }, LocalDate.parse("2026-06-01"),
        )
        clocks.now = "2026-06-21T22:01:00Z" // 00:01 on the next day
        assertEquals(Prayer.ISHA, saudi.read().iqama!!.adhan.prayer)
    }

    @Test fun ishaAfterMidnightIsStillTheNextPrayer() {
        buildDay = LocalDate.parse("2026-06-01")
        position = Position(43.37, -8.40, Instant.EPOCH) // A Coruña
        clocks.zone = "Europe/Madrid"
        clocks.now = "2026-06-21T22:05:00Z" // 00:05 on the next day
        val details = reader.read()
        assertEquals(Prayer.ISHA, details.nextPrayer!!.prayer)
        assertEquals(details.nextPrayer, details.prayers!!.five.last())
        clocks.now = details.nextPrayer!!.at.toString()
        assertEquals(Prayer.FAJR, reader.read().nextPrayer!!.prayer)
        assertEquals(LocalDate.parse("2026-06-22"), reader.read().prayers!!.date)
    }

    @Test fun aCarZoneFarFromThePlaceStillHasANextPrayer() {
        schedule.answer = NowAndNext(null, null)
        clocks.zone = "America/Los_Angeles"
        clocks.now = "2026-12-25T04:00:00Z" // still the 24th for the car, and 07:00 on the 25th in Makkah
        val details = reader.read()
        assertEquals("the car's midnight", Instant.parse("2026-12-25T08:00:00Z"), reader.nextChange(details))
        assertEquals(Prayer.DHUHR, details.nextPrayer!!.prayer)
    }

    /** The five times hold the next prayer, or all of them are over and it is the next day's Fajr. */
    @Test fun theFiveTimesAndTheNextPrayerAlwaysAgree() {
        schedule.answer = NowAndNext(null, null)
        val places = listOf(Position(21.42, 39.83, Instant.EPOCH), Position(1.87, -157.4, Instant.EPOCH), Position(-18.1, 178.4, Instant.EPOCH))
        for (zone in listOf("Asia/Riyadh", "America/Los_Angeles", "Etc/GMT+12", "Pacific/Kiritimati")) for (place in places) {
            clocks.zone = zone
            position = place
            for (hour in 0L..71L) {
                val now = Instant.parse("2026-12-25T12:30:00Z").plusSeconds(hour * 3_600)
                clocks.now = "$now"
                val what = "$zone $place $now"
                val details = reader.read()
                val next = details.nextPrayer!!
                val five = details.prayers!!.five
                assertTrue(what, next.at > now && next.at < now.plusSeconds(16 * 3_600))
                assertTrue(what, next in five || (next.prayer == Prayer.FAJR && five.all { it.at <= now }))
                assertTrue(what, reader.nextChange(details) > now)
            }
        }
    }

    @Test fun aChangeThatIsOverIsNeverTheNextOne() {
        val details = reader.read()
        val old = details.copy(programme = NowAndNext(null, null), nextPrayer = NextPrayer(Prayer.FAJR, details.now))
        assertEquals("midnight", Instant.parse("2026-12-24T21:00:00Z"), old.nextPrayerChange)
        assertEquals("midnight", Instant.parse("2026-12-24T21:00:00Z"), reader.nextChange(old))
        // This clock went from 00:01 back to 23:01, so at the second 23:30 midnight is over as well.
        val twice = old.copy(now = Instant.parse("2006-10-29T03:00:00Z"), zone = ZoneId.of("America/St_Johns"))
        assertTrue(reader.nextChange(twice) > twice.now)
    }

    @Test fun withoutAPositionThereAreNoTimes() {
        position = null
        assertNull(reader.read().prayers)
        assertNull(reader.read().nextPrayer)
        assertNull(reader.read().iqama)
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
        clocks.now = day.prayers!!.isha.plusSeconds(20 * 60).toString()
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
