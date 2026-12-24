// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Configuration.UI_MODE_NIGHT_MASK
import android.content.res.Configuration.UI_MODE_NIGHT_NO
import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.quranradio.R
import app.quranradio.settings.Appearance

/** This context in the chosen appearance. "Same as the car" leaves it as Android made it. */
fun Context.inAppearance(appearance: Appearance): Context {
    val night = when (appearance) {
        Appearance.SAME_AS_CAR -> return this
        Appearance.LIGHT -> UI_MODE_NIGHT_NO
        Appearance.DARK -> UI_MODE_NIGHT_YES
    }
    val config = Configuration(resources.configuration)
    config.uiMode = (config.uiMode and UI_MODE_NIGHT_MASK.inv()) or night
    return createConfigurationContext(config)
}

/** The colours of values/colors.xml, light or dark as this context says. */
class Palette(context: Context) {
    /** A car that says neither day nor night gets the dark colours, as the resources do. */
    val dark = context.resources.configuration.uiMode and UI_MODE_NIGHT_MASK != UI_MODE_NIGHT_NO

    private val read = { id: Int -> Color(context.getColor(id)) }
    val ground = read(R.color.ground)
    val row = read(R.color.row)
    val smallButton = read(R.color.small_button)
    val onAir = read(R.color.on_air)
    val stop = read(R.color.stop)
    val stopLine = read(R.color.stop_line)
    val text = read(R.color.text)
    val secondText = read(R.color.second_text)
    val sourceText = read(R.color.source_text)
    val quietTitle = read(R.color.quiet_title)
    val tick = read(R.color.tick)
    val sound = read(R.color.sound)
    val onSound = read(R.color.on_sound)
    val time = read(R.color.time)
    val onTime = read(R.color.on_time)
    val switchOff = read(R.color.switch_off)
}

val LocalPalette = staticCompositionLocalOf<Palette> { error("no palette") }

/** The colours in use. */
val colours: Palette @Composable get() = LocalPalette.current
