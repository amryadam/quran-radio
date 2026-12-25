// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.details

import app.quranradio.Clocks
import app.quranradio.prayer.PrayerCalculator
import app.quranradio.prayer.PrayerDay
import app.quranradio.prayer.PrayerMethod
import app.quranradio.prayer.Position
import app.quranradio.schedule.CairoTime
import app.quranradio.schedule.NowAndNext
import app.quranradio.schedule.Programme
import app.quranradio.schedule.ProgrammeDay
import app.quranradio.schedule.ScheduleRepository
import app.quranradio.schedule.ScheduleStatus
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformLatest

/** How much of the schedule the dial shows around now. */
const val MINUTES_BEFORE = 20L
const val MINUTES_AHEAD = 80L

enum class Prayer { FAJR, DHUHR, ASR, MAGHRIB, ISHA }

data class NextPrayer(val prayer: Prayer, val at: Instant)

/** Everything true at one moment. All of it is empty while the car's clock is not set. */
data class Details(
    val now: Instant,
    val zone: ZoneId,
    val date: LocalDate?,              // the car's local day, null while the clock is not set
    val programme: NowAndNext,
    val nearby: List<Programme>,       // for the dial
    val list: ProgrammeDay?,
    val scheduleStatus: ScheduleStatus,
    val prayers: PrayerDay?,           // holds the next prayer, unless that is the next day's Fajr
    val nextPrayer: NextPrayer?,
    val iqama: Iqama?,                 // awaited now, because its adhan is over
    val prayerMethod: PrayerMethod,    // never AUTOMATIC
) {
    /** The prayer to show, with the moment to count down to: its iqama, or the adhan of the next one. */
    val shownPrayer: NextPrayer? get() = iqama?.let { NextPrayer(it.adhan.prayer, it.at) } ?: nextPrayer

    /** The awaited iqama, the next prayer or local midnight, whichever is first. Always later than now. */
    val nextPrayerChange: Instant
        get() {
            val midnight = now.atZone(zone).toLocalDate().plusDays(1).atTime(LocalTime.MIDNIGHT).atZone(zone).toInstant()
            return listOfNotNull(iqama?.at, nextPrayer?.at, midnight).filter { it > now }.minOrNull() ?: now.plus(LOOK_AGAIN)
        }
}

/** For a zone whose clock went back over midnight, so that even midnight is over. */
private val LOOK_AGAIN: Duration = Duration.ofHours(1)

/** The five prayers of the day in order, without sunrise. */
val PrayerDay.five: List<NextPrayer>
    get() = listOf(
        NextPrayer(Prayer.FAJR, fajr),
        NextPrayer(Prayer.DHUHR, dhuhr),
        NextPrayer(Prayer.ASR, asr),
        NextPrayer(Prayer.MAGHRIB, maghrib),
        NextPrayer(Prayer.ISHA, isha),
    )

/** Collects the schedule and the prayer times for the screen and the widgets. */
class DetailsReader(
    private val clocks: Clocks,
    private val schedule: ScheduleRepository,
    private val position: () -> Position?,
    private val method: () -> PrayerMethod,
    private val buildDay: LocalDate,
) {
    private val calculator = PrayerCalculator()

    fun read(): Details {
        val now = clocks.now()
        val zone = clocks.zone()
        val date = now.atZone(zone).toLocalDate()
        val clockSet = date >= buildDay
        val prayers = if (clockSet) prayers(date, now, zone) else null
        return Details(
            now = now,
            zone = zone,
            date = date.takeIf { clockSet },
            programme = if (clockSet) schedule.at(now) else NowAndNext(null, null),
            nearby = if (!clockSet) emptyList() else schedule.between(
                now.minus(Duration.ofMinutes(MINUTES_BEFORE)), now.plus(Duration.ofMinutes(MINUTES_AHEAD)),
            ),
            list = schedule.today.value?.takeIf { clockSet && it.listDate == CairoTime.listDate(now) },
            scheduleStatus = schedule.status.value,
            prayers = prayers?.day,
            nextPrayer = prayers?.next,
            iqama = prayers?.iqama,
            prayerMethod = method().resolve(zone),
        )
    }

    /** The next moment at which something in the details changes. */
    fun nextChange(details: Details): Instant = listOfNotNull(
        details.programme.now?.let { CairoTime.instantOf(it.endCairoExclusive) },
        details.programme.next?.let { CairoTime.instantOf(it.startCairo) },
        details.nextPrayerChange,
    ).filter { it > details.now }.min()

    /** What is true now, again after each of these changes, at each next change, and at least every 30 s. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun watch(changes: Flow<*>): Flow<Details> = changes.transformLatest {
        while (true) {
            val details = read()
            emit(details)
            delay(Duration.between(details.now, nextChange(details)).toMillis().coerceIn(1_000, 30_000))
        }
    }

    private class Prayers(val day: PrayerDay, val next: NextPrayer?, val iqama: Iqama?)

    /**
     * The next prayer and the day to show with it, and the iqama that is awaited. The car's zone can be far from the place, and Isha can come
     * after midnight, so the next prayer is looked for on the days around the car's date.
     */
    private fun prayers(date: LocalDate, now: Instant, zone: ZoneId): Prayers? {
        val today = prayerDay(date, zone) ?: return null
        val days = listOfNotNull(
            prayerDay(date.minusDays(1), zone), today, prayerDay(date.plusDays(1), zone), prayerDay(date.plusDays(2), zone),
        )
        val next = days.flatMap { it.five }.filter { it.at > now }.minByOrNull { it.at }
        val its = days.firstOrNull { next in it.five } ?: today
        // After Isha the day stays until midnight, although the next prayer is tomorrow's Fajr.
        val shown = if (next?.prayer == Prayer.FAJR && its.date > date) today else its
        val called = days.flatMap { day -> day.five.map { it to day.date } }
            .filter { (adhan) -> adhan.at <= now }.maxByOrNull { (adhan) -> adhan.at }
        val iqama = called?.let { (adhan, day) -> iqama(adhan, day, method().resolve(zone)) }?.takeIf { it.at > now }
        return Prayers(shown, next, iqama)
    }

    private fun prayerDay(date: LocalDate, zone: ZoneId): PrayerDay? {
        val here = position() ?: return null
        return try {
            calculator.day(date, here.lat, here.lng, method(), zone)
        } catch (_: IllegalStateException) { // near the poles, where the sun does not set
            null
        }
    }
}
