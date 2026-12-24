// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import app.quranradio.text.RadioTexts

/** The window that the pages are drawn for, in dp. */
private const val DRAWN_WIDTH = 1_200f
private const val DRAWN_HEIGHT = 480f

/** A larger window than twice the drawn one gets more room instead of larger letters. */
private const val LARGEST_SCALE = 2f

/**
 * How much larger than drawn the pages stand in a window of this many dp. They never get smaller.
 *
 * Examples: car 1760 x 656 -> 1.37, drawn 1200 x 480 -> 1, phone 400 x 800 -> 1.
 */
internal fun pageScale(width: Float, height: Float): Float =
    minOf(width / DRAWN_WIDTH, height / DRAWN_HEIGHT).coerceIn(1f, LARGEST_SCALE)

/**
 * What stands around every page: the look, the ground, the edges of the car's bars, and the scale.
 * Every dp and sp inside is a drawn one, so a page measures the window as if it had the drawn size.
 * The car's own text size stays on top of that.
 */
@Composable
fun PageFrame(texts: RadioTexts, palette: Palette, page: @Composable () -> Unit) = RadioTheme(texts, palette) {
    Surface(Modifier.fillMaxSize(), color = palette.ground) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            val window = LocalDensity.current
            val scale = pageScale(maxWidth.value, maxHeight.value)
            CompositionLocalProvider(
                LocalDensity provides Density(window.density * scale, window.fontScale),
                content = page,
            )
        }
    }
}
