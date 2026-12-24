// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

enum class StartKind { DRIVER, AUTOMATIC }
enum class Focus { NONE, DELAYED, HELD, LOST_FOR_NOW, CHECKING }
enum class Gate { NONE, OTHER_SOUND, CARPLAY_PAUSE, CARPLAY_MUSIC }
enum class PlayerPhase { IDLE, CONNECTING, PLAYING, RETRY_WAIT }
enum class EndReason { DRIVER, CARPLAY_MUSIC, OTHER_APP }

enum class Phase {
    STOPPED, GAVE_WAY, YIELDED, CHECKING_SOUND, WAITING_FOR_INTERNET, WAITING_FOR_QUIET,
    PAUSING_CARPLAY, INTERRUPTED, RETRYING, CONNECTING, PLAYING
}

data class SessionSnapshot(
    val access: Boolean = false,              // notification access is granted
    val carPlayPresent: Boolean = false,      // DiPlay has an active session
    val carPlayAppearedAtMs: Long? = null,    // null if it was there when the watch started
    val carPlayPlaying: Boolean = false,
    val otherPlaying: Boolean = false,        // any other app's session is playing
)

data class VoiceSnapshot(
    val callOrAssistant: Boolean = false,
    val guidance: Boolean = false,
)

data class RadioState(
    val wanted: Boolean = false,
    val end: EndReason = EndReason.DRIVER,    // why it is not wanted
    val start: StartKind = StartKind.DRIVER,
    val online: Boolean = false,
    val focus: Focus = Focus.NONE,
    val gate: Gate = Gate.NONE,               // what a start is waiting for
    val player: PlayerPhase = PlayerPhase.IDLE,
    val source: StreamSource = StreamSource.OFFICIAL,
    val otherStreamTried: Boolean = false,    // the other stream already failed in this round
    val failedRounds: Int = 0,
    val sessions: SessionSnapshot = SessionSnapshot(),
    val voice: VoiceSnapshot = VoiceSnapshot(),
    val inCall: Boolean = false,              // a look at the audio mode saw a call, less than 5 quiet seconds ago
    val modeNormalSinceMs: Long? = null,      // the first normal look after that call
    val silentSinceMs: Long? = null,          // the first silent look since a gain is missing
    val afterCarPlay: Boolean = false,        // gave way to CarPlay music and has not come back yet
    val guidanceIgnored: Boolean = false,     // a guidance player that is open but taken as silent
    val lossAtMs: Long? = null,               // set from a loss until focus is held again
    val carPlayPlayedSinceLoss: Boolean = false, // DiPlay's session was playing at some time after the loss
    val reclaimTimesMs: List<Long> = emptyList(), // automatic reclaims in the last 10 minutes
    val resumeAfterCarPlay: Boolean = true,   // the driver's setting
    val pauseFailed: Boolean = false,         // CarPlay did not pause when the driver tapped Play
    val resumedAtMs: Long? = null,            // last automatic return after CarPlay music
    val shortResumesMs: List<Long> = emptyList(), // returns lost again within 10 s, in the last 10 minutes
) {
    val callMutes: Boolean
        get() = voice.callOrAssistant || inCall

    val guidanceMutes: Boolean
        get() = voice.guidance && !guidanceIgnored

    val muted: Boolean
        get() = callMutes || guidanceMutes ||
            focus == Focus.LOST_FOR_NOW || focus == Focus.DELAYED || focus == Focus.CHECKING

    /** Nothing else is heard, as far as events can tell. The audio mode is looked at separately. */
    val quiet: Boolean
        get() = !sessions.carPlayPlaying && !sessions.otherPlaying && !voice.callOrAssistant && !guidanceMutes

    /** The focus is lost for a moment and nobody can be heard, so the gain should come now. */
    val gainIsDue: Boolean
        get() = wanted && online && (focus == Focus.LOST_FOR_NOW || focus == Focus.DELAYED) && quiet

    val phase: Phase
        get() = when {
            !wanted && end == EndReason.DRIVER -> Phase.STOPPED
            !wanted -> Phase.GAVE_WAY
            gate == Gate.CARPLAY_MUSIC -> Phase.YIELDED
            focus == Focus.CHECKING -> Phase.CHECKING_SOUND
            !online -> Phase.WAITING_FOR_INTERNET
            gate == Gate.CARPLAY_PAUSE -> Phase.PAUSING_CARPLAY
            gate == Gate.OTHER_SOUND -> Phase.WAITING_FOR_QUIET
            muted -> Phase.INTERRUPTED
            player == PlayerPhase.RETRY_WAIT -> Phase.RETRYING
            player == PlayerPhase.PLAYING && focus == Focus.HELD -> Phase.PLAYING
            else -> Phase.CONNECTING
        }
}
