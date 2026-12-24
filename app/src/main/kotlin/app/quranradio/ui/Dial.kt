// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.runtime.Immutable
import app.quranradio.details.Details
import app.quranradio.details.MINUTES_AHEAD
import app.quranradio.details.MINUTES_BEFORE
import app.quranradio.schedule.CairoTime
import app.quranradio.text.RadioTexts
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Positions are minutes from the start side: 0 to 100, with the needle at 20. */
const val DIAL_MINUTES = MINUTES_BEFORE + MINUTES_AHEAD
const val NEEDLE_AT = MINUTES_BEFORE
private const val QUARTER = 15L

data class DialBlock(val from: Long, val to: Long, val title: String, val isNow: Boolean) {
    val minutes get() = to - from
}

data class DialMark(val at: Long, val text: String)

/** The schedule around now, like the scale of a radio. A gap in the list stays a gap. */
@Immutable
data class Dial(val now: String, val blocks: List<DialBlock>, val quarters: List<DialMark>, val prayer: DialMark?)

/** Null while the car's clock is not set. */
fun dial(details: Details, texts: RadioTexts): Dial? {
    if (details.date == null) return null
    val start = details.now.truncatedTo(ChronoUnit.MINUTES).minus(Duration.ofMinutes(NEEDLE_AT))
    fun at(instant: Instant) = Duration.between(start, instant).toMinutes()

    val list = details.nearby
    val blocks = list.mapIndexed { index, programme ->
        // The later start wins, as everywhere else.
        val end = listOfNotNull(programme.endCairoExclusive, list.getOrNull(index + 1)?.startCairo).min()
        DialBlock(
            from = at(CairoTime.instantOf(programme.startCairo)).coerceAtLeast(0),
            to = at(CairoTime.instantOf(end)).coerceAtMost(DIAL_MINUTES),
            title = programme.title,
            isNow = programme == details.programme.now,
        )
    }.filter { it.minutes > 0 }

    val firstQuarter = Math.floorMod(-start.epochSecond / 60, QUARTER)
    return Dial(
        now = texts.shortTime(details.now),
        blocks = blocks,
        quarters = (firstQuarter..DIAL_MINUTES step QUARTER).map {
            DialMark(it, texts.shortTime(start.plus(Duration.ofMinutes(it))))
        },
        prayer = details.nextPrayer?.let { DialMark(at(it.at), texts.prayer(it.prayer)) }
            ?.takeIf { it.at in 0..DIAL_MINUTES },
    )
}

/** Turns minutes into places on a scale of this width. In Arabic the scale runs from right to left. */
class DialScale(val width: Float, private val rightToLeft: Boolean) {
    val minute = width / DIAL_MINUTES

    fun x(at: Long): Float = if (rightToLeft) width - at * minute else at * minute

    fun left(block: DialBlock): Float = x(if (rightToLeft) block.to else block.from)

    /**
     * The marks whose label has room. The needle's label always stays, then comes the prayer.
     * A label that would touch another one, or leave the scale, is left out.
     */
    fun labels(dial: Dial, space: Float, textWidth: (String) -> Float): List<DialMark> {
        fun range(at: Long, text: String) = textWidth(text).let { x(at) - it / 2..x(at) + it / 2 }
        val taken = mutableListOf(range(NEEDLE_AT, dial.now))
        return (listOfNotNull(dial.prayer) + dial.quarters).filter { mark ->
            val own = range(mark.at, mark.text)
            val fits = own.start >= 0 && own.endInclusive <= width &&
                taken.all { own.start - space > it.endInclusive || own.endInclusive + space < it.start }
            if (fits) taken += own
            fits
        }
    }
}

/** A place for a title, in the same unit as the scale. */
data class Room(val left: Float, val width: Float)

/** Where the title of a block may stand. The needle never crosses a title, so beside it the larger side is taken. */
fun DialScale.roomFor(block: DialBlock, inset: Float): Room {
    val left = left(block) + inset
    val right = left(block) + block.minutes * minute - inset
    val needle = x(NEEDLE_AT)
    if (needle + inset <= left || needle - inset >= right) return Room(left, right - left)
    val before = needle - inset - left
    val after = right - needle - inset
    return if (after >= before) Room(needle + inset, after) else Room(left, before)
}

/** The title in whole words on at most this many lines, or nothing when it does not fit. */
fun titleLines(title: String, width: Float, lines: Int, textWidth: (String) -> Float): List<String> {
    val result = mutableListOf<String>()
    for (word in title.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
        val longer = result.lastOrNull()?.let { "$it $word" }
        when {
            longer != null && textWidth(longer) <= width -> result[result.lastIndex] = longer
            result.size < lines && textWidth(word) <= width -> result += word
            else -> return emptyList()
        }
    }
    return result
}
