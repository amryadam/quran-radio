// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.content.res.Resources
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import kotlin.math.ceil

/**
 * How much room a line of a widget needs, in dp. A widget cannot measure itself, and Arabic lines are half as high
 * again as Latin ones. The home screen draws with the same fonts, so what is measured here is true there.
 */
class TextSize(private val resources: Resources) {
    private val metrics get() = resources.displayMetrics // the car's text size can change
    private val paint = TextPaint()

    fun width(text: String, sp: Float, medium: Boolean = false): Float =
        ceil(paint(sp, medium).measureText(text)) / metrics.density

    /** The height that the text needs in this width, or null when a word or a line would be cut. */
    fun height(text: String, sp: Float, medium: Boolean = false, widthDp: Float = Float.MAX_VALUE, lines: Int = 1): Float? {
        val whole = if (lines == 1) listOf(text) else text.split(' ') // what no line may break
        if (whole.any { width(it, sp, medium) > widthDp }) return null
        val width = if (lines == 1) ANY_WIDTH else (widthDp * metrics.density).toInt().coerceAtMost(ANY_WIDTH)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint(sp, medium), width)
            .setIncludePad(false)
            .setUseLineSpacingFromFallbacks(true)
            .build()
        return if (layout.lineCount > lines) null else layout.height / metrics.density
    }

    /**
     * Leaves out whole words at the end until the text fits, or gives null when not even one word does.
     * Android would cut within an Arabic word, and the letter there takes another shape that no longer fits.
     * What stands before an isolated title is never shortened.
     *
     * Examples: "a long title" -> "a long…", "1:30 PM  <a long title>" -> "1:30 PM  <a long…>" or null.
     */
    fun shorten(text: String, sp: Float, medium: Boolean, widthDp: Float): String? {
        if (width(text, sp, medium) <= widthDp) return text
        val before = text.take(text.indexOf(ISOLATE_START) + 1)
        val end = if (text.endsWith(ISOLATE_END)) ISOLATE_END else ""
        return generateSequence(text.drop(before.length).trimEnd()) { it.substringBeforeLast(' ', "").trimEnd().ifEmpty { null } }
            .drop(1).map { "$before$it…$end" }.firstOrNull { width(it, sp, medium) <= widthDp }
    }

    private fun paint(sp: Float, medium: Boolean) = paint.apply {
        typeface = if (medium) MEDIUM else Typeface.DEFAULT
        // A size from a layout file is rounded to whole pixels, and one that is set is not.
        textSize = ceil(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics))
    }

    private companion object {
        const val ANY_WIDTH = 100_000
        const val ISOLATE_START = '\u2067'
        const val ISOLATE_END = "\u2069"
        val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
}
