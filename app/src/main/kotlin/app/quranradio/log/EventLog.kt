// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.log

import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface EventLog {
    fun add(text: String)
    suspend fun read(): String
    fun clear()
}

/**
 * Keeps the last 64 KB of events. Callers never pass an address, a token, a song title, the position or a city.
 * One worker does everything in order, so the main thread never waits for the disk.
 */
class FileEventLog(
    private val file: File,
    private val now: () -> LocalDateTime,
    private val worker: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    private val maxBytes: Int = 64 * 1024,
) : EventLog {
    private val scope = CoroutineScope(SupervisorJob() + worker)

    override fun add(text: String) {
        val time = now().truncatedTo(ChronoUnit.MILLIS)
        scope.launch { write("$time $text\n") }
    }

    private fun write(line: String) {
        // A log that cannot be written must never stop the radio.
        try {
            file.parentFile?.mkdirs()
            file.appendText(line)
            if (file.length() > maxBytes) dropOldest()
        } catch (_: IOException) {
        }
    }

    /** Keeps the newest half, from a line start, so this happens rarely. */
    private fun dropOldest() {
        val bytes = file.readBytes()
        val from = bytes.size - maxBytes / 2
        val lineStart = (from until bytes.size).firstOrNull { bytes[it] == '\n'.code.toByte() } ?: return
        file.writeBytes(bytes.copyOfRange(lineStart + 1, bytes.size))
    }

    override suspend fun read(): String = withContext(worker) { if (file.exists()) file.readText() else "" }

    override fun clear() {
        scope.launch { file.delete() }
    }
}
