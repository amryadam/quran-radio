// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

sealed interface RadioEvent {
    data class Play(
        val kind: StartKind,
        val sessions: SessionSnapshot,
        val voice: VoiceSnapshot,
        val musicActive: Boolean,
        val inCall: Boolean,                 // Android's audio mode is not normal
        val resumeAfterCarPlay: Boolean,
    ) : RadioEvent
    data class ResumeSettingChanged(val on: Boolean) : RadioEvent
    data object Stop : RadioEvent
    data object NetworkAvailable : RadioEvent
    data object NetworkLost : RadioEvent
    data class FocusResult(val result: FocusAnswer) : RadioEvent
    data class FocusChanged(val change: FocusChange) : RadioEvent
    data class SessionsChanged(val sessions: SessionSnapshot) : RadioEvent
    data class VoiceChanged(val voice: VoiceSnapshot) : RadioEvent
    data class SoundCheck(val musicActive: Boolean, val inCall: Boolean) : RadioEvent
    data object PlayerReady : RadioEvent     // sound is coming out
    data object PlayerBuffering : RadioEvent // playback ran dry
    data class PlayerFailed(val message: String) : RadioEvent
    data class TimerFired(val timer: Timer) : RadioEvent
}

enum class FocusAnswer { GRANTED, DELAYED, FAILED }
enum class FocusChange { GAIN, LOSS, LOSS_TRANSIENT, LOSS_TRANSIENT_CAN_DUCK }

enum class Timer {
    LOSS_CHECK, CALL_END, QUIET, SOUND_CHECK, OTHER_SOUND_LIMIT, CARPLAY_PAUSE, GUIDANCE_LIMIT,
    MUTE_LIMIT, RECOVERY, STALL, STEADY, RETRY
}
