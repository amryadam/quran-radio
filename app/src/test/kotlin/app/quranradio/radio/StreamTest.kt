// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.RadioAction.AbandonFocus
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.Hold
import app.quranradio.radio.RadioAction.EndService
import app.quranradio.radio.RadioAction.SetMuted
import app.quranradio.radio.RadioAction.StartTimer
import app.quranradio.radio.StreamSource.OFFICIAL
import app.quranradio.radio.StreamSource.RELAY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test for each row of "Network and stream" and "Mute, stop and restart", and for stale events. */
class StreamTest {
    private val radio = FakeRadio()

    // Network and stream

    @Test fun networkAvailableResetsFailuresAndReturnsToTheOfficialStream() {
        radio.playing()
        radio.fail()
        radio.fail()
        assertEquals(Phase.RETRYING, radio.phase)
        radio.actions.clear()
        radio.send(RadioEvent.NetworkAvailable)
        assertEquals(listOf<RadioAction>(Connect(OFFICIAL)), radio.done())
        assertEquals(0, radio.state.failedRounds)
        assertFalse(Timer.RETRY in radio.timers)
    }

    @Test fun networkAvailableWhileMutedWaitsForTheMuteToEnd() {
        radio.playing()
        radio.send(RadioEvent.NetworkLost)
        radio.voice(call = true)
        radio.send(RadioEvent.NetworkAvailable)
        assertFalse(radio.done().any { it is Connect })
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    @Test fun aChangedNetworkMakesANewConnectionFromTheRelayToo() {
        radio.playing()
        radio.fail()
        radio.send(RadioEvent.PlayerReady)
        assertEquals(RELAY, radio.state.source)
        radio.actions.clear()
        radio.send(RadioEvent.NetworkAvailable)
        assertEquals(listOf<RadioAction>(Connect(OFFICIAL)), radio.done())
        assertEquals(setOf(Timer.STALL), radio.timers)
    }

    @Test fun aChangedNetworkWhileMutedDropsTheOldConnection() {
        radio.playing()
        radio.voice(call = true)
        radio.send(RadioEvent.NetworkAvailable)
        assertEquals(listOf(SetMuted(true), Disconnect), radio.done())
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    @Test fun networkLostDisconnectsAndKeepsFocus() {
        radio.playing()
        radio.send(RadioEvent.NetworkLost)
        assertEquals(Phase.WAITING_FOR_INTERNET, radio.phase)
        assertEquals(listOf<RadioAction>(Disconnect), radio.done())
        assertEquals(Focus.HELD, radio.state.focus)
        assertTrue(radio.timers.isEmpty())
    }

    @Test fun playerReadyPlaysAndStartsTheSteadyTimer() {
        radio.play()
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
        assertEquals(setOf(Timer.STEADY), radio.timers)
    }

    @Test fun connectingForTwentySecondsIsAFailure() {
        radio.play()
        radio.advance(19_999)
        assertEquals(OFFICIAL, radio.state.source)
        radio.advance(1)
        assertEquals(Connect(RELAY), radio.done().last())
    }

    /** The official stream must not wait long behind a relay that does not answer either. */
    @Test fun theRelayHasEightSeconds() {
        radio.play()
        radio.fail()
        radio.advance(7_999)
        assertEquals(Phase.CONNECTING, radio.phase)
        radio.advance(1)
        assertEquals(Phase.RETRYING, radio.phase)
    }

    @Test fun duringALongFailureTheOfficialStreamIsTriedAtLeastEveryFiftySeconds() {
        radio.play()
        var last = radio.nowMs
        var seen = 0
        repeat(3_600) {
            radio.actions.clear()
            radio.advance(1_000)
            if (Connect(OFFICIAL) in radio.actions) {
                assertTrue("${radio.nowMs - last}", radio.nowMs - last <= 50_000)
                last = radio.nowMs
                seen++
            }
        }
        assertTrue("$seen", seen > 60)
    }

    @Test fun bufferingForTwentySecondsIsAFailure() {
        radio.playing()
        radio.send(RadioEvent.PlayerBuffering)
        assertEquals(Phase.CONNECTING, radio.phase)
        radio.advance(20_000)
        assertEquals(listOf<RadioAction>(Connect(RELAY)), radio.done())
    }

    @Test fun shortBufferingIsNoFailure() {
        radio.playing()
        radio.send(RadioEvent.PlayerBuffering)
        radio.advance(5_000)
        radio.send(RadioEvent.PlayerReady)
        radio.advance(60_000)
        assertTrue(radio.done().isEmpty())
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun aFailureTriesTheOtherStreamAtOnce() {
        radio.playing()
        radio.fail()
        assertEquals(listOf<RadioAction>(Connect(RELAY)), radio.done())
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun roundsFollowTheRetryTable() {
        radio.play()
        listOf(2_000L, 4_000L, 8_000L, 16_000L, 20_000L, 20_000L, 20_000L).forEach { wait ->
            assertEquals(OFFICIAL, radio.state.source)
            radio.fail()
            assertEquals(RELAY, radio.state.source)
            radio.fail()
            assertEquals(Phase.RETRYING, radio.phase)
            assertEquals(StartTimer(Timer.RETRY, wait), radio.actions.last())
            radio.advance(wait - 1)
            assertEquals(Phase.RETRYING, radio.phase)
            radio.advance(1)
            assertEquals(Phase.CONNECTING, radio.phase)
        }
    }

    @Test fun failuresResetOnlyAfterThirtySecondsOfPlay() {
        radio.play()
        radio.fail()
        radio.fail()
        radio.advance(2_000)
        radio.send(RadioEvent.PlayerReady)
        radio.advance(29_999)
        assertEquals(1, radio.state.failedRounds)
        radio.advance(1)
        assertEquals(0, radio.state.failedRounds)
    }

    @Test fun aFailureWhileMutedOnlyDisconnects() {
        radio.playing()
        radio.voice(call = true)
        radio.fail()
        assertEquals(listOf(SetMuted(true), Disconnect), radio.done())
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    @Test fun aRetryThatEndsWhileMutedWaitsForTheMuteToEnd() {
        radio.playing()
        radio.fail()
        radio.fail()
        radio.voice(call = true)
        radio.actions.clear()
        radio.advance(60_000)
        assertTrue(radio.done().isEmpty())
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(listOf(Hold, Connect(OFFICIAL)), radio.done())
    }

    @Test fun theRelayIsKeptWhileItPlaysWellAndLeftOnTheNextFailure() {
        radio.playing()
        radio.fail()
        radio.send(RadioEvent.PlayerReady)
        radio.advance(3_600_000)
        assertEquals(RELAY, radio.state.source)
        radio.fail()
        assertEquals(listOf<RadioAction>(Connect(RELAY), Connect(OFFICIAL)), radio.done())
    }

    // Mute, stop and restart

    @Test fun afterThirtySecondsOfMuteTheStreamIsOnlyKeptReady() {
        radio.playing()
        radio.voice(call = true)
        radio.advance(30_000)
        assertEquals(listOf<RadioAction>(SetMuted(true), Hold), radio.done())
        assertEquals(PlayerPhase.IDLE, radio.state.player)
        assertTrue(radio.state.wanted)
        assertEquals(Focus.HELD, radio.state.focus)
    }

    /** The official stream already failed, so only the relay is worth a connection, and it cannot wait in silence. */
    @Test fun afterThirtySecondsOfMuteTheRelayIsClosed() {
        radio.playing()
        radio.fail()
        radio.send(RadioEvent.PlayerReady)
        radio.voice(call = true)
        radio.actions.clear()
        radio.advance(30_000)
        assertEquals(listOf<RadioAction>(Disconnect), radio.done())
        assertFalse(radio.ready)
    }

    @Test fun aLostNetworkClosesAStreamThatIsKeptReady() {
        radio.playing()
        radio.voice(call = true)
        radio.advance(30_000)
        radio.send(RadioEvent.NetworkLost)
        assertFalse(radio.ready)
    }

    @Test fun aShortMuteKeepsTheConnection() {
        radio.playing()
        radio.voice(call = true)
        radio.advance(24_999)
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(listOf<RadioAction>(SetMuted(true), SetMuted(false)), radio.done())
    }

    @Test fun aLongMuteConnectsAgain() {
        radio.playing()
        radio.voice(call = true)
        radio.advance(30_001)
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    @Test fun stopEndsEveryPhase() {
        val phases = mapOf<Phase, FakeRadio.() -> Unit>(
            Phase.CONNECTING to { play() },
            Phase.PLAYING to { playing() },
            Phase.INTERRUPTED to { playing(); voice(call = true) },
            Phase.CHECKING_SOUND to { playing(); focus(FocusChange.LOSS) },
            Phase.YIELDED to { yielded() },
            Phase.WAITING_FOR_INTERNET to { send(RadioEvent.NetworkLost); play() },
            Phase.WAITING_FOR_QUIET to { play(StartKind.AUTOMATIC, FakeRadio.access(otherPlaying = true)) },
            Phase.PAUSING_CARPLAY to { play(sessions = FakeRadio.access(carPlayPlaying = true)) },
            Phase.RETRYING to { play(); fail(); fail() },
        )
        phases.forEach { (phase, prepare) ->
            val fresh = FakeRadio().apply(prepare)
            assertEquals(phase, fresh.phase)
            fresh.actions.clear()
            fresh.send(RadioEvent.Stop)
            assertEquals(Phase.STOPPED, fresh.phase)
            assertEquals(listOf(Disconnect, AbandonFocus, EndService), fresh.done())
            assertTrue(fresh.timers.isEmpty())
        }
    }

    @Test fun stopWhenAlreadyEndedChangesNothing() {
        radio.focusAnswer = FocusAnswer.FAILED
        radio.play()
        radio.actions.clear()
        radio.send(RadioEvent.Stop)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun sleepAndWakeGoesOn() {
        radio.playing()
        radio.send(RadioEvent.NetworkLost)
        radio.advance(8 * 3_600_000L)
        radio.send(RadioEvent.NetworkAvailable)
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
    }

    // Stale timers and events

    @Test fun staleTimersDoNothing() {
        radio.playing()
        val before = radio.state
        (Timer.entries - Timer.STEADY).forEach { radio.send(RadioEvent.TimerFired(it)) }
        assertEquals(before, radio.state)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun staleTimersDoNotEndTheWaitForCarPlay() {
        radio.yielded()
        val before = radio.state
        Timer.entries.forEach { radio.send(RadioEvent.TimerFired(it)) }
        assertEquals(before, radio.state)
        assertTrue(radio.done().isEmpty())
    }

    @Test fun nothingButPlayMovesAStoppedRadio() {
        val stopped = radio.state
        Timer.entries.forEach { radio.send(RadioEvent.TimerFired(it)) }
        radio.focus(FocusChange.GAIN)
        radio.voice(call = true)
        radio.sessions(FakeRadio.access(carPlayPlaying = true))
        radio.send(RadioEvent.SoundCheck(musicActive = false, inCall = false))
        radio.send(RadioEvent.FocusResult(FocusAnswer.GRANTED))
        radio.send(RadioEvent.PlayerReady)
        radio.fail()
        assertEquals(stopped, radio.state)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun lateEventsOfAClosedPlayerDoNothing() {
        radio.playing()
        radio.send(RadioEvent.NetworkLost)
        val before = radio.state
        radio.actions.clear()
        radio.send(RadioEvent.PlayerReady)
        radio.send(RadioEvent.PlayerBuffering)
        radio.fail()
        assertEquals(before, radio.state)
        assertTrue(radio.actions.isEmpty())
    }
}
