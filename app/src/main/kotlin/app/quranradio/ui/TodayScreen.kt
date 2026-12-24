// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.quranradio.R

/** The six prayer times and the list of the current Cairo list day. A tap opens the description in the same row. */
@Composable
fun TodayScreen(model: TodayModel, back: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val texts = LocalTexts.current
    val wide = maxWidth >= 1_000.dp
    var open by remember { mutableStateOf<Int?>(null) }
    val nowRow = model.rows.indexOfFirst { it.isNow }.coerceAtLeast(0)
    // The rows can arrive after the page has opened. Then the list starts again, at now.
    val list = key(model.rows.isEmpty()) { rememberLazyListState(initialFirstVisibleItemIndex = nowRow) }
    Column(
        Modifier.fillMaxSize().padding(start = 29.dp, top = 13.dp, end = 29.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val title = @Composable {
            PageHeader(texts[R.string.today], texts[R.string.from_schedule], small = true, back)
        }
        if (wide) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { title() }
                Prayers(model.prayers, Alignment.End)
            }
        } else {
            title()
            Prayers(model.prayers, Alignment.Start)
        }
        model.note?.let { Words(it, 24f, 32f, maxLines = 3) }
        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            itemsIndexed(model.rows) { index, row ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (row.isNow) colours.onAir else colours.row)
                        .clickable { open = if (open == index) null else index }
                        .heightIn(min = 76.dp)
                        .padding(horizontal = 21.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(27.dp),
                ) {
                    Words(
                        row.time, 24f, 33f, Modifier.widthIn(min = 73.dp),
                        colour = if (row.isNow) colours.time else colours.secondText,
                    )
                    Column(Modifier.weight(1f)) {
                        ArabicText(
                            row.title, 32f, 44f, Modifier.fillMaxWidth(), weight = FontWeight.Medium, maxLines = 2,
                        )
                        if (open == index) {
                            row.description?.let {
                                ArabicText(it, 24f, 37f, Modifier.fillMaxWidth(), colours.quietTitle, maxLines = 20)
                            }
                        }
                    }
                    if (row.isNow) {
                        Words(
                            texts[R.string.now], 24f, 33f,
                            Modifier.background(colours.time, RoundedCornerShape(8.dp)).padding(13.dp, 3.dp),
                            colour = colours.onTime, weight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

/** The six times, on the side that ends with the edge of the list. The next prayer has the colour of time. */
@Composable
private fun Prayers(prayers: List<PrayerTime>, side: Alignment.Horizontal) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(20.dp, side),
) {
    prayers.forEach {
        val colour = if (it.isNext) colours.time else colours.secondText
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Words(it.name, 20f, 28f, colour = colour)
            Words(it.time, 24f, 31f, colour = colour)
        }
    }
}
