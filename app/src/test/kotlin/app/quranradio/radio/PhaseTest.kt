// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test for each row of "Phases", built from the last row up, so that each row also beats those below it. */
class PhaseTest {
    private val playing = RadioState(
        wanted = true, online = true, focus = Focus.HELD, player = PlayerPhase.PLAYING,
    )
    private val connecting = playing.copy(player = PlayerPhase.CONNECTING)
    private val retrying = playing.copy(player = PlayerPhase.RETRY_WAIT)
    private val interrupted = retrying.copy(voice = VoiceSnapshot(callOrAssistant = true))
    private val waitingForQuiet = interrupted.copy(gate = Gate.OTHER_SOUND)
    private val pausingCarPlay = interrupted.copy(gate = Gate.CARPLAY_PAUSE)
    private val offline = pausingCarPlay.copy(online = false)
    private val checking = offline.copy(focus = Focus.CHECKING)
    private val yielded = checking.copy(gate = Gate.CARPLAY_MUSIC)

    @Test fun row11Playing() = assertEquals(Phase.PLAYING, playing.phase)

    @Test fun row10ConnectingWhilePlayerConnects() = assertEquals(Phase.CONNECTING, connecting.phase)

    @Test fun row10ConnectingWhileFocusIsRequested() =
        assertEquals(Phase.CONNECTING, RadioState(wanted = true, online = true).phase)

    @Test fun row9Retrying() = assertEquals(Phase.RETRYING, retrying.phase)

    @Test fun row8Interrupted() = assertEquals(Phase.INTERRUPTED, interrupted.phase)

    @Test fun row7WaitingForQuiet() = assertEquals(Phase.WAITING_FOR_QUIET, waitingForQuiet.phase)

    @Test fun row6PausingCarPlay() = assertEquals(Phase.PAUSING_CARPLAY, pausingCarPlay.phase)

    @Test fun row5WaitingForInternet() = assertEquals(Phase.WAITING_FOR_INTERNET, offline.phase)

    @Test fun row4CheckingSound() = assertEquals(Phase.CHECKING_SOUND, checking.phase)

    @Test fun row3Yielded() = assertEquals(Phase.YIELDED, yielded.phase)

    @Test fun row2GaveWay() {
        listOf(EndReason.CARPLAY_MUSIC, EndReason.OTHER_APP).forEach {
            assertEquals(Phase.GAVE_WAY, yielded.copy(wanted = false, end = it).phase)
        }
    }

    @Test fun row1StoppedByDriverOrNeverStarted() {
        assertEquals(Phase.STOPPED, yielded.copy(wanted = false, end = EndReason.DRIVER).phase)
        assertEquals(Phase.STOPPED, RadioState().phase)
    }

    @Test fun everyMuteReasonIsEnough() {
        assertTrue(playing.copy(focus = Focus.LOST_FOR_NOW).muted)
        assertTrue(playing.copy(focus = Focus.DELAYED).muted)
        assertTrue(playing.copy(focus = Focus.CHECKING).muted)
        assertTrue(playing.copy(voice = VoiceSnapshot(callOrAssistant = true)).muted)
        assertTrue(playing.copy(voice = VoiceSnapshot(guidance = true)).muted)
        assertFalse(playing.copy(voice = VoiceSnapshot(guidance = true), guidanceIgnored = true).muted)
        assertFalse(playing.muted)
    }
}
