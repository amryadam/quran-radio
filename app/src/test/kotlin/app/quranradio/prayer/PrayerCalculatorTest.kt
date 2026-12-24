// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerCalculatorTest {
    private val calculator = PrayerCalculator()
    private val cairo = ZoneId.of("Africa/Cairo")
    private val riyadh = ZoneId.of("Asia/Riyadh")

    @Test fun cairoOn24December2026() {
        val day = calculator.day(LocalDate.parse("2026-12-24"), 30.0444, 31.2357, PrayerMethod.EGYPTIAN, cairo)
        val expected = listOf("03:15", "04:48", "09:55", "12:42", "15:01", "16:24")
        val times = listOf(day.fajr, day.sunrise, day.dhuhr, day.asr, day.maghrib, day.isha)
        expected.zip(times).forEach { (utc, at) ->
            val off = Duration.between(Instant.parse("2026-12-24T$utc:00Z"), at).abs()
            assertTrue("$utc was $at", off <= Duration.ofMinutes(2))
        }
    }

    @Test fun theAutomaticMethodFollowsTheZone() {
        assertEquals(PrayerMethod.UMM_AL_QURA, PrayerMethod.AUTOMATIC.resolve(riyadh))
        assertEquals(PrayerMethod.EGYPTIAN, PrayerMethod.AUTOMATIC.resolve(cairo))
        assertEquals(PrayerMethod.MUSLIM_WORLD_LEAGUE, PrayerMethod.AUTOMATIC.resolve(ZoneId.of("Asia/Dubai")))
        assertEquals(PrayerMethod.EGYPTIAN, PrayerMethod.EGYPTIAN.resolve(riyadh))
    }

    private fun ishaAfterMaghrib(date: String, method: PrayerMethod): Long {
        val day = calculator.day(LocalDate.parse(date), 21.42, 39.83, method, riyadh)
        return Duration.between(day.maghrib, day.isha).toMinutes()
    }

    @Test fun ummAlQuraIshaIsThirtyMinutesLaterInRamadanOnly() {
        assertEquals(90, ishaAfterMaghrib("2027-02-07", PrayerMethod.UMM_AL_QURA))
        assertEquals(120, ishaAfterMaghrib("2027-02-08", PrayerMethod.UMM_AL_QURA)) // 1 Ramadan 1448
        assertTrue(ishaAfterMaghrib("2027-02-08", PrayerMethod.EGYPTIAN) < 90)
    }

    @Test fun aPlaceWithoutSunsetIsRefused() {
        assertThrows(IllegalStateException::class.java) {
            calculator.day(LocalDate.parse("2026-06-21"), 80.0, 20.0, PrayerMethod.MUSLIM_WORLD_LEAGUE, riyadh)
        }
    }
}
