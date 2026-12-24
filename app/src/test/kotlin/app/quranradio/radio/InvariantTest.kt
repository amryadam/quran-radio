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

    /**
     * What the radio was told of calls, kept apart from the machine.
     * After every single event the radio must be silent during a call and in the 5 s after it.
     */
    private class CallListener(private val radio: FakeRadio, private val seed: Int) {
        private var voice = false
        private var modeShowsCall = false
        private var lastSeenMs: Long? = null

        init {
            radio.beforeEvent = ::hear
            radio.afterEvent = ::check
        }

        private fun hear(event: RadioEvent) {
            if (event is RadioEvent.Play) {
                voice = event.voice.callOrAssistant
                modeShowsCall = event.inCall
            }
            if (!radio.state.wanted && event !is RadioEvent.Play) return
            val sounded = voice
            if (event is RadioEvent.VoiceChanged) voice = event.voice.callOrAssistant
            if (event is RadioEvent.SoundCheck) modeShowsCall = event.inCall
            if (sounded || voice) lastSeenMs = radio.nowMs
        }

        private fun check() {
            if (!radio.audible) return
            val say = "seed $seed: ${radio.state}"
            assertFalse("sound during a call, $say", voice)
            assertFalse("sound while the audio mode shows a call, $say", modeShowsCall)
            val since = lastSeenMs?.let { radio.nowMs - it }
            assertTrue("sound $since ms after a call, $say", since == null || since >= 5_000)
        }
    }

    /** DiPlay pauses its voice player in the gaps of a call, and Android 9 then does not list it. */
    private fun FakeRadio.callWithGaps(random: Random) {
        repeat(1 + random.nextInt(4)) {
            voice(call = true, guidance = random.nextInt(4) == 0)
            advance(random.nextLong(if (random.nextInt(4) == 0) 40_000 else 6_000))
            voice(guidance = random.nextInt(4) == 0)
            advance(random.nextLong(5_000))
            when (random.nextInt(8)) {
                0 -> play()
                1 -> focus(FocusChange.GAIN)
                2 -> inCall = random.nextBoolean()
                3 -> {
                    send(RadioEvent.Stop)
                    play()
                }
            }
        }
    }

    private fun FakeRadio.randomStep(random: Random) {
        when (random.nextInt(18)) {
            0 -> play(StartKind.DRIVER, sessions.random(random))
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
            16, 17 -> callWithGaps(random)
        }
        advance(random.nextLong(if (random.nextBoolean()) 40_000 else 5_000))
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
        if (audible) {
            assertEquals("seed $seed", Focus.HELD, state.focus)
            assertTrue("seed $seed", !state.muted && state.gate == Gate.NONE && state.wanted && state.online)
        }
        if (!state.wanted) assertTrue("seed $seed: ${timers}", timers.isEmpty())
    }

    @Test fun neverSoundsWhenItMayNot() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            val radio = FakeRadio()
            CallListener(radio, seed)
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
