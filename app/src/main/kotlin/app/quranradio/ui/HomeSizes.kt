// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

/**
 * What the main screen has room for. All numbers are dp, and `text` is the car's text size, 1 by default.
 * When space is short the description goes first, then the dates, then the picture gets smaller and goes.
 * They stand in different columns, so each of them goes only when its own column has no room.
 */
data class HomeSizes(
    val low: Boolean,              // smaller gaps, and one line of titles on the dial
    val body: Float,               // the height between the header and the dial, of the buttons and the picture
    val dateLines: Int,
    val pictureWidth: Float,       // 0 when there is no room
    val stayUnderPlay: Boolean,    // or beside it
) {
    val block get() = if (low) 36f else 67f
    val gap get() = if (low) 4f else 11f
    val underDial get() = if (low) 0f else 4f
    val textGap get() = if (low) 0f else 2f

    /** Blocks, ticks and labels, without the line under them. */
    fun dial(text: Float) = block + DIAL_EXTRA + LINE * text

    companion object {
        const val BUTTON = 176f
        const val BUTTONS_BESIDE = 240f
        const val PRAYERS = 240f
        const val COLUMN_GAP = 27f
        const val SIDE = 29f
        const val TOUCH = 76f
        const val BETWEEN = 23f
        const val TITLE_LINE = 44f
        const val LINE = 31f
        const val DESCRIPTION_LINE = 37f

        /** The largest picture. It is as high as the button, and loses its sides when the width is short. */
        const val FULL_BODY = 240f
        const val FULL_PICTURE = FULL_BODY * 16 / 9

        private const val LOW_BELOW = 440f
        private const val MIN_TEXT = 325f
        private const val MIN_PICTURE = 160f
        private const val DIAL_EXTRA = 21f

        fun of(width: Float, height: Float, text: Float): HomeSizes {
            val low = height < LOW_BELOW
            val draft = HomeSizes(low, 0f, dateLines = 0, pictureWidth = 0f, stayUnderPlay = false)
            val header = maxOf(TOUCH, 73 * text)
            val rest = header + draft.dial(text) + LINE * text + 3 * draft.gap + 2 * draft.underDial
            // The label, a title of two lines, and the time are never cut. Rather the page scrolls.
            val least = (2 * LINE + 2 * TITLE_LINE) * text + 3 * draft.textGap
            val body = (height - rest).coerceIn(least, maxOf(least, FULL_BODY))
            val prayer = (2 * LINE + TITLE_LINE) * text + 6 * draft.textGap
            val free = width - 2 * SIDE - BUTTON - PRAYERS - 3 * COLUMN_GAP - MIN_TEXT * text
            val picture = minOf(body * 16 / 9, free)
            return draft.copy(
                body = body,
                // A long Hijri date takes two lines, so both dates need three.
                dateLines = ((body - prayer) / (LINE * text)).toInt().coerceIn(0, 3),
                pictureWidth = if (picture >= MIN_PICTURE) picture else 0f,
                stayUnderPlay = body >= 96 + TOUCH + BETWEEN,
            )
        }
    }
}
