// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.runtime.Immutable
import app.quranradio.R
import app.quranradio.details.Details
import app.quranradio.details.Prayer
import app.quranradio.text.RadioTexts

data class PrayerTime(val name: String, val time: String, val isNext: Boolean)

data class ProgrammeRow(val time: String, val title: String, val description: String?, val isNow: Boolean)

/** The programme list of the day, with the six times above it. */
@Immutable
data class TodayModel(val prayers: List<PrayerTime>, val rows: List<ProgrammeRow>, val note: String?)

fun todayModel(details: Details, texts: RadioTexts): TodayModel {
    val rows = details.list?.items.orEmpty().map {
        ProgrammeRow(texts.startOf(it), it.title, it.description, isNow = it == details.programme.now)
    }
    return TodayModel(
        prayers = prayers(details, texts),
        rows = rows,
        note = if (rows.isEmpty() && details.date != null) missingProgramme(details, texts) else null,
    )
}

private fun prayers(details: Details, texts: RadioTexts): List<PrayerTime> {
    val day = details.prayers ?: return emptyList()
    val next = details.nextPrayer
    return listOf(
        Triple(R.string.fajr, day.fajr, Prayer.FAJR),
        Triple(R.string.sunrise, day.sunrise, null),
        Triple(R.string.dhuhr, day.dhuhr, Prayer.DHUHR),
        Triple(R.string.asr, day.asr, Prayer.ASR),
        Triple(R.string.maghrib, day.maghrib, Prayer.MAGHRIB),
        Triple(R.string.isha, day.isha, Prayer.ISHA),
    ).map { (name, at, prayer) ->
        PrayerTime(texts[name], texts.shortTime(at), isNext = prayer != null && next?.prayer == prayer && next.at == at)
    }
}
