// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class) // for Android's own org.json
@Config(sdk = [28], application = android.app.Application::class)
class ScheduleParserTest {
    private val day = LocalDate.parse("2026-12-24")
    private val parser = ScheduleParser()

    private fun row(
        from: String,
        to: String,
        title: Any? = "كتاب الصباح",
        description: Any? = "وصف",
        date: String = "2026-12-24T00:00:00",
    ) = JSONObject()
        .put("day", date).put("fromTime", from).put("toTime", to)
        .put("title", title).put("description", description).put("entityStatus", 4)

    private fun body(vararg rows: JSONObject, success: Boolean = true) =
        JSONObject().put("count", 0).put("data", JSONArray(rows.toList())).put("isSuccess", success).toString()

    private fun items(vararg rows: JSONObject) = (parser.parse(body(*rows), day) as ScheduleResult.Loaded).day.items

    private fun failure(body: String) = (parser.parse(body, day) as ScheduleResult.Failed).reason

    @Test fun readsTheResponseShape() {
        val body = """
            {"count":0,"data":[{"id":"00000000-0000-0000-0000-000000000001","day":"2026-12-24T00:00:00",
            "fromTime":"01:00 AM","toTime":"01:26 AM","title":"كتاب الصباح",
            "description":"وصف مخترع ","imageURL":"https://example.invalid/x","episodesUrl":"null",
            "entityStatus":4,"notify":false}],"isSuccess":true,"errors":[]}
        """.trimIndent()
        val expected = Programme(
            title = "كتاب الصباح",
            description = "وصف مخترع",
            startCairo = LocalDateTime.parse("2026-12-24T01:00"),
            endCairoExclusive = LocalDateTime.parse("2026-12-24T01:27"),
            pictureUrl = "https://example.invalid/x",
        )
        assertEquals(ScheduleResult.Loaded(ProgrammeDay(day, listOf(expected))), parser.parse(body, day))
    }

    /** Invented, but as long and as untidy as a real day: 48 to 131 rows from one in the morning to one in the morning. */
    @Test fun aFullDayIsComplete() {
        val clock = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)
        val lengths = listOf(26, 5, 30, 5, 1, 14, 3, 7) // minutes, with the last one counted in
        val rows = mutableListOf<JSONObject>()
        var minute = 0
        while (minute < 24 * 60) {
            val length = lengths[rows.size % lengths.size].coerceAtMost(24 * 60 - minute)
            val start = LocalTime.of(1, 0).plusMinutes(minute.toLong())
            rows += row(
                clock.format(start), clock.format(start.plusMinutes(length - 1L)), " برنامج  ${rows.size} ", "وصف\r\n",
            ).put("imageURL", "https://example.invalid/${rows.size}.jpeg")
            minute += length
        }
        val items = items(*rows.shuffled(Random(1)).toTypedArray())
        assertEquals(rows.size, items.size)
        assertEquals(day.atTime(1, 0), items.first().startCairo)
        assertEquals(day.plusDays(1).atTime(1, 0), items.last().endCairoExclusive)
        assertTrue("no gap", items.zipWithNext().all { (one, next) -> one.endCairoExclusive == next.startCairo })
        assertEquals(List(rows.size) { "برنامج $it" }, items.map { it.title })
        assertTrue(items.all { it.pictureUrl.orEmpty().startsWith("https://") })
    }

    @Test fun anEmptyDayIsNotPublished() {
        val body = """{"count":0,"data":[],"additionalMatchingTypes":[],
            "parentId":"00000000-0000-0000-0000-000000000000","isSuccess":true,"errors":[]}"""
        assertEquals(ScheduleResult.NotPublished, parser.parse(body, day))
    }

    @Test fun spacesAndLineEndsAreTidied() {
        val item = items(row("05:00 AM", "05:09 AM", "  كتاب   الصباح ", "\r\nسطر  أول \r\n سطر ثان\r\n\r\n")).single()
        assertEquals("كتاب الصباح", item.title)
        assertEquals("سطر أول\nسطر ثان", item.description)
    }

    @Test fun missingBlankAndNullDescriptionsAreNone() {
        listOf(null, JSONObject.NULL, "  ", "null").forEach {
            assertNull(items(row("05:00 AM", "05:09 AM", description = it)).single().description)
        }
    }

    @Test fun missingBlankAndNullPicturesAreNone() = listOf(null, JSONObject.NULL, "", " ", "null").forEach {
        assertNull(items(row("01:00 PM", "02:00 PM").put("imageURL", it)).single().pictureUrl)
    }

    @Test fun itemsWithoutATitleAreSkipped() {
        val good = row("05:00 AM", "05:09 AM", "أ")
        listOf(null, JSONObject.NULL, "  ", "null").forEach {
            assertEquals(1, items(row("06:00 AM", "06:09 AM", title = it), good).size)
        }
    }

    @Test fun otherTimeFormsAreSkipped() {
        val good = row("05:00 AM", "05:09 AM", "أ")
        listOf("13:00 PM", "5:00 AM", "05:60 AM", "05:00", "05:00 ص", "").forEach {
            assertEquals("'$it'", 1, items(row(it, "06:09 AM"), good).size)
        }
    }

    @Test fun timesDoNotFollowTheCarsLanguage() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals(day.atTime(17, 0), items(row("05:00 PM", "05:09 PM")).single().startCairo)
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun noonAndTheMidnightHour() {
        val (noon, midnight) = items(row("12:30 AM", "12:59 AM"), row("12:00 PM", "12:14 PM"))
        assertEquals(day.atTime(12, 0), noon.startCairo)
        assertEquals(day.plusDays(1).atTime(0, 30), midnight.startCairo)
        assertEquals(day.plusDays(1).atTime(1, 0), midnight.endCairoExclusive)
    }

    @Test fun aProgrammeThatCrossesMidnightEndsTheNextDay() {
        val item = items(row("11:50 PM", "12:10 AM")).single()
        assertEquals(day.atTime(23, 50), item.startCairo)
        assertEquals(day.plusDays(1).atTime(0, 11), item.endCairoExclusive)
    }

    @Test fun aProgrammeThatEndsAtMidnight() =
        assertEquals(day.plusDays(1).atStartOfDay(), items(row("11:50 PM", "11:59 PM")).single().endCairoExclusive)

    @Test fun itemsAreSortedByStart() {
        val titles = items(row("06:00 AM", "06:09 AM", "ب"), row("05:00 AM", "05:09 AM", "أ")).map { it.title }
        assertEquals(listOf("أ", "ب"), titles)
    }

    @Test fun badAnswersFail() {
        assertEquals("isSuccess is false", failure(body(row("05:00 AM", "05:09 AM"), success = false)))
        assertEquals("not valid JSON", failure("<html>busy</html>"))
        assertEquals("not valid JSON", failure("{\"isSuccess\":true,\"data\":[{\"day\""))
        assertEquals("not valid JSON", failure("{\"isSuccess\":true}"))
        assertEquals("not valid JSON", failure(""))
        assertEquals("wrong day", failure(body(row("05:00 AM", "05:09 AM", date = "2026-12-23T00:00:00"))))
        assertEquals("no usable item", failure(body(row("05:00", "05:09"))))
    }
}
