// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.FakeRadio.Companion.access
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.Hold
import app.quranradio.radio.RadioAction.PauseCarPlay
import app.quranradio.radio.RadioAction.RequestFocus
import app.quranradio.radio.RadioAction.SetMuted
import app.quranradio.radio.StreamSource.OFFICIAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A call or an assistant is over only after 5 quiet seconds, in every state.
 * The player of a call goes and comes back in each gap without sound.
 */
class CallTest {
    private val radio = FakeRadio()

    private fun callOf(ms: Long) {
        radio.voice(call = true)
        radio.advance(ms)
        radio.voice(call = false)
    }

    private fun assertSilentFor(ms: Long) {
        assertFalse(radio.audible)
        radio.advance(ms - 1)
        assertFalse("audible before $ms ms", radio.audible)
        assertFalse("asked before $ms ms", RequestFocus in radio.actions)
        radio.advance(1)
    }

    @Test fun aMutedRadioIsBackAfterFiveQuietSeconds() {
        radio.playing()
        callOf(10_000)
        assertSilentFor(5_000)
        assertEquals(listOf<RadioAction>(SetMuted(true), SetMuted(false)), radio.done())
        assertEquals(Phase.PLAYING, radio.phase)
        assertEquals(setOf(Timer.STEADY), radio.timers)
    }

    @Test fun aRadioThatIsKeptReadyInALongCallSoundsAfterFiveQuietSeconds() {
        radio.playing()
        callOf(300_000)
        assertSilentFor(5_000)
        assertEquals(listOf(SetMuted(true), Hold, Connect(OFFICIAL)), radio.done())
    }

    /** A stream that failed during the call is loaded again as soon as the voice is gone. */
    @Test fun theEndOfACallLoadsAFailedStreamBeforeItMaySound() {
        radio.playing()
        radio.voice(call = true)
        radio.fail()
        assertFalse(radio.ready)
        radio.voice(call = false)
        assertTrue(radio.ready)
        assertSilentFor(5_000)
        assertEquals(listOf(SetMuted(true), Disconnect, Hold, Connect(OFFICIAL)), radio.done())
    }

    @Test fun aCallWithGapsIsNeverInterrupted() {
        radio.playing()
        repeat(20) {
            callOf(3_000)
            assertSilentFor(4_999)
            assertEquals(Phase.INTERRUPTED, radio.phase)
        }
        radio.advance(1)
        assertTrue(radio.audible)
    }

    @Test fun afterTheCallTheAudioModeIsWaitedForWithoutALimit() {
        radio.playing()
        radio.inCall = true
        callOf(10_000)
        assertSilentFor(3_600_000)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.inCall = false
        assertSilentFor(5_000) // the first normal look only starts the five quiet seconds
        radio.advance(5_000)
        assertTrue(radio.audible)
    }

    @Test fun aGainDoesNotShortenTheFiveSeconds() {
        radio.playing()
        radio.focus(FocusChange.LOSS_TRANSIENT)
        callOf(10_000)
        radio.advance(1_000)
        radio.focus(FocusChange.GAIN)
        assertSilentFor(4_000)
        assertTrue(radio.audible)
    }

    @Test fun aNavigationVoiceThatEndsInTheGapDoesNotEndTheCall() {
        radio.playing()
        radio.voice(call = true, guidance = true)
        radio.voice(guidance = true)
        radio.advance(1_000)
        radio.voice()
        assertSilentFor(4_000)
        assertTrue(radio.audible)
    }

    @Test fun aTapDuringTheFiveSecondsIsNotEarlier() {
        radio.playing()
        callOf(10_000)
        radio.advance(1_000)
        radio.play()
        assertSilentFor(4_000)
        assertTrue(radio.audible)
    }

    @Test fun stopAndPlayDuringTheFiveSecondsAreNotEarlier() {
        radio.playing()
        callOf(10_000)
        radio.advance(1_000)
        radio.send(RadioEvent.Stop)
        assertEquals(Phase.STOPPED, radio.phase)
        assertTrue(radio.timers.isEmpty())
        radio.play()
        assertEquals(Phase.INTERRUPTED, radio.phase)
        assertSilentFor(4_000)
        assertTrue(radio.audible)
    }

    @Test fun aStartLongAfterStopDoesNotRememberTheCall() {
        radio.playing()
        callOf(10_000)
        radio.send(RadioEvent.Stop)
        radio.advance(5_000)
        radio.play()
        assertTrue(radio.audible)
    }

    @Test fun aDriversStartWaitsForTheEndOfAllGaps() {
        radio.play(voice = VoiceSnapshot(callOrAssistant = true))
        repeat(3) {
            radio.voice(call = false)
            assertSilentFor(4_999)
            radio.voice(call = true)
            radio.advance(60_000)
        }
        radio.voice(call = false)
        assertSilentFor(5_000)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun anAutomaticStartWaitsForFiveQuietSeconds() {
        radio.play(StartKind.AUTOMATIC, voice = VoiceSnapshot(callOrAssistant = true))
        radio.advance(20_000)
        radio.voice(call = false)
        assertSilentFor(5_000)
        assertTrue(radio.audible)
    }

    @Test fun theReturnAfterCarPlayMusicWaitsForFiveQuietSeconds() {
        radio.yielded()
        radio.carPlayPauses()
        callOf(60_000)
        assertSilentFor(5_000)
        assertTrue(radio.audible)
    }

    @Test fun missingInternetDoesNotShortenTheFiveSeconds() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.voice(call = true)
        radio.advance(3_000)
        radio.voice(call = false)
        radio.send(RadioEvent.NetworkLost)
        radio.advance(1_000)
        radio.send(RadioEvent.NetworkAvailable)
        assertSilentFor(4_000)
        assertTrue(radio.audible)
    }

    /** The end of the wait after a loss must not come early because the wait after a call ends. */
    @Test fun theEndOfACallDoesNotJudgeALossEarly() {
        radio.playing()
        callOf(1_000)
        radio.advance(4_000)
        radio.focus(FocusChange.LOSS)
        radio.advance(2_999)
        assertEquals(Phase.CHECKING_SOUND, radio.phase)
    }

    @Test fun carPlayThatPausesForACallDoesNotStartTheRadioInItsGaps() {
        radio.play(sessions = access(carPlayPlaying = true))
        radio.voice(call = true)
        radio.carPlayPauses()
        radio.voice(call = false)
        assertSilentFor(5_000)
        assertEquals(listOf(PauseCarPlay, RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    /** A look at the audio mode counts wherever it comes from, here from a tap on Play. */
    @Test fun aCallSeenWithATapSilencesARadioThatPlays() {
        radio.playing()
        radio.inCall = true
        radio.play()
        assertFalse(radio.audible)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.inCall = false
        radio.advance(10_000)
        assertTrue(radio.audible)
    }

    @Test fun aLongCallCostsNoTimer() {
        radio.playing()
        radio.voice(call = true)
        radio.advance(60_000)
        assertTrue(radio.timers.isEmpty())
        radio.actions.clear()
        radio.advance(3_600_000)
        assertTrue(radio.actions.isEmpty())
    }
}
