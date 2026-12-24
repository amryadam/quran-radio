// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.quranradio.R
import app.quranradio.settings.Appearance
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class PaletteTest {
    private fun palette(appearance: Appearance) = Palette(testContext().inAppearance(appearance))

    private val nightGround = Color(0xFF0A1512)
    private val dayGround = Color(0xFFEDF3EF)

    @Test @Config(qualifiers = "night") fun atNightTheCarMakesItDark() {
        assertEquals(nightGround, palette(Appearance.SAME_AS_CAR).ground)
        assertEquals(dayGround, palette(Appearance.LIGHT).ground)
        assertFalse(palette(Appearance.LIGHT).dark)
    }

    @Test @Config(qualifiers = "notnight") fun byDayTheCarMakesItLight() {
        assertEquals(dayGround, palette(Appearance.SAME_AS_CAR).ground)
        assertEquals(nightGround, palette(Appearance.DARK).ground)
        assertTrue(palette(Appearance.DARK).dark)
    }


    private fun contrast(one: Color, other: Color): Float {
        val (dark, light) = listOf(one.luminance(), other.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    /** Every text and graphic, on every ground that it stands on. */
    private fun pairs(appearance: Appearance): Pair<Map<String, Float>, Map<String, Float>> {
        val c = palette(appearance)
        val widget = Color(testContext().inAppearance(appearance).getColor(R.color.widget_ground))
        fun on(name: String, ground: Color, vararg inks: Pair<String, Color>) =
            inks.map { (ink, colour) -> "$ink on $name" to contrast(colour, ground) }
        val text = "text" to c.text
        val second = "second text" to c.secondText
        val sound = "sound" to c.sound
        val time = "time" to c.time
        val texts = on("ground", c.ground, text, second, time, "source text" to c.sourceText) +
            on("row", c.row, text, second, sound, "quiet title" to c.quietTitle) +
            on("small button", c.smallButton, text) +
            on("on air", c.onAir, text, second, time, "quiet title" to c.quietTitle) +
            on("stop", c.stop, text) +
            on("sound", c.sound, "its text" to c.onSound) +
            on("time", c.time, "its text" to c.onTime) +
            on("widget", widget, text, second, sound, time)
        val graphics = on("ground", c.ground, sound, time, second, "stop line" to c.stopLine, "tick" to c.tick) +
            on("stop", c.stop, "stop line" to c.stopLine) +
            on("row", c.row, sound, "switch off" to c.switchOff) +
            on("switch off", c.switchOff, second)
        return texts.toMap() to graphics.toMap()
    }

    @Test fun everyTextCanBeReadByDayAndByNight() = listOf(Appearance.LIGHT, Appearance.DARK).forEach {
        assertEquals("$it", emptyMap<String, Float>(), pairs(it).first.filterValues { found -> found < 4.5f })
    }

    /**
     * These three stay below 3 to 1, and none of them says anything alone: the minute ticks stand between the marks
     * of the quarters, a switch has its knob and the word Off, and the Stop button's line also stands on the ground.
     */
    @Test fun onlyTheseGraphicsAreFainter() = mapOf(
        Appearance.DARK to setOf("tick on ground", "switch off on row", "stop line on stop"),
        Appearance.LIGHT to setOf("tick on ground", "switch off on row"),
    ).forEach { (appearance, faint) ->
        assertEquals("$appearance", faint, pairs(appearance).second.filterValues { found -> found < 3f }.keys)
    }
}
