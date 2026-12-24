// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.time.LocalDate
import java.util.concurrent.CompletableFuture
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Talks to a small server on this Mac, never to the broadcaster. */
class ScheduleApiTest {
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val request = CompletableFuture<String>()
    private var bytes = 0L
    private val api = ScheduleApi({ bytes += it }, "http://127.0.0.1:${server.localPort}/GetByDay")
    private val day = LocalDate.parse("2026-12-24")

    private fun answer(status: String, body: ByteArray) {
        Thread {
            server.accept().use { socket ->
                val input = socket.getInputStream().bufferedReader()
                val head = generateSequence { input.readLine().takeIf { it.isNotEmpty() } }.toList()
                val length = head.first { it.startsWith("Content-Length", ignoreCase = true) }.substringAfter(":").trim()
                val sent = CharArray(length.toInt()).also { input.read(it) }
                request.complete((head + String(sent)).joinToString("\n"))
                val headers = "HTTP/1.1 $status\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                try {
                    socket.getOutputStream().write(headers.toByteArray() + body)
                } catch (_: IOException) { // the app stops reading an answer that is too large
                }
            }
        }.start()
    }

    @After fun close() = server.close()

    @Test fun sendsTheDateAndTheFixedNameOnly() {
        answer("200 OK", "الفجر".toByteArray())
        assertEquals("الفجر", api.load(day))
        val sent = request.get()
        assertTrue(sent.startsWith("POST /GetByDay HTTP/1.1"))
        assertTrue(sent.contains("User-Agent: QuranRadio/1.0"))
        assertTrue(sent.contains("Content-Type: application/json"))
        assertTrue(sent.endsWith("""{"Date":"2026-12-24"}"""))
        assertEquals(10, bytes)
    }

    @Test fun anotherStatusFails() {
        answer("503 Busy", ByteArray(0))
        assertThrows(IOException::class.java) { api.load(day) }
    }

    @Test fun moreThanOneMegabyteFails() {
        answer("200 OK", ByteArray(1_200_000) { ' '.code.toByte() })
        assertThrows(IOException::class.java) { api.load(day) }
    }
}
