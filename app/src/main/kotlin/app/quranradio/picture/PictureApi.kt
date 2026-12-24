// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.picture

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL

/** Loads one picture as it was published. */
fun interface PictureSource {
    @Throws(IOException::class)
    fun load(address: URL): ByteArray
}

/** An ordinary request with the app's fixed name. Call it from a worker thread. */
class PictureApi(private val addBytes: (Long) -> Unit) : PictureSource {
    override fun load(address: URL): ByteArray {
        val connection = address.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "QuranRadio/1.0")
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw IOException("status $status")
            if (connection.contentLengthLong > MAX_BYTES) throw IOException(TOO_LARGE)
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun read(connection: HttpURLConnection): ByteArray {
        val body = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        connection.inputStream.use { input ->
            while (true) {
                // The driver left the screen, so the rest is not worth its data.
                if (Thread.interrupted()) throw InterruptedIOException()
                val count = input.read(buffer)
                if (count < 0) break
                addBytes(count.toLong())
                body.write(buffer, 0, count)
                if (body.size() > MAX_BYTES) throw IOException(TOO_LARGE)
            }
        }
        return body.toByteArray()
    }

    private companion object {
        const val TIMEOUT_MS = 15_000
        const val MAX_BYTES = 1_500_000
        const val TOO_LARGE = "larger than 1.5 MB"
    }
}
