// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Talks to a small server on this computer, never to GitHub. */
class UpdateApiTest {
    @get:Rule val folder = TemporaryFolder()
    private val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
    private val requests = CopyOnWriteArrayList<String>()
    private var bytes = 0L
    private val base = "http://127.0.0.1:${server.localPort}"
    private val api = UpdateApi("$base/releases", { bytes += it }) { it.port == server.localPort }

    /** One answer after another. */
    private fun answer(vararg answers: Pair<String, ByteArray>) = Thread {
        for ((head, body) in answers) {
            try {
                server.accept().use { socket ->
                    val input = socket.getInputStream().bufferedReader()
                    requests += generateSequence { input.readLine().takeIf { it.isNotEmpty() } }.toList().first()
                    socket.getOutputStream().write("HTTP/1.1 $head\r\nConnection: close\r\n\r\n".toByteArray() + body)
                }
            } catch (_: IOException) { // the app stops reading an answer that is too large
            }
        }
    }.start()

    @After fun close() = server.close()

    private fun fails(message: String, work: () -> Unit) =
        assertEquals(message, assertThrows(IOException::class.java) { work() }.message)

    @Test fun onlyGitHubOverHttpsIsAllowed() {
        listOf(
            "https://github.com/a/b/releases/latest/download/update.json",
            "https://release-assets.githubusercontent.com/x?y=z",
        ).forEach { assertTrue(it, fromGitHub(URL(it))) }
        listOf(
            "http://github.com/a", "https://github.com:8443/a", "https://github.com.example.org/a",
            "https://github.com@example.org/a", "https://notgithubusercontent.com/a", "https://api.github.com/a",
        ).forEach { assertFalse(it, fromGitHub(URL(it))) }
        assertEquals("https://github.com/a/b/releases", UpdateApi.releasesOf("a/b"))
    }

    @Test fun redirectsAreFollowedAndBytesCounted() {
        answer("302 Found\r\nLocation: /tag" to ByteArray(0), "302 Found\r\nLocation: $base/file" to ByteArray(0), "200 OK" to "{}".toByteArray())
        assertEquals("{}", api.manifest())
        assertEquals(listOf("GET /releases/latest/download/update.json HTTP/1.1", "GET /tag HTTP/1.1", "GET /file HTTP/1.1"), requests)
        assertEquals(2, bytes)
    }

    @Test fun everyStepUsesTheNetworkThatItWasGiven() {
        answer("302 Found\r\nLocation: /tag" to ByteArray(0), "200 OK" to "{}".toByteArray())
        val opened = mutableListOf<String>()
        api.manifest { url -> url.openConnection().also { opened += url.path } }
        assertEquals(listOf("/releases/latest/download/update.json", "/tag"), opened)
    }

    @Test fun aRedirectToAForeignHostIsRefused() {
        answer("302 Found\r\nLocation: http://127.0.0.1:1/evil" to ByteArray(0))
        fails("a foreign address") { api.manifest() }
        assertEquals(1, requests.size)
    }

    @Test fun aCircleOfRedirectsEnds() {
        answer(*Array(5) { "302 Found\r\nLocation: /again" to ByteArray(0) })
        fails("too many redirects") { api.manifest() }
    }

    @Test fun noReleaseIsAFailure() {
        answer("404 Not Found" to ByteArray(0))
        fails("status 404") { api.manifest() }
    }

    @Test fun atMost16KilobytesAreReadForACheck() {
        answer("200 OK" to ByteArray(100_000))
        fails("larger than allowed") { api.manifest() }
        assertTrue("$bytes", bytes <= 2 * 16_384)
    }

    /** Each byte comes in time, but all of them together would keep the car awake. */
    @Test fun aCheckThatOnlyDripsEnds() {
        Thread {
            try {
                server.accept().use { socket ->
                    val out = socket.getOutputStream()
                    out.write("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n".toByteArray())
                    repeat(150) {
                        out.write(' '.code)
                        out.flush()
                        Thread.sleep(20)
                    }
                }
            } catch (_: IOException) { // the app hung up
            }
        }.start()
        fails("too slow") { UpdateApi("$base/releases", {}, maxCheckMs = 1_000) { true }.manifest() }
    }

    private fun release(size: Long) = UpdateManifest(12, "1.2", 28, size, SHA, "", "")

    /** A newer release may come between the check and the tap. The file must still fit the manifest that was read. */
    @Test fun theFileComesFromTheReleaseThatWasFound() {
        answer("200 OK" to ByteArray(5))
        api.apk(File(folder.root, "a.apk"), release(5)) {}
        assertEquals(listOf("GET /releases/download/v1.2/quran-radio.apk HTTP/1.1"), requests)
    }

    @Test fun theFileMustHaveTheSizeOfItsManifest() {
        val file = File(folder.root, "a.apk")
        val seen = mutableListOf<Long>()
        answer("200 OK" to ByteArray(40_000))
        api.apk(file, release(40_000)) { seen += it }
        assertEquals(40_000, file.length())
        assertEquals(40_000L, seen.last())
        answer("200 OK" to ByteArray(40_000))
        fails("the file ended early") { api.apk(file, release(40_001)) {} }
        answer("200 OK" to ByteArray(40_000))
        fails("larger than allowed") { api.apk(file, release(39_999)) {} }
        assertTrue(file.length() <= 39_999)
    }
}
