// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import app.quranradio.log.EventLog
import app.quranradio.radio.NetworkWatch
import app.quranradio.radio.RadioEvent
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/**
 * Asks where the internet connection is, from `start` until an answer or `stop`.
 * It asks once for each time that internet is there or comes back, and never repeats a failed try by itself.
 *
 * ```text
 * start -> internet? --yes--> ask --good--> found, the end
 *             ^                |
 *             +---- failed ----+   waits for other internet
 * ```
 */
class PlaceSearch(
    private val source: PlaceSource,
    network: (emit: (RadioEvent) -> Unit) -> NetworkWatch,
    private val scope: CoroutineScope,
    private val now: () -> Instant,
    private val zone: () -> ZoneId,
    private val log: EventLog,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val network = network { if (it == RadioEvent.NetworkAvailable) ask() }
    private var listener: Listener? = null
    private var request: Job? = null

    /** True while an answer is on its way. */
    var asking = false
        private set

    interface Listener {
        fun onFound(place: Place)
        fun onAskingChanged()
    }

    /** Does nothing while it already runs. */
    fun start(listener: Listener) {
        if (this.listener != null) return
        this.listener = listener
        network.start()
    }

    /** After this the listener hears nothing more, also not of an answer that is on its way. */
    fun stop() {
        if (listener == null) return
        listener = null
        network.stop()
        request?.cancel()
        asking = false
    }

    private fun ask() {
        val listener = listener ?: return
        request?.cancel() // it was sent over a network that is gone
        asking = true
        request = scope.launch {
            val place = load()
            asking = false
            if (place != null) {
                stop()
                listener.onFound(place)
            } else {
                listener.onAskingChanged()
            }
        }
        listener.onAskingChanged()
    }

    /** The log says how it went, and never where. */
    private suspend fun load(): Place? {
        val (place, result) = runInterruptible(io) {
            try {
                val place = placeFrom(source.load(), now(), zone())
                place to if (place == null) "No place from the internet: refused" else "Place from the internet: found"
            } catch (e: IOException) {
                null to "No place from the internet: ${e.javaClass.simpleName}"
            }
        }
        log.add(result)
        return place
    }
}
