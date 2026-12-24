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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.quranradio.R
import app.quranradio.prayer.PrayerMethod
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.Appearance
import app.quranradio.settings.SettingsValues

const val ACCESS_COMMAND =
    "cmd notification allow_listener app.quranradio/app.quranradio.audio.SessionAccessService"

data class SettingsActions(
    val update: ((SettingsValues) -> SettingsValues) -> Unit,
    val openAccessPage: () -> Unit,
    val openAbout: () -> Unit,
    val back: () -> Unit,
)

/** What opens under a row. */
private enum class Panel { ACCESS, LANGUAGE, APPEARANCE, METHOD }

private class Item(
    val title: String,
    val value: String = "",
    val panel: Panel? = null,
    val switch: Switch? = null,
    val open: (() -> Unit)? = null,    // another page
)

private class Switch(val on: Boolean, val change: (Boolean) -> Unit)

@Composable
fun SettingsScreen(model: SettingsState, actions: SettingsActions) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val texts = LocalTexts.current
    var open by remember { mutableStateOf<Panel?>(null) }
    val columns = if (maxWidth < 600.dp) 1 else 2
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 29.dp, vertical = 16.dp),
        // Google asks for 23 dp between two targets. Four rows fit on the car only with 16.
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeader(texts[R.string.settings], texts.appName, small = false, actions.back)
        items(model, actions).chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(23.dp)) {
                row.forEach { item ->
                    Line(item, Modifier.weight(1f)) {
                        item.open?.invoke() ?: run { open = if (open == item.panel) null else item.panel }
                    }
                }
            }
            row.firstOrNull { it.panel != null && it.panel == open }?.let { Opened(it.panel!!, model, actions) }
        }
    }
}

@Composable
private fun items(model: SettingsState, actions: SettingsActions): List<Item> {
    val texts = LocalTexts.current
    val values = model.values
    fun switch(on: Boolean, change: (SettingsValues, Boolean) -> SettingsValues) =
        Switch(on) { new -> actions.update { change(it, new) } }
    return listOf(
        Item(texts[R.string.start_with_car], switch = switch(values.startWithCar) { it, on -> it.copy(startWithCar = on) }),
        Item(
            texts[R.string.resume_after_carplay],
            switch = switch(values.resumeAfterCarPlay) { it, on -> it.copy(resumeAfterCarPlay = on) },
        ),
        Item(texts[R.string.steady_volume], switch = switch(values.steadyVolume) { it, on -> it.copy(steadyVolume = on) }),
        Item(
            texts[R.string.notification_access],
            texts[if (model.accessGranted) R.string.on else R.string.off],
            Panel.ACCESS,
        ),
        Item(texts[R.string.language], languages().getValue(values.language), Panel.LANGUAGE),
        Item(texts[R.string.appearance], appearances().getValue(values.appearance), Panel.APPEARANCE),
        Item(texts[R.string.prayer_method], texts.method(values.prayerMethod), Panel.METHOD),
        Item(
            texts[R.string.about],
            texts[if (model.updateAvailable) R.string.update_available else R.string.about_value],
            open = actions.openAbout,
        ),
    )
}

@Composable
private fun languages() = mapOf(
    AppLanguage.SAME_AS_CAR to LocalTexts.current[R.string.same_as_car],
    AppLanguage.ARABIC to "العربية",
    AppLanguage.ENGLISH to "English",
)

@Composable
private fun appearances() = LocalTexts.current.let { texts ->
    mapOf(
        Appearance.SAME_AS_CAR to texts[R.string.looks_as_car],
        Appearance.LIGHT to texts[R.string.light],
        Appearance.DARK to texts[R.string.dark],
    )
}

@Composable
private fun Line(item: Item, modifier: Modifier, tap: () -> Unit) {
    val texts = LocalTexts.current
    val switch = item.switch
    val touch = if (switch != null) {
        Modifier.toggleable(value = switch.on, role = Role.Switch, onValueChange = switch.change)
    } else {
        Modifier.clickable(role = Role.Button, onClick = tap)
    }
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(colours.row).then(touch)
            .heightIn(min = 76.dp).padding(horizontal = 21.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Words(item.title, 24f, 32f, Modifier.weight(1f), maxLines = 2)
        if (switch == null) {
            Words(item.value, 24f, 32f, colour = colours.secondText)
        } else {
            val words = texts[if (switch.on) R.string.on else R.string.off]
            Words(words, 24f, 32f, colour = if (switch.on) colours.sound else colours.secondText)
            Knob(switch.on)
        }
    }
}

@Composable
private fun Knob(on: Boolean) = Box(
    Modifier.size(61.dp, 35.dp).background(if (on) colours.sound else colours.switchOff, CircleShape).padding(4.dp),
    contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
) { Box(Modifier.size(27.dp).background(if (on) colours.onSound else colours.secondText, CircleShape)) }

@Composable
private fun Opened(panel: Panel, model: SettingsState, actions: SettingsActions) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 21.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    val texts = LocalTexts.current
    when (panel) {
        Panel.ACCESS -> Access(model.accessGranted, actions.openAccessPage)
        Panel.LANGUAGE -> Choice(languages(), model.values.language) { language ->
            actions.update { it.copy(language = language) }
        }
        Panel.APPEARANCE -> Choice(appearances(), model.values.appearance) { appearance ->
            actions.update { it.copy(appearance = appearance) }
        }
        Panel.METHOD -> {
            val methods = PrayerMethod.entries.associateWith { method ->
                if (method != PrayerMethod.AUTOMATIC) texts.method(method)
                else "${texts.method(method)} · ${texts.method(model.methodInUse)}"
            }
            Choice(methods, model.values.prayerMethod) { method -> actions.update { it.copy(prayerMethod = method) } }
        }
    }
}

/** The chosen one is light green and marked for screen readers. */
@Composable
private fun <T> Choice(options: Map<T, String>, chosen: T, choose: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(23.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        options.forEach { (value, name) ->
            val on = value == chosen
            Box(
                Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) colours.sound else colours.smallButton)
                    .selectable(selected = on, role = Role.RadioButton) { choose(value) }
                    .heightIn(min = 76.dp).padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) { Words(name, 24f, 32f, colour = if (on) colours.onSound else colours.text) }
        }
    }

@Composable
internal fun Note(text: String) = Words(text, 20f, 28f, colour = colours.secondText, maxLines = 60)

@Composable
private fun Access(granted: Boolean, openPage: () -> Unit) {
    val texts = LocalTexts.current
    Note(texts[R.string.access_why])
    if (granted) return
    Note(texts[R.string.access_without])
    SideButton(texts[R.string.open_car_settings], onClick = openPage)
    Note(texts[R.string.access_command])
    Machine(ACCESS_COMMAND)
}
