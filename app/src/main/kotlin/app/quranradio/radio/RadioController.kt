// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.media.AudioManager
import app.quranradio.audio.CarSound
import app.quranradio.audio.FocusGate
import app.quranradio.audio.SessionWatch
import app.quranradio.audio.VoiceWatch
import app.quranradio.log.EventLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Runs the machine on the main thread, carries out its actions, and publishes its state. */
class RadioController(
    private val player: StreamPlayer,
    private val focus: FocusGate,
    private val sessions: SessionWatch,
    private val voices: VoiceWatch,
    private val network: NetworkWatch,
    private val timers: RadioTimers,
    private val sound: CarSound,
    private val store: RadioStore,
    private val log: EventLog,
    private val elapsedMs: () -> Long,
    private val resumeAfterCarPlay: () -> Boolean,
    private val scope: CoroutineScope,
) {
    private val machine = RadioMachine()
    private val waiting = ArrayDeque<RadioEvent>()
    private var working = false
    private var current = RadioState()
    private var stops = 0
    private var lastLook = ""
    private val published = MutableStateFlow(current)
    val state: StateFlow<RadioState> = published

    /** Set by the service while it lives. */
    var endService: () -> Unit = {}

    /** The start is on the disk before any sound, so that a crash or a lost battery never starts the radio twice. */
    suspend fun play(kind: StartKind) {
        if (!current.wanted) {
            val before = stops
            store.saveStart()
            lastLook = ""
            if (stops != before) return endService() // Stop came while the disk was busy
        }
        if (!current.wanted) {
            network.start()
            sessions.start()
            voices.start()
        }
        dispatch(
            RadioEvent.Play(
                kind = kind,
                sessions = sessions.snapshot(),
                voice = voices.snapshot(),
                musicActive = sound.musicActive,
                inCall = sound.inCall,
                resumeAfterCarPlay = resumeAfterCarPlay(),
            )
        )
    }

    fun stop() {
        stops++
        scope.launch { store.saveStop() }
        dispatch(RadioEvent.Stop)
    }

    /** Takes events one after another, also those that come while another is being carried out. */
    fun dispatch(event: RadioEvent) {
        waiting += event
        if (working) return
        working = true
        try {
            while (waiting.isNotEmpty()) take(waiting.removeFirst())
        } finally {
            working = false
        }
        if (published.value.phase != current.phase) {
            log.add("${published.value.phase} -> ${current.phase}, ${current.source}")
        }
        published.value = current
    }

    private fun take(event: RadioEvent) {
        describe(event)?.let(log::add)
        val step = machine.reduce(current, event, elapsedMs())
        current = step.state
        step.actions.forEach(::carryOut)
    }

    private fun carryOut(action: RadioAction) {
        when (action) {
            is RadioAction.Connect -> player.connect(action.source)
            is RadioAction.SetMuted -> player.setMuted(action.muted)
            RadioAction.Hold -> player.hold()
            RadioAction.Disconnect -> player.disconnect()
            RadioAction.RequestFocus -> dispatch(RadioEvent.FocusResult(focus.request()))
            RadioAction.AbandonFocus -> focus.abandon()
            RadioAction.PauseCarPlay -> sessions.pauseCarPlay()
            RadioAction.SendPauseKey -> sound.sendPauseKey()
            RadioAction.CheckSound -> look()
            is RadioAction.StartTimer -> timers.start(action.timer, action.delayMs)
            is RadioAction.CancelTimer -> timers.cancel(action.timer)
            RadioAction.EndService -> end()
            is RadioAction.Log -> log.add(action.text)
        }
    }

    /** One look at what sends no event. The log gets a line only when the answer is not the one before. */
    private fun look() {
        val music = sound.musicActive
        val mode = sound.mode
        val line = "Sound: mode $mode, music $music, ${describe(current.voice)}, ${describe(current.sessions)}"
        if (line != lastLook) log.add(line)
        lastLook = line
        dispatch(RadioEvent.SoundCheck(music, inCall = mode != AudioManager.MODE_NORMAL))
    }

    private fun end() {
        scope.launch { store.saveEnd() }
        voices.stop()
        sessions.stop()
        network.stop()
        endService()
    }

    /** What the event log shows. It never holds an address, a title or a position. */
    private fun describe(event: RadioEvent): String? = when (event) {
        is RadioEvent.Play -> "Play, ${event.kind}, music ${event.musicActive}, call mode ${event.inCall}"
        RadioEvent.Stop -> "Stop"
        RadioEvent.NetworkAvailable -> "Network available"
        RadioEvent.NetworkLost -> "Network lost"
        is RadioEvent.FocusResult -> "Focus request ${event.result}"
        is RadioEvent.FocusChanged -> "Focus ${event.change}"
        is RadioEvent.SessionsChanged -> "Sessions: ${describe(event.sessions)}"
        is RadioEvent.VoiceChanged -> "Voices: ${describe(event.voice)}"
        else -> null
    }

    private fun describe(voice: VoiceSnapshot) =
        "call or assistant ${voice.callOrAssistant}, guidance ${voice.guidance}, " +
            "music player ${voice.media}, other player ${voice.other}"

    private fun describe(sessions: SessionSnapshot): String {
        val carPlay = when {
            !sessions.access -> return "no notification access"
            sessions.carPlayPlaying -> "playing"
            sessions.carPlayPresent -> "present, not playing"
            else -> "none"
        }
        return "CarPlay $carPlay, other app playing ${sessions.otherPlaying}"
    }
}
