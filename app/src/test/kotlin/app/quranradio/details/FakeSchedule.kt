// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.details

import app.quranradio.schedule.NowAndNext
import app.quranradio.schedule.Programme
import app.quranradio.schedule.ProgrammeDay
import app.quranradio.schedule.ScheduleRepository
import app.quranradio.schedule.ScheduleStatus
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow

/** One programme from 11:30 to 12:10 and one from 12:30 to 13:00, Cairo time. */
class FakeSchedule : ScheduleRepository {
    private val day = LocalDate.parse("2026-12-24")
    val first = Programme("أ", "وصف", day.atTime(11, 30), day.atTime(12, 10))
    val second = Programme("ب", null, day.atTime(12, 30), day.atTime(13, 0))
    override val today = MutableStateFlow<ProgrammeDay?>(ProgrammeDay(day, listOf(first, second)))
    override val status = MutableStateFlow(ScheduleStatus.LOADING)
    var answer = NowAndNext(first, second)
    override fun at(now: Instant) = answer
    var nearby = listOf(first, second)
    override fun between(from: Instant, to: Instant) = nearby
    override suspend fun refreshIfDue(now: Instant) = Unit
    override fun nextCheck(now: Instant): Instant = now
}
