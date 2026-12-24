// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.FakeRadio.Companion.access
import app.quranradio.radio.FakeRadio.Companion.noAccess
import app.quranradio.radio.RadioAction.AbandonFocus
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.Hold
import app.quranradio.radio.RadioAction.PauseCarPlay
import app.quranradio.radio.RadioAction.RequestFocus
import app.quranradio.radio.RadioAction.SendPauseKey
import app.quranradio.radio.StreamSource.OFFICIAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test for each row of the "Start" tables. */
class StartTest {
    private val radio = FakeRadio()
    private val call = VoiceSnapshot(callOrAssistant = true)

    @Test fun playWhenAlreadyWantedChangesNothing() {
        radio.playing()
        val before = radio.state
        radio.play()
        assertEquals(before, radio.state)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun secondTapAfterAFailedPauseAlwaysWins() {
        val music = access(carPlayPlaying = true)
        radio.play(sessions = music)
        radio.advance(3_000)
        assertTrue(radio.state.pauseFailed)
        radio.actions.clear()
        radio.play(sessions = music)
        assertEquals(listOf(PauseCarPlay, RequestFocus, Connect(OFFICIAL)), radio.done())
        assertFalse(radio.state.pauseFailed)
        assertEquals(setOf(Timer.STALL), radio.timers)
    }

    @Test fun secondTapAlsoWinsWhenTheResumeSettingIsOff() {
        val music = access(carPlayPlaying = true)
        radio.resumeAfterCarPlay = false
        radio.play(sessions = music)
        radio.advance(3_000)
        assertEquals(Phase.GAVE_WAY, radio.phase)
        radio.actions.clear()
        radio.play(sessions = music)
        assertEquals(listOf(PauseCarPlay, RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun playWhileYieldedAsksCarPlayToPause() {
        radio.yielded()
        radio.play(sessions = access(carPlayPlaying = true))
        assertEquals(listOf<RadioAction>(PauseCarPlay), radio.done())
        assertEquals(Phase.PAUSING_CARPLAY, radio.phase)
        radio.carPlayPauses()
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun playWhenNotWantedBecomesWanted() {
        assertFalse(radio.state.wanted)
        radio.play()
        assertTrue(radio.state.wanted)
    }

    @Test fun driverStartRequestsFocusThenConnects() {
        radio.play()
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
        assertEquals(Phase.CONNECTING, radio.phase)
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun driverStartAsksCarPlayMusicToPause() {
        radio.play(sessions = access(carPlayPlaying = true))
        assertEquals(listOf<RadioAction>(PauseCarPlay), radio.done())
        assertEquals(Phase.PAUSING_CARPLAY, radio.phase)
    }

    @Test fun carPlayPausesInTime() {
        radio.play(sessions = access(carPlayPlaying = true))
        radio.advance(2_900)
        radio.carPlayPauses()
        assertEquals(listOf(PauseCarPlay, RequestFocus, Connect(OFFICIAL)), radio.done())
        assertEquals(setOf(Timer.STALL), radio.timers)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun carPlayDoesNotPauseInTime() {
        radio.play(sessions = access(carPlayPlaying = true))
        radio.advance(3_000)
        assertEquals(Phase.YIELDED, radio.phase)
        assertTrue(radio.state.pauseFailed)
        assertEquals(listOf(PauseCarPlay, Hold, AbandonFocus), radio.done())
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
        assertFalse(radio.state.pauseFailed)
    }

    @Test fun losingAccessWhileCarPlayPausesDoesNotStartTheRadio() {
        radio.play(sessions = access(carPlayPlaying = true))
        radio.sessions(noAccess)
        assertEquals(Phase.PAUSING_CARPLAY, radio.phase)
        radio.advance(3_000)
        assertEquals(EndReason.CARPLAY_MUSIC, radio.state.end)
        assertEquals(Phase.GAVE_WAY, radio.phase)
        assertFalse(RequestFocus in radio.actions)
    }

    @Test fun driverStartWithoutAccessSendsOnePauseKeyWhenMusicIsActive() {
        radio.musicActive = true
        radio.play(sessions = noAccess)
        assertEquals(listOf(SendPauseKey, RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun driverStartWithoutAccessSendsNoKeyWhenQuiet() {
        radio.play(sessions = noAccess)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun driverStartTakesFocusFromAnotherApp() {
        radio.musicActive = true
        radio.play(sessions = access(otherPlaying = true))
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun driverStartIgnoresAnOpenNavigationVoiceUntilItDisappears() {
        radio.play(voice = VoiceSnapshot(guidance = true))
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
        radio.voice(guidance = false)
        radio.voice(guidance = true)
        assertEquals(Phase.INTERRUPTED, radio.phase)
    }

    @Test fun driverStartDuringACallWaitsForItsEnd() {
        radio.play(voice = call)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.advance(120_000)
        assertTrue(radio.done().isEmpty())
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun driverStartDuringACallSeenOnlyThroughTheAudioModeWaitsForItsEnd() {
        radio.inCall = true
        radio.play()
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.advance(120_000)
        assertTrue(radio.done().isEmpty())
        radio.inCall = false
        radio.advance(5_000)
        assertTrue("only the first normal look", radio.done().isEmpty())
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.advance(5_000)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun aCallThatOutlivesItsPlayerIsStillWaitedFor() {
        radio.inCall = true
        radio.play(voice = call)
        radio.advance(12_000)
        radio.voice(call = false)
        assertTrue(radio.done().isEmpty())
        radio.inCall = false
        radio.advance(10_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun driverStartDuringACallPausesCarPlayMusicAfterIt() {
        radio.play(sessions = access(carPlayPlaying = true), voice = call)
        assertTrue(radio.done().isEmpty())
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(listOf<RadioAction>(PauseCarPlay), radio.done())
    }

    @Test fun automaticStartDuringACallRequestsFocusOnlyAfterIt() {
        radio.play(StartKind.AUTOMATIC, voice = call)
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        radio.advance(10_000)
        assertTrue(radio.done().isEmpty())
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun automaticStartOutlastsALongCall() {
        radio.play(StartKind.AUTOMATIC, voice = call)
        radio.advance(600_000)
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        assertTrue(radio.done().isEmpty())
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun automaticStartOutlastsALongCallSeenOnlyThroughTheAudioMode() {
        radio.inCall = true
        radio.play(StartKind.AUTOMATIC)
        radio.advance(600_000)
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        radio.inCall = false
        radio.advance(5_999)
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        radio.advance(1)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun automaticStartDuringCarPlayMusicYieldsAtOnce() {
        radio.play(StartKind.AUTOMATIC, access(carPlayPlaying = true))
        assertEquals(Phase.YIELDED, radio.phase)
        assertFalse(RequestFocus in radio.actions)
    }

    @Test fun automaticStartWaitsSixtySecondsThenGivesWay() {
        radio.play(StartKind.AUTOMATIC, access(otherPlaying = true))
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        radio.advance(59_999)
        assertTrue(radio.state.wanted)
        radio.advance(1)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
        assertFalse(RequestFocus in radio.actions)
    }

    @Test fun automaticStartYieldsWhenCarPlayMusicBeginsDuringTheWait() {
        radio.play(StartKind.AUTOMATIC, access(otherPlaying = true))
        radio.advance(20_000)
        radio.sessions(access(otherPlaying = true, carPlayPlaying = true))
        assertEquals(Phase.YIELDED, radio.phase)
        assertTrue(radio.timers.isEmpty())
    }

    @Test fun automaticStartGoesOnWhenOtherSoundEnds() {
        radio.play(StartKind.AUTOMATIC, access(otherPlaying = true))
        radio.advance(20_000)
        radio.sessions(access())
        radio.advance(1_000)
        assertEquals(Phase.CONNECTING, radio.phase)
        assertEquals(setOf(Timer.STALL), radio.timers)
    }

    @Test fun automaticStartWhenQuiet() {
        radio.play(StartKind.AUTOMATIC)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun startWithoutInternetWaitsWithNoTimeLimitAndNoTimer() {
        val offline = FakeRadio(online = false)
        offline.inCall = true
        offline.play()
        assertEquals(Phase.WAITING_FOR_INTERNET, offline.phase)
        assertTrue(offline.timers.isEmpty())
        offline.advance(24 * 3_600_000L)
        assertEquals(Phase.WAITING_FOR_INTERNET, offline.phase)
        assertTrue(offline.done().isEmpty())
    }

    @Test fun driverStartThatWaitedForInternetDoesNotTakeSoundFromCarPlay() {
        val offline = FakeRadio(online = false)
        offline.play()
        offline.sessions(access(carPlayPlaying = true))
        offline.send(RadioEvent.NetworkAvailable)
        assertEquals(Phase.YIELDED, offline.phase)
        assertFalse(PauseCarPlay in offline.actions)
    }

    @Test fun driverStartThatWaitedForInternetDoesNotTakeSoundFromOthers() {
        val offline = FakeRadio(online = false)
        offline.play()
        offline.musicActive = true
        offline.send(RadioEvent.NetworkAvailable)
        assertEquals(Phase.WAITING_FOR_QUIET, offline.phase)
        offline.advance(60_000)
        assertEquals(EndReason.OTHER_APP, offline.state.end)
    }

    @Test fun startThatWaitedForInternetGoesOnWhenQuiet() {
        val offline = FakeRadio(online = false)
        offline.play()
        offline.send(RadioEvent.NetworkAvailable)
        assertEquals(Phase.CONNECTING, offline.phase)
        assertEquals(setOf(Timer.STALL), offline.timers)
    }

    // How "other sound" is judged

    @Test fun voicesAndTheAudioModeCountAsOtherSound() {
        listOf(call, VoiceSnapshot(guidance = true)).forEach {
            val fresh = FakeRadio()
            fresh.play(StartKind.AUTOMATIC, voice = it)
            assertEquals(Phase.WAITING_FOR_QUIET, fresh.phase)
        }
        radio.inCall = true
        radio.play(StartKind.AUTOMATIC)
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        radio.inCall = false
        radio.advance(6_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anIgnoredNavigationVoiceDoesNotCount() {
        radio.play(StartKind.AUTOMATIC, voice = VoiceSnapshot(guidance = true))
        radio.advance(31_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anotherAppsPlayingSessionCounts() {
        radio.play(StartKind.AUTOMATIC, access(otherPlaying = true, carPlayPresent = true))
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
    }

    @Test fun activeMusicIsNotUsedWhileDiPlayHasASilentSession() {
        radio.musicActive = true
        radio.play(StartKind.AUTOMATIC, access(carPlayPresent = true))
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun activeMusicCountsInAllOtherCases() {
        listOf(access(), noAccess).forEach {
            val fresh = FakeRadio()
            fresh.musicActive = true
            fresh.play(StartKind.AUTOMATIC, it)
            assertEquals(Phase.WAITING_FOR_QUIET, fresh.phase)
        }
    }

    /** A ringtone or an alarm is a sound that Android shows, so it has the same rule as another app. */
    @Test fun aPlayerOfAnotherKindHoldsAnAutomaticStartBack() {
        radio.play(StartKind.AUTOMATIC, voice = VoiceSnapshot(other = true))
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        radio.advance(20_000)
        assertTrue(radio.done().isEmpty())
        radio.voice()
        radio.advance(1_000)
        assertEquals(Phase.CONNECTING, radio.phase)
        val endless = FakeRadio()
        endless.play(StartKind.AUTOMATIC, voice = VoiceSnapshot(other = true))
        endless.advance(60_000)
        assertEquals(EndReason.OTHER_APP, endless.state.end)
    }

    @Test fun aPlayerOfAnotherKindDoesNotHoldTheDriverBack() {
        radio.play(voice = VoiceSnapshot(other = true))
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    /** DiPlay keeps its music track and its navigation track open, and fills them with silence. */
    @Test fun diPlaysOpenButSilentTracksDoNotHoldTheStartWithTheCarBackForEver() {
        radio.musicActive = true
        val silent = VoiceSnapshot(guidance = true, media = true)
        radio.play(StartKind.AUTOMATIC, access(carPlayPresent = true), silent)
        radio.advance(31_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }
}
