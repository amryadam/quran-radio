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

    private val size = TextSize(context.resources.displayMetrics)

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

    /** One cell is too small for words beside the button, and half a word helps nobody. Then it is only the button. */
    internal fun compact(model: WidgetModel, widthDp: Int, heightDp: Int): RemoteViews = views(COMPACT, model.look).apply {
        val small = widthDp in 1..<WORDS_FROM_WIDTH_DP || heightDp in 1..<WORDS_FROM_DP
        val room = Room(widthDp, 112f, heightDp, 8)
        show(R.id.widget_words, !small)
        setLine(R.id.widget_live, model.live)
        setLine(R.id.widget_state, model.shortState)
        room.take(model.live ?: model.shortState, 24f, medium = true, lines = 2)
        setLine(R.id.widget_name, room.take(model.name, 20f))
        setButton(model.takeUnless { small })
        if (small) setViewPadding(R.id.widget_root, 0, 0, 0, 0)
        show(R.id.widget_only_play, small && model.offersPlay)
        show(R.id.widget_only_stop, small && !model.offersPlay)
        val word = if (model.offersPlay) R.id.widget_only_play_text else R.id.widget_only_stop_text
        setTextViewText(word, model.button)
        setTextSize(word, if (heightDp in 1..<LINE_FROM_DP) 20f else 24f)
        // One cell may be too low for a large button, so the whole widget is the button.
        setOnClickPendingIntent(R.id.widget_root, buttonIntent(model))
    }

    /** The state comes first, then the programme, its time and the next one, as far as the height goes. */
    internal fun wide(model: WidgetModel, heightDp: Int, widthDp: Int = 0): RemoteViews = views(WIDE, model.look).apply {
        val low = heightDp in 1..<LARGE_FROM_DP
        val narrow = widthDp in 1..<LARGE_FROM_WIDTH_DP
        val side = if (narrow) 12 else 32
        val large = if (low) 24f else 32f
        val room = Room(widthDp, 44 + maxOf(76f, 2 * side + size.width(model.button, 24f, medium = true)), heightDp, 16)
        val state = if (low || narrow) model.shortState else model.state
        setLine(R.id.widget_live, model.live)
        setLine(R.id.widget_state, state)
        room.take(model.live ?: state, 24f, lines = 2)

        val name = model.name.takeIf { model.offersPlay }
        val largeName = room.take(name, large, medium = true)
        setLine(R.id.widget_name, largeName ?: room.take(name, 20f, medium = true))
        setTextSize(R.id.widget_name, if (largeName != null) large else 20f)

        // The station's titles can be longer than any widget, so only they may lose words.
        setLine(R.id.widget_programme, room.take(model.programme, large, medium = true, mayBeCut = true))
        setTextSize(R.id.widget_programme, large)
        val time = model.programmeTime.takeUnless { heightDp in 1..<TIME_FROM_DP }
        val largeTime = time?.let { room.take("${model.programmeLabel}  $it", 24f) ?: room.take(it, 24f) }
        setLine(R.id.widget_programme_time, largeTime ?: time?.let { room.take(model.programmeShortTime, 20f) })
        setTextSize(R.id.widget_programme_time, if (largeTime != null) 24f else 20f)
        val next = model.next.takeUnless { heightDp in 1..<NEXT_FROM_DP }
        setLine(R.id.widget_next, room.take(next, 24f, mayBeCut = true))

        setButton(model)
        listOf(R.id.widget_play, R.id.widget_stop).forEach { setViewPadding(it, dp(side), 0, dp(side), 0) }
        setOnClickPendingIntent(if (model.offersPlay) R.id.widget_play else R.id.widget_stop, buttonIntent(model))
        setOnClickPendingIntent(R.id.widget_root, openApp())
    }

    /** The home screen counts the seconds itself, and only while the widget can be seen. */
    internal fun prayers(model: PrayerModel, widthDp: Int, heightDp: Int): RemoteViews =
        views(PRAYER, model.look).apply {
            val low = widthDp in 1..<LARGE_FROM_WIDTH_DP || heightDp in 1..<FIVE_FROM_DP
            val titleSize = if (!low) 32f else if (model.note != null) 20f else 24f
            setLine(R.id.widget_prayer, model.title)
            setTextSize(R.id.widget_prayer, titleSize)
            setLine(R.id.widget_note, model.note)
            setTextSize(R.id.widget_note, if (low) 20f else 24f)
            setCountdown(model)
            show(R.id.widget_five, model.names.isNotEmpty() && !low) // smaller letters cannot be read in a car
            setHijri(model, low, widthDp, heightDp, titleSize)
            CHIPS.forEachIndexed { index, (chip, name, time) ->
                setInt(chip, "setBackgroundResource", if (index == model.marked) R.drawable.widget_chip else 0)
                setTextViewText(name, model.names.getOrNull(index).orEmpty())
                setTextViewText(time, model.times.getOrNull(index).orEmpty())
            }
            setOnClickPendingIntent(R.id.widget_root, openApp())
        }

    /** Beside the prayer, or on a line of its own. Without room for either the year goes first, and then the date. */
    private fun RemoteViews.setHijri(model: PrayerModel, low: Boolean, widthDp: Int, heightDp: Int, titleSize: Float) {
        val withoutYear = model.hijri?.substringBeforeLast(' ')
        val beside = Room(widthDp, 36 + size.width(model.title, titleSize, medium = true), 0, 0)
        val below = Room(widthDp, 24f, heightDp, 6)
        below.take(model.title, titleSize, medium = true)
        below.take(model.note, if (low) 20f else 24f, lines = 2)
        if (model.nextAt != null) below.take(model.countdownFormat, 24f)
        if (model.names.isNotEmpty() && !low) {
            below.leave(10f + size.height(model.names.first(), 20f) + size.height(model.times.first(), 24f))
        }
        val large = if (low) null else beside.take(model.hijri, 24f)
        val own = if (large != null || (low && model.note != null)) null else below.take(model.hijri.takeUnless { low } ?: withoutYear, 20f)
        setLine(R.id.widget_hijri, large ?: if (low || own != null) null else beside.take(withoutYear, 24f))
        setLine(R.id.widget_hijri_below, own)
    }

    /** What is left of a widget while it is filled line by line. A size of 0 is one that the home screen did not say. */
    private inner class Room(widthDp: Int, besideDp: Float, heightDp: Int, aroundDp: Int) {
        private val width = if (widthDp == 0) Float.MAX_VALUE else widthDp - besideDp
        private var height = if (heightDp == 0) Float.MAX_VALUE else (heightDp - aroundDp).toFloat()

        /** The text if it fits. Then its room is gone. */
        fun take(text: String?, sp: Float, medium: Boolean = false, lines: Int = 1, mayBeCut: Boolean = false): String? {
            if (text == null) return null
            if (mayBeCut) return take(size.shorten(text, sp, medium, width), sp, medium)
            if (lines == 1 && size.width(text, sp, medium) > width) return null
            val needs = size.height(text, sp, medium, if (lines == 1) Float.MAX_VALUE else width)
            if (needs > height) return null
            leave(needs)
            return text
        }

        fun leave(dp: Float) {
            height -= dp
        }
    }

    private fun RemoteViews.setCountdown(model: PrayerModel) {
        val left = model.nextAt?.let { Duration.between(clocks.now(), it).toMillis() }
        setViewVisibility(R.id.widget_countdown, if (left == null) View.GONE else View.VISIBLE)
        setChronometerCountDown(R.id.widget_countdown, true)
        setChronometer(
            R.id.widget_countdown, clocks.elapsedMs() + (left ?: 0), model.countdownFormat, left != null,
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

    private fun RemoteViews.setTextSize(id: Int, sp: Float) = setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp)

    /** Two buttons with their own colours, of which one is shown, or none. */
    private fun RemoteViews.setButton(model: WidgetModel?) {
        show(R.id.widget_play, model?.offersPlay == true)
        show(R.id.widget_stop, model?.offersPlay == false)
        if (model != null) setTextViewText(if (model.offersPlay) R.id.widget_play_text else R.id.widget_stop_text, model.button)
    }

    private fun buttonIntent(model: WidgetModel): PendingIntent =
        if (model.offersPlay) RadioService.playIntent(context) else RadioService.stopIntent(context)

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 3, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val WORDS_FROM_WIDTH_DP = 250
        const val WORDS_FROM_DP = 90
        const val LINE_FROM_DP = 42
        const val TIME_FROM_DP = 130
        const val LARGE_FROM_DP = 170
        const val NEXT_FROM_DP = 195
        const val LARGE_FROM_WIDTH_DP = 400
        const val FIVE_FROM_DP = 176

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
