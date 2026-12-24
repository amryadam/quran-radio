// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.util.DisplayMetrics
import android.util.TypedValue
import kotlin.math.ceil

/**
 * How much room a line of a widget needs, in dp. A widget cannot measure itself, and Arabic lines are half as high
 * again as Latin ones. The home screen draws with the same fonts, so what is measured here is true there.
 */
class TextSize(private val metrics: DisplayMetrics) {
    private val paint = TextPaint()

    fun width(text: String, sp: Float, medium: Boolean = false): Float =
        ceil(paint(sp, medium).measureText(text)) / metrics.density

    fun height(text: String, sp: Float, medium: Boolean = false, widthDp: Float = Float.MAX_VALUE): Float {
        val width = (widthDp * metrics.density).toInt().coerceIn(1, 100_000)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint(sp, medium), width)
            .setIncludePad(false)
            .setUseLineSpacingFromFallbacks(true)
            .build()
        return layout.height / metrics.density
    }

    /**
     * Leaves out whole words at the end until the text fits. Android would cut within an Arabic word, and the
     * letter there takes another shape that no longer fits.
     */
    fun shorten(text: String, sp: Float, medium: Boolean, widthDp: Float): String {
        if (width(text, sp, medium) <= widthDp) return text
        val end = if (text.endsWith(ISOLATE_END)) ISOLATE_END else ""
        return generateSequence(text.trimEnd()) { it.substringBeforeLast(' ', "").trimEnd().ifEmpty { null } }
            .drop(1).map { "$it…$end" }.firstOrNull { width(it, sp, medium) <= widthDp } ?: text
    }

    private fun paint(sp: Float, medium: Boolean) = paint.apply {
        typeface = if (medium) MEDIUM else Typeface.DEFAULT
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
    }

    private companion object {
        const val ISOLATE_END = "\u2069"
        val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
}
