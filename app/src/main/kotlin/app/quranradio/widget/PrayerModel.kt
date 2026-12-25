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
    val title: String,             // the next prayer or the awaited iqama with its time, or the widget's name
    val note: String?,             // said instead of the times
    val countdownTo: Instant?,
    val countdownFormat: String,
    val names: List<String>,       // the five prayers, empty without a position
    val times: List<String>,
    val marked: Int,               // which of the five the title is about, or -1 when it is another day's
    val hijri: String?,
    val changesAt: Instant,
    val look: WidgetLook,
)

fun prayerModel(details: Details, texts: RadioTexts, appearance: Appearance): PrayerModel {
    val shown = details.shownPrayer
    val five = details.prayers?.five.orEmpty()
    return PrayerModel(
        title = shown?.let {
            val name = texts.prayer(it.prayer)
            "${if (details.iqama == null) name else texts.format(R.string.iqama_of, name)}  ${texts.time(it.at)}"
        } ?: texts[R.string.prayer_times],
        // While the car's clock is not set, opening the app would not help.
        note = if (shown == null && details.date != null) texts[R.string.open_for_prayer_times] else null,
        countdownTo = shown?.at,
        countdownFormat = texts[R.string.time_left],
        names = five.map { texts.prayer(it.prayer) },
        times = five.map { texts.shortTime(it.at) },
        marked = five.indexOf(details.iqama?.adhan ?: details.nextPrayer),
        hijri = details.date?.let(texts::hijri),
        changesAt = details.nextPrayerChange,
        look = WidgetLook(texts.rightToLeft, appearance),
    )
}
