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

    /** The player that took the focus was seen, and it has ended. */
    private fun interrupted() = radio.apply {
        interruptedByNobody()
        voice(other = true)
        voice()
        actions.clear()
    }

    /** Nothing that Android shows explains the loss. */
    private fun interruptedByNobody() = radio.apply {
        playing()
        focus(FocusChange.LOSS_TRANSIENT)
        actions.clear()
    }

    private val signs = mapOf<String, FakeRadio.(Boolean) -> Unit>(
        "a call" to { voice(call = it) },
        "a navigation voice" to { voice(guidance = it) },
        "a player of music" to { voice(media = it) },
        "a player of another kind" to { voice(other = it) },
        "CarPlay music" to { sessions(access(carPlayPresent = true, carPlayPlaying = it)) },
        "another app" to { sessions(access(otherPlaying = it)) },
        "active music" to { musicActive = it },
        "the audio mode" to { inCall = it },
    )

    @Test fun afterEachSignOfALossTheRadioAsksWhenItHasEnded() = signs.forEach { (name, sign) ->
        val fresh = FakeRadio().playing()
        fresh.focus(FocusChange.LOSS_TRANSIENT)
        fresh.sign(true)
        fresh.advance(20_000)
        assertFalse(name, RequestFocus in fresh.actions)
        fresh.sign(false)
        fresh.advance(9_999)
        assertFalse(name, RequestFocus in fresh.actions)
        fresh.advance(10_000)
        assertTrue(name, RequestFocus in fresh.actions)
        assertEquals(name, Phase.CONNECTING, fresh.phase)
    }

    /** A navigation voice is not here: it is ignored after 30 s. */
    @Test fun nothingIsTakenFromSomebodyWhoStillSounds() = (signs - "a navigation voice").forEach { (name, sign) ->
        val fresh = FakeRadio().playing()
        fresh.focus(FocusChange.LOSS_TRANSIENT)
        fresh.sign(true)
        fresh.advance(3_600_000)
        assertFalse(name, RequestFocus in fresh.actions)
        assertFalse(name, fresh.state.needsTap)
        assertEquals(name, Phase.INTERRUPTED, fresh.phase)
    }

    @Test fun aSignFromBeforeTheLossCountsWhileItLasts() {
        radio.playing()
        radio.voice(other = true)
        radio.focus(FocusChange.LOSS_TRANSIENT)
        radio.voice()
        radio.advance(16_000)
        assertEquals(1, requests())
    }

    @Test fun aLossThatNothingExplainsIsLeftToTheDriver() {
        interruptedByNobody()
        radio.advance(15_999)
        assertFalse(radio.state.needsTap)
        radio.advance(1)
        assertTrue(radio.state.needsTap)
        assertTrue("it costs nothing", radio.timers.isEmpty())
        radio.advance(3_600_000)
        assertEquals(0, requests())
        assertEquals(Phase.INTERRUPTED, radio.phase)
    }

    @Test fun aLateGainStillBringsTheRadioBack() {
        interruptedByNobody()
        radio.advance(3_600_000)
        radio.focus(FocusChange.GAIN)
        assertEquals(Phase.CONNECTING, radio.phase)
        assertFalse(radio.state.needsTap)
    }

    @Test fun oneTapIsEnoughWhenNothingExplainsTheLoss() {
        interruptedByNobody()
        radio.advance(60_000)
        radio.play()
        assertEquals(1, requests())
        assertEquals(Phase.CONNECTING, radio.phase)
        assertFalse(radio.state.needsTap)
    }

    @Test fun afterARefusedTapTheDriverCanTapAgain() {
        interruptedByNobody()
        radio.advance(60_000)
        radio.focusAnswer = FocusAnswer.FAILED
        radio.play()
        radio.advance(60_000)
        assertEquals(1, requests())
        assertTrue(radio.state.needsTap)
    }

    @Test fun aTapThatShowsACallWaitsForItsEnd() {
        interruptedByNobody()
        radio.advance(60_000)
        radio.inCall = true
        radio.play()
        assertFalse(radio.state.needsTap)
        radio.advance(60_000)
        assertEquals(0, requests())
        radio.inCall = false
        radio.advance(16_000)
        assertEquals("the call explains the loss", 1, requests())
    }

    @Test fun aLateSignExplainsTheLossToo() {
        interruptedByNobody()
        radio.advance(60_000)
        radio.voice(other = true)
        assertFalse(radio.state.needsTap)
        radio.advance(60_000)
        assertEquals(0, requests())
        radio.voice()
        radio.advance(11_000)
        assertEquals(1, requests())
    }

    @Test fun eachLossNeedsItsOwnSign() {
        interrupted()
        radio.advance(16_000)
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
        radio.focus(FocusChange.LOSS_TRANSIENT)
        radio.advance(60_000)
        assertEquals(1, requests())
        assertTrue(radio.state.needsTap)
    }

    @Test fun aDelayedStartThatNothingExplainsIsLeftToTheDriver() {
        radio.focusAnswer = FocusAnswer.DELAYED
        radio.play()
        radio.advance(3_600_000)
        assertEquals(1, requests())
        assertTrue(radio.state.needsTap)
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
        radio.voice(other = true)
        radio.voice()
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
