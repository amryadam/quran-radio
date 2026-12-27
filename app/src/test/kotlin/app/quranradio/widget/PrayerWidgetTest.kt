// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.view.View
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.TextView
import app.quranradio.FakeClocks
import app.quranradio.R
import app.quranradio.details.DetailsReader
import app.quranradio.details.FakeSchedule
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.Appearance
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import app.quranradio.ui.MainActivity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings

@GraphicsMode(GraphicsMode.Mode.NATIVE) // real font sizes
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PrayerWidgetTest {
    private val context = testContext()
    private val manager = AppWidgetManager.getInstance(context)
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val clocks = FakeClocks(elapsed = 5_000_000)
    private var position: Position? = Position(21.42, 39.83, Instant.EPOCH)
    private val reader = DetailsReader(
        clocks.clocks, FakeSchedule(), { position }, { PrayerMethod.AUTOMATIC }, LocalDate.parse("2026-12-24"),
    )

    @Before fun prepare() {
        ShadowSettings.set24HourTimeFormat(true)
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
    }

    private fun model(language: AppLanguage = AppLanguage.ENGLISH) =
        prayerModel(reader.read(), RadioTexts.of(context, language, clocks.clocks.zone()), Appearance.SAME_AS_CAR)

    private val publisher = WidgetPublisher(
        context, clocks.clocks, PrayerAlarm(context), { error("no radio widget is placed") }, { model() },
    )

    private fun draw(model: PrayerModel = model(), width: Int = 0, height: Int = 0): View =
        publisher.prayers(model, width, height).apply(context, FrameLayout(context))

    private fun View.line(id: Int): String? =
        findViewById<TextView>(id).takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    private fun View.countdown() = findViewById<Chronometer>(R.id.widget_countdown)

    @Test fun itShowsTheNextPrayerTheFiveTimesAndTheHijriDate() {
        val next = reader.read().nextPrayer!!
        val view = draw()
        assertTrue(view.line(R.id.widget_prayer)!!.startsWith("Asr  "))
        assertEquals("15 Rajab 1448", view.line(R.id.widget_hijri))
        assertEquals("Fajr", view.line(R.id.widget_name_1))
        assertEquals("Isha", view.line(R.id.widget_name_5))
        assertEquals(view.line(R.id.widget_prayer)!!.substringAfter("  "), view.line(R.id.widget_time_3))
        assertNull(view.line(R.id.widget_note))
        assertEquals(2, model().marked)
        val left = next.at.toEpochMilli() - Instant.parse(clocks.now).toEpochMilli()
        assertTrue(view.countdown().isCountDown)
        assertEquals(clocks.elapsed + left, view.countdown().base)
        assertEquals("%1\$s left", view.countdown().format)
    }

    @Test fun afterTheAdhanItCountsToTheIqama() {
        val asr = reader.read().prayers!!.asr
        clocks.now = asr.toString()
        val view = draw()
        val time = RadioTexts.of(context, AppLanguage.ENGLISH, clocks.clocks.zone()).time(asr.plusSeconds(20 * 60))
        assertEquals("Asr iqama  $time", view.line(R.id.widget_prayer))
        assertEquals(clocks.elapsed + 20 * 60_000, view.countdown().base)
        assertEquals("still Asr", 2, model().marked)
        place()
        publisher.redraw()
        assertEquals(asr.plusSeconds(20 * 60), plannedAt())
    }

    @Test fun afterIshaNoneOfTheFiveIsMarkedBecauseTheNextOneIsTomorrows() {
        clocks.now = reader.read().prayers!!.isha.plusSeconds(20 * 60).toString()
        assertTrue(model().title.startsWith("Fajr  "))
        assertEquals(-1, model().marked)
    }

    @Test fun withoutAPositionItAsksToOpenTheApp() {
        position = null
        val view = draw()
        assertEquals("Prayer times", view.line(R.id.widget_prayer))
        assertEquals("Open the app to show prayer times", view.line(R.id.widget_note))
        assertEquals(View.GONE, view.findViewById<View>(R.id.widget_five).visibility)
        assertEquals(View.GONE, view.countdown().visibility)
        view.findViewById<View>(R.id.widget_root).performClick()
        val opened = shadowOf(context as Application).nextStartedActivity
        assertEquals(MainActivity::class.java.name, opened.component!!.className)
    }

    @Test fun aClockThatIsNotSetShowsNoTimesAndNoDate() {
        clocks.now = "2020-01-01T00:00:00Z"
        val view = draw()
        assertEquals("Prayer times", view.line(R.id.widget_prayer))
        assertNull(view.line(R.id.widget_note))
        assertNull(view.line(R.id.widget_hijri))
    }

    /** Five times in the smallest size would need letters that nobody can read while driving. */
    @Test fun theSmallestSizeKeepsTheNextPrayerAndLeavesTheFiveTimesOut() {
        val view = draw(model(), 250, 110)
        assertEquals(View.GONE, view.findViewById<View>(R.id.widget_five).visibility)
        assertEquals("15 Rajab", view.line(R.id.widget_hijri_below))
        assertEquals(View.VISIBLE, view.countdown().visibility)
        assertEquals(View.VISIBLE, draw(model(), 440, 193).findViewById<View>(R.id.widget_five).visibility)
    }

    /** The title gives way to the five times, but not below 24 sp. */
    @Test fun largerLettersMakeTheTitleSmallerAndThenTheFiveTimesGo() {
        fun drawn(scale: Float, width: Int, height: Int): Pair<Float, Boolean> {
            RuntimeEnvironment.setFontScale(scale)
            val view = draw(model(AppLanguage.ARABIC), width, height)
            val letters = view.findViewById<TextView>(R.id.widget_prayer).textSize / context.resources.displayMetrics.density / scale
            return letters.roundToInt().toFloat() to (view.findViewById<View>(R.id.widget_five).visibility == View.VISIBLE)
        }
        assertEquals(32f to true, drawn(1f, 440, 193))
        assertEquals(24f to true, drawn(1.15f, 440, 193))
        assertEquals(24f to false, drawn(1.3f, 440, 193))
        assertEquals(20f to false, drawn(1.3f, 250, 110))
        assertEquals(32f to true, drawn(1.3f, 600, 260))
    }

    @Test fun withLittleRoomTheYearGoesFirstAndThenTheDate() {
        fun dates(hijri: String, height: Int) = draw(model(AppLanguage.ARABIC).copy(title = "المغرب  5:45 م", hijri = hijri), 400, height)
            .let { it.line(R.id.widget_hijri) to it.line(R.id.widget_hijri_below) }
        assertEquals("15 رجب 1448" to null, dates("15 رجب 1448", 193))
        assertEquals("15 جمادى الآخرة" to null, dates("15 جمادى الآخرة 1448", 193))
        assertEquals(null to "15 جمادى الآخرة 1448", dates("15 جمادى الآخرة 1448", 220))
        assertEquals(null to null, dates("15 of a month with a very long name 1448", 193))
    }

    @Test fun arabicUsesTheRightToLeftLayout() {
        val view = draw(model(AppLanguage.ARABIC))
        view.measure(0, 0)
        assertEquals(View.LAYOUT_DIRECTION_RTL, view.findViewById<View>(R.id.widget_root).layoutDirection)
        assertTrue(view.line(R.id.widget_prayer)!!.startsWith("العصر"))
    }

    private fun place() = shadowOf(manager).createWidget(PrayerWidget::class.java, R.layout.widget_prayer_ltr)

    private fun receiverState() =
        context.packageManager.getComponentEnabledSetting(ComponentName(context, PrayerReceiver::class.java))

    private fun plannedAt(): Instant? = alarms.scheduledAlarms.map {
        assertEquals("it must not wake the car", AlarmManager.RTC, it.type)
        Instant.ofEpochMilli(it.triggerAtMs)
    }.also { assertTrue("$it", it.size <= 1) }.singleOrNull()

    @Test fun theAlarmIsAtTheNextPrayerOrAtMidnight() {
        place()
        publisher.redraw()
        val day = reader.read().prayers!!
        assertEquals(day.asr, plannedAt())
        clocks.now = day.isha.plusSeconds(20 * 60).toString()
        publisher.redraw()
        assertEquals("midnight in Riyadh", Instant.parse("2026-12-24T21:00:00Z"), plannedAt())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, receiverState())
    }

    @Test fun theAlarmIsNeverInThePast() {
        clocks.zone = "America/Los_Angeles"
        clocks.now = "2026-12-25T04:00:00Z" // every prayer of the car's day is over in Makkah
        place()
        publisher.redraw()
        assertEquals("midnight in Los Angeles", Instant.parse("2026-12-25T08:00:00Z"), plannedAt())
        assertEquals("Dhuhr, on the 25th in Makkah", 1, model().marked)
    }

    @Test fun withoutSuchAWidgetThereIsNoAlarmAndNobodyListens() {
        PrayerAlarm(context).plan(Instant.parse("2026-12-24T12:00:00Z"))
        assertEquals(1, alarms.scheduledAlarms.size)
        publisher.redraw() // none is placed any more
        assertNull(plannedAt())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, receiverState())
    }

    /** The real app, stopped: placing the widget draws it and sets the alarm, and the alarm sets the next one. */
    @Test fun itLivesWhileTheRadioIsStopped() {
        val id = place()
        onMain { context.graph.redrawWidgets().join() }
        assertEquals("Prayer times", shadowOf(manager).getViewFor(id).line(R.id.widget_prayer))
        val zone = ZoneId.systemDefault()
        val midnight = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant()
        assertEquals(midnight, plannedAt())
        PrayerAlarm(context).plan(null)
        PrayerReceiver().onReceive(context, Intent())
        onMain { context.graph.redrawWidgets().join() }
        assertEquals(midnight, plannedAt())
        assertFalse(context.graph.controller.state.value.wanted)
    }
}
