// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Application
import android.os.Handler
import android.os.Looper
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class HandlerTimersTest {
    private val events = mutableListOf<RadioEvent>()
    private val timers = HandlerTimers(Handler(Looper.getMainLooper())) { events += it }

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun fired(vararg timer: Timer) = timer.map(RadioEvent::TimerFired)

    @Test fun firesOnceInTime() {
        timers.start(Timer.QUIET, 5_000)
        pass(4_999)
        assertTrue(events.isEmpty())
        pass(1)
        pass(60_000)
        assertEquals(fired(Timer.QUIET), events)
    }

    @Test fun startingAgainReplacesTheRunningOne() {
        timers.start(Timer.QUIET, 5_000)
        pass(4_000)
        timers.start(Timer.QUIET, 5_000)
        pass(4_999)
        assertTrue(events.isEmpty())
        pass(1)
        assertEquals(fired(Timer.QUIET), events)
    }

    @Test fun aCancelledTimerNeverFiresAndOthersGoOn() {
        timers.start(Timer.STALL, 1_000)
        timers.start(Timer.STEADY, 1_000)
        timers.cancel(Timer.STALL)
        pass(5_000)
        assertEquals(fired(Timer.STEADY), events)
    }

    @Test fun timersThatEndTogetherFireInTheOrderTheyStarted() {
        timers.start(Timer.GUIDANCE_LIMIT, 30_000)
        timers.start(Timer.MUTE_LIMIT, 30_000)
        pass(30_000)
        assertEquals(fired(Timer.GUIDANCE_LIMIT, Timer.MUTE_LIMIT), events)
    }
}
