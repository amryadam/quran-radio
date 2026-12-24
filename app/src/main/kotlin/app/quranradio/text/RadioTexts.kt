// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.text

import android.content.Context
import app.quranradio.R
import app.quranradio.radio.EndReason
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioState

/** The texts of the notification. Task 23 adds the app's own language and all other texts. */
class RadioTexts private constructor(val context: Context) {
    operator fun get(id: Int): String = context.getString(id)

    val appName get() = this[R.string.app_name]
    val play get() = this[R.string.play]
    val stop get() = this[R.string.stop]

    /** The large button is Play when the radio is not wanted, and while it waits for CarPlay music. */
    fun offersPlay(state: RadioState) = !state.wanted || state.phase == Phase.YIELDED

    fun state(state: RadioState): String = this[
        when (state.phase) {
            Phase.STOPPED -> R.string.state_stopped
            Phase.GAVE_WAY ->
                if (state.end == EndReason.CARPLAY_MUSIC) R.string.state_gave_way_carplay
                else R.string.state_gave_way_other
            Phase.YIELDED -> if (state.pauseFailed) R.string.state_pause_failed else R.string.state_yielded
            Phase.CHECKING_SOUND -> R.string.state_paused
            Phase.WAITING_FOR_INTERNET -> R.string.state_waiting_internet
            Phase.WAITING_FOR_QUIET -> R.string.state_waiting_quiet
            Phase.PAUSING_CARPLAY -> R.string.state_pausing_carplay
            Phase.INTERRUPTED -> when {
                state.callMutes -> R.string.state_paused_call
                state.guidanceMutes -> R.string.state_paused_directions
                else -> R.string.state_paused
            }
            Phase.RETRYING -> R.string.state_retrying
            Phase.CONNECTING -> R.string.state_connecting
            Phase.PLAYING -> R.string.state_live
        }
    ]

    companion object {
        fun of(context: Context) = RadioTexts(context)
    }
}
