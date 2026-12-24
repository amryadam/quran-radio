// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.FakeRadio.Companion.access
import app.quranradio.radio.FakeRadio.Companion.noAccess
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.Hold
import app.quranradio.radio.RadioAction.SetMuted
import app.quranradio.radio.RadioAction.StartTimer
import app.quranradio.radio.StreamSource.OFFICIAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test for each row of the "Sessions and voices" table. */
class VoiceAndSessionTest {
    private val radio = FakeRadio()

    @Test fun anotherSessionStartingWhileFocusIsHeldChangesNothing() {
        radio.playing()
        radio.sessions(access(carPlayPlaying = true, otherPlaying = true))
        assertEquals(Phase.PLAYING, radio.phase)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun accessGrantedLaterAppliesToTheNextLoss() {
        radio.playing(noAccess)
        radio.sessions(access())
        assertTrue(radio.actions.isEmpty())
        radio.focus(FocusChange.LOSS)
        assertEquals(Phase.CHECKING_SOUND, radio.phase)
    }

    @Test fun accessTakenAwayAppliesToTheNextLoss() {
        radio.playing()
        radio.sessions(noAccess)
        radio.focus(FocusChange.LOSS)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
    }

    @Test fun aCallMutesAtOnce() {
        radio.playing()
        radio.voice(call = true)
        assertEquals(listOf<RadioAction>(SetMuted(true)), radio.done())
        assertEquals(Phase.INTERRUPTED, radio.phase)
    }

    @Test fun theEndOfACallUnmutes() {
        radio.playing()
        radio.voice(call = true)
        radio.advance(10_000)
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(listOf<RadioAction>(SetMuted(true), SetMuted(false)), radio.done())
        assertFalse(Timer.MUTE_LIMIT in radio.timers)
    }

    @Test fun theEndOfALongCallReconnects() {
        radio.playing()
        radio.voice(call = true)
        radio.advance(300_000)
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(listOf(SetMuted(true), Hold, Connect(OFFICIAL)), radio.done())
    }

    @Test fun theEndOfACallDoesNotUnmuteWhileFocusIsLost() {
        radio.playing()
        radio.focus(FocusChange.LOSS_TRANSIENT)
        radio.voice(call = true)
        radio.voice(call = false)
        assertEquals(listOf<RadioAction>(SetMuted(true)), radio.done())
        assertEquals(Phase.INTERRUPTED, radio.phase)
    }

    @Test fun aNavigationVoiceMutesAndStartsItsLimitBeforeTheMuteLimit() {
        radio.playing()
        radio.voice(guidance = true)
        assertEquals(listOf<RadioAction>(SetMuted(true)), radio.done())
        assertEquals(
            listOf(StartTimer(Timer.GUIDANCE_LIMIT, 30_000), StartTimer(Timer.MUTE_LIMIT, 30_000)),
            radio.actions.filterIsInstance<StartTimer>(),
        )
    }

    @Test fun aShortNavigationVoiceUnmutes() {
        radio.playing()
        radio.voice(guidance = true)
        radio.advance(15_000)
        radio.voice(guidance = false)
        assertEquals(listOf<RadioAction>(SetMuted(true), SetMuted(false)), radio.done())
        assertFalse(Timer.GUIDANCE_LIMIT in radio.timers)
    }

    @Test fun aLongNavigationVoiceIsIgnoredWithoutDisconnecting() {
        radio.playing()
        radio.voice(guidance = true)
        radio.advance(29_999)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.advance(1)
        assertEquals(Phase.PLAYING, radio.phase)
        assertEquals(listOf<RadioAction>(SetMuted(true), SetMuted(false)), radio.done())
        assertFalse(Timer.MUTE_LIMIT in radio.timers)
    }

    @Test fun theNextNavigationVoiceCountsAgain() {
        radio.playing()
        radio.voice(guidance = true)
        radio.advance(30_000)
        radio.voice(guidance = false)
        assertEquals(Phase.PLAYING, radio.phase)
        radio.voice(guidance = true)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        assertTrue(Timer.GUIDANCE_LIMIT in radio.timers)
    }

    @Test fun aCallDuringAnIgnoredNavigationVoiceStillMutes() {
        radio.playing()
        radio.voice(guidance = true)
        radio.advance(30_000)
        radio.voice(call = true, guidance = true)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.voice(guidance = true)
        radio.advance(5_000)
        assertEquals(Phase.PLAYING, radio.phase)
    }
}
