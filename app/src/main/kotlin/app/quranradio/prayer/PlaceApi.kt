// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL

/** Loads the raw answer to the question where this internet connection is. */
fun interface PlaceSource {
    @Throws(IOException::class)
    fun load(): String
}

/**
 * Asks one public service, which looks up the internet address that every server sees anyway.
 * The request says nothing about the car. Call it from a worker thread.
 */
class PlaceApi(
    private val addBytes: (Long) -> Unit,
    private val address: String = ADDRESS,
    private val maxMs: Int = 10_000, // for the whole answer, because a slow one can come in tiny pieces
) : PlaceSource {
    override fun load(): String {
        val end = System.nanoTime() + maxMs * 1_000_000L
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "QuranRadio/1.0")
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw IOException("status $status")
            if (connection.contentLengthLong > MAX_BYTES) throw IOException(TOO_LARGE)
            return read(connection, end)
        } finally {
            connection.disconnect()
        }
    }

    private fun read(connection: HttpURLConnection, end: Long): String {
        val body = ByteArrayOutputStream()
        val buffer = ByteArray(MAX_BYTES)
        connection.inputStream.use { input ->
            while (true) {
                if (Thread.interrupted()) throw InterruptedIOException() // the driver left the screen
                if (System.nanoTime() > end) throw IOException("too slow")
                val count = input.read(buffer)
                if (count < 0) break
                addBytes(count.toLong())
                body.write(buffer, 0, count)
                if (body.size() > MAX_BYTES) throw IOException(TOO_LARGE)
            }
        }
        return body.toString("UTF-8")
    }

    companion object {
        const val ADDRESS = "https://get.geojs.io/v1/ip/geo.json"
        private const val TIMEOUT_MS = 5_000
        private const val MAX_BYTES = 4_096 // a real answer has less than 500
        private const val TOO_LARGE = "larger than 4 KB"
    }
}
