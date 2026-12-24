// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.log

import java.io.File
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EventLogTest {
    @get:Rule val folder = TemporaryFolder()
    private val file by lazy { File(folder.root, "events.log") }
    private val now = { LocalDateTime.parse("2026-12-24T10:00:00.1234") }
    private val log by lazy { FileEventLog(file, now, Dispatchers.Unconfined, maxBytes = 1_000) }

    @Test fun keepsTimeAndText() = runTest {
        log.add("Play")
        assertEquals("2026-12-24T10:00:00.123 Play\n", log.read())
    }

    @Test fun dropsTheOldestLinesAndNeverGrowsPastTheLimit() = runTest {
        repeat(200) {
            log.add("event $it")
            assertTrue(file.length() <= 1_000)
        }
        val lines = log.read().trim().lines()
        assertTrue(lines.last().endsWith("event 199"))
        assertTrue(lines.all { it.startsWith("2026-12-24T10:00:00.123 event ") })
    }

    @Test fun clearEmptiesIt() = runTest {
        log.add("Play")
        log.clear()
        assertEquals("", log.read())
    }

    @Test fun aFileThatCannotBeWrittenIsIgnored() {
        FileEventLog(File(folder.root, "no/such/folder/events.log"), now, Dispatchers.Unconfined).add("Play")
    }

    @Test fun theCallerNeverWaitsForTheDisk() {
        val worker = StandardTestDispatcher()
        val log = FileEventLog(file, now, worker)
        log.add("first")
        log.add("second")
        assertFalse(file.exists())
        worker.scheduler.advanceUntilIdle()
        assertEquals(listOf("first", "second"), file.readLines().map { it.substringAfter(' ') })
    }
}
