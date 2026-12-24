// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.picture

import java.io.IOException
import java.io.InterruptedIOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.CompletableFuture
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Talks to a small server on this Mac, never to the broadcaster. */
class PictureApiTest {
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val request = CompletableFuture<List<String>>()
    private var bytes = 0L
    private val api = PictureApi { bytes += it }
    private val address = URL("http://127.0.0.1:${server.localPort}/picture.jpeg")

    private fun answer(head: String, body: ByteArray) {
        Thread {
            server.accept().use { socket ->
                val input = socket.getInputStream().bufferedReader()
                request.complete(generateSequence { input.readLine().takeIf { it.isNotEmpty() } }.toList())
                try {
                    socket.getOutputStream().write("HTTP/1.1 $head\r\nConnection: close\r\n\r\n".toByteArray() + body)
                } catch (_: IOException) { // the app stops reading an answer that is too large
                }
            }
        }.start()
    }

    @After fun close() = server.close()

    @Test fun sendsTheFixedNameAndCountsTheBytes() {
        val body = ByteArray(40_000) { it.toByte() }
        answer("200 OK\r\nContent-Length: 40000", body)
        assertArrayEquals(body, api.load(address))
        assertEquals("GET /picture.jpeg HTTP/1.1", request.get().first())
        assertTrue("User-Agent: QuranRadio/1.0" in request.get())
        assertEquals(40_000, bytes)
    }

    @Test fun anotherStatusFailsAndNoRedirectIsFollowed() {
        answer("302 Found\r\nLocation: http://127.0.0.1:1/other\r\nContent-Length: 0", ByteArray(0))
        assertEquals("status 302", assertThrows(IOException::class.java) { api.load(address) }.message)
    }

    @Test fun aLargePictureIsRefusedBeforeItIsLoaded() {
        answer("200 OK\r\nContent-Length: 1500001", ByteArray(10))
        assertThrows(IOException::class.java) { api.load(address) }
        assertEquals(0, bytes)
    }

    @Test fun aLargePictureWithoutALengthIsCutOff() {
        answer("200 OK", ByteArray(3_000_000))
        assertThrows(IOException::class.java) { api.load(address) }
        assertTrue("$bytes", bytes in 1_500_001L..1_520_000L)
    }

    @Test fun leavingTheScreenStopsTheDownload() {
        answer("200 OK", ByteArray(100))
        Thread.currentThread().interrupt()
        assertThrows(InterruptedIOException::class.java) { api.load(address) }
        assertEquals(0, bytes)
    }
}
