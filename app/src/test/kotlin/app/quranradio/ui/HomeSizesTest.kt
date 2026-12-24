// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSizesTest {
    @Test fun theDrawnSizeHasRoomForEverything() {
        val sizes = HomeSizes.of(1_200f, 480f, 1f)
        assertEquals(320f, sizes.pictureWidth)
        assertTrue("it loses its sides, not its height", sizes.pictureWidth < sizes.body * 16 / 9)
        assertEquals(3, sizes.dateLines)
        assertTrue(sizes.stayUnderPlay && !sizes.low)
    }

    /** The broadcaster's pictures are 16:9. The size is the car's window of 1760 x 656 dp after the scale. */
    @Test fun inTheCarThePictureIsWholeAndAsHighAsTheButton() {
        val sizes = HomeSizes.of(1_287.8f, 480f, 1f)
        assertEquals(sizes.body * 16 / 9, sizes.pictureWidth, 0.1f)
    }

    @Test fun theDatesGoBeforeThePicture() {
        val low = HomeSizes.of(1_200f, 360f, 1f)
        assertEquals(1, low.dateLines)
        assertTrue("smaller", low.pictureWidth in 160f..<320f)
        assertEquals("none", 0f, HomeSizes.of(880f, 360f, 1f).pictureWidth)
    }

    @Test fun theButtonsKeepTheirSizeEverywhere() {
        for (height in 300..720 step 10) for (text in listOf(1f, 1.3f, 1.6f)) {
            val sizes = HomeSizes.of(880f, height.toFloat(), text)
            assertTrue(sizes.body >= 96)
            if (sizes.stayUnderPlay) assertTrue(sizes.body - 76 - 23 >= 96)
        }
    }
}
