// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The dial, in one drawing without movement. It changes only with the screen's own refresh. */
@Composable
fun DialView(dial: Dial, sizes: HomeSizes, description: String, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val height = sizes.dial(LocalDensity.current.fontScale).dp
    val palette = colours
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        DialDrawing(this, measurer, palette, dial, sizes.block.dp.toPx()).draw()
    }
}

private class DialDrawing(
    private val scope: DrawScope,
    private val measurer: TextMeasurer,
    private val colours: Palette,
    private val dial: Dial,
    private val blockHeight: Float,
) {
    private val rightToLeft = scope.layoutDirection == LayoutDirection.Rtl
    private val scale = DialScale(scope.size.width, rightToLeft)
    private val blockTop = px(5)
    private val tickTop = blockTop + blockHeight + px(5)
    private val labelTop = tickTop + px(11)

    private val label = TextStyle(colours.secondText, 20.sp, fontFamily = plex, lineHeight = 25.sp)
    private val strong = label.copy(fontWeight = FontWeight.Medium)
    private val clock = strong.copy(color = colours.onTime, fontSize = 24.sp, lineHeight = 31.sp)

    private fun px(dp: Int) = with(scope) { dp.dp.toPx() }

    fun draw() {
        dial.blocks.forEach(::block)
        (0..DIAL_MINUTES).forEach { bar(it, px(1), px(8), colours.tick) }
        dial.quarters.forEach { bar(it.at, px(2), px(15), colours.secondText) }
        dial.prayer?.let { bar(it.at, px(2), px(15), colours.time) }
        scale.labels(dial, px(8)) { measure(it, if (it == dial.now) clock else strong).size.width.toFloat() }.forEach {
            text(it, if (it == dial.prayer) strong.copy(color = colours.time) else label)
        }
        needle()
    }

    private fun measure(text: String, style: TextStyle) = measurer.measure(text, style, softWrap = false, maxLines = 1)

    private fun bar(at: Long, width: Float, height: Float, colour: Color) =
        scope.drawRect(colour, Offset(scale.x(at) - width / 2, tickTop), Size(width, height))

    private fun text(mark: DialMark, style: TextStyle) {
        val words = measure(mark.text, style)
        scope.drawText(words, topLeft = Offset(scale.x(mark.at) - words.size.width / 2, labelTop))
    }

    private fun needle() {
        val x = scale.x(NEEDLE_AT)
        val round = CornerRadius(px(2))
        scope.drawRoundRect(colours.time, Offset(x - px(2), 0f), Size(px(4), labelTop), round)
        val words = measure(dial.now, clock)
        val plate = Size(words.size.width + px(12), words.size.height.toFloat() + px(1))
        scope.drawRoundRect(colours.time, Offset(x - plate.width / 2, labelTop), plate, CornerRadius(px(6)))
        scope.drawText(words, topLeft = Offset(x - words.size.width / 2, labelTop))
    }

    private fun block(block: DialBlock) {
        val gap = px(1)
        val left = scale.left(block) + gap
        val width = (block.minutes * scale.minute - 2 * gap).coerceAtLeast(gap)
        val fill = if (block.isNow) colours.onAir else colours.row
        scope.drawRoundRect(fill, Offset(left, blockTop), Size(width, blockHeight), CornerRadius(px(8)))
        val style = TextStyle(
            if (block.isNow) colours.text else colours.quietTitle, 24.sp, FontWeight.Normal, fontFamily = plex,
            lineHeight = 31.sp, textDirection = TextDirection.Rtl,
        )
        val lineHeight = with(scope) { 31.sp.toPx() }
        val room = scale.roomFor(block, inset = px(8))
        val lines = titleLines(block.title, room.width, (blockHeight / lineHeight).toInt().coerceAtMost(2)) {
            measure(it, style).size.width.toFloat()
        }
        val top = blockTop + (blockHeight - lines.size * lineHeight) / 2
        lines.forEachIndexed { index, line ->
            val words = measure(line, style)
            val x = if (rightToLeft) room.left + room.width - words.size.width else room.left
            scope.drawText(words, topLeft = Offset(x, top + index * lineHeight))
        }
    }
}
