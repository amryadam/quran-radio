// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.quranradio.audio.AndroidCarSound
import app.quranradio.audio.AndroidFocusGate
import app.quranradio.audio.AndroidSessionWatch
import app.quranradio.audio.AndroidVoiceWatch
import app.quranradio.audio.SessionAccessService
import app.quranradio.boot.BootStart
import app.quranradio.details.Details
import app.quranradio.details.DetailsReader
import app.quranradio.log.EventLog
import app.quranradio.log.FileEventLog
import app.quranradio.picture.PictureApi
import app.quranradio.picture.PictureSource
import app.quranradio.picture.PictureStore
import app.quranradio.prayer.CarPosition
import app.quranradio.prayer.PlaceApi
import app.quranradio.prayer.PlaceSearch
import app.quranradio.prayer.PlaceSource
import app.quranradio.radio.AndroidNetworkWatch
import app.quranradio.radio.HandlerTimers
import app.quranradio.radio.Media3StreamPlayer
import app.quranradio.radio.Phase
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
import app.quranradio.settings.Settings
import app.quranradio.storage.savedValues
import app.quranradio.text.RadioTexts
import app.quranradio.ui.MainActivity
import app.quranradio.update.ApkCheck
import app.quranradio.update.SessionInstaller
import app.quranradio.update.UpdateApi
import app.quranradio.update.UpdateSchedule
import app.quranradio.update.UpdateSource
import app.quranradio.update.Updates
import app.quranradio.usage.StoredUsageMeter
import app.quranradio.usage.eachMinuteWhile
import app.quranradio.usage.heartbeat
import app.quranradio.widget.PrayerAlarm
import app.quranradio.widget.WidgetPublisher
import app.quranradio.widget.prayerModel
import app.quranradio.widget.widgetModel
import java.io.File
import java.io.InputStream
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Connects every part by hand. Created only after the user is unlocked. A test replaces what reaches the internet. */
class AppGraph(
    private val context: Context,
    testPlayer: StreamPlayer? = null,
    testSchedule: ScheduleSource? = null,
    testPictures: PictureSource? = null,
    testPlaces: PlaceSource? = null,
    testUpdates: UpdateSource? = null,
    updateRepository: String = BuildConfig.UPDATE_REPOSITORY,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val buildDay = LocalDate.ofEpochDay(BuildConfig.BUILD_EPOCH_DAY)

    // The usual folders, by name: asking Android for them looks at the disk on this thread.
    private val files = File(context.dataDir, "files")
    private val cache = File(context.dataDir, "cache")

    val clocks = Clocks(SystemClock::elapsedRealtime, Instant::now, ZoneId::systemDefault)
    val log: EventLog = FileEventLog(File(files, "events.log"), LocalDateTime::now)
    val settings = Settings(savedValues(context, "settings"), scope)
    val store = RadioStore(savedValues(context, "radio")) { RadioStore.bootCount(context.contentResolver) }
    val usage = StoredUsageMeter(savedValues(context, "usage"), scope, clocks.elapsedMs) {
        if (clockIsSet()) YearMonth.now(clocks.zone()) else null
    }
    private val places = PlaceSearch(
        source = testPlaces ?: PlaceApi(usage::addBytes),
        network = { AndroidNetworkWatch(connectivity, handler, onWifi = {}, it) },
        scope = scope,
        now = clocks.now,
        zone = clocks.zone,
        log = log,
    )
    val position = CarPosition(context, savedValues(context, "position"), scope, handler, places, clocks.now)
    val schedule: ScheduleRepository = StoredScheduleRepository(
        folder = File(files, "schedule"),
        source = testSchedule ?: ScheduleApi(usage::addBytes),
        online = { connectivity.activeNetwork != null },
        log = log,
    )
    val pictures = PictureStore(File(cache, "pictures"), testPictures ?: PictureApi(usage::addBytes), log)
    val details = DetailsReader(
        clocks = clocks,
        schedule = schedule,
        position = { position.position.value },
        method = { settings.values.value.prayerMethod },
        buildDay = buildDay,
    )
    val controller: RadioController = RadioController(
        player = testPlayer
            ?: Media3StreamPlayer(context, { settings.values.value.steadyVolume }, usage::addBytes, ::emit),
        focus = AndroidFocusGate(audio, handler, ::emit),
        sessions = AndroidSessionWatch(context, handler, clocks.elapsedMs, ::emit),
        voices = AndroidVoiceWatch(audio, handler, ::emit),
        network = AndroidNetworkWatch(connectivity, handler, ::checkForUpdate, ::emit),
        timers = HandlerTimers(handler, ::emit),
        sound = AndroidCarSound(audio),
        store = store,
        log = log,
        elapsedMs = clocks.elapsedMs,
        resumeAfterCarPlay = { settings.values.value.resumeAfterCarPlay },
        scope = scope,
    )
    val bootStart = BootStart(
        store = store,
        startWithCar = { settings.values.value.startWithCar },
        elapsedMs = clocks.elapsedMs,
        log = log,
        withoutRadio = ::checkOnceOnWifi,
        showScreen = ::showScreen,
        startRadio = { RadioService.play(context, StartKind.AUTOMATIC) },
    )

    /** Null while no repository is set in gradle.properties. */
    val updates: Updates? = updateRepository.ifEmpty { null }?.let { repository ->
        Updates(
            source = testUpdates ?: UpdateApi(UpdateApi.releasesOf(repository), usage::addBytes),
            folder = File(cache, "update"),
            saved = savedValues(context, "update"),
            scope = scope,
            installedVersion = BuildConfig.VERSION_CODE.toLong(),
            now = clocks.now,
            elapsedMs = clocks.elapsedMs,
            bootCount = { RadioStore.bootCount(context.contentResolver) },
            radioIsOn = { controller.state.value.wanted },
            isRight = ApkCheck(context)::isRight,
            installer = SessionInstaller(context),
            log = log,
        )
    }

    private val updateSchedule = UpdateSchedule(context)

    /** On this Wi-Fi and on nothing else. */
    private fun checkForUpdate(wifi: Network) {
        updates?.checkByItself { wifi.openConnection(it) }
    }

    private fun currentWifi(): Network? = connectivity.activeNetwork?.takeIf {
        connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    /** While the radio does not run, nobody here hears of Wi-Fi, so Android runs the job: at once if it is there. */
    private fun checkOnceOnWifi() {
        if (updates != null && !updates.checkedSinceBoot()) updateSchedule.once()
    }

    /**
     * While a car starts, its home screen and other apps still open their own pages, so this looks again for a while.
     * Newer Android lets no app open a page like this. Then only the sound starts.
     */
    private fun showScreen() {
        scope.launch {
            repeat(SCREEN_LOOKS) {
                if (!screenOpen.value) {
                    context.startActivity(
                        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                delay(SCREEN_LOOK_MS)
            }
        }
    }

    private lateinit var loading: Job

    /** Set by the activity while it can be seen. */
    val screenOpen = MutableStateFlow(false)

    /** Counts how often the car's clock or zone was set. */
    val clockChanges = MutableStateFlow(0)

    /** For a screen that can be seen: again at each change, and at least every 30 s for the minutes and the dial. */
    val detailsNow: Flow<Details> = flow {
        load()
        val changes = listOf(schedule.today, schedule.status, settings.values, position.position, clockChanges)
        emitAll(details.watch(combine(changes) {}))
    }

    private val appearance get() = settings.values.value.appearance
    private val widgets = WidgetPublisher(
        context = context,
        clocks = clocks,
        alarm = PrayerAlarm(context),
        radio = { widgetModel(controller.state.value, details.read(), texts(), appearance) },
        prayers = { prayerModel(details.read(), texts(), appearance) },
    )

    private fun emit(event: RadioEvent) = controller.dispatch(event)

    fun texts(): RadioTexts = RadioTexts.of(context, settings.values.value.language, clocks.zone())

    fun playForTheDriver() = RadioService.play(context, StartKind.DRIVER)

    fun accessGranted(): Boolean = SessionAccessService.granted(context)

    fun openLicence(file: String): InputStream = context.assets.open("licences/$file")

    /** Waits until everything that was saved is in memory. Nothing may be decided or drawn before. */
    suspend fun load() = loading.join()

    fun whenLoaded(work: suspend () -> Unit): Job = scope.launch {
        load()
        work()
    }

    /** A new version runs for the first time. The radio goes on if it was on. */
    suspend fun onAppReplaced() {
        log.add("App replaced, version ${BuildConfig.VERSION_NAME}")
        widgets.redraw()
        if (updates?.onReplaced() == true) RadioService.play(context, StartKind.AUTOMATIC)
    }

    fun redrawWidgets(): Job = whenLoaded { widgets.redraw() }

    /** Called once, right after the creation. The disk is read on other threads. */
    fun start() {
        loading = scope.launch {
            launch { settings.load() }
            launch { store.load() }
            launch { usage.load() }
            launch { position.load() }
            updates?.let { launch { it.load() } }
        }
        watchClock()
        whenLoaded { startWork() }
    }

    private fun startWork() {
        scope.launch { controller.state.collect(usage::onState) }
        scope.launch {
            eachMinuteWhile(controller.state.map { it.phase == Phase.PLAYING }) {
                usage.update()
                log.add(heartbeat(usage.usage.value))
            }
        }
        scope.launch {
            settings.values.map { it.resumeAfterCarPlay }.distinctUntilChanged().drop(1)
                .collect { emit(RadioEvent.ResumeSettingChanged(it)) }
        }
        scope.launch {
            controller.state.map { it.wanted }.distinctUntilChanged().collect { if (it) position.readLast() }
        }
        scope.launch { screenOpen.collect { open -> if (open) currentWifi()?.let(::checkForUpdate) } }
        scope.launch {
            // The running radio hears of each Wi-Fi itself. When it ends, the job takes over.
            controller.state.map { it.wanted }.distinctUntilChanged().drop(1)
                .collect { on -> if (on) updateSchedule.cancel() else checkOnceOnWifi() }
        }
        scope.launch { keepSchedule() }
        scope.launch { keepWidgets() }
        scope.launch { clockChanges.drop(1).collect { redrawWidgets() } } // the countdown starts from the clock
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
                    usage.update()
                    if (!repeat) break
                    delay(until(schedule.nextCheck(clocks.now())))
                }
            }
    }

    /** One timer waits for the next programme or prayer, only while the widgets show them. */
    private suspend fun keepWidgets() {
        combine(
            controller.state, schedule.today, settings.values, position.position, clockChanges,
        ) { radio, _, _, _, _ -> radio }
            .collectLatest { radio ->
                widgets.redrawIfChanged()
                while (!texts().offersPlay(radio)) {
                    delay(until(details.nextChange(details.read())))
                    widgets.redrawIfChanged()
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

    private companion object {
        const val SCREEN_LOOKS = 4
        const val SCREEN_LOOK_MS = 4_000L
    }
}
