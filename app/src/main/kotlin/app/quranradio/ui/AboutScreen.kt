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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quranradio.R
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch

const val INSTALL_COMMAND = "appops set app.quranradio REQUEST_INSTALL_PACKAGES allow"

data class AboutActions(
    val tapUpdate: (UpdateTap) -> Unit,
    val openInstallPage: () -> Unit,
    val readLog: suspend () -> String,
    val clearLog: () -> Unit,
    val sourceAddress: String,         // empty until the public repository exists
    val readLicence: suspend (Licence) -> String,
    val back: () -> Unit,
)

/** What the one button of the card does. */
enum class UpdateTap { CHECK, DOWNLOAD, CANCEL, INSTALL }

/** The large card. Without updates it shows only the version. */
@Immutable
data class UpdateCard(
    val title: String,
    val line: String?,
    val notes: String?,
    val progress: Float?,          // 0 to 1 while it downloads
    val tap: UpdateTap?,           // no button without it
    val strong: Boolean,           // the button that moves the update on
    val showHelp: Boolean,         // how to allow installing
)

private enum class AboutPanel { LOG, SOURCES }

@Composable
fun AboutScreen(version: String, card: UpdateCard, lastPosition: Instant?, actions: AboutActions) =
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val texts = LocalTexts.current
        var open by remember { mutableStateOf<AboutPanel?>(null) }
        val wide = maxWidth >= 600.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 29.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(19.dp),
        ) {
            PageHeader(texts[R.string.about], "${texts.appName} $version", small = false, actions.back)
            Update(card, wide, actions)
            if (card.showHelp) InstallHelp(actions.openInstallPage)
            val rows = listOf(
                AboutPanel.LOG to texts[R.string.event_log],
                AboutPanel.SOURCES to texts[R.string.sources_and_licences],
            )
            rows.chunked(if (wide) 2 else 1).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(23.dp)) {
                    line.forEach { (panel, name) ->
                        Row(
                            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(colours.row)
                                .clickable(role = Role.Button) { open = if (open == panel) null else panel }
                                .heightIn(min = 76.dp).padding(horizontal = 21.dp),
                            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                        ) {
                            Words(name, 24f, 32f, Modifier.weight(1f), maxLines = 2)
                            Words(texts[R.string.show], 24f, 32f, colour = colours.secondText)
                        }
                    }
                }
                when (open.takeIf { panel -> line.any { it.first == panel } }) {
                    AboutPanel.LOG -> Log(actions)
                    AboutPanel.SOURCES -> Sources(lastPosition, actions)
                    null -> Unit
                }
            }
            Note(texts[R.string.hijri_note])
        }
    }

/** One card and one button, whatever the update is doing. The button is not green: green means sound. */
@Composable
private fun Update(card: UpdateCard, wide: Boolean, actions: AboutActions) {
    val words = @Composable { modifier: Modifier ->
        Column(modifier) {
            Words(card.title, 32f, 43f, weight = FontWeight.Medium, maxLines = 2)
            card.line?.let { Words(it, 24f, 33f, colour = colours.secondText, maxLines = 2) }
            card.notes?.let { Words(it, 20f, 28f, colour = colours.secondText, maxLines = 2) }
            card.progress?.let { Progress(it) }
        }
    }
    val button = @Composable { card.tap?.let { UpdateButton(it, card.strong) { actions.tapUpdate(it) } } }
    val box = Modifier.fillMaxWidth().background(colours.row, RoundedCornerShape(19.dp))
        .heightIn(min = 167.dp).padding(horizontal = 25.dp, vertical = 23.dp)
    if (wide) {
        Row(box, Arrangement.spacedBy(29.dp), Alignment.CenterVertically) {
            words(Modifier.weight(1f))
            button()
        }
    } else {
        Column(box, Arrangement.spacedBy(16.dp)) {
            words(Modifier)
            button()
        }
    }
}

@Composable
private fun UpdateButton(tap: UpdateTap, strong: Boolean, onClick: () -> Unit) {
    val name = LocalTexts.current[
        when (tap) {
            UpdateTap.CHECK -> R.string.check_now
            UpdateTap.DOWNLOAD -> R.string.download
            UpdateTap.CANCEL -> R.string.cancel
            UpdateTap.INSTALL -> R.string.install
        }
    ]
    Tile(onClick, if (strong) colours.text else colours.switchOff, 19.dp, Modifier.widthIn(min = 227.dp).height(87.dp)) {
        Words(
            name, 24f, 32f, Modifier.padding(horizontal = 26.dp),
            colour = if (strong) colours.ground else colours.text, weight = FontWeight.Medium,
        )
    }
}

@Composable
private fun Progress(part: Float) = Box(
    Modifier.padding(top = 15.dp).fillMaxWidth().height(11.dp).background(colours.switchOff, RoundedCornerShape(5.dp)),
) { Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).height(11.dp).background(colours.text, RoundedCornerShape(5.dp))) }

@Composable
private fun InstallHelp(openPage: () -> Unit) {
    val texts = LocalTexts.current
    Note(texts[R.string.allow_installing])
    SideButton(texts[R.string.open_car_settings], onClick = openPage)
    Note(texts[R.string.access_command])
    Machine(INSTALL_COMMAND)
}

/** Text for a computer: the command, and the log. */
@Composable
internal fun Machine(text: String) =
    Text(text, color = colours.text, fontFamily = FontFamily.Monospace, fontSize = 20.sp, lineHeight = 27.sp)

@Composable
private fun Log(actions: AboutActions) {
    val texts = LocalTexts.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(23.dp)) {
        SideButton(texts[R.string.show]) { scope.launch { text = actions.readLog() } }
        SideButton(texts[R.string.clear]) {
            actions.clearLog()
            text = ""
        }
    }
    // The newest lines are enough on the screen, and a very long text is slow to lay out.
    if (text.isNotEmpty()) Machine(text.trim().lines().takeLast(200).asReversed().joinToString("\n"))
}

/** Every licence text is inside the app, so it can be read without internet. */
enum class Licence(val label: String, val file: String) {
    GPL("GPL-3.0", "gpl-3.0.txt"),
    APACHE("Apache 2.0", "apache-2.0.txt"),
    MIT("adhan2 (MIT)", "adhan2-mit.txt"),
    BSD("Protocol Buffers (BSD)", "protobuf-bsd.txt"),
    OFL("IBM Plex Sans Arabic (OFL)", "ibm-plex-ofl.txt"),
}

@Composable
private fun Sources(lastPosition: Instant?, actions: AboutActions) {
    val texts = LocalTexts.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    Note(texts[R.string.unofficial])
    Note(texts[R.string.sources])
    lastPosition?.let {
        val day = it.atZone(ZoneId.systemDefault()).toLocalDate()
        Note(texts.format(R.string.last_position, "${texts.shortDate(day)} ${texts.time(it)}"))
    }
    Note(texts[R.string.free_software])
    if (actions.sourceAddress.isNotEmpty()) Note(texts.format(R.string.source_code, actions.sourceAddress))
    Note(texts[R.string.licences])
    FlowRow(horizontalArrangement = Arrangement.spacedBy(23.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Licence.entries.forEach { SideButton(it.label) { scope.launch { text = actions.readLicence(it) } } }
    }
    if (text.isNotEmpty()) Machine(text)
}
