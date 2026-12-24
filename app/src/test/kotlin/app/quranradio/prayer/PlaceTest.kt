// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import android.app.Application
import java.time.Instant
import java.time.ZoneId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class PlaceTest {
    private val winter = Instant.parse("2026-12-24T10:00:00Z")
    private val riyadh = ZoneId.of("Asia/Riyadh")

    /** The shape of a real answer, with a documentation address and the centre of a large city. */
    private fun body(vararg changes: Pair<String, Any?>) = JSONObject(
        """{"ip":"192.0.2.1","country":"Saudi Arabia","country_code":"SA","region":"Riyadh Region","city":"Riyadh",
            "latitude":"24.7136","longitude":"46.6753","accuracy":20,"timezone":"Asia/Riyadh"}"""
    ).apply { changes.forEach { (name, value) -> put(name, value) } }.toString()

    private fun place(vararg changes: Pair<String, Any?>) = placeFrom(body(*changes), winter, riyadh)

    @Test fun anOrdinaryAnswerIsRounded() {
        assertEquals(Place(24.71, 46.68, "Riyadh"), place())
        assertEquals("numbers instead of texts", Place(24.71, 46.68, "Riyadh"), place("latitude" to 24.7136))
        assertEquals(Place(-90.0, 180.0, "Riyadh"), place("latitude" to "-90", "longitude" to "180.000"))
    }

    @Test fun whatIsNoFlatObjectIsRefused() {
        listOf(
            "", " ", "null", "[]", "\"text\"", "{", "<html></html>", "{}", "\u0000", "[".repeat(4_096),
            "{\"a\":".repeat(800), """{"latitude":"24.7","longitude":"46.7"}""",
        ).forEach { assertNull(it.take(40), placeFrom(it, winter, riyadh)) }
    }

    @Test fun aNumberThatIsNoneOrOutOfRangeIsRefused() {
        listOf(
            "NaN", "Infinity", "-Infinity", "1e400", "90.01", "-90.01", "999", "", " ", "nil", "null", "0x18", "24d",
            "24,7", "٢٤", "24.7 ", "+24.7", null, true, JSONObject(), "2".repeat(3_000),
        ).forEach { assertNull("$it".take(40), place("latitude" to (it ?: JSONObject.NULL))) }
        listOf("180.01", "-180.01", "NaN", "nil").forEach { assertNull(it, place("longitude" to it)) }
        assertNull(place("latitude" to null)) // left out
    }

    @Test fun zeroAndZeroIsNoPlace() {
        assertNull(place("latitude" to "0", "longitude" to "0"))
        assertNull(place("latitude" to "-0.0", "longitude" to "0.001"))
        assertEquals(0.0, place("latitude" to "0")!!.lat, 0.0) // the equator alone is one
    }

    /** If only the country is known, the answer is the middle of it, and the times can be half an hour wrong. */
    @Test fun aPlaceThatIsNotExactEnoughIsRefused() {
        assertEquals("Riyadh", place("accuracy" to 100)?.city)
        assertEquals("a text instead of a number", "Riyadh", place("accuracy" to "50")?.city)
        listOf(101, 1_000, "1000", -1, "nil", "", JSONObject.NULL, null)
            .forEach { assertNull("$it", place("accuracy" to it)) }
    }

    /** A phone abroad and a VPN give a far wrong place. */
    @Test fun aZoneWithAnotherTimeIsRefused() {
        listOf("Europe/Berlin", "Africa/Cairo", "Asia/Dubai").forEach { assertNull(it, place("timezone" to it)) }
        assertEquals("the same time under another name", "Riyadh", place("timezone" to "Asia/Kuwait")?.city)
    }

    @Test fun theZonesAreComparedAtThisMoment() {
        val cairo = body("timezone" to "Africa/Cairo")
        assertNull("one hour apart in winter", placeFrom(cairo, winter, riyadh))
        assertEquals("the same in summer", "Riyadh", placeFrom(cairo, Instant.parse("2026-07-24T10:00:00Z"), riyadh)?.city)
    }

    @Test fun aZoneThatIsNoneIsRefused() {
        listOf("", "nil", "Mars/Olympus", "../../etc", JSONObject.NULL, 3, null)
            .forEach { assertNull("$it", place("timezone" to it)) }
    }

    @Test fun theNameOfTheCityIsMadeHarmless() {
        fun city(name: Any?) = place("city" to name)!!.city
        assertEquals("Riyadh", city("  Riyadh\t\n"))
        assertEquals("Riyadh", city("Ri\u0000ya\u0007dh\u0085"))
        assertEquals("no turned direction, no hidden sign", "Riyadh", city("\u202ERi\u200Fya\u2028dh\u2069\uFEFF"))
        assertEquals("a".repeat(40), city("a".repeat(3_000)))
        assertEquals("not half a letter", "a".repeat(39), city("a".repeat(39) + "\uD83D\uDE00"))
        assertEquals("الرياض", city("الرياض"))
        listOf("", " \n", JSONObject.NULL, 7, JSONObject(), null).forEach { assertNull("$it", city(it)) }
    }
}
