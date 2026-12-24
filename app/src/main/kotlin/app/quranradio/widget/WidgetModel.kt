// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import app.quranradio.R
import app.quranradio.details.Details
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioState
import app.quranradio.settings.Appearance
import app.quranradio.text.RadioTexts

/** Which layout file a widget needs. */
data class WidgetLook(val rightToLeft: Boolean, val appearance: Appearance)

/** What the two radio widgets show. A missing line is left out. */
data class WidgetModel(
    val name: String,
    val live: String?,             // "Live", in green
    val state: String?,            // any other state
    val shortState: String?,       // the same in at most two short lines
    val programmeLabel: String,
    val programmeTime: String?,
    val programmeShortTime: String?, // without AM and PM
    val programme: String?,
    val next: String?,
    val offersPlay: Boolean,
    val button: String,
    val look: WidgetLook,
)

fun widgetModel(radio: RadioState, details: Details, texts: RadioTexts, appearance: Appearance): WidgetModel {
    val offersPlay = texts.offersPlay(radio)
    val shown = details.takeUnless { offersPlay } // old programme data never stays on a silent widget
    val now = shown?.programme?.now
    val playing = radio.phase == Phase.PLAYING
    return WidgetModel(
        name = texts.appName,
        live = texts.state(radio).takeIf { playing },
        state = texts.state(radio).takeUnless { playing },
        shortState = texts.shortState(radio).takeUnless { playing },
        programmeLabel = texts[R.string.scheduled],
        programmeTime = now?.let(texts::range),
        programmeShortTime = now?.let(texts::shortRange),
        programme = now?.title,
        next = shown?.programme?.next?.let {
            // The signs U+2067 and U+2069 keep the Arabic title in one piece in both languages.
            "${texts.startOf(it)}  \u2067${it.title}\u2069"
        },
        offersPlay = offersPlay,
        button = if (offersPlay) texts.play else texts.stop,
        look = WidgetLook(texts.rightToLeft, appearance),
    )
}
