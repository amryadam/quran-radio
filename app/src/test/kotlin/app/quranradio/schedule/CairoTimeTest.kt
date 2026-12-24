// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class CairoTimeTest {
    private fun offset(instant: String) = CairoTime.offsetAt(Instant.parse(instant))
    private fun instant(wall: String) = CairoTime.instantOf(LocalDateTime.parse(wall))

    @Test fun checkValuesFor2026() {
        assertEquals(ZoneOffset.ofHours(2), offset("2026-04-23T21:59:59Z"))
        assertEquals(ZoneOffset.ofHours(3), offset("2026-04-23T22:00:00Z"))
        assertEquals(ZoneOffset.ofHours(3), offset("2026-10-29T20:59:59Z"))
        assertEquals(ZoneOffset.ofHours(2), offset("2026-10-29T21:00:00Z"))
    }

    @Test fun winterAroundNewYear() {
        assertEquals(ZoneOffset.ofHours(2), offset("2026-12-31T23:30:00Z"))
        assertEquals(LocalDateTime.parse("2027-01-01T01:30"), CairoTime.wallTime(Instant.parse("2026-12-31T23:30:00Z")))
    }

    @Test fun aRepeatedTimeMeansTheFirstOne() =
        assertEquals(Instant.parse("2026-10-29T20:30:00Z"), instant("2026-10-29T23:30:00"))

    @Test fun aSkippedTimeMovesOneHourForward() {
        val moved = instant("2026-04-24T00:30:00")
        assertEquals(Instant.parse("2026-04-23T22:30:00Z"), moved)
        assertEquals(LocalDateTime.parse("2026-04-24T01:30"), CairoTime.wallTime(moved))
    }

    @Test fun ordinaryTimesInBothSeasons() {
        assertEquals(Instant.parse("2026-12-24T10:00:00Z"), instant("2026-12-24T12:00:00"))
        assertEquals(Instant.parse("2026-07-01T09:00:00Z"), instant("2026-07-01T12:00:00"))
    }

    @Test fun halfPastMidnightBelongsToTheDayBefore() {
        assertEquals(LocalDate.parse("2026-12-23"), CairoTime.listDate(Instant.parse("2026-12-23T22:30:00Z")))
        assertEquals(LocalDate.parse("2026-12-24"), CairoTime.listDate(Instant.parse("2026-12-23T23:00:00Z")))
    }
}
