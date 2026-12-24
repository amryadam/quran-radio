// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.FakeRadio.Companion.access
import app.quranradio.radio.RadioAction.PauseCarPlay
import app.quranradio.radio.RadioAction.RequestFocus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Firmware that takes the focus for a moment and never gives it back. */
class RecoveryTest {
    private val radio = FakeRadio()

    private fun requests() = radio.actions.count { it == RequestFocus }

    private fun interrupted() = radio.apply {
        playing()
        focus(FocusChange.LOSS_TRANSIENT)
        actions.clear()
    }

    /** 5 s until our own player is closed, one second for that, and then 10 s without any sound. */
    @Test fun withoutAGainTheRadioAsksAgainAfterTenSilentSeconds() {
        interrupted()
        radio.advance(15_999)
        assertEquals(0, requests())
        assertEquals("our own player would count as music", PlayerPhase.IDLE, radio.state.player)
        radio.advance(1)
        assertEquals(1, requests())
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
        assertFalse(Timer.RECOVERY in radio.timers)
    }

    @Test fun aGainInTimeKeepsThePlayer() {
        interrupted()
        radio.advance(4_999)
        radio.focus(FocusChange.GAIN)
        assertEquals(Phase.PLAYING, radio.phase)
        assertFalse(RadioAction.Disconnect in radio.actions)
        radio.advance(60_000)
        assertEquals(0, requests())
    }

    @Test fun aRefusalStartsTheTenSecondsAgain() {
        interrupted()
        radio.focusAnswer = FocusAnswer.FAILED
        radio.advance(16_000)
        assertEquals(1, requests())
        assertEquals("the radio does not give up", Phase.INTERRUPTED, radio.phase)
        radio.advance(9_999)
        assertEquals(1, requests())
        radio.focusAnswer = FocusAnswer.GRANTED
        radio.advance(1)
        assertEquals(2, requests())
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aRequestThatIsOnlyDelayedDoesNotStaySilentForEver() {
        radio.focusAnswer = FocusAnswer.DELAYED
        radio.play()
        radio.focusAnswer = FocusAnswer.GRANTED
        radio.advance(11_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aLongCallCostsNoLookAndIsWaitedFor() {
        interrupted()
        radio.voice(call = true)
        radio.advance(60_000)
        radio.actions.clear()
        radio.advance(3_600_000)
        assertTrue(radio.actions.isEmpty())
        radio.voice(call = false)
        radio.advance(10_999)
        assertEquals(0, requests())
        radio.advance(1)
        assertEquals(1, requests())
    }

    @Test fun aLongCallSeenOnlyThroughTheAudioModeIsWaitedFor() {
        interrupted()
        radio.inCall = true
        radio.advance(3_600_000)
        assertEquals(0, requests())
        radio.inCall = false
        radio.advance(9_999)
        assertEquals(0, requests())
        radio.advance(5_001)
        assertEquals(1, requests())
    }

    @Test fun aCallWithPausesIsOneCall() {
        interrupted()
        repeat(20) {
            radio.voice(call = true)
            radio.advance(20_000)
            radio.voice(call = false)
            radio.advance(9_000)
        }
        assertEquals(0, requests())
        radio.advance(2_000)
        assertEquals(1, requests())
    }

    @Test fun activeMusicAndPlayingSessionsHoldItBack() {
        interrupted()
        radio.musicActive = true
        radio.advance(120_000)
        radio.sessions(access(otherPlaying = true))
        radio.musicActive = false
        radio.advance(120_000)
        assertEquals(0, requests())
        radio.sessions(access())
        radio.advance(11_000)
        assertEquals(1, requests())
    }

    @Test fun directionsDuringItStartTheTenSecondsAgain() {
        interrupted()
        radio.advance(14_000)
        radio.voice(guidance = true)
        radio.advance(5_000)
        radio.voice(guidance = false)
        radio.advance(10_999)
        assertEquals(0, requests())
        radio.advance(1)
        assertEquals(1, requests())
    }

    @Test fun directionsThatNeverCloseAreIgnoredAfterThirtySeconds() {
        interrupted()
        radio.voice(guidance = true)
        radio.advance(30_000 + 11_000)
        assertEquals(1, requests())
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun withoutInternetNothingIsLookedAt() {
        interrupted()
        radio.send(RadioEvent.NetworkLost)
        assertTrue(radio.timers.isEmpty())
        radio.send(RadioEvent.NetworkAvailable)
        radio.advance(11_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aTapOnPlayAsksAtOnce() {
        interrupted()
        radio.play()
        assertEquals(1, requests())
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun aTapOnPlayAlsoPausesCarPlayAndPassesOpenDirections() {
        interrupted()
        radio.play(sessions = access(carPlayPlaying = true), voice = VoiceSnapshot(guidance = true))
        assertTrue(PauseCarPlay in radio.actions)
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun aTapOnPlayDuringACallWaits() {
        interrupted()
        radio.play(voice = VoiceSnapshot(callOrAssistant = true))
        radio.voice(call = false)
        radio.inCall = true
        radio.play()
        assertEquals(0, requests())
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.inCall = false
        radio.focus(FocusChange.GAIN)
        assertEquals("the call is not over yet", Phase.INTERRUPTED, radio.phase)
        radio.advance(10_000)
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun aTapOnPlayAfterACallWaitsForTheFiveQuietSeconds() {
        radio.inCall = true
        radio.play()
        radio.advance(20_000)
        radio.inCall = false
        radio.play()
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.advance(10_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anAutomaticStartIsNoTap() {
        interrupted()
        radio.play(StartKind.AUTOMATIC)
        assertEquals(0, requests())
    }
}
