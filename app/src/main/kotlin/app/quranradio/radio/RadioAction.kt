// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

sealed interface RadioAction {
    data class Connect(val source: StreamSource) : RadioAction // replaces any connection, starts unmuted
    data class SetMuted(val muted: Boolean) : RadioAction
    data object Disconnect : RadioAction
    data object Hold : RadioAction             // loads the official stream without a sound, so that Connect sounds at once
    data object RequestFocus : RadioAction     // answers with FocusResult
    data object AbandonFocus : RadioAction
    data object PauseCarPlay : RadioAction     // through DiPlay's media session
    data object SendPauseKey : RadioAction     // only without notification access
    data object CheckSound : RadioAction       // answers with SoundCheck
    data class StartTimer(val timer: Timer, val delayMs: Long) : RadioAction // replaces a running one
    data class CancelTimer(val timer: Timer) : RadioAction
    data object EndService : RadioAction
    data class Log(val text: String) : RadioAction
}
