// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.FakeRadio.Companion.access
import app.quranradio.radio.FakeRadio.Companion.noAccess
import app.quranradio.radio.RadioAction.AbandonFocus
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.Hold
import app.quranradio.radio.RadioAction.EndService
import app.quranradio.radio.RadioAction.RequestFocus
import app.quranradio.radio.RadioAction.SetMuted
import app.quranradio.radio.StreamSource.OFFICIAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test for each row of the "Audio focus" table, and for the reclaim rule. */
class FocusTest {
    private val radio = FakeRadio()

    private fun connectCarPlaySilently() {
        radio.focus(FocusChange.LOSS)
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.advance(3_000)
    }

    @Test fun grantedConnects() {
        radio.play()
        assertEquals(Focus.HELD, radio.state.focus)
        assertEquals(PlayerPhase.CONNECTING, radio.state.player)
    }

    @Test fun grantedDoesNotUnmuteWhileANavigationVoiceSounds() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.voice(guidance = true)
        radio.advance(3_000)
        assertEquals(Focus.HELD, radio.state.focus)
        assertFalse(SetMuted(false) in radio.actions)
        radio.voice(guidance = false)
        assertEquals(SetMuted(false), radio.done().last())
    }

    @Test fun delayedWaitsForGain() {
        radio.focusAnswer = FocusAnswer.DELAYED
        radio.play()
        assertEquals(Phase.INTERRUPTED, radio.phase)
        assertEquals(listOf<RadioAction>(RequestFocus), radio.done())
        radio.focus(FocusChange.GAIN)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun failedGivesWay() {
        radio.focusAnswer = FocusAnswer.FAILED
        radio.play()
        assertEquals(EndReason.OTHER_APP, radio.state.end)
        assertEquals(Phase.GAVE_WAY, radio.phase)
    }

    @Test fun transientLossMutesUntilGain() {
        radio.playing()
        radio.focus(FocusChange.LOSS_TRANSIENT)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        assertEquals(listOf<RadioAction>(SetMuted(true)), radio.done())
    }

    @Test fun duckingIsTreatedAsSilence() {
        radio.playing()
        radio.focus(FocusChange.LOSS_TRANSIENT_CAN_DUCK)
        assertEquals(Focus.LOST_FOR_NOW, radio.state.focus)
        assertEquals(listOf<RadioAction>(SetMuted(true)), radio.done())
    }

    @Test fun gainUnmutes() {
        radio.playing()
        radio.focus(FocusChange.LOSS_TRANSIENT)
        radio.advance(4_000)
        radio.focus(FocusChange.GAIN)
        assertEquals(listOf<RadioAction>(SetMuted(true), SetMuted(false)), radio.done())
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun gainReconnectsAfterTheMuteLimit() {
        radio.playing()
        radio.focus(FocusChange.LOSS_TRANSIENT)
        radio.sessions(access(otherPlaying = true))
        radio.advance(30_000)
        radio.focus(FocusChange.GAIN)
        assertEquals(listOf(SetMuted(true), Hold, Connect(OFFICIAL)), radio.done())
    }

    @Test fun lossWithoutAccessGivesWayAtOnce() {
        radio.playing(noAccess)
        radio.focus(FocusChange.LOSS)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
        assertEquals(listOf(SetMuted(true), Disconnect, AbandonFocus, EndService), radio.done())
        assertTrue(radio.timers.isEmpty())
    }

    @Test fun lossWithAccessMutesAndChecks() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        assertEquals(Phase.CHECKING_SOUND, radio.phase)
        assertEquals(listOf<RadioAction>(SetMuted(true)), radio.done())
        assertTrue(Timer.LOSS_CHECK in radio.timers)
    }

    @Test fun silentCarPlayConnectionGoesOnAfterThreeSeconds() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        radio.advance(500)
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.advance(2_499)
        assertEquals(Phase.CHECKING_SOUND, radio.phase)
        radio.advance(1)
        assertEquals(Phase.PLAYING, radio.phase)
        assertEquals(listOf(SetMuted(true), RequestFocus, SetMuted(false)), radio.done())
        assertFalse(Timer.MUTE_LIMIT in radio.timers)
    }

    @Test fun silentSessionMayAppearUpToThreeSecondsBeforeTheLoss() {
        radio.playing()
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.advance(3_000)
        radio.focus(FocusChange.LOSS)
        radio.advance(3_000)
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun sessionThatAppearedEarlierIsNoReasonToReclaim() {
        radio.playing()
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.advance(3_001)
        radio.focus(FocusChange.LOSS)
        radio.advance(3_000)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
    }

    @Test fun sessionThatWasThereWhenTheWatchStartedIsNoReasonToReclaim() {
        radio.playing(access(carPlayPresent = true))
        radio.focus(FocusChange.LOSS)
        radio.advance(3_000)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
    }

    // An app on the phone opens CarPlay's sound, and DiPlay's session goes on saying "paused"

    private fun phoneAppOpens() {
        radio.playing(access(carPlayPresent = true))
        radio.focus(FocusChange.LOSS)
        radio.advance(400)
        radio.voice(media = true)
        radio.advance(2_600)
    }

    /** Seen in the car: Twitter opened a stream of plain silence for 56 s. */
    @Test fun anAppOnThePhoneOnlyPausesTheRadio() {
        phoneAppOpens()
        assertEquals(Phase.YIELDED, radio.phase)
        radio.advance(3_600_000)
        assertEquals("its player is still open", Phase.YIELDED, radio.phase)
        assertTrue(radio.ready)
        assertTrue(radio.timers.isEmpty())
        radio.voice()
        radio.advance(499)
        assertEquals(Phase.YIELDED, radio.phase)
        radio.advance(1)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done().takeLast(2))
    }

    @Test fun aShortSoundOfThePhoneOnlyPausesTheRadioToo() {
        radio.playing(access(carPlayPresent = true))
        radio.focus(FocusChange.LOSS)
        radio.voice(media = true)
        radio.advance(2_000)
        radio.voice()
        radio.advance(1_000)
        assertEquals(Phase.YIELDED, radio.phase)
        radio.advance(500)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aPlayerThatWasOpenBeforeTheLossCountsToo() {
        radio.playing(access(carPlayPresent = true))
        radio.voice(media = true)
        radio.focus(FocusChange.LOSS)
        radio.advance(3_000)
        assertEquals(Phase.YIELDED, radio.phase)
    }

    /** From then on the session tells the end, and the open player does not count again. */
    @Test fun aSongAfterTheAppEndsWithItsPause() {
        phoneAppOpens()
        radio.sessions(access(carPlayPlaying = true))
        radio.advance(180_000)
        radio.carPlayPauses()
        radio.advance(500)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anAppThatOpensAgainWithoutInternetIsStillWaitedFor() {
        phoneAppOpens()
        radio.send(RadioEvent.NetworkLost)
        radio.voice()
        radio.advance(500)
        assertEquals(Phase.WAITING_FOR_INTERNET, radio.phase)
        radio.voice(media = true)
        radio.send(RadioEvent.NetworkAvailable)
        radio.advance(60_000)
        assertEquals(Phase.YIELDED, radio.phase)
        radio.voice()
        radio.advance(500)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anotherAppOfTheCarStillEndsTheRadio() {
        radio.playing(access(carPlayPresent = true))
        radio.focus(FocusChange.LOSS)
        radio.voice(media = true)
        radio.sessions(access(carPlayPresent = true, otherPlaying = true))
        radio.advance(3_000)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
    }

    @Test fun aPlayerWithoutCarPlayStillEndsTheRadio() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        radio.voice(media = true)
        radio.advance(3_000)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
    }

    @Test fun reclaimDuringACallAsksAfterTheCall() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.voice(call = true)
        radio.advance(3_000)
        assertFalse(RequestFocus in radio.actions)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(1, radio.actions.count { it == RequestFocus })
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    @Test fun reclaimWhileAnotherPlayerSoundsWaitsForItsEnd() {
        radio.playing()
        radio.voice(other = true)
        connectCarPlaySilently()
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        assertFalse(RequestFocus in radio.actions)
        radio.voice()
        radio.advance(1_000)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done().takeLast(2))
    }

    @Test fun reclaimWhileTheAudioModeShowsACallAsksAfterIt() {
        radio.playing()
        radio.inCall = true
        connectCarPlaySilently()
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.advance(90_000)
        assertFalse(RequestFocus in radio.actions)
        assertEquals(PlayerPhase.IDLE, radio.state.player)
        radio.inCall = false
        radio.advance(5_000)
        assertFalse("only the first normal look", RequestFocus in radio.actions)
        radio.advance(5_000)
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    /** Our own silent player counts as active music, so it must not be open while the radio looks for music. */
    @Test fun ourOwnPlayerIsClosedWhileACallHoldsTheReclaimBack() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.voice(call = true)
        radio.advance(3_000)
        assertEquals(PlayerPhase.IDLE, radio.state.player)
    }

    @Test fun lossCheckYieldsWhenCarPlayPlays() {
        radio.playing()
        radio.carPlayMusicStarts()
        assertEquals(Phase.YIELDED, radio.phase)
        assertEquals(listOf(SetMuted(true), Hold, AbandonFocus), radio.done())
        assertTrue(radio.timers.isEmpty())
    }

    /** Seen in the car: a song that was paused after 1 s, and the radio still took the 3 s to judge. */
    @Test fun carPlayMusicIsJudgedAtOnce() {
        radio.playing(access(carPlayPresent = true))
        radio.focus(FocusChange.LOSS)
        radio.advance(600)
        radio.sessions(access(carPlayPlaying = true))
        assertEquals(Phase.YIELDED, radio.phase)
        assertFalse(Timer.LOSS_CHECK in radio.timers)
        radio.advance(1_000)
        radio.carPlayPauses()
        radio.advance(499)
        assertEquals(Phase.YIELDED, radio.phase)
        radio.advance(1)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun musicThatWasSeenJustBeforeTheLossIsJudgedAtOnceToo() {
        radio.playing(access(carPlayPresent = true))
        radio.sessions(access(carPlayPlaying = true))
        radio.focus(FocusChange.LOSS)
        assertEquals(Phase.YIELDED, radio.phase)
    }

    @Test fun aCallThatPausesTheMusicBeforeTheCheckEndsIsWaitedForToo() {
        radio.playing(access(carPlayPresent = true))
        radio.sessions(access(carPlayPlaying = true)) // the session may change just before the loss
        radio.focus(FocusChange.LOSS)
        radio.voice(call = true)
        radio.carPlayPauses()
        radio.advance(300_000)
        assertEquals(Phase.YIELDED, radio.phase)
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anotherAppGivesWayAndNeverResumes() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        radio.sessions(access(otherPlaying = true, carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.advance(3_000)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
        assertTrue(radio.timers.isEmpty())
        radio.actions.clear()
        radio.sessions(access())
        radio.focus(FocusChange.GAIN)
        radio.send(RadioEvent.NetworkAvailable)
        radio.advance(3_600_000)
        assertFalse(radio.state.wanted)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun threeReclaimsInTenMinutesThenItGivesWay() {
        radio.playing()
        repeat(3) {
            connectCarPlaySilently()
            assertEquals(Phase.PLAYING, radio.phase)
            radio.advance(60_000)
        }
        connectCarPlaySilently()
        assertEquals(Phase.GAVE_WAY, radio.phase)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
    }

    @Test fun reclaimsOlderThanTenMinutesDoNotCount() {
        radio.playing()
        repeat(3) { connectCarPlaySilently() }
        radio.advance(600_000)
        connectCarPlaySilently()
        assertEquals(Phase.PLAYING, radio.phase)
        assertEquals(1, radio.state.reclaimTimesMs.size)
    }

    @Test fun focusIsKeptWhileWaitingForInternet() {
        radio.playing()
        radio.send(RadioEvent.NetworkLost)
        assertEquals(Focus.HELD, radio.state.focus)
        assertFalse(AbandonFocus in radio.actions)
        radio.send(RadioEvent.NetworkAvailable)
        assertEquals(listOf(Disconnect, Connect(OFFICIAL)), radio.done())
    }

    @Test fun lossWhileWaitingForInternetIsHandledTheSameWay() {
        radio.playing()
        radio.send(RadioEvent.NetworkLost)
        connectCarPlaySilently()
        assertEquals(Focus.HELD, radio.state.focus)
        assertEquals(Phase.WAITING_FOR_INTERNET, radio.phase)
        radio.carPlayMusicStarts()
        assertEquals(Phase.YIELDED, radio.phase)
    }
}
