// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.usage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioState
import app.quranradio.storage.load
import app.quranradio.storage.save
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class Usage(val sessionSeconds: Long = 0, val sessionBytes: Long = 0, val monthBytes: Long = 0)

interface UsageMeter {
    val usage: StateFlow<Usage>
    fun addBytes(count: Long)
}

/** Counts listening time and data. `month` is the calendar month in the car's time, or null while its clock is not set. */
class StoredUsageMeter(
    private val file: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val elapsedMs: () -> Long,
    private val month: () -> YearMonth?,
) : UsageMeter {
    private val newBytes = AtomicLong() // added by the loading threads, taken in update()
    private var wanted = false
    private var playingSinceMs: Long? = null
    private var sessionMs = 0L
    private var unsavedBytes = 0L       // waits for a month to belong to
    private var savedMonth: String? = null
    private var savedBytes = 0L
    private val state = MutableStateFlow(Usage())
    override val usage: StateFlow<Usage> = state

    /** Call it before anything else. Bytes that were added earlier are kept. */
    suspend fun load() {
        val saved = file.load()
        savedMonth = saved[MONTH]
        savedBytes = saved[BYTES] ?: 0
        state.value = Usage(monthBytes = savedMonthBytes())
    }

    override fun addBytes(count: Long) {
        newBytes.addAndGet(count)
    }

    /** Called on the main thread with every state of the radio. */
    fun onState(radio: RadioState) {
        val startsNow = radio.wanted && !wanted
        val endsNow = !radio.wanted && wanted
        val playing = radio.phase == Phase.PLAYING
        if (startsNow) {
            update()
            sessionMs = 0
            state.value = state.value.copy(sessionSeconds = 0, sessionBytes = 0)
        }
        if (playing != (playingSinceMs != null)) {
            countTime()
            playingSinceMs = if (playing) elapsedMs() else null
        }
        wanted = radio.wanted
        if (endsNow) update()
    }

    /** Called once a minute while playing, and at each stop. Saves the totals. */
    fun update() {
        countTime()
        val added = newBytes.getAndSet(0)
        val old = state.value
        val new = Usage(
            sessionSeconds = sessionMs / 1000,
            sessionBytes = old.sessionBytes + added,
            monthBytes = savedMonthBytes() + unsavedBytes + added,
        )
        unsavedBytes += added
        val month = month()
        if (month != null && unsavedBytes > 0) {
            savedMonth = month.toString()
            savedBytes = new.monthBytes
            scope.launch {
                file.save {
                    it[MONTH] = month.toString()
                    it[BYTES] = new.monthBytes
                }
            }
            unsavedBytes = 0
        }
        state.value = new
    }

    private fun countTime() {
        val since = playingSinceMs ?: return
        val now = elapsedMs()
        sessionMs += now - since
        playingSinceMs = now
    }

    private fun savedMonthBytes(): Long {
        val month = month()
        return if (month == null || savedMonth == month.toString()) savedBytes else 0
    }

    private companion object {
        val MONTH = stringPreferencesKey("month")
        val BYTES = longPreferencesKey("bytes")
    }
}
