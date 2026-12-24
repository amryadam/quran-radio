// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.boot

import android.app.Application
import app.quranradio.FakeLog
import app.quranradio.MemoryValues
import app.quranradio.mainScope
import app.quranradio.onMain
import app.quranradio.radio.RadioStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class BootStartTest {
    private var boot: Int? = 7
    private var on = true
    private var elapsed = 20_000L
    private var starts = 0
    private var screens = 0
    private var without = 0
    private val values = MemoryValues()
    private val store = RadioStore(values) { boot }
    private val bootStart = BootStart(store, { on }, { elapsed }, FakeLog(), { without++ }, { screens++ }) { starts++ }

    private fun send(trigger: BootTrigger) = onMain { bootStart.onTrigger(trigger) }

    @Test fun theFirstTriggerStartsAndTheOthersDoNot() {
        BootTrigger.entries.forEach(::send)
        assertEquals(1, starts)
    }

    @Test fun everyTriggerIsEnough() {
        BootTrigger.entries.forEachIndexed { i, trigger ->
            boot = 100 + i
            send(trigger)
            assertEquals(i + 1, starts)
        }
    }

    @Test fun switchedOffItStartsNothingAndSaysSo() {
        send(BootTrigger.BOOT_COMPLETED)
        assertEquals(0, without)
        on = false
        boot = 8
        send(BootTrigger.BOOT_COMPLETED)
        assertEquals(1, starts)
        assertEquals(1, without)
        assertEquals("the screen stays away too", 1, screens)
    }

    @Test fun theScreenComesOnceWithTheRadio() {
        BootTrigger.entries.forEach(::send)
        assertEquals(1, screens)
    }

    @Test fun aTapBeforeTheTriggerCountsAsHandled() {
        onMain { store.saveBootHandled() }
        send(BootTrigger.LOCKED_BOOT_COMPLETED)
        assertEquals(0, starts)
    }

    @Test fun aWidgetUpdateCountsOnlyInTheFirstThreeMinutes() {
        elapsed = 180_000
        send(BootTrigger.WIDGET_UPDATE)
        assertEquals(0, starts)
        elapsed = 179_999
        send(BootTrigger.WIDGET_UPDATE)
        assertEquals(1, starts)
    }

    @Test fun withoutABootCountOnlyTheFirstTriggerInThisProcessCounts() {
        boot = null
        BootTrigger.entries.forEach(::send)
        assertEquals(1, starts)
    }

    @Test fun theBootIsMarkedOnTheDiskBeforeTheRadioStarts() {
        values.writable = CompletableDeferred()
        val first = mainScope.launch { bootStart.onTrigger(BootTrigger.LOCKED_BOOT_COMPLETED) }
        assertEquals(0, starts)
        send(BootTrigger.BOOT_COMPLETED) // comes while the disk is busy
        assertEquals(0, starts)
        values.writable.complete(Unit)
        onMain { first.join() }
        assertEquals(1, starts)
    }
}
