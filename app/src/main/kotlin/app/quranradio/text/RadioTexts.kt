// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.text

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.text.format.DateFormat
import app.quranradio.R
import app.quranradio.details.Prayer
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.radio.EndReason
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioState
import app.quranradio.radio.StreamSource
import app.quranradio.schedule.CairoTime
import app.quranradio.schedule.Programme
import app.quranradio.settings.AppLanguage
import app.quranradio.usage.Usage
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.util.Locale

/** Every text the app shows, in the app's own language, which can differ from the car's. */
class RadioTexts private constructor(
    /** For stringResource() and drawing in the app's language. */
    val context: Context,
    val rightToLeft: Boolean,
    private val zone: ZoneId,
) {
    // Digits are Latin (0-9) in both languages.
    private val locale = if (rightToLeft) Locale.forLanguageTag("ar-u-nu-latn") else Locale.ENGLISH
    private val clock = DateTimeFormatter.ofPattern(
        if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a", locale,
    )

    private val shortClock = DateTimeFormatter.ofPattern(
        if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", locale,
    )

    operator fun get(id: Int): String = context.getString(id)
    fun format(id: Int, vararg values: String): String = context.getString(id, *values)

    val appName get() = this[R.string.app_name]
    val play get() = this[R.string.play]
    val stop get() = this[R.string.stop]

    /** The large button is Play when the radio is not wanted, while it waits for CarPlay music, and when it needs a tap. */
    fun offersPlay(state: RadioState) = !state.wanted || state.phase == Phase.YIELDED || state.needsTap

    fun state(state: RadioState): String = this[
        when (state.phase) {
            Phase.STOPPED -> R.string.state_stopped
            Phase.GAVE_WAY ->
                if (state.end == EndReason.CARPLAY_MUSIC) R.string.state_gave_way_carplay
                else R.string.state_gave_way_other
            Phase.YIELDED -> if (state.pauseFailed) R.string.state_pause_failed else R.string.state_yielded
            Phase.CHECKING_SOUND -> R.string.state_paused
            Phase.WAITING_FOR_INTERNET -> R.string.state_waiting_internet
            Phase.WAITING_FOR_QUIET -> R.string.state_waiting_quiet
            Phase.PAUSING_CARPLAY -> R.string.state_pausing_carplay
            Phase.INTERRUPTED -> when {
                state.callMutes -> R.string.state_paused_call
                state.guidanceMutes -> R.string.state_paused_directions
                state.needsTap -> R.string.state_needs_tap
                else -> R.string.state_paused
            }
            Phase.RETRYING -> R.string.state_retrying
            Phase.CONNECTING -> R.string.state_connecting
            Phase.PLAYING -> R.string.state_live
        }
    ]

    /** For a small widget. A state without its own short text already is short. */
    fun shortState(state: RadioState): String = when (state.phase) {
        Phase.GAVE_WAY ->
            if (state.end == EndReason.CARPLAY_MUSIC) R.string.short_gave_way_carplay else R.string.short_gave_way_other
        Phase.YIELDED -> if (state.pauseFailed) R.string.short_pause_failed else R.string.short_yielded
        Phase.WAITING_FOR_QUIET -> R.string.short_waiting_quiet
        Phase.PAUSING_CARPLAY -> R.string.short_pausing_carplay
        Phase.INTERRUPTED -> when {
            state.callMutes -> R.string.short_paused_call
            state.guidanceMutes -> R.string.short_paused_directions
            state.needsTap -> R.string.short_needs_tap
            else -> null
        }
        Phase.RETRYING -> R.string.short_retrying
        else -> null
    }?.let(::get) ?: state(state)

    fun stream(source: StreamSource) =
        this[if (source == StreamSource.OFFICIAL) R.string.official_stream else R.string.relay_stream]

    fun prayer(prayer: Prayer) = this[
        when (prayer) {
            Prayer.FAJR -> R.string.fajr
            Prayer.DHUHR -> R.string.dhuhr
            Prayer.ASR -> R.string.asr
            Prayer.MAGHRIB -> R.string.maghrib
            Prayer.ISHA -> R.string.isha
        }
    ]

    fun method(method: PrayerMethod) = this[
        when (method) {
            PrayerMethod.AUTOMATIC -> R.string.automatic
            PrayerMethod.UMM_AL_QURA -> R.string.umm_al_qura
            PrayerMethod.EGYPTIAN -> R.string.egyptian
            PrayerMethod.MUSLIM_WORLD_LEAGUE -> R.string.muslim_world_league
        }
    ]

    /** In the car's local time and its 12-hour or 24-hour setting. */
    fun time(at: Instant): String = clock.format(at.atZone(zone))

    /** Without AM or PM, where there is little room and no doubt. */
    fun shortTime(at: Instant): String = shortClock.format(at.atZone(zone))

    fun startOf(programme: Programme) = time(CairoTime.instantOf(programme.startCairo))

    /** One piece that is always read from left to right, so its start and end never swap. AM or PM is said once. */
    fun range(programme: Programme): String {
        val start = CairoTime.instantOf(programme.startCairo)
        val end = CairoTime.instantOf(programme.endCairoExclusive)
        val sameHalf = start.atZone(zone).hour / 12 == end.atZone(zone).hour / 12
        return "\u2066${if (sameHalf) shortTime(start) else time(start)} – ${time(end)}\u2069"
    }

    fun shortRange(programme: Programme) = "\u2066" + shortTime(CairoTime.instantOf(programme.startCairo)) +
        " – " + shortTime(CairoTime.instantOf(programme.endCairoExclusive)) + "\u2069"

    /** The Arabic names of the days have no short form. */
    fun shortDate(date: LocalDate): String =
        DateTimeFormatter.ofPattern(if (rightToLeft) "EEEE d MMMM" else "EEE d MMMM", locale).format(date)

    fun hijri(date: LocalDate): String {
        val hijri = HijrahDate.from(date)
        val month = context.resources.getStringArray(R.array.hijri_months)[hijri.get(ChronoField.MONTH_OF_YEAR) - 1]
        return "${hijri.get(ChronoField.DAY_OF_MONTH)} $month ${hijri.get(ChronoField.YEAR)}"
    }

    /** "17 min left". Minutes are rounded up, so it never says 0 while something is still on. */
    fun timeLeft(from: Instant, to: Instant) = format(R.string.time_left, duration(minutes(from, to)))

    /** "in 1 h 42 min" */
    fun timeUntil(from: Instant, to: Instant) =
        format(R.string.time_until, duration(minutes(from, to), R.plurals.minutes_after, R.plurals.hours_after))

    /** The name of the city can be in another script, so it is kept apart from the words around it. */
    fun lastPosition(position: Position): String {
        val at = "${shortDate(position.at.atZone(zone).toLocalDate())} ${time(position.at)}"
        return when {
            !position.approximate -> format(R.string.last_position, at)
            position.city == null -> format(R.string.last_place, at)
            else -> format(R.string.last_place_near, at, "\u2068${position.city}\u2069")
        }
    }

    fun listening(usage: Usage): String = duration(usage.sessionSeconds / 60)

    private fun minutes(from: Instant, to: Instant) =
        ((Duration.between(from, to).seconds + 59) / 60).coerceAtLeast(1)

    /** Arabic has its own word forms after "in", so there are two sets of them. */
    private fun duration(all: Long, minutes: Int = R.plurals.minutes, hours: Int = R.plurals.hours): String {
        fun count(id: Int, number: Long) = context.resources.getQuantityString(id, number.toInt(), "$number")
        val inHours = count(hours, all / 60)
        val inMinutes = count(minutes, all % 60)
        return when {
            all < 60 -> inMinutes
            all % 60 == 0L -> inHours
            else -> format(R.string.hours_minutes, inHours, inMinutes)
        }
    }

    /** "3.7 of 6 MB" */
    fun progress(bytes: Long, all: Long): String =
        format(R.string.progress, String.format(Locale.ENGLISH, "%.1f", bytes / 1e6), data(all))

    fun data(bytes: Long): String =
        if (bytes < 1_000_000_000) format(R.string.megabytes, "${bytes / 1_000_000}")
        else format(R.string.gigabytes, String.format(Locale.ENGLISH, "%.1f", bytes / 1e9).removeSuffix(".0"))

    companion object {
        fun of(context: Context, language: AppLanguage, zone: ZoneId): RadioTexts {
            val car = Resources.getSystem().configuration.locales[0].language
            val arabic = language == AppLanguage.ARABIC || (language == AppLanguage.SAME_AS_CAR && car == "ar")
            val config = Configuration(context.resources.configuration)
            config.setLocale(Locale.forLanguageTag(if (arabic) "ar" else "en"))
            config.setLayoutDirection(config.locales[0])
            return RadioTexts(context.createConfigurationContext(config), arabic, zone)
        }
    }
}
