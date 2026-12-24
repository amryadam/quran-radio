// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.quranradio.text.RadioTexts

/** What stands around every page: the look, the ground, and the edges of the car's bars. */
@Composable
fun PageFrame(texts: RadioTexts, palette: Palette, page: @Composable () -> Unit) = RadioTheme(texts, palette) {
    Surface(Modifier.fillMaxSize(), color = palette.ground) {
        Box(Modifier.safeDrawingPadding()) { page() }
    }
}
