// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

/** Cairo's clock by its own rule, because the car's zone data may not know Egypt's summer time. */
object CairoTime {
    private val WINTER = ZoneOffset.ofHours(2)
    private val SUMMER = ZoneOffset.ofHours(3)

    fun offsetAt(instant: Instant): ZoneOffset {
        val year = instant.atOffset(WINTER).year
        val summer = !instant.isBefore(summerStart(year)) && instant.isBefore(summerEnd(year))
        return if (summer) SUMMER else WINTER
    }

    fun wallTime(instant: Instant): LocalDateTime = LocalDateTime.ofInstant(instant, offsetAt(instant))

    /** A repeated time in October means the first one. A skipped time in April moves one hour forward. */
    fun instantOf(cairoWallTime: LocalDateTime): Instant {
        val asSummer = cairoWallTime.toInstant(SUMMER)
        return if (offsetAt(asSummer) == SUMMER) asSummer else cairoWallTime.toInstant(WINTER)
    }

    /**
     * Where the schedule stands at this moment. A repeated time means the first one, so in the second of the two
     * hours in October the schedule waits just before midnight, and no programme comes back.
     */
    fun scheduleTime(instant: Instant): LocalDateTime {
        val wall = wallTime(instant)
        return if (instantOf(wall) == instant) wall else wall.with(LocalTime.MAX)
    }

    /** The list for a date runs from 01:00 on that date to 00:59 on the next, in Cairo. */
    fun listDate(instant: Instant): LocalDate = wallTime(instant).minusHours(1).toLocalDate()

    private fun summerStart(year: Int): Instant =
        LocalDate.of(year, Month.APRIL, 1)
            .with(TemporalAdjusters.lastInMonth(DayOfWeek.FRIDAY))
            .atTime(LocalTime.MIDNIGHT)
            .toInstant(WINTER)

    private fun summerEnd(year: Int): Instant =
        LocalDate.of(year, Month.OCTOBER, 1)
            .with(TemporalAdjusters.lastInMonth(DayOfWeek.THURSDAY))
            .plusDays(1)
            .atTime(LocalTime.MIDNIGHT)
            .toInstant(SUMMER)
}
