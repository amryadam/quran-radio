// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import app.quranradio.R
import app.quranradio.details.Details
import app.quranradio.details.five
import app.quranradio.settings.Appearance
import app.quranradio.text.RadioTexts
import java.time.Instant

/** What the prayer widget shows. It does not depend on the radio. */
data class PrayerModel(
    val title: String,             // the next prayer and its time, or the widget's name
    val note: String?,             // said instead of the times
    val nextAt: Instant?,
    val countdownFormat: String,
    val names: List<String>,       // the five prayers, empty without a position
    val times: List<String>,
    val marked: Int,               // which of the five is next, or -1 when it is tomorrow's
    val hijri: String?,
    val changesAt: Instant,        // the next prayer or local midnight, whichever is first
    val look: WidgetLook,
)

fun prayerModel(details: Details, texts: RadioTexts, appearance: Appearance): PrayerModel {
    val next = details.nextPrayer
    val five = details.prayers?.five.orEmpty()
    return PrayerModel(
        title = next?.let { "${texts.prayer(it.prayer)}  ${texts.time(it.at)}" } ?: texts[R.string.prayer_times],
        // While the car's clock is not set, opening the app would not help.
        note = if (next == null && details.date != null) texts[R.string.open_for_prayer_times] else null,
        nextAt = next?.at,
        countdownFormat = texts[R.string.time_until],
        names = five.map { texts.prayer(it.prayer) },
        times = five.map { texts.shortTime(it.at) },
        marked = five.indexOf(next),
        hijri = details.date?.let(texts::hijri),
        changesAt = details.nextPrayerChange,
        look = WidgetLook(texts.rightToLeft, appearance),
    )
}
