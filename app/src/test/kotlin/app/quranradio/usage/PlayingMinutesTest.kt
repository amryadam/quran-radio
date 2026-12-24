// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.usage

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayingMinutesTest {
    @Test fun itWorksOnceAMinuteWhilePlayingOnly() = runTest {
        val playing = MutableStateFlow(false)
        var minutes = 0
        backgroundScope.launch { eachMinuteWhile(playing) { minutes++ } }
        advanceTimeBy(600_000)
        assertEquals(0, minutes)
        playing.value = true
        runCurrent()
        advanceTimeBy(180_001)
        assertEquals(3, minutes)
        playing.value = false
        runCurrent()
        advanceTimeBy(600_000)
        assertEquals(3, minutes)
    }

    @Test fun theLineIsShort() =
        assertEquals("Still playing, 42 min, 111 MB", heartbeat(Usage(2_520, 111_900_000, 2_000_000_000)))
}
