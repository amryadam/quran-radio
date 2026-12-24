// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.time.LocalDate
import java.time.LocalDateTime

data class Programme(
    val title: String,
    val description: String?,
    val startCairo: LocalDateTime,
    val endCairoExclusive: LocalDateTime,
    val pictureUrl: String? = null,
)

/** The list for one date: from 01:00 on that date to 00:59 on the next, sorted by start. */
data class ProgrammeDay(val listDate: LocalDate, val items: List<Programme>)

data class NowAndNext(val now: Programme?, val next: Programme?)

sealed interface ScheduleResult {
    data class Loaded(val day: ProgrammeDay) : ScheduleResult
    data object NotPublished : ScheduleResult
    data class Failed(val reason: String) : ScheduleResult
}
