// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PageScaleTest {
    private fun scale(width: Int, height: Int) = pageScale(width.toFloat(), height.toFloat())

    @Test fun inTheCarThePageStandsAsDrawn() {
        val scale = scale(1_760, 656)
        assertEquals(1.367f, scale, 0.001f)
        assertEquals(480f, 656 / scale, 0.01f)
        assertEquals(1_287.8f, 1_760 / scale, 0.1f)
    }

    @Test fun theShorterSideDecides() {
        assertEquals(1f, scale(1_200, 480))
        assertEquals("width", 1_280f / 1_200, scale(1_280, 800))
        assertEquals("height", 1.5f, scale(1_840, 720))
    }

    @Test fun aSmallWindowStaysAsItIs() {
        assertEquals("a phone", 1f, scale(400, 800))
        assertEquals("a phone on its side", 1f, scale(880, 360))
        assertEquals("wide and low", 1f, scale(1_760, 360))
        assertEquals("narrow and high", 1f, scale(800, 1_280))
    }

    @Test fun aHugeWindowDoesNotGetHugeLetters() = assertEquals(2f, scale(3_840, 2_160))
}
