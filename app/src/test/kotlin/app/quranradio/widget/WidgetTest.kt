// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
import android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
import android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
import android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH
import android.content.Intent
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.core.os.bundleOf
import app.quranradio.FakeClocks
import app.quranradio.R
import app.quranradio.details.DetailsReader
import app.quranradio.details.FakeSchedule
import app.quranradio.eventually
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.radio.Focus
import app.quranradio.radio.Gate
import app.quranradio.radio.PlayerPhase
import app.quranradio.radio.RadioService
import app.quranradio.radio.RadioState
import app.quranradio.radio.StopReceiver
import app.quranradio.radio.StreamSource
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.Appearance
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import app.quranradio.ui.MainActivity
import java.time.Instant
import java.time.LocalDate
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
class WidgetTest {
    private val context = testContext()
    private val app = shadowOf(context as Application)
    private val clocks = FakeClocks()
    private val details = DetailsReader(
        clocks.clocks, FakeSchedule(), { Position(21.42, 39.83, Instant.EPOCH) }, { PrayerMethod.AUTOMATIC },
        LocalDate.parse("2026-12-24"),
    )
    private val playing = RadioState(
        wanted = true, online = true, focus = Focus.HELD, player = PlayerPhase.PLAYING, source = StreamSource.RELAY,
    )
    private val yielded = playing.copy(focus = Focus.NONE, gate = Gate.CARPLAY_MUSIC, player = PlayerPhase.IDLE)

    @Before fun prepare() {
        ShadowSettings.set24HourTimeFormat(true)
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
    }

    private fun model(
        state: RadioState,
        language: AppLanguage = AppLanguage.ENGLISH,
        appearance: Appearance = Appearance.SAME_AS_CAR,
    ) = widgetModel(state, details.read(), RadioTexts.of(context, language, clocks.clocks.zone()), appearance)

    private fun publisher(model: WidgetModel) = WidgetPublisher(context, clocks.clocks, PrayerAlarm(context), { model }) { error("no prayer widget") }

    private fun wide(state: RadioState, heightDp: Int = 0, language: AppLanguage = AppLanguage.ENGLISH): View {
        val model = model(state, language)
        return publisher(model).wide(model, heightDp).apply(context, FrameLayout(context))
    }

    private fun compact(state: RadioState, widthDp: Int = 0, heightDp: Int = 0, language: AppLanguage = AppLanguage.ENGLISH): View {
        val model = model(state, language)
        return publisher(model).compact(model, widthDp, heightDp).apply(context, FrameLayout(context))
    }

    /** The text of a line, or null when the line is left out. */
    private fun View.line(id: Int): String? =
        findViewById<TextView>(id).takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    /** The word on the one button that is shown. */
    private fun View.button(): String = listOf(
        R.id.widget_play to R.id.widget_play_text, R.id.widget_stop to R.id.widget_stop_text,
    ).single { (button, _) -> findViewById<View>(button).visibility == View.VISIBLE }.let { (_, text) -> line(text)!! }

    private fun View.click(id: Int): Intent? {
        findViewById<View>(id).performClick()
        return app.nextStartedService ?: app.nextStartedActivity ?: app.broadcastIntents.lastOrNull()
    }

    @Test fun wideWhilePlaying() {
        val view = wide(playing)
        assertNull(view.line(R.id.widget_name))
        assertEquals("Live", view.line(R.id.widget_live))
        assertNull(view.line(R.id.widget_state))
        assertEquals("Scheduled  \u206612:30 – 13:10\u2069", view.line(R.id.widget_programme_time))
        assertEquals("أ", view.line(R.id.widget_programme))
        assertEquals("13:30  \u2067ب\u2069", view.line(R.id.widget_next))
        assertEquals("Stop", view.button())
    }

    @Test fun silentWidgetsShowOnlyNameStateAndPlay() {
        listOf(RadioState() to "Stopped", yielded to "Waiting for CarPlay music to end").forEach { (state, words) ->
            val view = wide(state)
            assertEquals("Quran Radio", view.line(R.id.widget_name))
            assertEquals(words, view.line(R.id.widget_state))
            assertEquals("Play", view.button())
            listOf(
                R.id.widget_live, R.id.widget_programme_time, R.id.widget_programme, R.id.widget_next,
            ).forEach { assertNull(view.line(it)) }
        }
    }

    @Test fun aLowWidgetDropsTheNextProgramme() {
        val low = wide(playing, 194)
        assertNull(low.line(R.id.widget_next))
        assertEquals("أ", low.line(R.id.widget_programme))
        assertEquals("Stop", low.button())
        assertEquals("13:30  \u2067ب\u2069", wide(playing, 195).line(R.id.widget_next))
        assertNull(wide(playing, WidgetPublisher.TIME_FROM_DP - 1).line(R.id.widget_programme_time))
    }

    /** A time without a title says nothing. */
    @Test fun theNextProgrammeLosesWordsOnlyInItsTitle() {
        val model = model(playing).copy(next = "1:30 PM  \u2067جولة طويلة في كتاب\u2069")
        val lines = (150..500 step 10).map { width ->
            publisher(model).wide(model, 250, width).apply(context, FrameLayout(context)).line(R.id.widget_next)
        }
        assertEquals(
            setOf(null) + listOf("جولة…", "جولة طويلة…", "جولة طويلة في…", "جولة طويلة في كتاب").map { "1:30 PM  \u2067$it\u2069" },
            lines.toSet(),
        )
    }

    /** The home screen gives the widest and lowest size for landscape, and the narrowest and highest for portrait. */
    @Test fun theSizeIsTheOneOfTheOrientation() {
        val title = "حديث المساء عن الكتب"
        val model = model(playing).copy(programme = title)
        val publisher = publisher(model)
        val manager = AppWidgetManager.getInstance(context)
        val id = shadowOf(manager).createWidget(WideWidget::class.java, R.layout.widget_wide_ltr)
        fun drawn(orientation: String, vararg sizes: Pair<String, Int>): Pair<String?, String?> {
            RuntimeEnvironment.setQualifiers("+$orientation")
            manager.updateAppWidgetOptions(id, bundleOf(*sizes))
            publisher.redraw()
            return shadowOf(manager).getViewFor(id).let { it.line(R.id.widget_programme) to it.line(R.id.widget_next) }
        }
        val low = arrayOf(OPTION_APPWIDGET_MIN_WIDTH to 250, OPTION_APPWIDGET_MIN_HEIGHT to 110)
        val high = arrayOf(OPTION_APPWIDGET_MAX_WIDTH to 600, OPTION_APPWIDGET_MAX_HEIGHT to 300)
        assertEquals("only 250 x 110 is said", "حديث المساء…" to null, drawn("port", *low))
        assertEquals("600 x 110", title to null, drawn("land", *low, *high))
        assertEquals("250 x 300", "حديث…" to model.next, drawn("port", *low, *high))
        val zero = arrayOf(OPTION_APPWIDGET_MAX_WIDTH to 0, OPTION_APPWIDGET_MAX_HEIGHT to 0)
        listOf("land", "port").forEach {
            assertEquals("250 x 110 and zeros", "حديث المساء…" to null, drawn(it, *low, *zero))
        }
    }

    /** The app decides what fits, so new letters or a turned screen need a new drawing. */
    @Test fun aNewTextSizeDensityOrOrientationRedrawsTheWidgets() {
        val manager = AppWidgetManager.getInstance(context)
        val id = shadowOf(manager).createWidget(WideWidget::class.java, R.layout.widget_wide_ltr)
        onMain { context.graph.redrawWidgets().join() }
        fun redrawnAfter(change: Configuration.() -> Unit): Boolean {
            manager.updateAppWidget(id, RemoteViews(context.packageName, R.layout.widget_compact_ltr))
            val new = Configuration(context.resources.configuration).apply(change)
            (context as Application).onConfigurationChanged(new)
            shadowOf(Looper.getMainLooper()).idle()
            return shadowOf(manager).getViewFor(id).findViewById<View>(R.id.widget_programme) != null
        }
        assertTrue("text size", redrawnAfter { fontScale = 1.3f })
        assertTrue("density", redrawnAfter { fontScale = 1.3f; densityDpi = 240 })
        assertTrue("orientation", redrawnAfter { fontScale = 1.3f; densityDpi = 240; orientation = Configuration.ORIENTATION_LANDSCAPE })
        assertFalse("a keyboard changes nothing", redrawnAfter {
            fontScale = 1.3f; densityDpi = 240; orientation = Configuration.ORIENTATION_LANDSCAPE
            keyboard = Configuration.KEYBOARD_QWERTY
        })
    }

    @Test fun compactShowsNameStateAndButton() {
        val view = compact(playing, 253, 120)
        assertEquals("Quran Radio", view.line(R.id.widget_name))
        assertEquals("Live", view.line(R.id.widget_live))
        assertEquals("Stop", view.button())
        assertNull("no room for the name", compact(yielded, 253, 100, AppLanguage.ARABIC).line(R.id.widget_name))
        assertEquals("Live", compact(playing, 253, 100).line(R.id.widget_live))
        assertEquals("Waiting for CarPlay", compact(yielded, 253, 100).line(R.id.widget_state))
    }

    @Test fun oneCellIsOnlyTheButton() {
        listOf(150 to 50, 253 to 50, 150 to 100).forEach { (width, height) ->
            val stop = compact(playing, width, height)
            assertEquals("Stop", stop.line(R.id.widget_only_stop_text))
            listOf(R.id.widget_words, R.id.widget_play, R.id.widget_stop, R.id.widget_only_play)
                .forEach { assertEquals(View.GONE, stop.findViewById<View>(it).visibility) }
            assertEquals("Play", compact(yielded, width, height).line(R.id.widget_only_play_text))
        }
        assertEquals(StopReceiver::class.java.name, compact(playing, 150, 50).click(R.id.widget_root)!!.component!!.className)
    }

    /** Android works the direction out when it measures. */
    private fun View.resolvedDirection(): Int {
        measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        return findViewById<View>(R.id.widget_root).layoutDirection
    }

    @Test fun arabicUsesTheRightToLeftLayout() {
        listOf(wide(playing, language = AppLanguage.ARABIC), compact(playing, language = AppLanguage.ARABIC)).forEach {
            assertEquals(View.LAYOUT_DIRECTION_RTL, it.resolvedDirection())
            assertEquals("إيقاف", it.button())
        }
        assertEquals(View.LAYOUT_DIRECTION_LTR, wide(playing).resolvedDirection())
    }

    @Test fun playAndStopDoWhatTheySay() {
        assertEquals(RadioService::class.java.name, wide(RadioState()).click(R.id.widget_play)!!.component!!.className)
        assertEquals(RadioService::class.java.name, wide(yielded).click(R.id.widget_play)!!.component!!.className)
        assertEquals(StopReceiver::class.java.name, wide(playing).click(R.id.widget_stop)!!.component!!.className)
        assertEquals(StopReceiver::class.java.name, compact(playing).click(R.id.widget_root)!!.component!!.className)
        assertEquals(MainActivity::class.java.name, wide(playing).click(R.id.widget_root)!!.component!!.className)
    }

    @Test fun placedWidgetsAreRedrawnAndAnOldStopStartsNothing() {
        val manager = AppWidgetManager.getInstance(context)
        val id = shadowOf(manager).createWidget(WideWidget::class.java, R.layout.widget_wide_ltr)
        eventually { app.nextStartedService != null } // placing it so soon after the boot counts as a boot trigger
        StopReceiver().onReceive(context, Intent())
        onMain { context.graph.redrawWidgets().join() }
        assertEquals("Stopped", shadowOf(manager).getViewFor(id).line(R.id.widget_state))
        assertNull(app.nextStartedService)
    }

    @Test fun aWidgetUpdateSoonAfterTheBootStartsTheRadio() {
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
        WideWidget().onUpdate(context, AppWidgetManager.getInstance(context), intArrayOf(1))
        eventually { app.peekNextStartedService() != null }
        assertEquals(RadioService::class.java.name, app.nextStartedService.component!!.className)
        WideWidget().onAppWidgetOptionsChanged(context, AppWidgetManager.getInstance(context), 1, Bundle())
        onMain { context.graph.redrawWidgets().join() }
        assertNull(app.nextStartedService)
    }

    @Test fun onlyChangesAreDrawn() {
        var model = model(playing)
        var reads = 0
        val publisher = WidgetPublisher(context, clocks.clocks, PrayerAlarm(context), { reads++; model }) { error("no prayer widget") }
        val manager = AppWidgetManager.getInstance(context)
        val id = shadowOf(manager).createWidget(CompactWidget::class.java, R.layout.widget_compact_ltr)
        publisher.redrawIfChanged()
        val first = shadowOf(manager).getViewFor(id)
        assertEquals("Live", first.line(R.id.widget_live))
        val afterFirst = reads
        publisher.redrawIfChanged()
        assertEquals("one look, no drawing", afterFirst + 1, reads)
        model = model(yielded)
        publisher.redrawIfChanged()
        assertEquals("Play", shadowOf(manager).getViewFor(id).button())
    }

    private val dayText = 0xFF0D1F18.toInt()
    private val nightText = 0xFFEAF2EC.toInt()

    private fun View.textColour() = findViewById<TextView>(R.id.widget_programme).currentTextColor

    private fun drawn(appearance: Appearance) = model(playing, appearance = appearance).let {
        publisher(it).wide(it, 0).apply(context, FrameLayout(context)).textColour()
    }

    /** The colours come from the layout, so the home screen finds them without this app. */
    @Test fun theCarDecidesTheColoursUnlessTheDriverDid() {
        RuntimeEnvironment.setQualifiers("+notnight")
        assertEquals(listOf(dayText, dayText, nightText), Appearance.entries.map(::drawn))
        RuntimeEnvironment.setQualifiers("+night")
        assertEquals(listOf(nightText, dayText, nightText), Appearance.entries.map(::drawn))
    }

    @Test fun aPlacedWidgetTakesTheNewColoursWithTheNextUpdate() {
        RuntimeEnvironment.setQualifiers("+notnight")
        val manager = AppWidgetManager.getInstance(context)
        val id = shadowOf(manager).createWidget(WideWidget::class.java, R.layout.widget_wide_ltr)
        val publisher = publisher(model(playing))
        publisher.redraw()
        assertEquals(dayText, shadowOf(manager).getViewFor(id).textColour())
        RuntimeEnvironment.setQualifiers("+night")
        publisher.redraw()
        assertEquals(nightText, shadowOf(manager).getViewFor(id).textColour())
    }
}
