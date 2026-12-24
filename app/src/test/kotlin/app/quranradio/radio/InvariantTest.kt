// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Random histories: the radio must never sound when it may not, and must never get stuck. */
class InvariantTest {
    private val sessions = listOf(
        FakeRadio.noAccess,
        FakeRadio.access(),
        FakeRadio.access(carPlayPresent = true),
        FakeRadio.access(carPlayPlaying = true),
        FakeRadio.access(otherPlaying = true),
        FakeRadio.access(carPlayPlaying = true, otherPlaying = true),
    )

    /** Whether the player can be heard, worked out from the actions alone. */
    private fun audible(actions: List<RadioAction>): Boolean {
        var open = false
        var muted = false
        actions.forEach {
            when (it) {
                is RadioAction.Connect -> { open = true; muted = false }
                RadioAction.Disconnect -> open = false
                is RadioAction.SetMuted -> muted = it.muted
                else -> Unit
            }
        }
        return open && !muted
    }

    private fun FakeRadio.randomStep(random: Random) {
        when (random.nextInt(16)) {
            0 -> play(StartKind.DRIVER, sessions.random(random), VoiceSnapshot(random.nextBoolean(), random.nextBoolean()))
            1 -> play(StartKind.AUTOMATIC, sessions.random(random))
            2 -> if (random.nextInt(4) == 0) send(RadioEvent.Stop)
            3 -> send(RadioEvent.NetworkAvailable)
            4 -> send(RadioEvent.NetworkLost)
            5 -> focus(FocusChange.entries.random(random))
            6, 7 -> sessions(sessions.random(random).let { if (it.carPlayPresent) it.copy(carPlayAppearedAtMs = nowMs) else it })
            8, 9 -> voice(random.nextBoolean(), random.nextBoolean())
            10 -> send(RadioEvent.PlayerReady)
            11 -> send(if (random.nextBoolean()) RadioEvent.PlayerBuffering else RadioEvent.PlayerFailed("x"))
            12 -> inCall = random.nextBoolean()
            13 -> focusAnswer = FocusAnswer.entries.random(random)
            14, 15 -> musicActive = random.nextBoolean()
        }
        advance(random.nextLong(40_000))
    }

    /**
     * Every request that a tap did not make directly, judged by what is really heard at that moment.
     * Active music does not count in two cases: while DiPlay's silent session is there at a first start,
     * and when the radio takes the sound back 3 s after a silent connection, because it hears itself.
     */
    private fun FakeRadio.assertNobodyElseIsHeard(seed: Int) {
        onRequest = { before, now ->
            val say = "seed $seed: $before"
            val reclaims = before.focus == Focus.CHECKING
            assertFalse("a call, $say", now.voice.callOrAssistant || inCall)
            if (!reclaims) assertTrue("our own player is open, $say", now.player == PlayerPhase.IDLE)
            val driverWaited = before.focus == Focus.NONE && before.start == StartKind.DRIVER
            if (!driverWaited) {
                val sessions = now.sessions
                assertFalse("a session, $say", sessions.access && (sessions.carPlayPlaying || sessions.otherPlaying))
                if (!reclaims) assertFalse("directions, $say", now.guidanceMutes)
                val firstStart = before.focus == Focus.NONE && !before.afterCarPlay
                val silentCarPlay = sessions.access && sessions.carPlayPresent
                if (!reclaims && !(firstStart && silentCarPlay)) assertFalse("music, $say", musicActive)
            }
        }
    }

    private fun FakeRadio.assertSafe(seed: Int) {
        if (audible(actions)) {
            assertEquals("seed $seed", Focus.HELD, state.focus)
            assertTrue("seed $seed", !state.muted && state.gate == Gate.NONE && state.wanted && state.online)
        }
        if (!state.wanted) assertTrue("seed $seed: ${timers}", timers.isEmpty())
    }

    @Test fun neverSoundsWhenItMayNot() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            val radio = FakeRadio()
            radio.assertNobodyElseIsHeard(seed)
            repeat(40) {
                radio.randomStep(random)
                radio.assertSafe(seed)
            }
        }
    }

    @Test fun neverGetsStuckOnceAllIsQuiet() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            val radio = FakeRadio()
            repeat(40) { radio.randomStep(random) }
            radio.focusAnswer = FocusAnswer.GRANTED
            radio.inCall = false
            radio.musicActive = false
            radio.voice()
            radio.sessions(FakeRadio.access())
            radio.send(RadioEvent.NetworkAvailable) // and no gain: some firmware never sends it
            repeat(61) {
                radio.advance(1_000)
                radio.send(RadioEvent.PlayerReady) // the station answers
            }
            if (radio.state.wanted) {
                assertEquals("seed $seed: ${radio.state}", Phase.PLAYING, radio.phase)
            }
        }
    }
}
