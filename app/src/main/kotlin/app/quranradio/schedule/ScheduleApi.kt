// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** Loads the raw answer for one day. */
fun interface ScheduleSource {
    @Throws(IOException::class)
    fun load(date: LocalDate): String
}

/** The broadcaster's own service. It sends a date and nothing else. Call it from a worker thread. */
class ScheduleApi(
    private val addBytes: (Long) -> Unit,
    private val address: String = "https://api.misrquran.gov.eg/api/RadioProgrammeSchedule/GetByDay",
) : ScheduleSource {
    override fun load(date: LocalDate): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("User-Agent", "QuranRadio/1.0")
            connection.outputStream.use { it.write("""{"Date":"$date"}""".toByteArray()) }
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw IOException("status $status")
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun read(connection: HttpURLConnection): String {
        val body = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        connection.inputStream.use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                addBytes(count.toLong())
                body.write(buffer, 0, count)
                if (body.size() > MAX_BYTES) throw IOException("larger than 1 MB")
            }
        }
        return body.toString("UTF-8")
    }

    private companion object {
        const val TIMEOUT_MS = 15_000
        const val MAX_BYTES = 1_000_000
    }
}
