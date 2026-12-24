// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.Application
import app.quranradio.FakeLog
import app.quranradio.MemoryValues
import app.quranradio.eventually
import app.quranradio.mainScope
import app.quranradio.onMain
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class UpdatesTest {
    @get:Rule val temporary = TemporaryFolder()
    private val folder by lazy { File(temporary.root, "update") }
    private val file by lazy { File(folder, "quran-radio.apk") }
    private var now = Instant.parse("2026-12-24T10:00:00Z")
    private var elapsed = 60_000L
    private var boot: Int? = 7
    private var radioIsOn = true
    private var right = true
    private val calls = CopyOnWriteArrayList<String>()
    private val values = MemoryValues()

    private var manifest: () -> String = { manifestText() }
    private var useNetwork = false
    private var opened: ((URL) -> URLConnection)? = null
    private var apk: (File) -> Unit = { it.writeText("apk") }
    private val source = object : UpdateSource {
        override fun manifest(open: (URL) -> URLConnection): String {
            calls += "check"
            if (useNetwork) open(URL("https://example.org/"))
            return manifest.invoke()
        }
        override fun apk(
            into: File, found: UpdateManifest, open: (URL) -> URLConnection, progress: (Long) -> Unit,
        ) {
            opened = open
            calls += "download"
            progress(3_700_000)
            apk.invoke(into)
        }
    }
    private val installer = object : ApkInstaller {
        override var allowed = true
        var failure: IOException? = null
        var session = 0
        var copying: () -> Unit = {}
        override fun newSession(file: File) = ++session
        override fun install(session: Int, file: File) {
            copying()
            failure?.let { throw it }
            calls += "install ${file.name}"
        }
        override fun abandon(session: Int) { calls += "abandon $session" }
    }

    private fun updates(installed: Long = 11, io: CoroutineDispatcher = Dispatchers.Unconfined) = Updates(
        source, folder, values, mainScope, installed, { now }, { elapsed }, { boot }, { radioIsOn },
        { file, _ -> file.exists() && right }, installer, FakeLog(), io,
    ).also { onMain { it.load() } }

    private val updates by lazy { updates() }
    private val state get() = updates.state.value

    @Test fun aNewerVersionIsFoundAndKept() {
        assertEquals(UpdateStep.NEVER_CHECKED, state.step)
        updates.checkNow()
        assertEquals(UpdateStep.AVAILABLE, state.step)
        assertEquals("1.2", state.found!!.versionName)
        assertEquals("after a restart", UpdateStep.AVAILABLE, updates().state.value.step)
        assertEquals("the update is installed", UpdateStep.CURRENT, updates(installed = 12).state.value.step)
    }

    @Test fun theSameAnOlderAndATooModernVersionAreNoUpdate() {
        listOf(manifestText("11"), manifestText("10"), manifestText().replace("\"minSdk\":28", "\"minSdk\":29")).forEach {
            manifest = { it }
            updates.checkNow()
            assertEquals(UpdateState(UpdateStep.CURRENT), state)
        }
    }

    private fun byItself() = updates.checkByItself(URL::openConnection)

    @Test fun aWifiThatComesAndGoesDoesNotAskAgain() {
        byItself()
        elapsed += 15 * 60_000 - 1
        byItself()
        updates().checkByItself(URL::openConnection) // also after a restart of the process
        assertEquals(listOf("check"), calls)
        elapsed += 1
        byItself()
        assertEquals(2, calls.size)
    }

    @Test fun aNewCarStartAsksAtOnce() {
        elapsed = 100_000
        byItself()
        assertTrue(updates.checkedSinceBoot())
        boot = 8
        elapsed = 100_001
        assertFalse(updates.checkedSinceBoot())
        byItself()
        assertEquals(2, calls.size)
    }

    @Test fun withoutABootCountTheTimeAloneCannotBlockACheck() {
        boot = null
        byItself()
        byItself()
        assertEquals(2, calls.size)
    }

    @Test fun theDriversOwnCheckIgnoresTheFifteenMinutes() {
        byItself()
        updates.checkNow()
        assertEquals(2, calls.size)
    }

    /** The new Wi-Fi, the job and the opened app can come together. */
    @Test fun onlyOneCheckRunsAtATime() {
        val answer = CountDownLatch(1)
        manifest = {
            answer.await()
            manifestText()
        }
        val updates = updates(io = Dispatchers.IO)
        val first = updates.checkByItself(URL::openConnection)!!
        assertNull(updates.checkByItself(URL::openConnection))
        answer.countDown()
        onMain { first.join() }
        assertEquals(listOf("check"), calls)
        assertEquals(UpdateStep.AVAILABLE, updates.state.value.step)
    }

    /** A check that waits for its answer, on another thread. */
    private fun slowCheck(updates: Updates, answer: CountDownLatch, text: () -> String = { manifestText() }): Job {
        manifest = {
            answer.await()
            text()
        }
        elapsed += 15 * 60_000
        return updates.checkByItself(URL::openConnection)!!.also { eventually { calls.lastOrNull() == "check" } }
    }

    @Test fun aTapOnCheckNowShowsTheCheckThatAlreadyRuns() {
        val updates = updates(io = Dispatchers.IO)
        val answer = CountDownLatch(1)
        val check = slowCheck(updates, answer)
        assertEquals("the driver does not see it", UpdateStep.NEVER_CHECKED, updates.state.value.step)
        updates.checkNow()
        assertEquals(UpdateStep.CHECKING, updates.state.value.step)
        updates.checkNow()
        answer.countDown()
        onMain { check.join() }
        assertEquals(listOf("check"), calls)
        assertEquals(UpdateStep.AVAILABLE, updates.state.value.step)
    }

    @Test fun aCheckThatTheDriverSeesAlsoShowsItsFailure() {
        val updates = updates(io = Dispatchers.IO)
        val answer = CountDownLatch(1)
        val check = slowCheck(updates, answer) { throw IOException() }
        updates.checkNow()
        answer.countDown()
        onMain { check.join() }
        assertEquals(UpdateState(problem = UpdateProblem.NO_ANSWER), updates.state.value)
    }

    /** The first check hangs in a Wi-Fi without internet while the next one gets it. */
    @Test fun aWifiThatCameDuringAFailingCheckIsCheckedOnce() {
        val updates = updates(io = Dispatchers.IO)
        val answer = CountDownLatch(1)
        val asked = CopyOnWriteArrayList<String>()
        val check = slowCheck(updates, answer) { throw IOException() }
        repeat(3) { wifi ->
            assertNull(updates.checkByItself { asked += "$wifi"; throw IOException() })
        }
        useNetwork = true
        answer.countDown()
        onMain { check.join() }
        assertEquals("only the newest, once, and also after its failure not again", listOf("2"), asked)
        assertEquals(UpdateState(), updates.state.value)
    }

    @Test fun aWifiThatCameDuringTheDriversFailingCheckBringsTheResult() {
        val updates = updates(io = Dispatchers.IO)
        val answer = CountDownLatch(1)
        var first = true
        manifest = {
            if (first) {
                first = false
                answer.await()
                throw IOException()
            }
            manifestText()
        }
        updates.checkNow()
        assertNull(updates.checkByItself(URL::openConnection))
        answer.countDown()
        eventually { updates.state.value.step == UpdateStep.AVAILABLE }
        assertEquals(listOf("check", "check"), calls)
    }

    @Test fun afterAGoodCheckNothingIsOwed() {
        val updates = updates(io = Dispatchers.IO)
        val answer = CountDownLatch(1)
        val check = slowCheck(updates, answer)
        assertNull(updates.checkByItself(URL::openConnection))
        answer.countDown()
        onMain { check.join() }
        manifest = { throw IOException() }
        updates.checkNow()
        eventually { updates.state.value.problem == UpdateProblem.NO_ANSWER }
        repeat(20) {
            Thread.sleep(5)
            onMain { }
        }
        assertEquals(listOf("check", "check"), calls)
    }

    @Test fun aTapOnDownloadOrInstallEndsAQuietCheck() {
        updates.checkNow()
        val updates = updates(io = Dispatchers.IO)
        val never = CountDownLatch(1)
        var check = slowCheck(updates, never)
        updates.download()
        eventually { updates.state.value.step == UpdateStep.READY }
        assertTrue(check.isCancelled)
        check = slowCheck(updates, never)
        updates.install()
        eventually { updates.state.value.androidAsks }
        assertTrue(check.isCancelled)
        assertEquals("install quran-radio.apk", calls.last())
    }

    @Test fun aQuietFailureKeepsTheOldResultAndDoesNotCount() {
        updates.checkNow()
        elapsed += 15 * 60_000
        manifest = { throw IOException() }
        byItself()
        assertEquals(UpdateState(UpdateStep.AVAILABLE, state.found), state)
        byItself()
        assertEquals("the next Wi-Fi may try at once", 3, calls.size)
        updates.checkNow()
        assertEquals(UpdateProblem.NO_ANSWER, state.problem)
        manifest = { "nonsense" }
        updates.checkNow()
        assertEquals(UpdateProblem.NO_ANSWER, state.problem)
    }

    @Test fun aCheckDoesNotDisturbAReadyUpdate() {
        ready()
        elapsed += 15 * 60_000
        byItself()
        assertEquals(listOf("check"), calls)
        assertEquals(UpdateStep.READY, state.step)
    }

    private fun ready() {
        updates.checkNow()
        updates.download()
        assertEquals(UpdateStep.READY, state.step)
        calls.clear()
    }

    @Test fun nothingIsDownloadedOrInstalledWithoutATap() {
        byItself()
        assertEquals(listOf("check"), calls)
        updates.download()
        assertEquals(listOf("check", "download"), calls)
        assertTrue(file.exists())
    }

    @Test fun aFileFromAnEarlierDriveIsNotLoadedAgain() {
        ready()
        val later = updates()
        later.download()
        assertEquals(UpdateStep.READY, later.state.value.step)
        assertTrue(calls.isEmpty())
    }

    @Test fun aWrongFileIsDeleted() {
        updates.checkNow()
        right = false
        updates.download()
        assertEquals(UpdateStep.AVAILABLE, state.step)
        assertEquals(UpdateProblem.WRONG_FILE, state.problem)
        assertEquals(0, folder.list()!!.size)
    }

    @Test fun aFileThatChangedAfterTheDownloadIsNotInstalled() {
        ready()
        right = false
        updates.install()
        assertEquals(UpdateProblem.WRONG_FILE, state.problem)
        assertTrue(calls.isEmpty())
        assertFalse(file.exists())
    }

    @Test fun aBrokenDownloadCanBeTriedAgain() {
        updates.checkNow()
        apk = { throw IOException() }
        updates.download()
        assertEquals(UpdateProblem.DOWNLOAD_BROKE, state.problem)
        apk = { it.writeText("apk") }
        updates.download()
        assertEquals(UpdateStep.READY, state.step)
    }

    /** The old request may still hang in the network. It must neither hold back the next tap nor change what is shown. */
    @Test fun aCancelledDownloadIsNoFailureAndTheNextTapWorksAtOnce() {
        val hangs = CountDownLatch(1)
        val updates = updates(io = Dispatchers.IO).also { it.checkNow() }
        eventually { updates.state.value.step == UpdateStep.AVAILABLE }
        val found = updates.state.value.found
        val ended = CountDownLatch(1)
        apk = {
            while (hangs.count > 0) try { hangs.await() } catch (_: InterruptedException) { } // as a socket does
            ended.countDown()
            throw IOException("closed")
        }
        updates.download()
        eventually { calls.last() == "download" }
        updates.cancel()
        assertEquals(UpdateState(UpdateStep.AVAILABLE, found), updates.state.value)
        apk = { it.writeText("apk") }
        updates.download()
        eventually { updates.state.value.step == UpdateStep.READY }
        hangs.countDown()
        ended.await()
        repeat(20) { // the old request ends on its own thread, and may tell the main thread
            Thread.sleep(5)
            onMain { }
        }
        assertEquals(listOf(file.name), folder.list()!!.toList())
        assertEquals(UpdateState(UpdateStep.READY, found), updates.state.value)
    }

    @Test fun cancelClosesTheConnection() {
        val updates = updates(io = Dispatchers.IO).also { it.checkNow() }
        eventually { updates.state.value.step == UpdateStep.AVAILABLE }
        val isOpen = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val address = URL(null, "https://example.org/", object : URLStreamHandler() {
            override fun openConnection(url: URL) = object : HttpURLConnection(url) {
                override fun connect() = Unit
                override fun usingProxy() = false
                override fun disconnect() = closed.countDown()
            }
        })
        apk = {
            opened!!(address)
            isOpen.countDown()
            while (closed.count > 0) try { closed.await() } catch (_: InterruptedException) { }
            throw IOException("closed")
        }
        updates.download()
        eventually { isOpen.count == 0L } // cancelled earlier, it is never opened
        updates.cancel()
        assertTrue(closed.await(5, TimeUnit.SECONDS))
        repeat(20) {
            Thread.sleep(5)
            onMain { }
        }
        assertNull(updates.state.value.problem)
    }

    @Test fun aCancelledInstallationLeavesTheFileReady() {
        ready()
        updates.install()
        assertEquals(UpdateState(UpdateStep.INSTALLING, state.found, androidAsks = true), state)
        assertEquals(listOf("install quran-radio.apk"), calls)
        updates.onInstallResult(installer.session, InstallResult.CANCELLED)
        assertEquals(UpdateState(UpdateStep.READY, state.found), state)
        assertFalse("nothing was replaced", updates.let { onMain { it.onReplaced() } })
    }

    @Test fun cancelTakesTheInstallationBack() {
        ready()
        updates.install()
        updates.cancel()
        onMain { }
        assertEquals(UpdateStep.READY, state.step)
        assertNull(state.problem)
        val until = System.nanoTime() + 5_000_000_000
        while ("abandon 1" !in calls && System.nanoTime() < until) Thread.sleep(5)
        assertTrue("abandon 1" in calls)
    }

    /** Taking a session back while its file is still written would make Android refuse the rest. */
    @Test fun duringTheCopyThereIsNothingToCancel() {
        ready()
        val copied = CountDownLatch(1)
        installer.copying = { copied.await() }
        val updates = updates(io = Dispatchers.IO)
        updates.download()
        eventually { updates.state.value.step == UpdateStep.READY }
        updates.install()
        updates.cancel()
        assertEquals(UpdateState(UpdateStep.INSTALLING, updates.state.value.found), updates.state.value)
        copied.countDown()
        eventually { updates.state.value.androidAsks }
        assertEquals(listOf("install quran-radio.apk"), calls)
    }

    @Test fun theAnswerToAnEarlierInstallationIsNotTakenForThisOne() {
        ready()
        updates.install()
        updates.cancel()
        updates.install()
        updates.onInstallResult(1, InstallResult.CANCELLED)
        assertEquals(UpdateState(UpdateStep.INSTALLING, state.found, androidAsks = true), state)
        assertTrue("the radio still goes on", updates(installed = 12).let { onMain { it.onReplaced() } })
    }

    /** Android ends the earlier session just before it opens the new one, so its answer can come in between. */
    @Test fun anEarlierAnswerDuringTheCopyIsNotTakenForThisOne() {
        ready()
        updates.install()
        updates.cancel()
        installer.copying = { updates.onInstallResult(1, InstallResult.CANCELLED) }
        updates.install()
        assertTrue(state.androidAsks)
        assertTrue("the radio still goes on", updates(installed = 12).let { onMain { it.onReplaced() } })
    }

    @Test fun afterARestartOnlyTheAnswerToTheSavedInstallationCounts() {
        ready()
        updates.install()
        val restarted = updates()
        restarted.onInstallResult(2, InstallResult.CANCELLED)
        assertTrue(values.onDisk.asMap().isNotEmpty() && values.onDisk.asMap().keys.any { it.name == "installAt" })
        restarted.onInstallResult(1, InstallResult.CANCELLED)
        assertFalse(values.onDisk.asMap().keys.any { it.name == "installAt" })
    }

    /** Android's answer can be faster than the end of our own call. */
    @Test fun anAnswerDuringTheCopyIsNotOverwritten() {
        ready()
        installer.copying = { updates.onInstallResult(installer.session, InstallResult.FAILED) }
        updates.install()
        assertEquals(UpdateState(UpdateStep.READY, state.found, problem = UpdateProblem.NOT_INSTALLED), state)
    }

    @Test fun everyRefusalHasItsReason() {
        ready()
        installer.allowed = false
        updates.install()
        assertEquals(UpdateProblem.NOT_ALLOWED, state.problem)
        assertTrue(calls.isEmpty())
        installer.allowed = true
        mapOf(
            InstallResult.BLOCKED to UpdateProblem.NOT_ALLOWED, InstallResult.NO_SPACE to UpdateProblem.NO_SPACE,
            InstallResult.FAILED to UpdateProblem.NOT_INSTALLED,
        ).forEach { (result, problem) ->
            updates.install()
            updates.onInstallResult(installer.session, result)
            assertEquals(UpdateState(UpdateStep.READY, state.found, problem = problem), state)
        }
        installer.failure = IOException()
        updates.install()
        assertEquals(UpdateProblem.NOT_INSTALLED, state.problem)
    }

    @Test fun theRadioGoesOnOnceAfterTheUpdate() {
        ready()
        updates.install()
        now = now.plusSeconds(60)
        val newVersion = updates(installed = 12)
        assertTrue(onMain { newVersion.onReplaced() })
        assertFalse(folder.exists())
        assertFalse("once only", onMain { newVersion.onReplaced() })
    }

    @Test fun aStoppedRadioStaysStopped() {
        ready()
        radioIsOn = false
        updates.install()
        assertFalse(updates(installed = 12).let { onMain { it.onReplaced() } })
    }

    @Test fun afterTenMinutesNobodyExpectsTheRadioAnyMore() {
        ready()
        updates.install()
        now = now.plusSeconds(600)
        assertFalse(updates(installed = 12).let { onMain { it.onReplaced() } })
    }
}
