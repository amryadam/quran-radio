// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quranradio.R

/** What the main screen can ask for. */
data class HomeActions(
    val play: () -> Unit,
    val stop: () -> Unit,
    val showPrayerTimes: () -> Unit,
    val openToday: () -> Unit,
    val openSettings: () -> Unit,
)

@Composable
fun HomeScreen(model: HomeModel, actions: HomeActions, picture: ImageBitmap? = null) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val text = LocalDensity.current.fontScale
        val sizes = HomeSizes.of(maxWidth.value, maxHeight.value, text)
        // Fits without scrolling from 360 dp. With larger text in the car it scrolls instead of losing its end.
        val page = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight)
            .padding(top = sizes.gap.dp)
        val inside = Modifier.fillMaxWidth().padding(horizontal = HomeSizes.SIDE.dp)
        if (maxWidth < 600.dp) {
            Narrow(model, actions, picture, sizes, page, inside)
        } else {
            Column(page, verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    inside.heightIn(min = HomeSizes.TOUCH.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(HomeSizes.BETWEEN.dp),
                ) {
                    State(model.state, model.stateLine, model.live, Modifier.weight(1f))
                    PageButtons(actions)
                }
                Row(
                    inside.heightIn(min = sizes.body.dp),
                    horizontalArrangement = Arrangement.spacedBy(HomeSizes.COLUMN_GAP.dp),
                ) {
                    RadioButtons(model.offersPlay, model.offersStayStopped, actions, sizes)
                    if (picture != null && sizes.pictureWidth > 0) {
                        Picture(picture, Modifier.size(sizes.pictureWidth.dp, sizes.pictureHeight.dp))
                    }
                    Programme(model, sizes, Modifier.weight(1f).height(sizes.body.dp))
                    Prayers(model, actions, sizes, Modifier.width((HomeSizes.PRAYERS * text.coerceAtMost(1.3f)).dp))
                }
                DialPanel(model, sizes)
            }
        }
    }
}

/** One column that scrolls, for a phone. */
@Composable
private fun Narrow(
    model: HomeModel, actions: HomeActions, picture: ImageBitmap?, sizes: HomeSizes, modifier: Modifier, inside: Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
    State(model.state, model.stateLine, model.live, inside)
    Row(inside, horizontalArrangement = Arrangement.spacedBy(HomeSizes.BETWEEN.dp)) { PageButtons(actions) }
    LargeButton(model.offersPlay, actions, inside.height(120.dp))
    if (model.offersStayStopped) StayStopped(actions, inside.height(HomeSizes.TOUCH.dp))
    picture?.let { Picture(it, inside.height(180.dp)) }
    Programme(model, sizes, inside.height(sizes.body.dp))
    Prayers(model, actions, sizes.copy(dateLines = 3), inside)
    DialPanel(model, sizes)
}

@Composable
private fun RowScope.PageButtons(actions: HomeActions) {
    val texts = LocalTexts.current
    SideButton(texts[R.string.today], onClick = actions.openToday)
    SideButton(texts[R.string.settings], onClick = actions.openSettings)
}

/** The state in words. The dot only repeats it: full while live, a ring otherwise. */
@Composable
private fun State(state: String, line: String, live: Boolean, modifier: Modifier) = Row(
    modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    val dot = if (live) colours.sound else colours.secondText
    Box(
        Modifier.size(20.dp).border(4.dp, dot, CircleShape)
            .background(if (live) dot else Color.Transparent, CircleShape),
    )
    Column {
        Words(state, 32f, 41f, weight = FontWeight.Medium, shrink = true)
        Words(line, 24f, 32f, colour = colours.secondText, shrink = true)
    }
}

@Composable
private fun RadioButtons(offersPlay: Boolean, offersStayStopped: Boolean, actions: HomeActions, sizes: HomeSizes) {
    val between = Arrangement.spacedBy(HomeSizes.BETWEEN.dp)
    if (!offersStayStopped) {
        LargeButton(offersPlay, actions, Modifier.size(HomeSizes.BUTTON.dp, sizes.body.dp))
    } else if (sizes.stayUnderPlay) {
        Column(Modifier.size(HomeSizes.BUTTON.dp, sizes.body.dp), between) {
            LargeButton(offersPlay, actions, Modifier.fillMaxWidth().weight(1f))
            StayStopped(actions, Modifier.fillMaxWidth().height(HomeSizes.TOUCH.dp))
        }
    } else {
        Row(Modifier.size(HomeSizes.BUTTONS_BESIDE.dp, sizes.body.dp), between) {
            LargeButton(offersPlay, actions, Modifier.fillMaxHeight().weight(1f))
            StayStopped(actions, Modifier.fillMaxHeight().weight(1f))
        }
    }
}

@Composable
private fun LargeButton(offersPlay: Boolean, actions: HomeActions, modifier: Modifier) {
    val texts = LocalTexts.current
    val ink = if (offersPlay) colours.onSound else colours.text
    Tile(
        onClick = if (offersPlay) actions.play else actions.stop,
        colour = if (offersPlay) colours.sound else colours.stop,
        line = if (offersPlay) colours.sound else colours.stopLine,
        corner = 29.dp,
        modifier = modifier,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val icon = if (offersPlay) R.drawable.ic_play else R.drawable.ic_stop
            Icon(painterResource(icon), contentDescription = null, Modifier.size(56.dp), tint = ink)
            Words(if (offersPlay) texts.play else texts.stop, 32f, 40f, colour = ink, weight = FontWeight.Medium)
        }
    }
}

@Composable
private fun StayStopped(actions: HomeActions, modifier: Modifier) =
    SideButton(LocalTexts.current[R.string.stay_stopped], modifier, side = 6.dp, onClick = actions.stop)

@Composable
private fun Picture(picture: ImageBitmap, modifier: Modifier) = Image(
    picture, contentDescription = null, contentScale = ContentScale.Crop,
    modifier = modifier.clip(RoundedCornerShape(19.dp)).testTag("picture"),
)

/** The description takes only the lines that are left. */
@Composable
private fun Programme(model: HomeModel, sizes: HomeSizes, modifier: Modifier) {
    val texts = LocalTexts.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(sizes.textGap.dp)) {
        if (model.programmeTitle == null) {
            Words(texts.appName, 32f, HomeSizes.TITLE_LINE, weight = FontWeight.Medium, maxLines = 2)
            model.programmeNote?.let { Words(it, 24f, 32f, colour = colours.secondText, maxLines = 3) }
            return@Column
        }
        Words(texts[R.string.scheduled_now], 24f, HomeSizes.LINE, colour = colours.secondText)
        ArabicText(
            model.programmeTitle, 32f, HomeSizes.TITLE_LINE, Modifier.fillMaxWidth(),
            weight = FontWeight.Medium, maxLines = 2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Words(
                model.programmeRange.orEmpty(), 24f, HomeSizes.LINE,
                Modifier.weight(1f, fill = false).alignByBaseline(), shrink = true,
            )
            Words(model.programmeLeft.orEmpty(), 24f, HomeSizes.LINE, Modifier.alignByBaseline(), colours.time)
        }
        BoxWithConstraints(Modifier.weight(1f).padding(top = 5.dp)) {
            val lines = with(LocalDensity.current) { (maxHeight / HomeSizes.DESCRIPTION_LINE.sp.toDp()).toInt() }
            if (lines == 0) return@BoxWithConstraints
            if (model.adhanNote != null) {
                Words(model.adhanNote, 24f, 32f, colour = colours.secondText, maxLines = lines)
            } else if (model.programmeDescription != null) {
                ArabicText(
                    model.programmeDescription, 24f, HomeSizes.DESCRIPTION_LINE, Modifier.fillMaxWidth(),
                    colours.secondText, maxLines = lines,
                )
            }
        }
    }
}

@Composable
private fun Prayers(model: HomeModel, actions: HomeActions, sizes: HomeSizes, modifier: Modifier) {
    val texts = LocalTexts.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(sizes.textGap.dp)) {
        if (model.prayerPanel != PrayerPanel.HIDDEN) {
            Words(texts[R.string.next_prayer], 24f, HomeSizes.LINE, colour = colours.secondText)
        }
        model.nextPrayer?.let {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Words(
                    it.label, 32f, HomeSizes.TITLE_LINE, Modifier.weight(1f).alignByBaseline(),
                    weight = FontWeight.Medium, shrink = true,
                )
                Words(it.value, 32f, HomeSizes.TITLE_LINE, Modifier.alignByBaseline(), weight = FontWeight.Medium)
            }
        }
        model.nextPrayerIn?.let { Words(it, 24f, HomeSizes.LINE, colour = colours.time, shrink = true) }
        when (model.prayerPanel) {
            PrayerPanel.SEARCHING -> Words(texts[R.string.finding_position], 24f, HomeSizes.LINE, maxLines = 2)
            PrayerPanel.NOT_AVAILABLE -> Words(texts[R.string.position_not_available], 24f, HomeSizes.LINE)
            else -> Unit
        }
        if (model.prayerPanel == PrayerPanel.ASK || model.prayerPanel == PrayerPanel.NOT_AVAILABLE) {
            SideButton(
                texts[R.string.show_prayer_times], Modifier.fillMaxWidth(), side = 6.dp, onClick = actions.showPrayerTimes,
            )
        }
        // The car shows its own date somewhere, so the Hijri date stays longer.
        if (sizes.dateLines > 1) model.date?.let { Date(it, 1) }
        if (sizes.dateLines > 0) model.hijri?.let { Date(it, sizes.dateLines.coerceAtMost(2)) }
    }
}

@Composable
private fun Date(text: String, lines: Int) =
    Words(text, 24f, HomeSizes.LINE, colour = colours.secondText, maxLines = lines, shrink = lines == 1)

/** The dial, and under it the next programme and where the schedule comes from. */
@Composable
private fun DialPanel(model: HomeModel, sizes: HomeSizes) = Column {
    model.dial?.let { DialView(it, sizes, model.dialDescription) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = HomeSizes.SIDE.dp, vertical = sizes.underDial.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val next = model.next
        if (next == null) {
            Words("", 24f, HomeSizes.LINE, Modifier.weight(1f))
        } else {
            Words(LocalTexts.current[R.string.next], 24f, HomeSizes.LINE, colour = colours.secondText)
            Words(next.label, 24f, HomeSizes.LINE)
            ArabicText(next.value, 24f, HomeSizes.LINE, Modifier.weight(1f))
        }
        model.sourceNote?.let { Words(it, 20f, HomeSizes.LINE, colour = colours.sourceText) }
    }
}
