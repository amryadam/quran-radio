// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.runtime.Immutable
import app.quranradio.R
import app.quranradio.details.Details
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioState
import app.quranradio.schedule.CairoTime
import app.quranradio.schedule.ScheduleStatus
import app.quranradio.text.RadioTexts
import app.quranradio.usage.Usage
import java.time.ZoneId

data class Labelled(val label: String, val value: String)

/** What the prayer panel shows when there are no times. */
enum class PrayerPanel { TIMES, ASK, SEARCHING, NOT_AVAILABLE, HIDDEN }

/** What the screen knows about looking for the position. */
data class PositionSearch(val allowed: Boolean, val searching: Boolean, val asked: Boolean)

/** The facts for the main screen, without any words. */
data class HomeState(val radio: RadioState, val details: Details, val usage: Usage, val search: PositionSearch)

/** The main screen as ready texts. */
@Immutable
data class HomeModel(
    val state: String,
    val stateLine: String,
    val live: Boolean,
    val offersPlay: Boolean,
    val offersStayStopped: Boolean,
    val programmeRange: String?,
    val programmeLeft: String?,
    val programmeTitle: String?,
    val programmeDescription: String?,
    val programmeNote: String?,        // said instead of a programme
    val adhanNote: String?,
    val pictureUrl: String?,
    val next: Labelled?,               // time and title
    val sourceNote: String?,
    val date: String?,
    val hijri: String?,
    val prayerPanel: PrayerPanel,
    val prayerTitle: String,           // whether the adhan or the iqama is next
    val prayer: Labelled?,             // its name and time
    val prayerLeft: String?,
    val dial: Dial?,                   // null while the car's clock is not set
    val dialDescription: String,       // the dial for someone who cannot see it
)

fun homeModel(facts: HomeState, texts: RadioTexts): HomeModel {
    val (radio, details, usage, search) = facts
    val now = details.programme.now
    val next = details.programme.next
    val adhanElsewhere = now != null && now.title.startsWith("أذان ") && details.zone != ZoneId.of("Africa/Cairo")
    val note = if (now == null && details.date != null) missingProgramme(details, texts) else null
    val dial = dial(details, texts)
    return HomeModel(
        state = texts.state(radio),
        stateLine = stateLine(radio, usage, texts),
        live = radio.phase == Phase.PLAYING,
        offersPlay = texts.offersPlay(radio),
        offersStayStopped = radio.phase == Phase.YIELDED || radio.needsTap,
        programmeRange = now?.let(texts::range),
        programmeLeft = now?.let { texts.timeLeft(details.now, CairoTime.instantOf(it.endCairoExclusive)) },
        programmeTitle = now?.title?.let(::glance),
        programmeDescription = now?.description?.let(::glance),
        programmeNote = note,
        adhanNote = if (adhanElsewhere) texts[R.string.adhan_cairo] else null,
        pictureUrl = now?.pictureUrl,
        next = next?.let { Labelled(texts.startOf(it), glance(it.title)) },
        sourceNote = if (dial?.blocks.isNullOrEmpty()) null else texts[R.string.from_schedule],
        date = details.date?.let(texts::shortDate),
        hijri = details.date?.let(texts::hijri),
        prayerPanel = when {
            details.date == null -> PrayerPanel.HIDDEN
            details.prayers != null -> PrayerPanel.TIMES
            search.searching -> PrayerPanel.SEARCHING
            search.asked && search.allowed -> PrayerPanel.NOT_AVAILABLE
            else -> PrayerPanel.ASK
        },
        prayerTitle = texts[if (details.iqama == null) R.string.next_prayer else R.string.iqama],
        prayer = details.shownPrayer?.let { Labelled(texts.prayer(it.prayer), texts.time(it.at)) },
        prayerLeft = details.shownPrayer?.let { texts.timeLeft(details.now, it.at) },
        dial = dial,
        dialDescription = listOfNotNull(
            now?.let { "${texts[R.string.scheduled_now]}: ${it.title}, ${texts.range(it)}" } ?: note,
            next?.let { "${texts[R.string.next_programme]}: ${it.title}, ${texts.startOf(it)}" },
        ).joinToString(". "),
    )
}

/** Google's limit for a text beside a driving person: 120 characters. It is cut between two words. */
internal fun glance(text: String): String =
    if (text.length <= GLANCE) text else text.take(GLANCE - 1).substringBeforeLast(' ').trimEnd() + "…"

private const val GLANCE = 120

/** The second line of the header: use while there is sound, otherwise the month, or what comes next. */
private fun stateLine(radio: RadioState, usage: Usage, texts: RadioTexts): String = when (radio.phase) {
    Phase.PLAYING, Phase.INTERRUPTED, Phase.CHECKING_SOUND -> listOf(
        texts.stream(radio.source),
        texts.listening(usage),
        texts.format(R.string.about_data, texts.data(usage.sessionBytes)),
    ).joinToString(" · ")
    Phase.YIELDED -> texts[R.string.comes_back]
    else -> texts.format(R.string.about_month, texts.data(usage.monthBytes))
}

internal fun missingProgramme(details: Details, texts: RadioTexts): String = texts[
    when {
        details.list != null -> R.string.no_programme
        details.scheduleStatus == ScheduleStatus.LOADING -> R.string.schedule_loading
        details.scheduleStatus == ScheduleStatus.NOT_PUBLISHED -> R.string.schedule_not_published
        else -> R.string.schedule_not_available
    }
]
