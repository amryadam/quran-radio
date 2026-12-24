// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.RadioAction.AbandonFocus
import app.quranradio.radio.RadioAction.CancelTimer
import app.quranradio.radio.RadioAction.CheckSound
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.EndService
import app.quranradio.radio.RadioAction.Hold
import app.quranradio.radio.RadioAction.Log
import app.quranradio.radio.RadioAction.PauseCarPlay
import app.quranradio.radio.RadioAction.RequestFocus
import app.quranradio.radio.RadioAction.SendPauseKey
import app.quranradio.radio.RadioAction.SetMuted
import app.quranradio.radio.RadioAction.StartTimer

data class Step(val state: RadioState, val actions: List<RadioAction>)

/** Decides everything about playing. Pure: it holds no state and touches no Android class. */
class RadioMachine {
    fun reduce(state: RadioState, event: RadioEvent, nowMs: Long): Step = Turn(state, nowMs).run(event)

    companion object {
        const val LOSS_CHECK_MS = 3_000L
        const val SESSION_NEAR_LOSS_MS = 3_000L
        const val CALL_END_MS = 5_000L
        const val QUIET_MS = 5_000L
        const val COME_BACK_MS = 1_000L
        const val TAKING_TURNS_MS = 30_000L // instead, after three short returns
        const val CARPLAY_PAUSE_MS = 3_000L
        const val GUIDANCE_LIMIT_MS = 30_000L
        const val MUTE_LIMIT_MS = 30_000L
        const val RECOVERY_MS = 10_000L
        const val STALL_MS = 20_000L
        const val RELAY_STALL_MS = 8_000L
        const val STEADY_MS = 30_000L
        const val OTHER_SOUND_LIMIT_MS = 60_000L
        const val SOUND_CHECK_MS = 1_000L
        const val SHORT_RESUME_MS = 10_000L
        const val MAX_RECLAIMS = 3
        const val MAX_SHORT_RESUMES = 3
        const val WINDOW_MS = 600_000L
        val RETRY_MS = listOf(2_000L, 4_000L, 8_000L, 16_000L, 20_000L)
    }
}

/** One event being worked through. `s` is the state so far and `actions` what must be done. */
private class Turn(private var s: RadioState, private val nowMs: Long) {
    private val actions = mutableListOf<RadioAction>()

    /** The player is open, whether or not it can be heard. */
    private val connected: Boolean
        get() = s.player == PlayerPhase.CONNECTING || s.player == PlayerPhase.PLAYING

    /** The radio may sound only with focus and without a mute reason. */
    private val maySound: Boolean
        get() = s.focus == Focus.HELD && !s.muted

    private val yielded: Boolean
        get() = s.wanted && s.gate == Gate.CARPLAY_MUSIC

    fun run(event: RadioEvent): Step {
        val gainWasDue = s.gainIsDue
        val callEndWasDue = s.callEndIsDue
        when (event) {
            is RadioEvent.Play -> play(event)
            RadioEvent.Stop -> if (s.wanted) finish(EndReason.DRIVER)
            RadioEvent.NetworkAvailable -> networkAvailable()
            RadioEvent.NetworkLost -> networkLost()
            is RadioEvent.ResumeSettingChanged -> resumeSettingChanged(event.on)
            else -> if (s.wanted) runWanted(event)
        }
        if (s.lossIsExplainedNow) s = s.copy(lossExplained = true)
        if (s.gainIsDue != gainWasDue || (s.needsTap && s.lossExplained)) watchForGain()
        if (s.callEndIsDue != callEndWasDue) watchForCallEnd()
        return Step(s, actions)
    }

    private fun runWanted(event: RadioEvent) {
        when (event) {
            is RadioEvent.FocusResult -> focusResult(event.result)
            is RadioEvent.FocusChanged -> focusChanged(event.change)
            is RadioEvent.SessionsChanged -> sessionsChanged(event.sessions)
            is RadioEvent.VoiceChanged -> voiceChanged(event.voice)
            is RadioEvent.SoundCheck -> soundCheck(event.musicActive, event.inCall)
            RadioEvent.PlayerReady -> playerReady()
            RadioEvent.PlayerBuffering -> playerBuffering()
            is RadioEvent.PlayerFailed -> if (connected) streamFailed(event.message)
            is RadioEvent.TimerFired -> timerFired(event.timer)
            else -> Unit
        }
    }

    // Start

    private fun play(event: RadioEvent.Play) {
        val driver = event.kind == StartKind.DRIVER
        if (s.wanted && (event.inCall || event.voice.callOrAssistant)) silencing(::callIsSeen)
        if (driver && s.wanted && s.phase == Phase.INTERRUPTED) return playWhileInterrupted(event)
        if (s.wanted && !(yielded && driver)) return
        val askCarPlay = !s.pauseFailed // the second tap after a failed pause does not wait again
        closeGate()
        s = RadioState(
            wanted = true,
            start = event.kind,
            online = s.online,
            held = s.held,
            sessions = event.sessions,
            voice = event.voice,
            inCall = s.inCall,
            callGoneSinceMs = s.callGoneSinceMs,
            guidanceIgnored = driver && event.voice.guidance,
            reclaimTimesMs = s.reclaimTimesMs,
            resumeAfterCarPlay = event.resumeAfterCarPlay,
            shortResumesMs = s.shortResumesMs,
        )
        lookForCall(event.inCall)
        if (s.guidanceMutes) start(Timer.GUIDANCE_LIMIT, RadioMachine.GUIDANCE_LIMIT_MS)
        when {
            !s.online -> waitForInternet()
            driver -> driverStart(event.musicActive, askCarPlay)
            else -> automaticStart(event.musicActive)
        }
    }

    /** The driver hears nothing and asks for it, so nothing but a call is waited for. */
    private fun playWhileInterrupted(event: RadioEvent.Play) {
        if (s.focus == Focus.HELD || s.callMutes) return
        s = s.copy(sessions = event.sessions, voice = event.voice, guidanceIgnored = event.voice.guidance)
        if (s.focus == Focus.NONE) {
            driverStart(event.musicActive, askCarPlay = true)
        } else {
            if (s.sessions.carPlayPlaying) actions += PauseCarPlay
            actions += RequestFocus
        }
    }

    /** From here on the automatic rule applies, because the driver may start something else meanwhile. */
    private fun waitForInternet() {
        s = s.copy(start = StartKind.AUTOMATIC, lossAtMs = null)
    }

    private fun driverStart(musicActive: Boolean, askCarPlay: Boolean) {
        when {
            s.callMutes -> Unit // soundCheck() starts again from here when the call is over
            s.sessions.access && s.sessions.carPlayPlaying && askCarPlay -> {
                s = s.copy(gate = Gate.CARPLAY_PAUSE)
                actions += PauseCarPlay
                start(Timer.CARPLAY_PAUSE, RadioMachine.CARPLAY_PAUSE_MS)
            }
            else -> {
                if (s.sessions.access && s.sessions.carPlayPlaying) actions += PauseCarPlay // asked again, not waited for
                if (!s.sessions.access && musicActive) actions += SendPauseKey
                actions += RequestFocus
            }
        }
    }

    private fun callIsSeen() {
        s = s.copy(inCall = true, callGoneSinceMs = null)
    }

    /** A call has gaps in which nothing shows it, so it is over only after 5 s without any sign of it. */
    private fun lookForCall(modeShowsCall: Boolean) {
        if (modeShowsCall || s.voice.callOrAssistant) return callIsSeen()
        if (!s.inCall) return
        val goneSince = s.callGoneSinceMs ?: nowMs
        val over = nowMs - goneSince >= RadioMachine.CALL_END_MS
        s = s.copy(inCall = !over, callGoneSinceMs = goneSince.takeUnless { over })
    }

    /** The voice reports its own end, but the audio mode sends no event and is looked at when the 5 s end. */
    private fun watchForCallEnd() {
        if (s.callEndIsDue) {
            start(Timer.CALL_END, untilCallEnd)
            if (s.focus == Focus.HELD && s.player == PlayerPhase.IDLE && !s.held) hold()
        } else {
            cancel(Timer.CALL_END)
        }
    }

    private val untilCallEnd: Long
        get() = (RadioMachine.CALL_END_MS - (nowMs - (s.callGoneSinceMs ?: nowMs))).coerceAtLeast(0)

    private fun automaticStart(musicActive: Boolean) {
        when {
            s.sessions.access && s.sessions.carPlayPlaying -> yieldToCarPlay()
            // The way back from CarPlay music led through a time without internet. The same rule still holds.
            s.afterCarPlay && s.sessions.access && otherSound(musicActive) -> {
                s = s.copy(gate = Gate.CARPLAY_MUSIC)
                if (s.quiet) start(Timer.QUIET, comeBackMs)
            }
            otherSound(musicActive) -> {
                s = s.copy(gate = Gate.OTHER_SOUND)
                start(Timer.OTHER_SOUND_LIMIT, RadioMachine.OTHER_SOUND_LIMIT_MS)
                start(Timer.SOUND_CHECK, RadioMachine.SOUND_CHECK_MS)
            }
            else -> actions += RequestFocus
        }
    }

    private fun otherSound(musicActive: Boolean): Boolean = when {
        s.callMutes || s.guidanceMutes || s.voice.other || (s.waitsForTrack && s.voice.media) -> true
        s.sessions.access && s.sessions.otherPlaying -> true
        else -> heardMusic(musicActive)
    }

    /**
     * DiPlay's silent track counts as active music, and it stays open for about 6 s after the music.
     * DiPlay passes on what the iPhone itself says about playing, so its session is believed instead.
     */
    private fun heardMusic(musicActive: Boolean) = musicActive && !(s.sessions.access && s.sessions.carPlayPresent)

    /** The answer to CheckSound. What it means depends on what the radio is waiting for. */
    private fun soundCheck(musicActive: Boolean, inCall: Boolean) {
        val wasMuted = s.muted
        silencing { lookForCall(inCall) }
        when {
            s.focus == Focus.CHECKING -> judgeLoss()
            // Our own open player would count as music.
            s.gainIsDue -> if (!connected) recoverAfterSilence(musicActive || inCall)
            s.focus != Focus.NONE -> if (wasMuted && !s.muted) goOn()
            s.gate == Gate.CARPLAY_MUSIC -> comeBackIfQuiet(musicActive)
            s.gate == Gate.OTHER_SOUND -> if (!otherSound(musicActive)) {
                closeGate()
                actions += RequestFocus
            }
            s.gate == Gate.CARPLAY_PAUSE || !s.online -> Unit
            s.callMutes && (s.start == StartKind.DRIVER || s.lossAtMs != null) -> Unit
            s.start == StartKind.DRIVER -> driverStart(musicActive, askCarPlay = true)
            else -> automaticStart(musicActive)
        }
    }

    private fun closeGate() {
        when (s.gate) {
            Gate.NONE -> return
            Gate.OTHER_SOUND -> {
                cancel(Timer.OTHER_SOUND_LIMIT)
                cancel(Timer.SOUND_CHECK)
            }
            Gate.CARPLAY_PAUSE -> cancel(Timer.CARPLAY_PAUSE)
            Gate.CARPLAY_MUSIC -> cancel(Timer.QUIET)
        }
        s = s.copy(gate = Gate.NONE)
    }

    // Audio focus

    private fun focusResult(result: FocusAnswer) {
        if (s.focus == Focus.HELD || s.focus == Focus.CHECKING) return
        when (result) {
            FocusAnswer.GRANTED -> focusHeld()
            FocusAnswer.DELAYED -> s = s.copy(
                focus = Focus.DELAYED,
                lossExplained = s.lossExplained && s.focus != Focus.NONE, // each loss needs its own sign
            )
            // While a gain is missing, the wait for it goes on as before.
            FocusAnswer.FAILED -> if (s.focus == Focus.NONE) finish(EndReason.OTHER_APP)
        }
    }

    private fun focusHeld() {
        s = s.copy(focus = Focus.HELD, lossAtMs = null, afterCarPlay = false, waitsForTrack = false)
        goOn()
    }

    /** Some firmware takes the focus for a moment and never gives it back. */
    private fun watchForGain() {
        s = s.copy(silentSinceMs = null, needsTap = false)
        if (s.gainIsDue) {
            // An ordinary gain comes at once. It finds the player still open for the first 5 s.
            start(Timer.RECOVERY, if (connected) RadioMachine.QUIET_MS else RadioMachine.SOUND_CHECK_MS)
        } else {
            cancel(Timer.RECOVERY)
        }
    }

    /**
     * Asks for the focus again after 10 s in which every look found silence.
     * If nobody was ever seen, somebody unseen may still hold it, and then only the driver asks.
     */
    private fun recoverAfterSilence(sound: Boolean) {
        val since = if (sound) null else s.silentSinceMs ?: nowMs
        val silentLongEnough = since != null && nowMs - since >= RadioMachine.RECOVERY_MS
        s = s.copy(
            silentSinceMs = if (silentLongEnough) nowMs else since, // a refusal starts the 10 s again
            lossExplained = s.lossExplained || sound,
        )
        if (silentLongEnough && !s.lossExplained) {
            actions += Log("No focus gain came and nobody was seen, waiting for the driver")
            s = s.copy(needsTap = true)
            return
        }
        start(Timer.RECOVERY, if (sound) RadioMachine.QUIET_MS else RadioMachine.SOUND_CHECK_MS)
        if (silentLongEnough) {
            actions += Log("No focus gain came, asking again")
            actions += RequestFocus
        }
    }

    private fun focusChanged(change: FocusChange) {
        when (change) {
            FocusChange.GAIN -> if (s.focus == Focus.LOST_FOR_NOW || s.focus == Focus.DELAYED) focusHeld()
            FocusChange.LOSS_TRANSIENT, FocusChange.LOSS_TRANSIENT_CAN_DUCK -> if (s.focus == Focus.HELD) {
                silencing { s = s.copy(focus = Focus.LOST_FOR_NOW, lossExplained = false) }
            }
            FocusChange.LOSS -> if (s.focus != Focus.NONE && s.focus != Focus.CHECKING) focusLost()
        }
    }

    private fun focusLost() {
        silencing {
            s = s.copy(
                focus = Focus.CHECKING,
                lossAtMs = nowMs,
                carPlayPlayedSinceLoss = s.sessions.carPlayPlaying,
                trackSinceLoss = s.voice.media,
            )
        }
        if (s.sessions.access) {
            start(Timer.LOSS_CHECK, RadioMachine.LOSS_CHECK_MS)
        } else {
            finish(EndReason.OTHER_APP)
        }
    }

    private fun judgeLoss() {
        val loss = s.lossAtMs ?: return
        val sessions = s.sessions
        val appeared = sessions.carPlayAppearedAtMs
        val near = RadioMachine.SESSION_NEAR_LOSS_MS
        val carPlayJustConnected =
            sessions.carPlayPresent && appeared != null && appeared in (loss - near)..(loss + near)
        val reclaims = recent(s.reclaimTimesMs)
        when {
            sessions.carPlayPlaying -> yieldToCarPlay()
            carPlayJustConnected && !sessions.otherPlaying && reclaims.size < RadioMachine.MAX_RECLAIMS -> {
                actions += Log("Taking focus back, ${reclaims.size + 1} of ${RadioMachine.MAX_RECLAIMS}")
                s = s.copy(
                    focus = Focus.NONE,
                    start = StartKind.AUTOMATIC, // if somebody delays it, look again before asking
                    reclaimTimesMs = reclaims + nowMs,
                )
                if (s.callMutes || s.voice.other) {
                    hold() // our own silent player would count as music when the radio looks again
                    goOn()
                } else {
                    actions += RequestFocus
                }
            }
            // The music took the focus and stopped again, or a call paused it, before the 3 s ended.
            s.carPlayPlayedSinceLoss && !sessions.otherPlaying -> yieldToCarPlay()
            // An app on the phone opened CarPlay's sound, and DiPlay's session says nothing about it.
            sessions.carPlayPresent && s.trackSinceLoss && !sessions.otherPlaying -> yieldToCarPlay(waitsForTrack = true)
            else -> finish(EndReason.OTHER_APP)
        }
    }

    private fun recent(times: List<Long>) = times.filter { nowMs - it < RadioMachine.WINDOW_MS }

    // After CarPlay music

    private fun yieldToCarPlay(pauseFailed: Boolean = false, waitsForTrack: Boolean = false) {
        val loss = s.lossAtMs
        val resumed = s.resumedAtMs
        val short = loss != null && resumed != null && loss - resumed < RadioMachine.SHORT_RESUME_MS
        val shortResumes = recent(s.shortResumesMs) + listOfNotNull(nowMs.takeIf { short })
        s = s.copy(pauseFailed = pauseFailed, waitsForTrack = waitsForTrack, shortResumesMs = shortResumes)
        if (!s.resumeAfterCarPlay || !s.sessions.access) {
            finish(EndReason.CARPLAY_MUSIC)
            return
        }
        // GUIDANCE_LIMIT goes on: a navigation voice left open must not hold the radio back by itself.
        Timer.entries.filter { it != Timer.GUIDANCE_LIMIT }.forEach(::cancel)
        s = s.copy(
            start = StartKind.AUTOMATIC,
            focus = Focus.NONE,
            gate = Gate.CARPLAY_MUSIC,
            afterCarPlay = true,
            source = StreamSource.OFFICIAL,
            failedRounds = 0,
            lossAtMs = null,
            resumedAtMs = null,
        )
        hold()
        actions += AbandonFocus
        actions += Log("Waiting for CarPlay music to end")
        if (s.quiet) start(Timer.QUIET, comeBackMs)
    }

    /** Longer when the returns keep getting lost, so that two apps do not take turns all the time. */
    private val comeBackMs: Long
        get() {
            val takingTurns = recent(s.shortResumesMs).size >= RadioMachine.MAX_SHORT_RESUMES
            return if (takingTurns) RadioMachine.TAKING_TURNS_MS else RadioMachine.COME_BACK_MS
        }

    /** Makes a change, and starts or cancels the quiet second when it ends or breaks the quiet. */
    private fun watchingQuiet(change: () -> Unit) {
        val wasQuiet = s.quiet
        change()
        if (!yielded || s.quiet == wasQuiet) return
        if (s.quiet) start(Timer.QUIET, comeBackMs) else cancel(Timer.QUIET)
    }

    /** Our own player gives no sound here, so active music is always somebody else's. */
    private fun comeBackIfQuiet(musicActive: Boolean) {
        if (!s.quiet) return
        if (s.inCall || heardMusic(musicActive)) {
            start(Timer.QUIET, if (s.inCall) untilCallEnd else RadioMachine.COME_BACK_MS)
            return
        }
        closeGate()
        s = s.copy(pauseFailed = false)
        if (s.online) {
            s = s.copy(resumedAtMs = nowMs)
            actions += Log("CarPlay music ended")
            actions += RequestFocus
        } else {
            waitForInternet()
        }
    }

    private fun resumeSettingChanged(on: Boolean) {
        s = s.copy(resumeAfterCarPlay = on)
        if (yielded && !on) finish(EndReason.CARPLAY_MUSIC)
    }

    // Sessions and voices

    private fun sessionsChanged(sessions: SessionSnapshot) {
        // Once the session speaks, it also tells the end.
        watchingQuiet { s = s.copy(sessions = sessions, waitsForTrack = s.waitsForTrack && !sessions.carPlayPlaying) }
        if (s.focus == Focus.CHECKING && sessions.carPlayPlaying) s = s.copy(carPlayPlayedSinceLoss = true)
        when (s.gate) {
            Gate.NONE -> Unit
            Gate.CARPLAY_MUSIC -> if (!sessions.access) finish(EndReason.CARPLAY_MUSIC)
            Gate.OTHER_SOUND -> if (sessions.access && sessions.carPlayPlaying) yieldToCarPlay()
            // Without access nobody can say that the music stopped, so the 3 s go on.
            Gate.CARPLAY_PAUSE -> if (sessions.access && !sessions.carPlayPlaying) {
                closeGate()
                goOn()
            }
        }
    }

    private fun voiceChanged(voice: VoiceSnapshot) {
        val before = s
        // Started before MUTE_LIMIT, so it is handled first when both end together.
        if (voice.guidance && !before.voice.guidance) start(Timer.GUIDANCE_LIMIT, RadioMachine.GUIDANCE_LIMIT_MS)
        if (!voice.guidance && before.voice.guidance) cancel(Timer.GUIDANCE_LIMIT)
        silencing {
            watchingQuiet {
                s = s.copy(
                    voice = voice,
                    trackSinceLoss = s.trackSinceLoss || voice.media,
                    guidanceIgnored = s.guidanceIgnored && voice.guidance,
                    inCall = s.inCall || voice.callOrAssistant,
                    callGoneSinceMs = when {
                        voice.callOrAssistant -> null
                        before.voice.callOrAssistant -> nowMs
                        else -> s.callGoneSinceMs
                    },
                )
            }
        }
        if (before.muted && !s.muted) goOn()
    }

    /** Makes a change, and mutes the player at once if it may no longer sound. */
    private fun silencing(change: () -> Unit) {
        val couldSound = maySound
        change()
        if (couldSound && !maySound && connected) {
            actions += SetMuted(true)
            start(Timer.MUTE_LIMIT, RadioMachine.MUTE_LIMIT_MS)
        }
    }

    /** Called whenever something that held the radio back may have ended. */
    private fun goOn() {
        if (s.gate != Gate.NONE || s.muted || !s.online) return
        when {
            s.focus == Focus.NONE -> actions += CheckSound // soundCheck() starts again from there
            connected -> {
                cancel(Timer.MUTE_LIMIT)
                actions += SetMuted(false)
            }
            s.player == PlayerPhase.IDLE -> connect(s.source)
            else -> Unit // RETRY_WAIT: the retry timer goes on
        }
    }

    // Network and stream

    private fun networkAvailable() {
        val wasOnline = s.online
        s = s.copy(online = true)
        if (s.held) actions += Hold // over the new network
        if (!s.wanted || yielded) return
        cancelStreamTimers()
        s = s.copy(source = StreamSource.OFFICIAL, otherStreamTried = false, failedRounds = 0)
        when {
            maySound -> connect(StreamSource.OFFICIAL)
            s.player != PlayerPhase.IDLE -> disconnect()
            !wasOnline && s.focus == Focus.NONE -> actions += CheckSound
        }
    }

    private fun networkLost() {
        s = s.copy(online = false)
        if (yielded && s.held) actions += Disconnect // it stays held, and the next network loads it again
        if (!s.wanted || yielded) return
        disconnect()
        closeGate()
        if (s.focus == Focus.NONE) waitForInternet()
    }

    private fun connect(source: StreamSource) {
        s = s.copy(source = source, player = PlayerPhase.CONNECTING, held = false)
        actions += Connect(source)
        startStallTimer()
    }

    /** The relay gets less time, because the official stream is tried again only after it. */
    private fun startStallTimer() = start(Timer.STALL, stallMs)

    private val stallMs: Long
        get() = if (s.source == StreamSource.RELAY) RadioMachine.RELAY_STALL_MS else RadioMachine.STALL_MS

    private fun disconnect() {
        cancelStreamTimers()
        cancel(Timer.MUTE_LIMIT)
        s = s.copy(player = PlayerPhase.IDLE, held = false)
        actions += Disconnect
    }

    /** Ends the sound and goes on loading, so that it can come back at once. This costs as much data as playing. */
    private fun hold() {
        if (s.source == StreamSource.RELAY) return disconnect() // the relay has no list to go on from, it would go stale
        cancelStreamTimers()
        cancel(Timer.MUTE_LIMIT)
        s = s.copy(player = PlayerPhase.IDLE, otherStreamTried = false, held = true)
        actions += if (s.online) Hold else Disconnect
    }

    private fun cancelStreamTimers() {
        cancel(Timer.STALL)
        cancel(Timer.STEADY)
        cancel(Timer.RETRY)
    }

    private fun playerReady() {
        if (s.player != PlayerPhase.CONNECTING) return
        s = s.copy(player = PlayerPhase.PLAYING)
        cancel(Timer.STALL)
        start(Timer.STEADY, RadioMachine.STEADY_MS)
    }

    private fun playerBuffering() {
        if (s.player != PlayerPhase.PLAYING) return
        s = s.copy(player = PlayerPhase.CONNECTING)
        cancel(Timer.STEADY)
        startStallTimer()
    }

    private fun streamFailed(reason: String) {
        actions += Log("Stream ${s.source} failed: $reason")
        when {
            !maySound -> {
                disconnect()
                s = s.copy(source = StreamSource.OFFICIAL, otherStreamTried = false)
            }
            !s.otherStreamTried -> {
                cancelStreamTimers()
                s = s.copy(otherStreamTried = true)
                connect(s.source.other)
            }
            else -> {
                disconnect()
                val wait = RadioMachine.RETRY_MS[s.failedRounds.coerceAtMost(RadioMachine.RETRY_MS.lastIndex)]
                s = s.copy(
                    player = PlayerPhase.RETRY_WAIT,
                    source = StreamSource.OFFICIAL,
                    otherStreamTried = false,
                    failedRounds = s.failedRounds + 1,
                )
                start(Timer.RETRY, wait)
            }
        }
    }

    // Timers. Each one checks that it still applies, so a stale timer does nothing.

    private fun timerFired(timer: Timer) {
        when (timer) {
            Timer.LOSS_CHECK -> if (s.focus == Focus.CHECKING) actions += CheckSound
            Timer.CALL_END -> if (s.callEndIsDue) {
                start(Timer.CALL_END, RadioMachine.CALL_END_MS)
                actions += CheckSound
            }
            Timer.QUIET -> if (yielded) actions += CheckSound
            Timer.SOUND_CHECK -> if (s.gate == Gate.OTHER_SOUND) {
                start(Timer.SOUND_CHECK, RadioMachine.SOUND_CHECK_MS)
                actions += CheckSound
            }
            Timer.OTHER_SOUND_LIMIT -> if (s.gate == Gate.OTHER_SOUND) {
                // A call may last long, and the radio must still come when it ends.
                if (s.callMutes) {
                    start(Timer.OTHER_SOUND_LIMIT, RadioMachine.OTHER_SOUND_LIMIT_MS)
                } else {
                    finish(EndReason.OTHER_APP)
                }
            }
            Timer.CARPLAY_PAUSE -> if (s.gate == Gate.CARPLAY_PAUSE) yieldToCarPlay(pauseFailed = true)
            Timer.GUIDANCE_LIMIT -> if (s.guidanceMutes) {
                watchingQuiet { s = s.copy(guidanceIgnored = true) }
                goOn()
            }
            Timer.MUTE_LIMIT -> if (connected && !maySound) hold()
            Timer.RECOVERY -> if (s.gainIsDue) {
                if (connected) { // our own silent player counts as music, so it goes first
                    hold()
                    start(Timer.RECOVERY, RadioMachine.SOUND_CHECK_MS)
                } else {
                    actions += CheckSound
                }
            }
            Timer.STALL -> if (s.player == PlayerPhase.CONNECTING) streamFailed("no sound for ${stallMs / 1_000} s")
            Timer.STEADY -> if (s.player == PlayerPhase.PLAYING) {
                s = s.copy(failedRounds = 0, otherStreamTried = false)
            }
            Timer.RETRY -> if (s.player == PlayerPhase.RETRY_WAIT) {
                s = s.copy(player = PlayerPhase.IDLE)
                goOn()
            }
        }
    }

    private fun start(timer: Timer, delayMs: Long) {
        actions += StartTimer(timer, delayMs)
    }

    private fun cancel(timer: Timer) {
        actions += CancelTimer(timer)
    }

    // End

    private fun finish(reason: EndReason) {
        Timer.entries.forEach(::cancel)
        actions += Disconnect
        actions += AbandonFocus
        actions += Log("Ended: $reason")
        actions += EndService
        s = RadioState(
            wanted = false,
            end = reason,
            start = s.start,
            online = s.online,
            inCall = s.callMutes,             // a new start must not come into the same call
            callGoneSinceMs = if (s.callMutes) s.callGoneSinceMs ?: nowMs else null,
            source = s.source,
            reclaimTimesMs = s.reclaimTimesMs,
            resumeAfterCarPlay = s.resumeAfterCarPlay,
            pauseFailed = s.pauseFailed && reason == EndReason.CARPLAY_MUSIC,
            shortResumesMs = s.shortResumesMs,
        )
    }
}
