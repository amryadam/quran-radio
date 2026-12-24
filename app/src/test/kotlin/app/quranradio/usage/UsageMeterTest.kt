// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.usage

import android.app.Application
import app.quranradio.MemoryValues
import app.quranradio.mainScope
import app.quranradio.onMain
import app.quranradio.radio.Focus
import app.quranradio.radio.Gate
import app.quranradio.radio.PlayerPhase
import app.quranradio.radio.RadioState
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class UsageMeterTest {
    private var now = 0L
    private var month: YearMonth? = YearMonth.of(2026, 12)
    private val values = MemoryValues()
    private fun meter() = StoredUsageMeter(values, mainScope, { now }, { month }).also { onMain { it.load() } }

    private val stopped = RadioState()
    private val playing =
        RadioState(wanted = true, online = true, focus = Focus.HELD, player = PlayerPhase.PLAYING)
    private val yielded = RadioState(wanted = true, online = true, gate = Gate.CARPLAY_MUSIC)

    @Test fun onlyPlayingCountsAndWaitingForCarPlayDoesNotEndTheSession() {
        val meter = meter()
        meter.onState(playing)
        now += 60_000
        meter.onState(yielded)
        now += 600_000
        meter.onState(playing)
        now += 30_000
        meter.update()
        assertEquals(90, meter.usage.value.sessionSeconds)
        meter.onState(stopped)
        now += 60_000
        meter.onState(playing)
        assertEquals("a new session", 0, meter.usage.value.sessionSeconds)
    }

    @Test fun bytesCountForTheSessionAndTheMonth() {
        val meter = meter()
        meter.addBytes(85_000) // a schedule loaded before the start
        meter.onState(playing)
        meter.addBytes(1_000_000)
        meter.update()
        assertEquals(1_000_000, meter.usage.value.sessionBytes)
        assertEquals(1_085_000, meter.usage.value.monthBytes)
    }

    @Test fun totalsAreSavedAtEachStop() {
        val meter = meter()
        meter.onState(playing)
        meter.addBytes(5_000)
        meter.onState(stopped)
        assertEquals(5_000, meter().usage.value.monthBytes)
    }

    @Test fun aClockThatIsNotSetYetDoesNotLoseTheMonth() {
        meter().run {
            addBytes(5_000)
            update()
        }
        month = null // the car has just started
        val meter = meter()
        meter.addBytes(300)
        meter.update()
        assertEquals(5_300, meter.usage.value.monthBytes)
        month = YearMonth.of(2026, 12)
        meter.addBytes(40)
        meter.update()
        assertEquals(5_340, meter().usage.value.monthBytes)
    }

    @Test fun aNewMonthStartsAtZero() {
        val meter = meter()
        meter.addBytes(5_000)
        meter.update()
        month = YearMonth.of(2027, 1)
        assertEquals(0, meter().usage.value.monthBytes)
        meter.addBytes(100)
        meter.update()
        assertEquals(100, meter.usage.value.monthBytes)
    }
}
