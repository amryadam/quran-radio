// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CompletableFuture
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Talks to a small server on this computer, never to the real service. */
class PlaceApiTest {
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val request = CompletableFuture<List<String>>()
    private var bytes = 0L
    private val api = PlaceApi({ bytes += it }, "http://127.0.0.1:${server.localPort}/geo.json", maxMs = 1_000)

    /** Sends the pieces one after the other, with this pause between them. */
    private fun answer(head: String, vararg pieces: ByteArray, pauseMs: Long = 0) {
        Thread {
            server.accept().use { socket ->
                val input = socket.getInputStream().bufferedReader()
                request.complete(generateSequence { input.readLine().takeIf { it.isNotEmpty() } }.toList())
                try {
                    val output = socket.getOutputStream()
                    output.write("HTTP/1.1 $head\r\nConnection: close\r\n\r\n".toByteArray())
                    pieces.forEach {
                        output.write(it)
                        output.flush()
                        Thread.sleep(pauseMs)
                    }
                } catch (_: IOException) { // the app stops reading
                }
            }
        }.apply { isDaemon = true }.start()
    }

    @After fun close() = server.close()

    @Test fun onlyThisHostIsAskedAndOnlyOverHttps() {
        assertEquals("https://get.geojs.io/v1/ip/geo.json", PlaceApi.ADDRESS)
    }

    @Test fun sendsTheFixedNameAndNothingAboutTheCar() {
        answer("200 OK\r\nSet-Cookie: a=b", "الرياض".toByteArray())
        assertEquals("الرياض", api.load())
        assertEquals("GET /geo.json HTTP/1.1", request.get().first())
        assertTrue("User-Agent: QuranRadio/1.0" in request.get())
        val names = request.get().drop(1).map { it.substringBefore(":").lowercase() }
        assertTrue("$names", setOf("user-agent", "host", "accept", "connection", "accept-encoding").containsAll(names))
        assertEquals(12, bytes)
    }

    @Test fun anotherStatusFailsAndNoRedirectIsFollowed() {
        answer("302 Found\r\nLocation: http://127.0.0.1:1/other\r\nContent-Length: 0")
        assertEquals("status 302", assertThrows(IOException::class.java) { api.load() }.message)
    }

    @Test fun aLargeAnswerIsRefusedBeforeItIsLoaded() {
        answer("200 OK\r\nContent-Length: 4097", ByteArray(10))
        assertThrows(IOException::class.java) { api.load() }
        assertEquals(0, bytes)
    }

    @Test fun aLargeAnswerWithoutALengthIsCutOff() {
        answer("200 OK", ByteArray(100_000))
        assertThrows(IOException::class.java) { api.load() }
        assertTrue("$bytes", bytes in 4_097L..8_192L)
    }

    @Test fun anAnswerThatDripsInIsGivenUp() {
        answer("200 OK", *Array(40) { ByteArray(1) }, pauseMs = 100)
        assertEquals("too slow", assertThrows(IOException::class.java) { api.load() }.message)
    }
}
