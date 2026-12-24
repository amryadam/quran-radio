// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt
import org.json.JSONException
import org.json.JSONObject

/** Roughly where the internet connection is, rounded like a GPS position. */
data class Place(val lat: Double, val lng: Double, val city: String?)

/**
 * Reads the answer of the service, which is not trusted. Null for anything that is not surely a place near the car:
 * wrong prayer times are worse than none, and a phone abroad or a VPN gives a place far away.
 *
 * Examples, for a car in Asia/Riyadh:
 * `latitude "24.7136", longitude "46.6753", accuracy 20, timezone "Asia/Riyadh"` -> `24.71, 46.68`,
 * the same with `timezone "Europe/Berlin"` or with `accuracy 1000` -> null, `latitude "nil"` -> null.
 */
fun placeFrom(body: String, now: Instant, carZone: ZoneId): Place? {
    if (body.count { it == '{' || it == '[' } > MAX_BRACKETS) return null // the parser calls itself for each level
    return try {
        val answer = JSONObject(body)
        val zone = ZoneId.of(answer.getString("timezone"))
        if (zone.rules.getOffset(now) != carZone.rules.getOffset(now)) return null
        val lat = degrees(answer, "latitude", 90.0) ?: return null
        val lng = degrees(answer, "longitude", 180.0) ?: return null
        val kilometres = number(answer, "accuracy") ?: return null
        if (kilometres !in 0.0..LARGEST_ERROR_KM) return null
        if (lat == 0.0 && lng == 0.0) null else Place(lat, lng, city(answer.opt("city")))
    } catch (_: JSONException) {
        null
    } catch (_: DateTimeException) { // a zone that this car does not know
        null
    }
}

/** About 1 km. */
internal fun rounded(degrees: Double) = (degrees * 100).roundToInt() / 100.0

private fun degrees(answer: JSONObject, field: String, limit: Double): Double? =
    number(answer, field)?.takeIf { it in -limit..limit }?.let(::rounded)

private fun number(answer: JSONObject, field: String): Double? =
    answer.optString(field).takeIf(NUMBER::matches)?.toDouble()

/** Without signs that cannot be seen: they could break the line or turn its direction. */
private fun city(value: Any?): String? = (value as? String)
    ?.filter { it.category !in UNSEEN }
    ?.trim()
    ?.take(MAX_CITY)
    ?.let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }
    ?.trim()
    ?.ifEmpty { null }

private val NUMBER = Regex("-?[0-9]{1,3}(\\.[0-9]{1,20})?")
private val UNSEEN = setOf(
    CharCategory.CONTROL, CharCategory.FORMAT, CharCategory.LINE_SEPARATOR, CharCategory.PARAGRAPH_SEPARATOR,
)
private const val MAX_CITY = 40

/** 100 km to the east or west are about 4 minutes in a prayer time. */
private const val LARGEST_ERROR_KM = 100.0
private const val MAX_BRACKETS = 20
