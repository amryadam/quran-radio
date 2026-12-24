// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Application
import app.quranradio.MemoryValues
import app.quranradio.mainScope
import app.quranradio.onMain
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class RadioStoreTest {
    private var boot: Int? = 7
    private val values = MemoryValues()

    /** A new store on the same file, as after a restart of the process. */
    private fun store() = RadioStore(values) { boot }.also { onMain { it.load() } }

    @Test fun wantedIsKeptForThisBootOnly() {
        assertFalse(store().wantedInThisBoot())
        store().let { onMain { it.saveStart() } }
        assertTrue(store().wantedInThisBoot())
        boot = 8
        assertFalse(store().wantedInThisBoot())
    }

    @Test fun anEndIsKeptAndTheBootStaysHandled() {
        store().let { onMain { it.saveStart() } }
        store().let { onMain { it.saveEnd() } }
        assertFalse(store().wantedInThisBoot())
        assertTrue(store().bootHandled())
    }

    @Test fun aBootIsHandledOnce() {
        assertFalse(store().bootHandled())
        store().let { onMain { it.saveBootHandled() } }
        assertTrue(store().bootHandled())
        assertFalse(store().wantedInThisBoot())
        boot = 8
        assertFalse(store().bootHandled())
    }

    @Test fun withoutABootCountOnlyThisProcessCounts() {
        boot = null
        val first = store()
        onMain { first.saveStart() }
        assertFalse(first.wantedInThisBoot())
        assertTrue(first.bootHandled())
        assertFalse(store().bootHandled())
    }

    @Test fun aSaveReturnsOnlyWhenItIsOnTheDisk() {
        val store = store()
        values.writable = CompletableDeferred()
        val saving = mainScope.launch { store.saveStart() }
        assertFalse(saving.isCompleted)
        assertTrue("a second trigger must see it already", store.bootHandled())
        values.writable.complete(Unit)
        onMain { saving.join() }
        assertTrue(store().bootHandled())
    }
}
