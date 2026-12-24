// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.quranradio.log.EventLog
import app.quranradio.storage.load
import app.quranradio.storage.save
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

enum class UpdateStep { NEVER_CHECKED, CURRENT, CHECKING, AVAILABLE, DOWNLOADING, READY, INSTALLING }

enum class UpdateProblem { NO_ANSWER, DOWNLOAD_BROKE, WRONG_FILE, NOT_ALLOWED, NO_SPACE, NOT_INSTALLED }

/** `found` is there from AVAILABLE on. A problem says why the last tap did not work. */
data class UpdateState(
    val step: UpdateStep = UpdateStep.NEVER_CHECKED,
    val found: UpdateManifest? = null,
    val bytes: Long = 0,
    val problem: UpdateProblem? = null,
    val androidAsks: Boolean = false, // while installing: the file is handed over, and the driver can take it back
)

/** Looks for a newer release, and installs it when the driver asks for it. Only the small check runs by itself. */
class Updates(
    private val source: UpdateSource,
    private val folder: File,
    private val saved: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val installedVersion: Long,
    private val now: () -> Instant,
    private val elapsedMs: () -> Long,
    private val bootCount: () -> Int?,
    private val radioIsOn: () -> Boolean,
    private val isRight: (File, UpdateManifest) -> Boolean,
    private val installer: ApkInstaller,
    private val log: EventLog,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val current = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = current

    /** When and in which boot the last good check was, by the clock that runs since the boot. */
    private var checkedMs: Long? = null
    private var checkedBoot: Int? = null
    private var work: Job? = null
    private var quietCheck: Job? = null // the work, while it is a check that the driver does not see
    private var beforeCheck: UpdateState? = null // what was shown before the check that the driver sees
    private var owed: ((URL) -> URLConnection)? = null // the newest check by itself that came while another one ran

    /** Android's number of the running installation. It is saved, because this process may end before the answer. */
    private var session: Int? = null
    private val file = File(folder, "quran-radio.apk")

    suspend fun load() {
        val values = saved.load()
        session = values[SESSION]
        checkedMs = values[CHECKED_MS] ?: return
        checkedBoot = values[CHECKED_BOOT]
        val found = try {
            values[FOUND]?.let(::parseManifest)
        } catch (_: IOException) {
            null
        }
        current.value = afterCheck(found)
    }

    private fun afterCheck(found: UpdateManifest?): UpdateState =
        if (found != null && found.versionCode > installedVersion && found.minSdk <= Build.VERSION.SDK_INT) {
            UpdateState(UpdateStep.AVAILABLE, found)
        } else {
            UpdateState(UpdateStep.CURRENT)
        }

    /** Whether this car start already had a good check. The car's date is not used: it can be wrong for a while. */
    fun checkedSinceBoot(): Boolean {
        val at = checkedMs ?: return false
        return checkedBoot != null && checkedBoot == bootCount() && at <= elapsedMs()
    }

    /**
     * For a new Wi-Fi, for the job, and when the app opens. Nothing happens within 15 minutes after a good check,
     * so a Wi-Fi that comes and goes does not ask again. The driver hears nothing of a failure.
     * While another check runs, this one waits, and it runs only if that one fails.
     */
    fun checkByItself(open: (URL) -> URLConnection): Job? {
        if (checkedSinceBoot() && elapsedMs() - checkedMs!! < QUIET_MS) return null
        if (work?.isActive == true) {
            owed = open
            return null
        }
        return start { check(open) }.also { quietCheck = it }
    }

    /** Each request runs at most once, so failures alone can never keep this going. */
    private suspend fun check(open: (URL) -> URLConnection) {
        var next: ((URL) -> URLConnection)? = open
        while (next != null) {
            owed = null
            next = if (checkOnce(next)) null else owed
            if (next != null) quietCheck = currentCoroutineContext().job
        }
    }

    private suspend fun checkOnce(open: (URL) -> URLConnection): Boolean {
        val found = ask(open)
        val shown = beforeCheck
        beforeCheck = null
        if (shown != null) {
            current.value = found ?: shown.copy(problem = UpdateProblem.NO_ANSWER)
        } else if (found != null && current.value.step <= UpdateStep.AVAILABLE) {
            current.value = found // an update that the driver already downloaded stays as it is
        }
        return found != null
    }

    /** The driver's own check, on any connection. One that already runs unseen becomes the driver's. */
    fun checkNow() {
        val runs = quietCheck?.isActive == true
        if (!runs && work?.isActive == true) return
        val before = current.value.copy(problem = null)
        beforeCheck = before
        current.value = before.copy(step = UpdateStep.CHECKING)
        quietCheck = null
        if (!runs) start { check(URL::openConnection) }
    }

    private suspend fun ask(open: (URL) -> URLConnection): UpdateState? = try {
        val text = request(open) { source.manifest(it) }
        val found = afterCheck(parseManifest(text))
        val at = elapsedMs()
        val boot = bootCount()
        checkedMs = at
        checkedBoot = boot
        saved.save {
            it[CHECKED_MS] = at
            if (boot != null) it[CHECKED_BOOT] = boot else it.remove(CHECKED_BOOT)
            if (found.found != null) it[FOUND] = text else it.remove(FOUND)
        }
        log.add("Update check: ${found.found?.versionName ?: "nothing newer"}")
        found
    } catch (e: IOException) {
        log.add("Update check failed: ${e.javaClass.simpleName}")
        null
    }

    /** A thread that waits for the network does not hear of a cancellation, so its connection is closed as well. */
    private suspend fun <T> request(
        open: (URL) -> URLConnection = URL::openConnection, work: ((URL) -> URLConnection) -> T,
    ): T = coroutineScope {
        val connection = AtomicReference<HttpURLConnection>()
        val closer = launch(io, CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                connection.get()?.disconnect()
            }
        }
        try {
            runInterruptible(io) {
                work { url ->
                    open(url).also {
                        connection.set(it as? HttpURLConnection)
                        if (!closer.isActive) throw InterruptedIOException()
                    }
                }
            }
        } finally {
            closer.cancel()
        }
    }

    fun download() {
        val found = current.value.found ?: return
        if (!takeOver()) return
        current.value = UpdateState(UpdateStep.DOWNLOADING, found)
        start {
            val job = currentCoroutineContext().job
            try {
                val right = request { open -> fetch(found, open, job) }
                current.value = if (right) UpdateState(UpdateStep.READY, found) else refused(found)
            } catch (e: IOException) {
                log.add("Update download failed: ${e.javaClass.simpleName}")
                val full = folder.usableSpace < found.size
                val problem = if (full) UpdateProblem.NO_SPACE else UpdateProblem.DOWNLOAD_BROKE
                current.value = UpdateState(UpdateStep.AVAILABLE, found, problem = problem)
            }
        }
    }

    /** A file from an earlier drive is used again if it is still right. */
    private fun fetch(found: UpdateManifest, open: (URL) -> URLConnection, job: Job): Boolean {
        if (isRight(file, found)) return true
        folder.deleteRecursively()
        folder.mkdirs()
        // Its own name each time: a cancelled download may still be ending while the next one runs.
        val fresh = File.createTempFile("new", ".tmp", folder)
        try {
            source.apk(fresh, found, open) { bytes ->
                current.update {
                    // Whole steps of 100 KB are enough for the screen.
                    if (job.isActive && bytes / STEP != it.bytes / STEP) it.copy(bytes = bytes) else it
                }
            }
            return isRight(fresh, found) && job.isActive && fresh.renameTo(file)
        } finally {
            fresh.delete()
        }
    }

    private fun refused(found: UpdateManifest): UpdateState {
        log.add("Update refused: wrong file")
        return UpdateState(UpdateStep.AVAILABLE, found, problem = UpdateProblem.WRONG_FILE)
    }

    /** Stops the download, or takes an installation back that Android still asks about. */
    fun cancel() {
        val now = current.value
        if (now.step == UpdateStep.DOWNLOADING) {
            work?.cancel()
            current.value = UpdateState(UpdateStep.AVAILABLE, now.found)
        } else if (now.androidAsks) {
            session?.let { scope.launch(io) { installer.abandon(it) } }
            installEnded(InstallResult.CANCELLED)
        }
    }

    fun install() {
        val found = current.value.found ?: return
        if (!takeOver()) return
        if (!installer.allowed) {
            current.value = UpdateState(UpdateStep.READY, found, problem = UpdateProblem.NOT_ALLOWED)
            return
        }
        current.value = UpdateState(UpdateStep.INSTALLING, found)
        session = null // an answer to an earlier installation counts no more
        start {
            try {
                val new = runInterruptible(io) {
                    if (isRight(file, found)) installer.newSession(file) else null.also { folder.deleteRecursively() }
                }
                if (new == null) {
                    forgetInstall()
                    current.value = refused(found)
                    return@start
                }
                session = new
                // On the disk first: the installation ends this process.
                val on = radioIsOn()
                val at = now().toEpochMilli()
                saved.save {
                    it[INSTALL_AT] = at
                    it[RADIO_WAS_ON] = on
                    it[SESSION] = new
                }
                runInterruptible(io) { installer.install(new, file) }
                // Android's answer may have been faster than this line.
                current.update { if (it.step == UpdateStep.INSTALLING) it.copy(androidAsks = true) else it }
            } catch (e: IOException) {
                log.add("Update installation failed: ${e.javaClass.simpleName}")
                val full = folder.usableSpace < found.size
                installEnded(if (full) InstallResult.NO_SPACE else InstallResult.FAILED)
            }
        }
    }

    /** Android answers for an abandoned session too, and often late. Such an answer says nothing about this one. */
    fun onInstallResult(of: Int, result: InstallResult): Job? {
        if (of != session) return null
        val forgotten = installEnded(result)
        if (result != InstallResult.BLOCKED) return forgotten
        return scope.launch {
            forgotten?.join()
            runInterruptible(io) { installer.abandon(of) } // it would wait for its page for ever
        }
    }

    private fun installEnded(result: InstallResult): Job? {
        log.add("Update installation: $result")
        if (result == InstallResult.INSTALLED) return null // the new version goes on from here
        session = null
        showEnd(result)
        return scope.launch { forgetInstall() }
    }

    private fun showEnd(result: InstallResult) {
        val found = current.value.found ?: return
        current.value = UpdateState(
            UpdateStep.READY, found,
            problem = when (result) {
                InstallResult.BLOCKED -> UpdateProblem.NOT_ALLOWED
                InstallResult.NO_SPACE -> UpdateProblem.NO_SPACE
                InstallResult.FAILED -> UpdateProblem.NOT_INSTALLED
                else -> null
            },
        )
    }

    private suspend fun forgetInstall() = saved.save {
        it.remove(INSTALL_AT)
        it.remove(RADIO_WAS_ON)
        it.remove(SESSION)
    }

    /** Called once by the new version. True when the radio was on at the start of the installation. */
    suspend fun onReplaced(): Boolean {
        val values = saved.load()
        forgetInstall() // used once, even if this start fails
        runInterruptible(io) { folder.deleteRecursively() }
        val at = values[INSTALL_AT]?.let(Instant::ofEpochMilli) ?: return false
        val fresh = now() >= at && Duration.between(at, now()) < MARK_IS_GOOD_FOR
        return fresh && values[RADIO_WAS_ON] == true
    }

    /** One thing at a time. A tap ends a check that the driver does not see, but nothing that the driver started. */
    private fun takeOver(): Boolean {
        if (work?.isActive != true) return true
        if (quietCheck?.isActive != true) return false
        quietCheck?.cancel()
        return true
    }

    private fun start(block: suspend () -> Unit): Job = scope.launch { block() }.also { work = it }

    private companion object {
        const val QUIET_MS = 15 * 60_000L
        val MARK_IS_GOOD_FOR: Duration = Duration.ofMinutes(10)
        const val STEP = 100_000L
        val CHECKED_MS = longPreferencesKey("checkedMs")
        val CHECKED_BOOT = intPreferencesKey("checkedBoot")
        val FOUND = stringPreferencesKey("found")
        val INSTALL_AT = longPreferencesKey("installAt")
        val RADIO_WAS_ON = booleanPreferencesKey("radioWasOn")
        val SESSION = intPreferencesKey("session")
    }
}
