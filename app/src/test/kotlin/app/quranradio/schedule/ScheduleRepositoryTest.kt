// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import android.app.Application
import app.quranradio.FakeLog
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ScheduleRepositoryTest {
    @get:Rule val temporary = TemporaryFolder()
    private val folder by lazy { File(temporary.root, "schedule") }
    private val asked = mutableListOf<String>()
    private val answers = mutableMapOf<String, String>()
    private var online = true
    private var now = Instant.parse("2026-12-24T10:00:00Z") // 12:00 in Cairo

    private fun repository() = StoredScheduleRepository(
        folder = folder,
        source = { date ->
            asked += "$date"
            answers["$date"] ?: throw IOException("no answer")
        },
        online = { online },
        log = FakeLog(),
        io = UnconfinedTestDispatcher(),
    )

    private fun list(date: String, vararg rows: Triple<String, String, String>) = rows.joinToString(
        prefix = """{"isSuccess":true,"data":[""", postfix = "]}",
    ) { (from, to, title) ->
        """{"day":"${date}T00:00:00","fromTime":"$from","toTime":"$to","title":"$title","description":null}"""
    }

    private val empty = """{"isSuccess":true,"data":[]}"""

    private fun threeProgrammes() {
        answers["2026-12-24"] = list(
            "2026-12-24",
            Triple("11:30 AM", "12:10 PM", "أ"),
            Triple("12:05 PM", "12:14 PM", "ب"),
            Triple("12:30 PM", "12:59 AM", "ج"),
        )
        answers["2026-12-25"] = list("2026-12-25", Triple("01:00 AM", "01:26 AM", "د"))
    }

    private fun StoredScheduleRepository.titlesAt(cairo: String): Pair<String?, String?> {
        val found = at(Instant.parse("2026-12-${cairo}:00+02:00"))
        return found.now?.title to found.next?.title
    }

    @Test fun answersNowAndNext() = runTest {
        threeProgrammes()
        val repository = repository()
        repository.refreshIfDue(now)
        assertEquals("أ" to "ب", repository.titlesAt("24T12:00"))
        assertEquals("the later start wins", "ب" to "ج", repository.titlesAt("24T12:05"))
        assertEquals("a gap names nothing", null to "ج", repository.titlesAt("24T12:20"))
        assertEquals("the end is exclusive", null to "ج", repository.titlesAt("24T12:15"))
        assertEquals("the midnight hour, then tomorrow", "ج" to "د", repository.titlesAt("25T00:30"))
    }

    @Test fun loadsTodayAndTomorrowOncePerListDay() = runTest {
        threeProgrammes()
        answers["2026-12-26"] = empty
        val repository = repository()
        repository.refreshIfDue(now)
        repository.refreshIfDue(now.plusSeconds(3_600))
        assertEquals(listOf("2026-12-24", "2026-12-25"), asked)
        repository.refreshIfDue(Instant.parse("2026-12-24T22:59:00Z")) // 00:59 in Cairo: still the same list
        assertEquals(2, asked.size)
        repository.refreshIfDue(Instant.parse("2026-12-24T23:00:00Z"))
        assertEquals(listOf("2026-12-25", "2026-12-26"), asked.drop(2))
        assertEquals(LocalDate.parse("2026-12-25"), repository.today.value?.listDate)
    }

    @Test fun aSavedListIsShownWithoutInternet() = runTest {
        threeProgrammes()
        repository().refreshIfDue(now)
        online = false
        asked.clear()
        val afterRestart = repository()
        afterRestart.refreshIfDue(now)
        assertEquals("أ" to "ب", afterRestart.titlesAt("24T12:00"))
        assertTrue(asked.isEmpty())
    }

    @Test fun aSavedListThatIsBrokenIsLoadedAgain() = runTest {
        threeProgrammes()
        repository().refreshIfDue(now)
        File(folder, "2026-12-24.json").run {
            writeText("")
            setLastModified(now.toEpochMilli())
        }
        val afterRestart = repository()
        afterRestart.refreshIfDue(now)
        assertEquals("أ" to "ب", afterRestart.titlesAt("24T12:00"))
    }

    @Test fun failuresAreRetriedAfter1And5And15And60Minutes() = runTest {
        answers["2026-12-25"] = empty
        val repository = repository()
        repository.refreshIfDue(now)
        assertEquals(ScheduleStatus.NOT_AVAILABLE, repository.status.value)
        listOf(1L, 5L, 15L, 60L, 60L).forEach { minutes ->
            val due = now + Duration.ofMinutes(minutes)
            asked.clear()
            repository.refreshIfDue(due.minusSeconds(1))
            assertTrue("before $minutes minutes", "2026-12-24" !in asked)
            assertTrue(repository.nextCheck(due.minusSeconds(1)) <= due)
            repository.refreshIfDue(due)
            assertTrue("after $minutes minutes", "2026-12-24" in asked)
            now = due
        }
    }

    @Test fun aFailureKeepsTheSavedList() = runTest {
        threeProgrammes()
        val repository = repository()
        repository.refreshIfDue(now)
        answers["2026-12-25"] = "<html>busy</html>"
        repository.refreshIfDue(now.plus(Duration.ofDays(1)))
        assertEquals("د", repository.today.value?.items?.single()?.title)
        assertNull(repository.at(now.plus(Duration.ofDays(1))).now)
    }

    @Test fun anUnpublishedDayIsAskedForAgainAfterAnHour() = runTest {
        answers["2026-12-24"] = empty
        answers["2026-12-25"] = empty
        val repository = repository()
        repository.refreshIfDue(now)
        assertEquals(ScheduleStatus.NOT_PUBLISHED, repository.status.value)
        repository.refreshIfDue(now.plus(Duration.ofMinutes(59)))
        assertEquals(2, asked.size)
        repository.refreshIfDue(now.plus(Duration.ofMinutes(60)))
        assertEquals(4, asked.size)
    }

    @Test fun aDayIsAskedForAgainWhenItBecomesToday() = runTest {
        threeProgrammes()
        answers["2026-12-25"] = empty
        answers["2026-12-26"] = empty
        val repository = repository()
        val before = Instant.parse("2026-12-24T22:55:00Z") // 00:55 in Cairo
        repository.refreshIfDue(before)
        val dayChange = Instant.parse("2026-12-24T23:00:00Z")
        assertEquals(dayChange, repository.nextCheck(before))
        online = false
        repository.refreshIfDue(dayChange)
        assertEquals("it can be asked at any moment", dayChange.plus(Duration.ofMinutes(1)), repository.nextCheck(dayChange))
        online = true
        asked.clear()
        repository.refreshIfDue(dayChange)
        assertEquals(listOf("2026-12-25", "2026-12-26"), asked)
        assertEquals(ScheduleStatus.NOT_PUBLISHED, repository.status.value)
        assertEquals("then again after an hour", dayChange.plus(Duration.ofMinutes(60)), repository.nextCheck(dayChange))
    }

    @Test fun eachDayKeepsItsOwnResultWhileItIsAskedForAgain() = runTest {
        threeProgrammes()
        answers["2026-12-25"] = empty
        val seen = mutableListOf<ScheduleStatus>()
        lateinit var repository: StoredScheduleRepository
        repository = StoredScheduleRepository(
            folder, { date ->
                seen += repository.status.value
                answers["$date"] ?: throw IOException("no answer")
            }, { online }, FakeLog(), UnconfinedTestDispatcher(),
        )
        repository.refreshIfDue(Instant.parse("2026-12-24T22:55:00Z"))
        seen.clear()
        repository.refreshIfDue(Instant.parse("2026-12-24T23:00:00Z"))
        assertEquals(ScheduleStatus.NOT_PUBLISHED, seen.first())
    }

    @Test fun withoutInternetNothingIsAskedAndTheStatusSaysSo() = runTest {
        online = false
        val repository = repository()
        repository.refreshIfDue(now)
        assertTrue(asked.isEmpty())
        assertEquals(ScheduleStatus.NOT_AVAILABLE, repository.status.value)
    }

    @Test fun withoutInternetAnEndedWaitIsNotCheckedEverySecond() = runTest {
        val repository = repository()
        repository.refreshIfDue(now) // fails, so the next try is due in a minute
        online = false
        val later = now.plus(Duration.ofMinutes(10))
        repository.refreshIfDue(later)
        assertEquals(later.plus(Duration.ofMinutes(1)), repository.nextCheck(later))
    }

    @Test fun listsOlderThanYesterdayAreDeleted() = runTest {
        folder.mkdirs()
        listOf("2026-12-22", "2026-12-23").forEach {
            File(folder, "$it.json").writeText(list(it, Triple("01:00 AM", "02:00 AM", "أ")))
        }
        threeProgrammes()
        repository().refreshIfDue(now)
        assertEquals(
            listOf("2026-12-23.json", "2026-12-24.json", "2026-12-25.json"),
            folder.list()!!.sorted(),
        )
    }

    /** Cairo's clock shows 23:00 to 24:00 twice on 29 October 2026. */
    @Test fun inTheHourThatComesTwiceNoProgrammeComesBack() = runTest {
        answers["2026-10-29"] = list(
            "2026-10-29",
            Triple("10:30 PM", "11:14 PM", "أ"),
            Triple("11:15 PM", "11:44 PM", "ب"),
            Triple("11:45 PM", "12:09 AM", "ج"),
            Triple("12:10 AM", "12:59 AM", "د"),
        )
        val repository = repository()
        repository.refreshIfDue(Instant.parse("2026-10-29T20:00:00Z"))
        fun titles(at: String) = repository.at(Instant.parse(at)).let { it.now?.title to it.next?.title }
        assertEquals("ب" to "ج", titles("2026-10-29T20:20:00Z"))
        assertEquals("ج" to "د", titles("2026-10-29T20:50:00Z"))
        assertEquals("23:20 again", "ج" to "د", titles("2026-10-29T21:20:00Z"))
        assertEquals("ج" to "د", titles("2026-10-29T22:05:00Z"))
        assertEquals("د" to null, titles("2026-10-29T22:10:00Z"))
        fun dial(from: String, to: String) = repository.between(Instant.parse(from), Instant.parse(to)).map { it.title }
        assertEquals(listOf("ب", "ج", "د"), dial("2026-10-29T20:40:00Z", "2026-10-29T22:20:00Z"))
        assertEquals(listOf("ج"), dial("2026-10-29T20:50:00Z", "2026-10-29T21:30:00Z"))
    }

    private fun StoredScheduleRepository.titlesBetween(from: String, to: String): List<String> {
        val (start, end) = listOf(from, to).map { CairoTime.instantOf(LocalDateTime.parse(it)) }
        return between(start, end).map { it.title }
    }

    @Test fun theDialSeesTheListsOnBothSidesOfOneInTheMorning() = runTest {
        threeProgrammes()
        val repository = repository()
        repository.refreshIfDue(now)
        assertEquals(listOf("ج", "د"), repository.titlesBetween("2026-12-25T00:40", "2026-12-25T02:20"))
        assertEquals("an end does not count", listOf("ب", "ج"), repository.titlesBetween("2026-12-24T12:11", "2026-12-24T12:31"))
        assertEquals("a gap", emptyList<String>(), repository.titlesBetween("2026-12-24T12:15", "2026-12-24T12:30"))
        now = Instant.parse("2026-12-24T23:05:00Z") // 01:05 in Cairo, so yesterday's list is still needed
        online = false
        val restarted = repository()
        restarted.refreshIfDue(now)
        assertEquals(listOf("ج", "د"), restarted.titlesBetween("2026-12-25T00:45", "2026-12-25T02:25"))
    }

    /** Main-thread work must not wait for the disk, so the answer cannot come from there. */
    @Test fun theNextCheckIsKnownWithoutTheDisk() = runTest {
        threeProgrammes()
        val repository = repository()
        repository.refreshIfDue(now)
        folder.deleteRecursively()
        assertEquals("01:00 in Cairo", Instant.parse("2026-12-24T23:00:00Z"), repository.nextCheck(now))
    }
}
