// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.app.Application
import android.view.View
import android.view.View.MeasureSpec.makeMeasureSpec
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import app.quranradio.FakeClocks
import app.quranradio.R
import app.quranradio.details.DetailsReader
import app.quranradio.details.FakeSchedule
import app.quranradio.details.five
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.radio.EndReason
import app.quranradio.radio.Focus
import app.quranradio.radio.Gate
import app.quranradio.radio.Phase
import app.quranradio.radio.PlayerPhase
import app.quranradio.radio.RadioState
import app.quranradio.radio.VoiceSnapshot
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.Appearance
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings

/** Lays every widget out as the home screen does, in each size and language and with each text. */
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real font sizes
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class WidgetFitTest {
    private val context = testContext()
    private val clocks = FakeClocks(now = "2026-12-24T12:30:00Z") // Maghrib is next, the longest name
    private var position: Position? = Position(21.42, 39.83, Instant.EPOCH)
    private val reader = DetailsReader(
        clocks.clocks, FakeSchedule(), { position }, { PrayerMethod.AUTOMATIC }, LocalDate.parse("2026-12-24"),
    )
    private val publisher = WidgetPublisher(context, clocks.clocks, PrayerAlarm(context), { error("") }, { error("") })
    private val faults = mutableListOf<String>()

    private val playing = RadioState(wanted = true, online = true, focus = Focus.HELD, player = PlayerPhase.PLAYING)
    private val states = listOf(
        playing,
        RadioState(),
        RadioState(end = EndReason.CARPLAY_MUSIC),
        RadioState(end = EndReason.OTHER_APP),
        playing.copy(focus = Focus.NONE, gate = Gate.CARPLAY_MUSIC),
        playing.copy(focus = Focus.NONE, gate = Gate.CARPLAY_MUSIC, pauseFailed = true),
        playing.copy(focus = Focus.CHECKING),
        playing.copy(online = false),
        playing.copy(focus = Focus.NONE, gate = Gate.OTHER_SOUND),
        playing.copy(focus = Focus.NONE, gate = Gate.CARPLAY_PAUSE),
        playing.copy(voice = VoiceSnapshot(callOrAssistant = true)),
        playing.copy(voice = VoiceSnapshot(guidance = true)),
        playing.copy(focus = Focus.LOST_FOR_NOW),
        playing.copy(focus = Focus.LOST_FOR_NOW, needsTap = true),
        playing.copy(player = PlayerPhase.RETRY_WAIT),
        playing.copy(player = PlayerPhase.CONNECTING),
    )

    private val languages = listOf(AppLanguage.ENGLISH, AppLanguage.ARABIC)
    private fun texts(language: AppLanguage) = RadioTexts.of(context, language, clocks.clocks.zone())

    /** Not isShown: it is false for every view that is in no window. */
    private fun View.visible(): List<View> = when {
        visibility != View.VISIBLE -> emptyList()
        this is ViewGroup -> listOf(this) + (0..<childCount).flatMap { getChildAt(it).visible() }
        else -> listOf(this)
    }

    private fun check(widget: RemoteViews, width: Int, height: Int, what: String): View {
        val density = context.resources.displayMetrics.density
        val exactly = { dp: Int -> makeMeasureSpec((dp * density).toInt(), View.MeasureSpec.EXACTLY) }
        val view = widget.apply(context, FrameLayout(context))
        // The running clock puts "in" before the time with its first tick.
        view.visible().filterIsInstance<Chronometer>().forEach { it.base = it.base }
        view.measure(exactly(width), exactly(height))
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val shown = view.visible().filterIsInstance<TextView>()
        assertTrue(what, shown.isNotEmpty())
        shown.forEach { text ->
            val say = "$what in $width x $height: \"${text.text}\""
            val lines = text.layout
            if (lines == null || text.height < lines.height) faults += "$say has ${text.height} of ${lines?.height} px"
            if (lines != null) {
                if ((0..<lines.lineCount).any { lines.getEllipsisCount(it) > 0 }) faults += "$say is shortened"
                if (lines.getLineEnd(lines.lineCount - 1) < text.text.length) faults += "$say loses its end"
                // A long word that does not fit is broken in its middle.
                val breaks = (0..<lines.lineCount - 1).map { lines.getLineEnd(it) }
                if (breaks.any { text.text[it - 1] != ' ' }) faults += "$say breaks a word"
            }
            var parent = text.parent as? View
            var top = text.top
            while (parent != null) {
                if (top < 0 || top + text.height > parent.height) {
                    faults += "$say leaves its place"
                    break
                }
                top += parent.top
                parent = parent.parent as? View
            }
        }
        return view
    }

    /** The text sizes that Android 9 offers, each with both clocks. */
    private fun inEachTextSize(work: (String) -> Unit) {
        for (scale in listOf(0.85f, 1f, 1.15f, 1.3f)) for (twentyFour in listOf(false, true)) {
            RuntimeEnvironment.setFontScale(scale)
            ShadowSettings.set24HourTimeFormat(twentyFour)
            work("$scale ${if (twentyFour) 24 else 12} h")
        }
    }

    private fun assertNoFaults() = assertEquals("", faults.distinct().joinToString("\n"))

    @Test fun everyStateIsHere() = assertEquals(Phase.entries.toSet(), states.map { it.phase }.toSet())

    private fun radioWidgets(work: (WidgetModel, String) -> Unit) = inEachTextSize { size ->
        languages.forEach { language ->
            states.forEach { work(widgetModel(it, reader.read(), texts(language), Appearance.SAME_AS_CAR), "$size $language ${it.phase}") }
        }
    }

    @Test fun theSmallRadioWidget() {
        radioWidgets { model, what ->
            for (width in listOf(110, 150, 249, 250, 253, 300, 440)) for (height in listOf(40, 41, 42, 50, 89, 90, 100, 120, 193)) {
                val view = check(publisher.compact(model, width, height), width, height, what)
                val words = view.visible().any { it.id == R.id.widget_live || it.id == R.id.widget_state }
                assertEquals("$what in $width x $height says its state", width >= 250 && height >= 90, words)
            }
        }
        assertNoFaults()
    }

    @Test fun theOnAirWidget() {
        radioWidgets { short, what ->
            // A title of the station can be longer than any widget. Whole words are left out then.
            val model = short.copy(
                programme = short.programme?.let { "حديث المساء عن الكتب والمكتبات القديمة في مصر" },
                next = short.next?.let { "1:30 PM  \u2067جولة طويلة في كتاب من كتب التراث العربي\u2069" },
            )
            for (width in listOf(250, 300, 399, 400, 440, 600)) for (height in listOf(110, 129, 130, 169, 170, 193, 194, 195, 250)) {
                val view = check(publisher.wide(model, height, width), width, height, what)
                assertTrue("$what in $width x $height says no state", view.visible().any { it.id == R.id.widget_live || it.id == R.id.widget_state })
            }
        }
        assertNoFaults()
    }

    @Test fun thePrayerWidgetInAllTwelveMonths() {
        inEachTextSize { size ->
            languages.forEach { language ->
                val texts = texts(language)
                val model = prayerModel(reader.read(), texts, Appearance.SAME_AS_CAR)
                texts.context.resources.getStringArray(R.array.hijri_months).forEach { month ->
                    for (width in listOf(250, 399, 400, 440, 600)) for (height in listOf(110, 122, 130, 150, 170, 175, 176, 193, 220, 260)) {
                        check(publisher.prayers(model.copy(hijri = "15 $month 1448"), width, height), width, height, "$size $language $month")
                    }
                }
            }
        }
        assertNoFaults()
    }

    @Test fun thePrayerWidgetFromTheAdhanToTheIqama() {
        val adhans = reader.read().prayers!!.five
        inEachTextSize { size ->
            languages.forEach { language ->
                adhans.forEach { adhan ->
                    clocks.now = adhan.at.toString()
                    val model = prayerModel(reader.read(), texts(language), Appearance.SAME_AS_CAR)
                    for (width in listOf(250, 399, 400, 440, 600)) for (height in listOf(110, 130, 170, 193, 260)) {
                        check(publisher.prayers(model, width, height), width, height, "$size $language ${adhan.prayer}")
                    }
                }
            }
        }
        assertNoFaults()
    }

    @Test fun thePrayerWidgetWithoutAPosition() {
        position = null
        inEachTextSize { size ->
            languages.forEach { language ->
                val model = prayerModel(reader.read(), texts(language), Appearance.SAME_AS_CAR).copy(hijri = "15 Jumada al-Akhirah 1448")
                for (width in listOf(250, 400, 440)) for (height in listOf(110, 170, 193)) {
                    val view = check(publisher.prayers(model, width, height), width, height, "$size $language")
                    val date = view.visible().filter { it.id == R.id.widget_hijri || it.id == R.id.widget_hijri_below }
                    if (height == 110) assertTrue(date.isEmpty())
                }
            }
        }
        assertNoFaults()
    }
}
