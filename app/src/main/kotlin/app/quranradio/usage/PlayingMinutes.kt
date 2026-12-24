// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.usage

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

private const val MINUTE_MS = 60_000L

/** Once a minute, and only while the radio plays. */
suspend fun eachMinuteWhile(playing: Flow<Boolean>, act: () -> Unit) =
    playing.distinctUntilChanged().collectLatest { on ->
        while (on) {
            delay(MINUTE_MS)
            act()
        }
    }

/** A line of the event log. A minute without it shows when the app, or the whole car, stood still. */
fun heartbeat(usage: Usage) = "Still playing, ${usage.sessionSeconds / 60} min, ${usage.sessionBytes / 1_000_000} MB"
