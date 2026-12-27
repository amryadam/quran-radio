// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import com.batoulapps.adhan2.CalculationMethod
import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.Madhab
import com.batoulapps.adhan2.PrayerTimes
import com.batoulapps.adhan2.data.DateComponents
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

enum class PrayerMethod {
    AUTOMATIC, UMM_AL_QURA, EGYPTIAN, MUSLIM_WORLD_LEAGUE;

    /** The method that is really used in this zone. */
    fun resolve(zone: ZoneId): PrayerMethod = when {
        this != AUTOMATIC -> this
        zone.id == "Asia/Riyadh" -> UMM_AL_QURA
        zone.id == "Africa/Cairo" -> EGYPTIAN
        else -> MUSLIM_WORLD_LEAGUE
    }
}

data class PrayerDay(
    val date: LocalDate,
    val fajr: Instant, val sunrise: Instant, val dhuhr: Instant,
    val asr: Instant, val maghrib: Instant, val isha: Instant,
)

internal val LocalDate.inRamadan: Boolean get() = HijrahDate.from(this).get(ChronoField.MONTH_OF_YEAR) == 9

/** Calculates prayer times on the device. */
class PrayerCalculator {
    /** @throws IllegalStateException where the sun does not rise or set on this day */
    fun day(date: LocalDate, lat: Double, lng: Double, method: PrayerMethod, zone: ZoneId): PrayerDay {
        val used = method.resolve(zone)
        val parameters = when (used) {
            PrayerMethod.UMM_AL_QURA -> CalculationMethod.UMM_AL_QURA
            PrayerMethod.EGYPTIAN -> CalculationMethod.EGYPTIAN
            else -> CalculationMethod.MUSLIM_WORLD_LEAGUE
        }.parameters.copy(madhab = Madhab.SHAFI)
        val times = PrayerTimes(
            Coordinates(lat, lng),
            DateComponents(date.year, date.monthValue, date.dayOfMonth),
            parameters,
        )
        val laterIsha = if (used == PrayerMethod.UMM_AL_QURA && date.inRamadan) Duration.ofMinutes(30) else Duration.ZERO
        return PrayerDay(
            date = date,
            fajr = times.fajr.toJava(),
            sunrise = times.sunrise.toJava(),
            dhuhr = times.dhuhr.toJava(),
            asr = times.asr.toJava(),
            maghrib = times.maghrib.toJava(),
            isha = times.isha.toJava() + laterIsha,
        )
    }

    private fun kotlin.time.Instant.toJava(): Instant = Instant.ofEpochMilli(toEpochMilliseconds())
}
