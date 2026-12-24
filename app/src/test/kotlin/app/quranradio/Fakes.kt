// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.content.Context
import android.os.Looper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.core.app.ApplicationProvider
import app.quranradio.log.EventLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.robolectric.Shadows.shadowOf

fun testContext(): Context = ApplicationProvider.getApplicationContext()

val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** Runs this on the main thread, as the app does, and lets the other threads answer meanwhile. */
fun <T> onMain(work: suspend () -> T): T {
    check(!waiting) { "onMain inside onMain would wait for ever" }
    waiting = true
    try {
        return waitFor(work)
    } finally {
        waiting = false
    }
}

private var waiting = false

@OptIn(ExperimentalCoroutinesApi::class)
private fun <T> waitFor(work: suspend () -> T): T {
    val result = mainScope.async { work() }
    val until = System.nanoTime() + 10_000_000_000
    while (!result.isCompleted) {
        check(System.nanoTime() < until) { "it never ended" }
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(1)
    }
    return result.getCompleted()
}

/** Waits for work that ends by itself some time later. */
fun eventually(isTrue: () -> Boolean) {
    val until = System.nanoTime() + 10_000_000_000
    while (!isTrue()) {
        check(System.nanoTime() < until) { "it never happened" }
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(1)
    }
}

/** Saved values without a disk. A test can hold back the first read or the writes, like a slow disk. */
class MemoryValues : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    private val order = Mutex()
    var readable = CompletableDeferred(Unit)
    var writable = CompletableDeferred(Unit)
    val onDisk: Preferences get() = state.value
    override val data = state.onStart { readable.await() }
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = order.withLock {
        val new = transform(state.value)
        writable.await()
        new.also { state.value = it }
    }
}

class FakeLog : EventLog {
    val lines = mutableListOf<String>()
    override fun add(text: String) { lines += text }
    override suspend fun read() = lines.joinToString("\n")
    override fun clear() = lines.clear()
}
