// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import app.quranradio.log.EventLog
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** What the programme panel says when no list is there for now. */
enum class ScheduleStatus { LOADING, NOT_AVAILABLE, NOT_PUBLISHED }

interface ScheduleRepository {
    val today: StateFlow<ProgrammeDay?>
    val status: StateFlow<ScheduleStatus>
    fun at(now: Instant): NowAndNext

    /** Everything that is on between these two moments, sorted by start. */
    fun between(from: Instant, to: Instant): List<Programme>
    suspend fun refreshIfDue(now: Instant)

    /** When refreshIfDue may have something to do again. */
    fun nextCheck(now: Instant): Instant
}

/** Loads, checks, saves and answers questions about the schedule. Used from the main thread. */
class StoredScheduleRepository(
    private val folder: File,
    private val source: ScheduleSource,
    private val online: () -> Boolean,
    private val log: EventLog,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ScheduleRepository {
    /** What came of the last try for a date, and when the next one is due. A new list day ends every wait. */
    private class Wait(val status: ScheduleStatus, val failures: Int, val until: Instant, val listDay: LocalDate) {
        fun isOver(now: Instant) = now >= until || listDay != CairoTime.listDate(now)
    }

    private val parser = ScheduleParser()
    private var days = emptyMap<LocalDate, ProgrammeDay>()

    /** The list day in which each list was loaded, so that asking for the time never reads the disk. */
    private var loadedIn = emptyMap<LocalDate, LocalDate>()
    private val waits = mutableMapOf<LocalDate, Wait>()
    private val todayFlow = MutableStateFlow<ProgrammeDay?>(null)
    private val statusFlow = MutableStateFlow(ScheduleStatus.LOADING)
    override val today: StateFlow<ProgrammeDay?> = todayFlow
    override val status: StateFlow<ScheduleStatus> = statusFlow

    override fun at(now: Instant): NowAndNext {
        val time = CairoTime.scheduleTime(now)
        val listDate = CairoTime.listDate(now)
        val list = days[listDate]?.items.orEmpty()
        val tomorrow = days[listDate.plusDays(1)]?.items.orEmpty()
        return NowAndNext(
            // The list is sorted, so the last match is the one that started later.
            now = list.lastOrNull { it.startCairo <= time && time < it.endCairoExclusive },
            next = (list + tomorrow).firstOrNull { it.startCairo > time },
        )
    }

    override fun between(from: Instant, to: Instant): List<Programme> {
        val start = CairoTime.scheduleTime(from)
        val end = CairoTime.scheduleTime(to)
        return listOf(CairoTime.listDate(from), CairoTime.listDate(to)).distinct()
            .flatMap { days[it]?.items.orEmpty() }
            .filter { it.startCairo < end && it.endCairoExclusive > start }
    }

    override suspend fun refreshIfDue(now: Instant) {
        val listDate = CairoTime.listDate(now)
        val wanted = listOf(listDate, listDate.plusDays(1))
        val (saved, loaded) = withContext(io) { savedDays(listDate) to loadDays(wanted) }
        days = saved
        loadedIn = loaded
        tell(listDate)
        for (date in wanted) if (isDue(date, now)) {
            load(date, now)
            tell(listDate)
        }
    }

    private fun tell(listDate: LocalDate) {
        todayFlow.value = days[listDate]
        statusFlow.value =
            if (online()) waits[listDate]?.status ?: ScheduleStatus.LOADING else ScheduleStatus.NOT_AVAILABLE
    }

    override fun nextCheck(now: Instant): Instant {
        val listDate = CairoTime.listDate(now)
        val nextListDay = CairoTime.instantOf(listDate.plusDays(1).atTime(1, 0))
        val retries = listOf(listDate, listDate.plusDays(1)).filter { it in waits || loadedIn[it] != listDate }
            // A wait that is over can only mean that there is no internet.
            .map { date -> waits[date]?.takeUnless { it.isOver(now) }?.until ?: now.plus(OFFLINE_WAIT) }
        return (retries + nextListDay).min().coerceAtLeast(now.plusSeconds(1))
    }

    private fun isDue(date: LocalDate, now: Instant): Boolean {
        if (!online()) return false
        val wait = waits[date]
        if (wait != null) return wait.isOver(now)
        // Each list is loaded once in each list day, so tomorrow's list is loaded again when it becomes today's.
        return loadedIn[date] != CairoTime.listDate(now)
    }

    private fun loadDays(dates: List<LocalDate>): Map<LocalDate, LocalDate> = dates.map { it to file(it) }
        .filter { (_, file) -> file.exists() }
        .associate { (date, file) -> date to CairoTime.listDate(Instant.ofEpochMilli(file.lastModified())) }

    private suspend fun load(date: LocalDate, now: Instant) {
        val listDay = CairoTime.listDate(now)
        val result = withContext(io) {
            try {
                val body = source.load(date)
                parser.parse(body, date).also { if (it is ScheduleResult.Loaded) save(date, body, now) }
            } catch (e: IOException) {
                ScheduleResult.Failed(e.javaClass.simpleName)
            }
        }
        when (result) {
            is ScheduleResult.Loaded -> {
                days = days + (date to result.day)
                loadedIn = loadedIn + (date to listDay)
                waits -= date
                log.add("Schedule $date: ${result.day.items.size} programmes")
            }
            ScheduleResult.NotPublished -> {
                waits[date] = Wait(ScheduleStatus.NOT_PUBLISHED, 0, now + NOT_PUBLISHED_WAIT, listDay)
                log.add("Schedule $date: not published yet")
            }
            is ScheduleResult.Failed -> {
                val failures = (waits[date]?.failures ?: 0) + 1
                val wait = FAILURE_WAITS[(failures - 1).coerceAtMost(FAILURE_WAITS.lastIndex)]
                waits[date] = Wait(ScheduleStatus.NOT_AVAILABLE, failures, now + wait, listDay)
                log.add("Schedule $date failed: ${result.reason}")
            }
        }
    }

    /** Yesterday's list is kept for the part of the dial before one in the morning. */
    private fun savedDays(listDate: LocalDate): Map<LocalDate, ProgrammeDay> {
        folder.listFiles().orEmpty().forEach { file ->
            val date = runCatching { LocalDate.parse(file.nameWithoutExtension) }.getOrNull()
            if (date == null || date < listDate.minusDays(1)) file.delete()
        }
        return (-1L..1L).map(listDate::plusDays).mapNotNull { days[it] ?: readSaved(it) }.associateBy { it.listDate }
    }

    private fun readSaved(date: LocalDate): ProgrammeDay? {
        val file = file(date)
        if (!file.exists()) return null
        val result = parser.parse(file.readText(), date)
        if (result !is ScheduleResult.Loaded) file.delete() // the car lost power while it was written
        return (result as? ScheduleResult.Loaded)?.day
    }

    private fun save(date: LocalDate, body: String, now: Instant) {
        folder.mkdirs()
        val fresh = File(folder, "$date.tmp")
        fresh.writeText(body)
        fresh.setLastModified(now.toEpochMilli())
        fresh.renameTo(file(date)) // never a half-written list
    }

    private fun file(date: LocalDate) = File(folder, "$date.json")

    private companion object {
        val FAILURE_WAITS = listOf(1L, 5L, 15L, 60L).map(Duration::ofMinutes)
        val NOT_PUBLISHED_WAIT: Duration = Duration.ofMinutes(60)
        val OFFLINE_WAIT: Duration = Duration.ofMinutes(1)
    }
}
