// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Application
import android.media.AudioManager
import app.quranradio.FakeLog
import app.quranradio.MemoryValues
import app.quranradio.audio.CarSound
import app.quranradio.audio.FocusGate
import app.quranradio.audio.SessionWatch
import app.quranradio.audio.VoiceWatch
import app.quranradio.mainScope
import app.quranradio.onMain
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class RadioControllerTest {
    private val calls = mutableListOf<String>()
    private var online = true
    private var sessions = FakeRadio.access()
    private val log = FakeLog()
    private val values = MemoryValues()
    private val store = RadioStore(values) { 7 }
    private lateinit var controller: RadioController

    private val sound = object : CarSound {
        override var musicActive = false
        override var mode = AudioManager.MODE_NORMAL
        override fun sendPauseKey() { calls += "pause key" }
    }

    init {
        controller = RadioController(
            player = object : StreamPlayer {
                override fun connect(source: StreamSource) { calls += "connect $source" }
                override fun setMuted(muted: Boolean) { calls += "muted $muted" }
                override fun hold() { calls += "hold" }
                override fun disconnect() { calls += "disconnect" }
            },
            focus = object : FocusGate {
                override fun request() = FocusAnswer.GRANTED.also { calls += "focus" }
                override fun abandon() { calls += "abandon" }
            },
            sessions = object : SessionWatch {
                override fun start() { calls += "sessions on" }
                override fun stop() { calls += "sessions off" }
                override fun snapshot() = sessions
                override fun pauseCarPlay() { calls += "pause CarPlay" }
            },
            voices = object : VoiceWatch {
                override fun start() { calls += "voices on" }
                override fun stop() { calls += "voices off" }
                override fun snapshot() = VoiceSnapshot()
            },
            network = object : NetworkWatch {
                override fun start() {
                    calls += "network on"
                    controller.dispatch(if (online) RadioEvent.NetworkAvailable else RadioEvent.NetworkLost)
                }
                override fun stop() { calls += "network off" }
            },
            timers = object : RadioTimers {
                override fun start(timer: Timer, delayMs: Long) = Unit
                override fun cancel(timer: Timer) = Unit
            },
            sound = sound,
            store = store,
            log = log,
            elapsedMs = { 0 },
            resumeAfterCarPlay = { true },
            scope = mainScope,
        )
        controller.endService = { calls += "end service" }
    }

    private fun play() = onMain { controller.play(StartKind.DRIVER) }

    @Test fun playSavesStartsTheWatchesAndConnects() {
        play()
        assertEquals(listOf("network on", "sessions on", "voices on", "focus", "connect OFFICIAL"), calls)
        assertTrue(store.wantedInThisBoot())
        assertTrue(store.bootHandled())
        controller.dispatch(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, controller.state.value.phase)
    }

    @Test fun aDriverStartWithInternetStaysADriverStart() {
        sessions = FakeRadio.access(carPlayPlaying = true)
        play()
        assertEquals("pause CarPlay", calls.last())
    }

    @Test fun playTwiceStartsNothingTwice() {
        play()
        val before = calls.toList()
        play()
        assertEquals(before, calls)
    }

    @Test fun stopEndsEverythingAndIsSaved() {
        play()
        calls.clear()
        controller.stop()
        assertEquals(
            listOf("disconnect", "abandon", "voices off", "sessions off", "network off", "end service"), calls,
        )
        assertFalse(store.wantedInThisBoot())
        assertEquals(Phase.STOPPED, controller.state.value.phase)
    }

    @Test fun stopBeforeAnyStartOnlyMarksTheBootAsHandled() {
        controller.stop()
        assertTrue(calls.isEmpty())
        assertTrue(store.bootHandled())
    }

    @Test fun waitingForCarPlayKeepsTheRadioWantedAndTheWatchesOn() {
        play()
        controller.dispatch(RadioEvent.FocusChanged(FocusChange.LOSS))
        controller.dispatch(RadioEvent.SessionsChanged(FakeRadio.access(carPlayPlaying = true)))
        controller.dispatch(RadioEvent.TimerFired(Timer.LOSS_CHECK))
        assertEquals(Phase.YIELDED, controller.state.value.phase)
        assertTrue(store.wantedInThisBoot())
        assertFalse("sessions off" in calls)
        assertFalse("end service" in calls)
    }

    @Test fun theAudioModeIsPassedOn() {
        sound.mode = AudioManager.MODE_IN_CALL
        play()
        assertEquals(Phase.INTERRUPTED, controller.state.value.phase)
        assertFalse("focus" in calls)
    }

    @Test fun theStepsBetweenAreNotPublished() = runTest(UnconfinedTestDispatcher()) {
        val seen = mutableListOf<Phase>()
        backgroundScope.launch { controller.state.collect { seen += it.phase } }
        play()
        controller.dispatch(RadioEvent.NetworkLost)
        controller.dispatch(RadioEvent.NetworkAvailable)
        assertEquals(
            listOf(Phase.STOPPED, Phase.CONNECTING, Phase.WAITING_FOR_INTERNET, Phase.CONNECTING),
            seen.fold(emptyList<Phase>()) { all, phase -> if (all.lastOrNull() == phase) all else all + phase },
        )
    }

    @Test fun theLogHoldsNoAddress() {
        play()
        controller.dispatch(RadioEvent.PlayerFailed("ERROR_CODE_IO_BAD_HTTP_STATUS"))
        controller.stop()
        assertTrue(log.lines.any { it == "CONNECTING -> STOPPED, RELAY" })
        assertFalse(log.lines.any { "http" in it || "webvideocore" in it || "radiojar" in it })
    }

    /** Car checks 5 and 7 are read from the log. */
    @Test fun aSoundCheckIsInTheLogOnlyWhenItsAnswerIsNew() {
        play()
        controller.dispatch(RadioEvent.FocusChanged(FocusChange.LOSS))
        controller.dispatch(RadioEvent.SessionsChanged(FakeRadio.access(carPlayPlaying = true)))
        controller.dispatch(RadioEvent.TimerFired(Timer.LOSS_CHECK))
        controller.dispatch(RadioEvent.SessionsChanged(FakeRadio.access()))
        log.lines.clear()
        fun look() = controller.dispatch(RadioEvent.TimerFired(Timer.QUIET))
        sound.musicActive = true
        look()
        look()
        sound.mode = AudioManager.MODE_RINGTONE
        look()
        look()
        assertEquals(
            listOf(
                "Sound: mode 0, music true, call or assistant false, guidance false, music player false, other player false, CarPlay none, other app playing false",
                "Sound: mode 1, music true, call or assistant false, guidance false, music player false, other player false, CarPlay none, other app playing false",
            ),
            log.lines,
        )
    }

    private val onDisk get() = RadioStore(values) { 7 }.also { onMain { it.load() } }

    @Test fun nothingSoundsBeforeTheStartIsOnTheDisk() {
        values.writable = CompletableDeferred()
        val starting = mainScope.launch { controller.play(StartKind.AUTOMATIC) }
        assertTrue(calls.isEmpty())
        assertFalse(onDisk.bootHandled())
        values.writable.complete(Unit)
        onMain { starting.join() }
        assertTrue(onDisk.bootHandled())
        assertEquals("connect OFFICIAL", calls.last())
    }

    @Test fun stopWinsWhileTheDiskIsBusy() {
        values.writable = CompletableDeferred()
        val starting = mainScope.launch { controller.play(StartKind.DRIVER) }
        controller.stop()
        values.writable.complete(Unit)
        onMain { starting.join() }
        assertEquals(listOf("end service"), calls)
        assertFalse(onDisk.wantedInThisBoot())
        assertTrue(onDisk.bootHandled())
    }
}
