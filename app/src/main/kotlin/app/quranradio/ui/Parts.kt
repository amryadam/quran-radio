// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quranradio.R
import app.quranradio.text.RadioTexts

/** The app's own texts, which can be in another language than the car. */
val LocalTexts = staticCompositionLocalOf<RadioTexts> { error("no texts") }

/** For Arabic and Latin, in the two weights that can be read at a glance. All its digits have the same width. */
val plex = FontFamily(
    Font(R.font.plex_arabic_regular, FontWeight.Normal),
    Font(R.font.plex_arabic_medium, FontWeight.Medium),
)

@Composable
fun RadioTheme(texts: RadioTexts, palette: Palette, content: @Composable () -> Unit) {
    val direction = if (texts.rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(
        LocalTexts provides texts,
        LocalPalette provides palette,
        LocalLayoutDirection provides direction,
        content = content,
    )
}

/**
 * One piece of text. `line` is the height of a line, so that the screen can count on it.
 * With `shrink` it may get smaller to stay on its line, but never below 20 sp.
 */
@Composable
fun Words(
    text: String,
    size: Float,
    line: Float,
    modifier: Modifier = Modifier,
    colour: Color = colours.text,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
    align: TextAlign = TextAlign.Start,
    shrink: Boolean = false,
) = Text(
    text, if (shrink) modifier.lineBox(line) else modifier,
    autoSize = if (shrink) TextAutoSize.StepBased(20.sp, size.sp, 0.5.sp) else null,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    style = TextStyle(colour, size.sp, weight, fontFamily = plex, lineHeight = line.sp, textAlign = align),
)

/** A text that can shrink forgets its line height and takes more, so here it gets exactly its line. */
private fun Modifier.lineBox(line: Float) = layout { measurable, constraints ->
    val text = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val height = line.sp.roundToPx()
    layout(text.width, height) { text.placeRelative(0, (height - text.height) / 2) }
}

/** Programme text is always Arabic and always reads from right to left. It stands at the start side. */
@Composable
fun arabicStyle(size: Float, line: Float, colour: Color, weight: FontWeight) = TextStyle(
    colour, size.sp, weight, fontFamily = plex, lineHeight = line.sp, textDirection = TextDirection.Rtl,
    textAlign = if (LocalLayoutDirection.current == LayoutDirection.Ltr) TextAlign.Left else TextAlign.Right,
)

@Composable
fun ArabicText(
    text: String,
    size: Float,
    line: Float,
    modifier: Modifier = Modifier,
    colour: Color = colours.text,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
) = Text(
    text, modifier,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    style = arabicStyle(size, line, colour, weight),
)

/** Every button. Its content is centred. */
@Composable
fun Tile(
    onClick: () -> Unit,
    colour: Color,
    corner: Dp,
    modifier: Modifier = Modifier,
    line: Color? = null,
    content: @Composable () -> Unit,
) = Surface(
    onClick = onClick,
    modifier = modifier.semantics { role = Role.Button },
    shape = RoundedCornerShape(corner),
    color = colour,
    contentColor = colours.text,
    border = line?.let { BorderStroke(2.dp, it) },
) { Box(contentAlignment = Alignment.Center) { content() } }

/** Every button except the large one: at least 76 dp, Google's size for a finger in a car. */
@Composable
fun SideButton(text: String, modifier: Modifier = Modifier, side: Dp = 26.dp, onClick: () -> Unit) =
    Tile(onClick, colours.smallButton, 16.dp, modifier.defaultMinSize(minWidth = 76.dp, minHeight = 76.dp)) {
        Words(text, 24f, 30f, Modifier.padding(horizontal = side), maxLines = 2, align = TextAlign.Center)
    }

/** The top of the programme list and of the settings. */
@Composable
fun PageHeader(title: String, below: String, small: Boolean, back: () -> Unit) {
    val name = LocalTexts.current[R.string.back]
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(19.dp)) {
        Tile(back, colours.smallButton, 16.dp, Modifier.size(76.dp).semantics { contentDescription = name }) {
            Icon(painterResource(R.drawable.ic_back), contentDescription = null, Modifier.size(29.dp))
        }
        Column {
            Words(title, 32f, 41f, weight = FontWeight.Medium)
            Words(below, if (small) 20f else 24f, if (small) 28f else 32f, colour = colours.secondText)
        }
    }
}
