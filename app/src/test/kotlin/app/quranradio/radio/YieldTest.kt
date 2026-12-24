// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.FakeRadio.Companion.access
import app.quranradio.radio.FakeRadio.Companion.noAccess
import app.quranradio.radio.RadioAction.AbandonFocus
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.EndService
import app.quranradio.radio.RadioAction.Hold
import app.quranradio.radio.RadioAction.RequestFocus
import app.quranradio.radio.StreamSource.OFFICIAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test for each row of the "After CarPlay music" table, and for each part of "quiet". */
class YieldTest {
    private val radio = FakeRadio()

    private fun assertStillWaiting() {
        assertEquals(Phase.YIELDED, radio.phase)
        assertFalse(RequestFocus in radio.actions)
    }

    private fun assertEndedForCarPlay() {
        assertEquals(Phase.GAVE_WAY, radio.phase)
        assertEquals(EndReason.CARPLAY_MUSIC, radio.state.end)
        assertTrue(EndService in radio.actions)
        assertTrue(radio.timers.isEmpty())
    }

    @Test fun withTheSettingOffItEnds() {
        radio.resumeAfterCarPlay = false
        radio.playing()
        radio.carPlayMusicStarts()
        assertEndedForCarPlay()
    }

    @Test fun yieldingKeepsTheServiceAndGivesUpTheRest() {
        radio.playing()
        radio.carPlayMusicStarts()
        assertTrue(radio.state.wanted)
        assertEquals(Focus.NONE, radio.state.focus)
        assertEquals(PlayerPhase.IDLE, radio.state.player)
        assertFalse(EndService in radio.actions)
        assertEquals(listOf(Hold, AbandonFocus), radio.done().takeLast(2))
    }

    @Test fun aLongWaitCostsNoTimerAndKeepsTheStreamReady() {
        radio.yielded()
        radio.advance(3 * 3_600_000)
        assertStillWaiting()
        assertTrue(radio.ready)
        assertTrue(radio.timers.isEmpty())
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun itComesBackOneSecondAfterTheMusic() {
        radio.yielded()
        radio.advance(60_000)
        radio.carPlayPauses()
        radio.advance(999)
        assertStillWaiting()
        assertTrue(radio.ready)
        radio.advance(1)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
        assertEquals(radio.nowMs, radio.state.resumedAtMs)
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun itComesBackWhenDiPlaysSessionIsGone() {
        radio.yielded()
        radio.sessions(access())
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aNewSongWithinOneSecondStartsTheWaitAgain() {
        radio.yielded()
        radio.carPlayPauses()
        radio.advance(600)
        radio.sessions(access(carPlayPlaying = true))
        assertFalse(Timer.QUIET in radio.timers)
        radio.advance(180_000)
        assertStillWaiting()
        radio.carPlayPauses()
        radio.advance(999)
        assertStillWaiting()
        radio.advance(1)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aFurtherChangeThatStaysQuietDoesNotRestartTheTimer() {
        radio.yielded()
        radio.carPlayPauses()
        radio.advance(600)
        radio.sessions(access())
        radio.advance(400)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aCallOrSiriHoldsItBack() {
        radio.yielded()
        radio.carPlayPauses()
        radio.advance(600)
        radio.voice(call = true)
        radio.advance(300_000)
        assertStillWaiting()
        radio.voice(call = false)
        radio.advance(4_999)
        assertStillWaiting()
        radio.advance(1)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    /**
     * Android 9 counts a navigation stream as active music, also one that gives only silence.
     * The voice is ignored after 30 s, but the radio stays on the safe side until the stream closes.
     */
    @Test fun anOpenNavigationStreamHoldsItBackUntilItCloses() {
        radio.yielded()
        radio.voice(guidance = true)
        radio.musicActive = true
        radio.sessions(access())
        radio.advance(3_600_000)
        assertStillWaiting()
        assertTrue(radio.state.guidanceIgnored)
        radio.voice()
        radio.musicActive = false
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aNavigationStreamThatWasOpenBeforeYieldingHoldsItBackToo() {
        radio.playing()
        radio.voice(guidance = true)
        radio.musicActive = true
        radio.carPlayMusicStarts()
        radio.sessions(access())
        radio.advance(3_600_000)
        assertStillWaiting()
        radio.play()
        assertEquals("a tap does not wait for it", Phase.CONNECTING, radio.phase)
    }

    @Test fun anotherAppHoldsItBack() {
        radio.yielded()
        radio.sessions(access(carPlayPresent = true, otherPlaying = true))
        radio.advance(300_000)
        assertStillWaiting()
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aPlayerOfAnotherKindHoldsItBack() {
        radio.yielded()
        radio.carPlayPauses()
        radio.voice(other = true)
        radio.advance(300_000)
        assertStillWaiting()
        assertTrue(radio.timers.isEmpty())
        radio.voice()
        radio.advance(999)
        assertStillWaiting()
        radio.advance(1)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    /** Active music decides about music tracks: DiPlay may leave its own open without any sound in it. */
    @Test fun anOpenMusicTrackThatGivesNoSoundDoesNotHoldItBack() {
        radio.yielded()
        radio.voice(media = true)
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aCallSeenOnlyThroughTheAudioModeHoldsItBack() {
        radio.yielded()
        radio.inCall = true
        radio.carPlayPauses()
        radio.advance(300_000)
        assertStillWaiting()
        assertEquals(setOf(Timer.QUIET), radio.timers)
        radio.inCall = false
        radio.advance(5_000)
        assertStillWaiting() // the first normal look only starts the five quiet seconds
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    /** An app without a media session, while CarPlay is not there. */
    @Test fun activeMusicThatNoSessionShowsHoldsItBack() {
        radio.yielded()
        radio.musicActive = true
        radio.sessions(access())
        radio.advance(500_000)
        assertStillWaiting()
        assertEquals(setOf(Timer.QUIET), radio.timers)
        radio.musicActive = false
        radio.advance(1_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    /** Seen in the car: DiPlay says "paused" at once, but its silent track stays open for 6 s more. */
    @Test fun diPlaysTrackThatIsStillOpenDoesNotDelayTheReturn() {
        radio.yielded()
        radio.musicActive = true
        radio.voice(media = true)
        radio.carPlayPauses()
        radio.advance(1_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun activeMusicAlsoCountsWhenTheReturnHadToWaitForInternet() {
        radio.yielded()
        radio.send(RadioEvent.NetworkLost)
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.WAITING_FOR_INTERNET, radio.phase)
        radio.sessions(access())
        radio.musicActive = true
        radio.send(RadioEvent.NetworkAvailable)
        radio.advance(600_000)
        assertStillWaiting()
        radio.musicActive = false
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    private fun shortReturn() {
        radio.carPlayPauses()
        radio.advance(1_000)
        assertEquals(Phase.CONNECTING, radio.phase)
        radio.advance(9_999 - 3_000)
        radio.carPlayMusicStarts()
    }

    /** Somebody who opens one short video after the other must not end the radio for good. */
    @Test fun afterThreeShortReturnsItWaitsForThirtySeconds() {
        radio.yielded()
        repeat(3) {
            shortReturn()
            assertEquals(Phase.YIELDED, radio.phase)
        }
        radio.carPlayPauses()
        radio.advance(29_999)
        assertEquals(Phase.YIELDED, radio.phase)
        radio.advance(1)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun shortReturnsOlderThanTenMinutesDoNotCount() {
        radio.yielded()
        shortReturn()
        shortReturn()
        radio.advance(600_000)
        shortReturn()
        radio.carPlayPauses()
        radio.advance(1_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aReturnThatLastedTenSecondsIsNotShort() {
        radio.yielded()
        repeat(4) {
            radio.carPlayPauses()
            radio.advance(1_000 + 10_000)
            radio.carPlayMusicStarts()
            assertEquals(Phase.YIELDED, radio.phase)
        }
        assertTrue(radio.state.shortResumesMs.isEmpty())
    }

    @Test fun aRefusedRequestAfterAReturnGivesWay() {
        radio.yielded()
        radio.focusAnswer = FocusAnswer.FAILED
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.GAVE_WAY, radio.phase)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
    }

    @Test fun theNetworkOnlyChangesOnlineAndTheStreamThatIsKeptReady() {
        radio.yielded()
        val before = radio.state
        radio.send(RadioEvent.NetworkLost)
        assertEquals(before.copy(online = false), radio.state)
        assertFalse(radio.ready)
        radio.send(RadioEvent.NetworkAvailable)
        assertEquals(before, radio.state)
        assertTrue(radio.ready)
        assertEquals(listOf(Disconnect, Hold), radio.done())
    }

    @Test fun aTapDuringTheWaitUsesTheStreamThatIsReady() {
        radio.yielded()
        radio.play(sessions = access(carPlayPlaying = true))
        assertEquals(Phase.PAUSING_CARPLAY, radio.phase)
        assertTrue(radio.ready)
        radio.carPlayPauses()
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    @Test fun comingBackWithoutInternetWaitsForItWithoutFocus() {
        radio.yielded()
        radio.send(RadioEvent.NetworkLost)
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.WAITING_FOR_INTERNET, radio.phase)
        assertFalse(RequestFocus in radio.actions)
        radio.sessions(access(carPlayPlaying = true))
        radio.send(RadioEvent.NetworkAvailable)
        assertEquals(Phase.YIELDED, radio.phase)
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun switchingTheSettingOffEndsTheWait() {
        radio.yielded()
        radio.send(RadioEvent.ResumeSettingChanged(false))
        assertEndedForCarPlay()
    }

    @Test fun switchingTheSettingOffWhilePlayingAppliesToTheNextLoss() {
        radio.playing()
        radio.send(RadioEvent.ResumeSettingChanged(false))
        assertEquals(Phase.PLAYING, radio.phase)
        radio.carPlayMusicStarts()
        assertEndedForCarPlay()
    }

    @Test fun losingAccessEndsTheWait() {
        radio.yielded()
        radio.sessions(noAccess)
        assertEndedForCarPlay()
    }

    @Test fun stopEndsTheWaitAndTheRadioStaysStopped() {
        radio.yielded()
        radio.carPlayPauses()
        radio.send(RadioEvent.Stop)
        assertEquals(Phase.STOPPED, radio.phase)
        assertTrue(EndService in radio.actions)
        radio.actions.clear()
        radio.advance(60_000)
        assertEquals(Phase.STOPPED, radio.phase)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun aRestartedProcessYieldsAgainDuringCarPlayMusic() {
        radio.play(StartKind.AUTOMATIC, access(carPlayPlaying = true))
        assertEquals(Phase.YIELDED, radio.phase)
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anAutomaticStartDoesNotEndTheWait() {
        radio.yielded()
        radio.play(StartKind.AUTOMATIC, access())
        assertStillWaiting()
    }
}
