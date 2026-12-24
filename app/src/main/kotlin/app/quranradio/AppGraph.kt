// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.quranradio.audio.AndroidCarSound
import app.quranradio.audio.AndroidFocusGate
import app.quranradio.audio.AndroidSessionWatch
import app.quranradio.audio.AndroidVoiceWatch
import app.quranradio.boot.BootStart
import app.quranradio.log.EventLog
import app.quranradio.log.FileEventLog
import app.quranradio.radio.AndroidNetworkWatch
import app.quranradio.radio.HandlerTimers
import app.quranradio.radio.Media3StreamPlayer
import app.quranradio.radio.RadioController
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.RadioService
import app.quranradio.radio.RadioStore
import app.quranradio.radio.StartKind
import app.quranradio.radio.StreamPlayer
import app.quranradio.schedule.ScheduleApi
import app.quranradio.schedule.ScheduleRepository
import app.quranradio.schedule.ScheduleSource
import app.quranradio.schedule.StoredScheduleRepository
import app.quranradio.settings.AppLanguage
import app.quranradio.storage.savedValues
import app.quranradio.text.RadioTexts
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Connects every part by hand. Created only after the user is unlocked. A test replaces what reaches the internet. */
class AppGraph(
    private val context: Context,
    testPlayer: StreamPlayer? = null,
    testSchedule: ScheduleSource? = null,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val buildDay = LocalDate.ofEpochDay(BuildConfig.BUILD_EPOCH_DAY)

    // The usual folder, by name: asking Android for it looks at the disk on this thread.
    private val files = File(context.dataDir, "files")

    val clocks = Clocks(SystemClock::elapsedRealtime, Instant::now, ZoneId::systemDefault)
    val log: EventLog = FileEventLog(File(files, "events.log"), LocalDateTime::now)
    val store = RadioStore(savedValues(context, "radio")) { RadioStore.bootCount(context.contentResolver) }
    val schedule: ScheduleRepository = StoredScheduleRepository(
        folder = File(files, "schedule"),
        source = testSchedule ?: ScheduleApi(addBytes = {}),
        online = { connectivity.activeNetwork != null },
        log = log,
    )
    val controller: RadioController = RadioController(
        player = testPlayer ?: Media3StreamPlayer(context, steadyVolume = { true }, addBytes = {}, ::emit),
        focus = AndroidFocusGate(audio, handler, ::emit),
        sessions = AndroidSessionWatch(context, handler, clocks.elapsedMs, ::emit),
        voices = AndroidVoiceWatch(audio, handler, ::emit),
        network = AndroidNetworkWatch(connectivity, handler, onWifi = {}, ::emit),
        timers = HandlerTimers(handler, ::emit),
        sound = AndroidCarSound(audio),
        store = store,
        log = log,
        elapsedMs = clocks.elapsedMs,
        resumeAfterCarPlay = { true },
        scope = scope,
    )
    val bootStart = BootStart(
        store = store,
        startWithCar = { true },
        elapsedMs = clocks.elapsedMs,
        log = log,
        withoutRadio = {},
        startRadio = { RadioService.play(context, StartKind.AUTOMATIC) },
    )

    private lateinit var loading: Job

    /** Set by the activity while it can be seen. */
    val screenOpen = MutableStateFlow(false)

    /** Counts how often the car's clock or zone was set. */
    val clockChanges = MutableStateFlow(0)

    private fun emit(event: RadioEvent) = controller.dispatch(event)

    fun texts(): RadioTexts = RadioTexts.of(context, AppLanguage.SAME_AS_CAR, clocks.zone())

    /** Waits until everything that was saved is in memory. Nothing may be decided or drawn before. */
    suspend fun load() = loading.join()

    fun whenLoaded(work: suspend () -> Unit): Job = scope.launch {
        load()
        work()
    }

    /** There are no widgets yet. Task 25 draws them here. */
    fun redrawWidgets(): Job = whenLoaded {}

    /** Called once, right after the creation. The disk is read on other threads. */
    fun start() {
        loading = scope.launch {
            store.load()
        }
        watchClock()
        whenLoaded { keepSchedule() }
    }

    /**
     * Works only while the radio is wanted or the screen is open.
     * While the radio waits for internet it reads the saved lists once and then rests.
     */
    private suspend fun keepSchedule() {
        combine(controller.state, screenOpen, clockChanges) { radio, open, changes ->
            Triple(radio.wanted || open, radio.online || open, changes)
        }
            .distinctUntilChanged()
            .collectLatest { (needed, repeat, _) ->
                while (needed && clockIsSet()) {
                    schedule.refreshIfDue(clocks.now())
                    if (!repeat) break
                    delay(until(schedule.nextCheck(clocks.now())))
                }
            }
    }

    /** The car may set its clock long after the boot, so everything that waits for a time looks again. */
    private fun watchClock() {
        val changed = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                clockChanges.value++
            }
        }
        val actions = IntentFilter(Intent.ACTION_TIME_CHANGED).apply { addAction(Intent.ACTION_TIMEZONE_CHANGED) }
        context.registerReceiver(changed, actions) // only Android can send these
    }

    /** A clock earlier than the day this app was built is not set yet. */
    private fun clockIsSet() = !clocks.now().atZone(clocks.zone()).toLocalDate().isBefore(buildDay)

    private fun until(at: Instant): Long = Duration.between(clocks.now(), at).toMillis().coerceAtLeast(1_000)
}
