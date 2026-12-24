// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.time.LocalDate
import java.time.LocalTime
import org.json.JSONException
import org.json.JSONObject

/** Reads one day of the broadcaster's schedule. It never invents or completes anything. */
class ScheduleParser {
    fun parse(body: String, listDate: LocalDate): ScheduleResult = try {
        read(JSONObject(body), listDate)
    } catch (e: JSONException) {
        ScheduleResult.Failed("not valid JSON")
    }

    private fun read(root: JSONObject, listDate: LocalDate): ScheduleResult {
        if (!root.optBoolean("isSuccess", false)) return ScheduleResult.Failed("isSuccess is false")
        val data = root.getJSONArray("data")
        if (data.length() == 0) return ScheduleResult.NotPublished
        val rows = (0 until data.length()).map(data::getJSONObject)
        if (rows.any { it.optString("day").take(DATE_LENGTH) != listDate.toString() }) {
            return ScheduleResult.Failed("wrong day")
        }
        val items = rows.mapNotNull { programme(it, listDate) }.sortedBy { it.startCairo }
        return if (items.isEmpty()) {
            ScheduleResult.Failed("no usable item")
        } else {
            ScheduleResult.Loaded(ProgrammeDay(listDate, items))
        }
    }

    private fun programme(row: JSONObject, listDate: LocalDate): Programme? {
        val title = text(row, "title") ?: return null
        val from = time(row.optString("fromTime")) ?: return null
        val to = time(row.optString("toTime")) ?: return null
        // The midnight hour closes the list, so it falls on the next calendar day.
        val startDate = if (from.hour == 0) listDate.plusDays(1) else listDate
        val start = startDate.atTime(from)
        val end = startDate.atTime(to).plusMinutes(1) // "to" is the last minute of the programme
        return Programme(
            title = title,
            description = text(row, "description"),
            startCairo = start,
            endCairoExclusive = if (end > start) end else end.plusDays(1),
            pictureUrl = text(row, "imageURL"),
        )
    }

    private fun text(row: JSONObject, field: String): String? {
        if (row.isNull(field)) return null
        val clean = row.optString(field)
            .replace("\r\n", "\n")
            .lines()
            .joinToString("\n") { it.replace(SPACES, " ").trim() }
            .trim('\n')
        return clean.takeUnless { it.isBlank() || it == "null" }
    }

    /** Reads "hh:mm AM" without the car's language. */
    private fun time(text: String): LocalTime? {
        val match = TIME.matchEntire(text.trim()) ?: return null
        val (hour, minute, half) = match.destructured
        val twelve = hour.toInt() % 12
        return LocalTime.of(if (half == "PM") twelve + 12 else twelve, minute.toInt())
    }

    private companion object {
        const val DATE_LENGTH = 10
        val SPACES = Regex("[ \\t\\u00A0]+")
        val TIME = Regex("(0[1-9]|1[0-2]):([0-5][0-9]) (AM|PM)")
    }
}
