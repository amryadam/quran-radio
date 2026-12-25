// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
import android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
import android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
import android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import app.quranradio.Clocks
import app.quranradio.R
import app.quranradio.radio.RadioService
import app.quranradio.ui.MainActivity
import java.time.Duration
import java.time.Instant

/**
 * Draws the widgets. Play and Stop are two different actions, so an old widget never does the opposite.
 * No colour is set here: the layouts name them, and the home screen looks them up for day or night.
 */
class WidgetPublisher(
    private val context: Context,
    private val clocks: Clocks,
    private val alarm: PrayerAlarm,
    private val radio: () -> WidgetModel,
    private val prayers: () -> PrayerModel,
) {
    private val manager = AppWidgetManager.getInstance(context)

    private val size = TextSize(context.resources)

    private var drawnRadio: WidgetModel? = null
    private var drawnPrayers: PrayerModel? = null

    fun redrawIfChanged() {
        if (radio() != drawnRadio) redrawRadio()
        if (ids(PrayerWidget::class.java).isNotEmpty() && prayers() != drawnPrayers) redrawPrayers()
    }

    fun redraw() {
        redrawRadio()
        redrawPrayers()
    }

    private fun redrawRadio() {
        val compact = ids(CompactWidget::class.java)
        val wide = ids(WideWidget::class.java)
        if (compact.isEmpty() && wide.isEmpty()) return
        val model = radio().also { drawnRadio = it }
        compact.forEach { id ->
            val (width, height) = sizeOf(id)
            manager.updateAppWidget(id, framed(compact(model, width, height)))
        }
        wide.forEach { id ->
            val (width, height) = sizeOf(id)
            manager.updateAppWidget(id, framed(wide(model, height, width)))
        }
    }

    /** The prayer widget must be right while the radio is stopped, so an alarm redraws it at its next change. */
    private fun redrawPrayers() {
        val ids = ids(PrayerWidget::class.java)
        val model = if (ids.isEmpty()) null else prayers()
        drawnPrayers = model
        alarm.plan(model?.changesAt)
        if (model == null) return
        ids.forEach { id ->
            val (width, height) = sizeOf(id)
            manager.updateAppWidget(id, framed(prayers(model, width, height)))
        }
    }

    /** The home screen keeps the colours of a layout that it knows. A new child makes it look them up again. */
    private fun framed(widget: RemoteViews) = RemoteViews(context.packageName, R.layout.widget_frame).apply {
        removeAllViews(R.id.widget_frame)
        addView(R.id.widget_frame, widget)
    }

    private fun ids(provider: Class<*>) = manager.getAppWidgetIds(ComponentName(context, provider))

    /**
     * Width and height in dp, each 0 when the home screen does not say it.
     * It gives the widest and lowest size for landscape, and the narrowest and highest for portrait.
     */
    private fun sizeOf(id: Int): Pair<Int, Int> {
        val options = manager.getAppWidgetOptions(id)
        fun either(option: String, other: String) = options.getInt(option).takeIf { it > 0 } ?: options.getInt(other)
        return if (context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            either(OPTION_APPWIDGET_MAX_WIDTH, OPTION_APPWIDGET_MIN_WIDTH) to
                either(OPTION_APPWIDGET_MIN_HEIGHT, OPTION_APPWIDGET_MAX_HEIGHT)
        } else {
            either(OPTION_APPWIDGET_MIN_WIDTH, OPTION_APPWIDGET_MAX_WIDTH) to
                either(OPTION_APPWIDGET_MAX_HEIGHT, OPTION_APPWIDGET_MIN_HEIGHT)
        }
    }

    /** The limits are for the normal text size, and larger letters need more. */
    private fun below(dp: Int, limit: Int) = dp > 0 && dp < limit * fontScale

    private val fontScale get() = context.resources.configuration.fontScale

    /** As large as 20 sp are at the normal text size. A line that must be there gets it when nothing larger fits. */
    private val smallest get() = 20f / fontScale

    /** One cell is too small for words beside the button, and half a word helps nobody. Then it is only the button. */
    internal fun compact(model: WidgetModel, widthDp: Int, heightDp: Int): RemoteViews = views(COMPACT, model.look).apply {
        val room = Room(widthDp, 112f, heightDp, 8)
        val words = model.live ?: model.shortState
        val state = room.first(words at 24f, words at 20f, words at smallest, medium = true, lines = 2)
        val small = state == null || widthDp in 1..<WORDS_FROM_WIDTH_DP || heightDp in 1..<WORDS_FROM_DP
        show(R.id.widget_words, !small)
        setLine(R.id.widget_live, state.takeIf { model.live != null })
        setLine(R.id.widget_state, state.takeIf { model.live == null })
        setLine(R.id.widget_name, room.take(model.name, 20f))
        val button = if (small) Room(widthDp, 43f, heightDp, 0) else Room(80, 0f, heightDp, 43)
        val word = button.word(model)
        setButton(model.takeUnless { small }, word)
        if (small) setViewPadding(R.id.widget_root, 0, 0, 0, 0)
        show(R.id.widget_only_play, small && model.offersPlay)
        show(R.id.widget_only_stop, small && !model.offersPlay)
        setLine(if (model.offersPlay) R.id.widget_only_play_text else R.id.widget_only_stop_text, word)
        // One cell may be too low for a large button, so the whole widget is the button.
        setOnClickPendingIntent(R.id.widget_root, buttonIntent(model))
    }

    /** The state comes first, then the programme, its time and the next one, as far as the height goes. */
    internal fun wide(model: WidgetModel, heightDp: Int, widthDp: Int = 0): RemoteViews = views(WIDE, model.look).apply {
        val low = below(heightDp, LARGE_FROM_DP)
        val narrow = below(widthDp, LARGE_FROM_WIDTH_DP)
        val side = if (narrow) 12 else 32
        val large = if (low) 24f else 32f
        val word = Room(0, 0f, heightDp, 51).word(model)
        val room = Room(widthDp, 44 + maxOf(76f, 2 * side + size.width(word.text, word.sp, medium = true)), heightDp, 16)
        setLine(R.id.widget_live, room.take(model.live, 24f, medium = true))
        val state = model.state.takeUnless { low || narrow }
        val short = model.shortState
        setLine(R.id.widget_state, room.first(state at 24f, short at 24f, short at 20f, short at smallest, lines = 2))

        val name = model.name.takeIf { model.offersPlay }
        setLine(R.id.widget_name, room.first(name at large, name at 20f, medium = true))

        // The station's titles can be longer than any widget, so only they may lose words.
        setLine(R.id.widget_programme, room.take(model.programme, large, medium = true, mayBeCut = true))
        setTextSize(R.id.widget_programme, large)
        val time = model.programmeTime.takeUnless { below(heightDp, TIME_FROM_DP) }
        val labelled = time?.let { "${model.programmeLabel}  $it" }
        val shortTime = model.programmeShortTime.takeIf { time != null }
        setLine(R.id.widget_programme_time, room.first(labelled at 24f, time at 24f, shortTime at 20f))
        val next = model.next.takeUnless { below(heightDp, NEXT_FROM_DP) }
        setLine(R.id.widget_next, room.take(next, 24f, mayBeCut = true))

        setButton(model, word)
        listOf(R.id.widget_play, R.id.widget_stop).forEach { setViewPadding(it, dp(side), 0, dp(side), 0) }
        setOnClickPendingIntent(if (model.offersPlay) R.id.widget_play else R.id.widget_stop, buttonIntent(model))
        setOnClickPendingIntent(R.id.widget_root, openApp())
    }

    /**
     * The next prayer or its iqama comes first, then the five times if all of them fit, and then the date.
     * The home screen counts the seconds itself, and only while the widget can be seen.
     */
    internal fun prayers(model: PrayerModel, widthDp: Int, heightDp: Int): RemoteViews =
        views(PRAYER, model.look).apply {
            /** What is left under these lines, or null when they do not fit. */
            fun under(title: Float, note: Float, fiveDp: Float = 0f) = Room(widthDp, 24f, heightDp, 6).takeIf {
                it.has(model.title, title, medium = true) && it.has(model.note, note, lines = 2) &&
                    it.has(model.countdownFormat.takeIf { model.countdownTo != null }, 24f) && it.leave(fiveDp)
            }

            val fiveDp = heightOfFive(model, widthDp)
            val titleOverFive = fiveDp?.let { dp -> listOf(32f, 24f).firstOrNull { under(it, 24f, dp) != null } }
            val low = titleOverFive == null &&
                (model.names.isNotEmpty() || below(widthDp, LARGE_FROM_WIDTH_DP) || below(heightDp, NOTE_FROM_DP))
            val titles = when {
                titleOverFive != null -> listOf(titleOverFive)
                !low -> listOf(32f, 24f, 20f)
                model.note == null -> listOf(24f, 20f)
                else -> listOf(20f)
            }
            fun note(title: Float) = minOf(title, if (low) 20f else 24f)
            val title = titles.firstOrNull { under(it, note(it)) != null } ?: smallest
            val room = under(title, note(title), fiveDp.takeIf { titleOverFive != null } ?: 0f)

            setLine(R.id.widget_prayer, Line(model.title, title))
            setLine(R.id.widget_note, model.note.takeIf { room != null } at note(title))
            setCountdown(model.countdownTo.takeIf { room != null }, model.countdownFormat)
            show(R.id.widget_five, titleOverFive != null) // smaller letters cannot be read in a car
            setHijri(model, low, widthDp, title, room)
            CHIPS.forEachIndexed { index, (chip, name, time) ->
                setInt(chip, "setBackgroundResource", if (index == model.marked) R.drawable.widget_chip else 0)
                setTextViewText(name, model.names.getOrNull(index).orEmpty())
                setTextViewText(time, model.times.getOrNull(index).orEmpty())
            }
            setOnClickPendingIntent(R.id.widget_root, openApp())
        }

    /** Null without the times, or when a name or a time is wider than its fifth of the widget. */
    private fun heightOfFive(model: PrayerModel, widthDp: Int): Float? {
        if (model.names.isEmpty()) return null
        val fifth = if (widthDp == 0) Float.MAX_VALUE else (widthDp - 24) / 5f
        val names = model.names.map { size.height(it, 20f, widthDp = fifth) ?: return null }
        val times = model.times.map { size.height(it, 24f, widthDp = fifth) ?: return null }
        return 10 + names.max() + times.max()
    }

    /** Beside the prayer, or on a line of its own. Without room for either the year goes first, and then the date. */
    private fun RemoteViews.setHijri(model: PrayerModel, low: Boolean, widthDp: Int, title: Float, under: Room?) {
        val withoutYear = model.hijri?.substringBeforeLast(' ')
        val beside = Room(widthDp, 36 + size.width(model.title, title, medium = true), 0, 0)
        val large = if (low) null else beside.take(model.hijri, 24f)
        val own = if (large != null || (low && model.note != null)) null else under?.take(if (low) withoutYear else model.hijri, 20f)
        setLine(R.id.widget_hijri, large ?: if (low || own != null) null else beside.take(withoutYear, 24f))
        setLine(R.id.widget_hijri_below, own)
    }

    private class Line(val text: String, val sp: Float)

    private infix fun String?.at(sp: Float) = this?.let { Line(it, sp) }

    /** What is left of a widget while it is filled line by line. A size of 0 is one that the home screen did not say. */
    private inner class Room(widthDp: Int, besideDp: Float, heightDp: Int, aroundDp: Int) {
        private val width = if (widthDp == 0) Float.MAX_VALUE else widthDp - besideDp
        private var height = if (heightDp == 0) Float.MAX_VALUE else (heightDp - aroundDp).toFloat()

        /** The text if it fits. Then its room is gone. */
        fun take(text: String?, sp: Float, medium: Boolean = false, lines: Int = 1, mayBeCut: Boolean = false): String? {
            if (text == null) return null
            if (mayBeCut) return take(size.shorten(text, sp, medium, width), sp, medium)
            val needs = size.height(text, sp, medium, width, lines) ?: return null
            return text.takeIf { leave(needs) }
        }

        /** Also true when there is no such text. */
        fun has(text: String?, sp: Float, medium: Boolean = false, lines: Int = 1) =
            text == null || take(text, sp, medium, lines) != null

        /** The first of these that fits. */
        fun first(vararg choices: Line?, medium: Boolean = false, lines: Int = 1): Line? =
            choices.firstOrNull { it != null && take(it.text, it.sp, medium, lines) != null }

        /** The button is always named. */
        fun word(model: WidgetModel): Line =
            first(model.button at 24f, model.button at 20f, medium = true) ?: Line(model.button, smallest)

        /** False, and nothing is gone, when there is less room. */
        fun leave(dp: Float): Boolean {
            if (dp > height) return false
            height -= dp
            return true
        }
    }

    private fun RemoteViews.setCountdown(to: Instant?, format: String) {
        val left = to?.let { Duration.between(clocks.now(), it).toMillis() }
        setViewVisibility(R.id.widget_countdown, if (left == null) View.GONE else View.VISIBLE)
        setChronometerCountDown(R.id.widget_countdown, true)
        setChronometer(
            R.id.widget_countdown, clocks.elapsedMs() + (left ?: 0), format, left != null,
        )
    }

    private fun views(layouts: List<Int>, look: WidgetLook) =
        RemoteViews(context.packageName, layouts[look.appearance.ordinal * 2 + if (look.rightToLeft) 1 else 0])

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    private fun RemoteViews.show(id: Int, shown: Boolean) =
        setViewVisibility(id, if (shown) View.VISIBLE else View.GONE)

    private fun RemoteViews.setLine(id: Int, text: String?) {
        setTextViewText(id, text.orEmpty())
        show(id, text != null)
    }

    private fun RemoteViews.setLine(id: Int, line: Line?) {
        setLine(id, line?.text)
        if (line != null) setTextSize(id, line.sp)
    }

    private fun RemoteViews.setTextSize(id: Int, sp: Float) = setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp)

    /** Two buttons with their own colours, of which one is shown, or none. */
    private fun RemoteViews.setButton(model: WidgetModel?, word: Line) {
        show(R.id.widget_play, model?.offersPlay == true)
        show(R.id.widget_stop, model?.offersPlay == false)
        if (model != null) setLine(if (model.offersPlay) R.id.widget_play_text else R.id.widget_stop_text, word)
    }

    private fun buttonIntent(model: WidgetModel): PendingIntent =
        if (model.offersPlay) RadioService.playIntent(context) else RadioService.stopIntent(context)

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 3, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val WORDS_FROM_WIDTH_DP = 250
        const val WORDS_FROM_DP = 90
        const val TIME_FROM_DP = 130
        const val LARGE_FROM_DP = 170
        const val NEXT_FROM_DP = 195
        const val LARGE_FROM_WIDTH_DP = 400
        const val NOTE_FROM_DP = 176

        // In the order of Appearance, each left to right and then right to left.
        private val COMPACT = listOf(
            R.layout.widget_compact_ltr, R.layout.widget_compact_rtl,
            R.layout.widget_compact_ltr_light, R.layout.widget_compact_rtl_light,
            R.layout.widget_compact_ltr_dark, R.layout.widget_compact_rtl_dark,
        )
        private val WIDE = listOf(
            R.layout.widget_wide_ltr, R.layout.widget_wide_rtl,
            R.layout.widget_wide_ltr_light, R.layout.widget_wide_rtl_light,
            R.layout.widget_wide_ltr_dark, R.layout.widget_wide_rtl_dark,
        )
        private val PRAYER = listOf(
            R.layout.widget_prayer_ltr, R.layout.widget_prayer_rtl,
            R.layout.widget_prayer_ltr_light, R.layout.widget_prayer_rtl_light,
            R.layout.widget_prayer_ltr_dark, R.layout.widget_prayer_rtl_dark,
        )

        private val CHIPS = listOf(
            Triple(R.id.widget_chip_1, R.id.widget_name_1, R.id.widget_time_1),
            Triple(R.id.widget_chip_2, R.id.widget_name_2, R.id.widget_time_2),
            Triple(R.id.widget_chip_3, R.id.widget_name_3, R.id.widget_time_3),
            Triple(R.id.widget_chip_4, R.id.widget_name_4, R.id.widget_time_4),
            Triple(R.id.widget_chip_5, R.id.widget_name_5, R.id.widget_time_5),
        )
    }
}
