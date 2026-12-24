// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.RadioAction.CancelTimer
import app.quranradio.radio.RadioAction.CheckSound
import app.quranradio.radio.RadioAction.RequestFocus
import app.quranradio.radio.RadioAction.StartTimer

/** Drives the real machine with a fake clock, and answers its questions the way the controller does. */
class FakeRadio(online: Boolean = true) {
    private data class Running(val timer: Timer, val dueMs: Long, val order: Int)

    private val machine = RadioMachine()
    private val running = mutableListOf<Running>()
    private var order = 0

    var nowMs = 1_000_000L
        private set
    var state = RadioState(online = online)
        private set
    val actions = mutableListOf<RadioAction>()

    var focusAnswer = FocusAnswer.GRANTED
    var musicActive = false
    var inCall = false
    var resumeAfterCarPlay = true

    val phase get() = state.phase
    val timers get() = running.map { it.timer }.toSet()

    /** What Android would list now. The machine hears of a change only while the radio is wanted. */
    var voice = VoiceSnapshot()
        private set

    /** The player can be heard, worked out from the actions alone. */
    val audible get() = open && !silenced
    private var open = false
    private var silenced = false

    /** The stream is loaded without a sound, worked out from the actions alone. */
    var ready = false
        private set

    /** Told of each event before it is worked through, and again when everything that follows from it is done. */
    var beforeEvent: (RadioEvent) -> Unit = {}
    var afterEvent: () -> Unit = {}

    /** Told of each focus request that does not come directly from a tap, with the states before and after. */
    var onRequest: (RadioState, RadioState) -> Unit = { _, _ -> }

    fun send(event: RadioEvent) {
        beforeEvent(event)
        val before = state
        val step = machine.reduce(state, event, nowMs)
        state = step.state
        step.actions.forEach { action ->
            actions += action
            when (action) {
                is StartTimer -> {
                    running.removeAll { it.timer == action.timer }
                    running += Running(action.timer, nowMs + action.delayMs, order++)
                }
                is CancelTimer -> running.removeAll { it.timer == action.timer }
                RequestFocus -> {
                    if ((event as? RadioEvent.Play)?.kind != StartKind.DRIVER) onRequest(before, step.state)
                    send(RadioEvent.FocusResult(focusAnswer))
                }
                CheckSound -> send(RadioEvent.SoundCheck(musicActive, inCall))
                is RadioAction.Connect -> {
                    open = true
                    silenced = false
                    ready = false
                }
                RadioAction.Hold -> {
                    open = false
                    ready = true
                }
                RadioAction.Disconnect -> {
                    open = false
                    ready = false
                }
                is RadioAction.SetMuted -> silenced = action.muted
                else -> Unit
            }
        }
        afterEvent()
    }

    /** Moves the clock and fires every timer that ends on the way, in order. */
    fun advance(ms: Long) {
        val until = nowMs + ms
        while (true) {
            val next = running.filter { it.dueMs <= until }
                .minWithOrNull(compareBy({ it.dueMs }, { it.order })) ?: break
            running -= next
            nowMs = next.dueMs
            send(RadioEvent.TimerFired(next.timer))
        }
        nowMs = until
    }

    fun play(
        kind: StartKind = StartKind.DRIVER,
        sessions: SessionSnapshot = access(),
        voice: VoiceSnapshot = this.voice,
    ) {
        this.voice = voice
        send(RadioEvent.Play(kind, sessions, voice, musicActive, inCall, resumeAfterCarPlay))
    }

    /** Taps Play and lets the sound begin. */
    fun playing(sessions: SessionSnapshot = access()): FakeRadio {
        play(sessions = sessions)
        send(RadioEvent.PlayerReady)
        actions.clear()
        return this
    }

    /** Plays, then CarPlay music takes the sound and the radio yields. */
    fun yielded(): FakeRadio {
        playing()
        carPlayMusicStarts()
        actions.clear()
        return this
    }

    fun carPlayMusicStarts() {
        focus(FocusChange.LOSS)
        sessions(access(carPlayPlaying = true))
        advance(3_000)
    }

    fun carPlayPauses() = sessions(access(carPlayPresent = true))
    fun sessions(sessions: SessionSnapshot) = send(RadioEvent.SessionsChanged(sessions))
    fun focus(change: FocusChange) = send(RadioEvent.FocusChanged(change))
    fun voice(call: Boolean = false, guidance: Boolean = false, media: Boolean = false, other: Boolean = false) {
        voice = VoiceSnapshot(callOrAssistant = call, guidance = guidance, media = media, other = other)
        send(RadioEvent.VoiceChanged(voice))
    }
    fun fail() = send(RadioEvent.PlayerFailed("ERROR_CODE_IO_BAD_HTTP_STATUS"))

    /** What was done, without timers, checks and log lines. */
    fun done(): List<RadioAction> = actions.filterNot {
        it is StartTimer || it is CancelTimer || it is RadioAction.Log || it == CheckSound
    }

    companion object {
        fun access(
            carPlayPlaying: Boolean = false,
            otherPlaying: Boolean = false,
            carPlayPresent: Boolean = carPlayPlaying,
            appearedAtMs: Long? = null,
        ) = SessionSnapshot(true, carPlayPresent, appearedAtMs, carPlayPlaying, otherPlaying)

        val noAccess = SessionSnapshot(access = false)
    }
}
