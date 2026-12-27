// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.details

import app.quranradio.prayer.PrayerMethod
import app.quranradio.prayer.inRamadan
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** The second call, when the prayer in the mosque begins. */
data class Iqama(val adhan: NextPrayer, val at: Instant)

/**
 * The Ministry of Islamic Affairs of Saudi Arabia tells its mosques how long to wait after the adhan.
 * Elsewhere each mosque decides, so with another method there is no iqama.
 */
fun iqama(adhan: NextPrayer, date: LocalDate, method: PrayerMethod): Iqama? {
    if (method != PrayerMethod.UMM_AL_QURA) return null
    val minutes = when (adhan.prayer) {
        Prayer.FAJR -> if (date.inRamadan) 15L else 25L
        Prayer.DHUHR -> if (date.dayOfWeek == DayOfWeek.FRIDAY) return null else 20L // the sermon comes first
        Prayer.ASR -> 20L
        Prayer.MAGHRIB -> 10L
        Prayer.ISHA -> if (date.inRamadan) 15L else 20L
    }
    return Iqama(adhan, adhan.at + Duration.ofMinutes(minutes))
}
