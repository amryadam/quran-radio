// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.content.BroadcastReceiver

/**
 * Does this work after the saved values are loaded, and holds the broadcast until it is done.
 * Otherwise Android may end the process as soon as onReceive returns.
 */
fun BroadcastReceiver.holdWhile(graph: AppGraph, work: suspend AppGraph.() -> Unit) {
    val held: BroadcastReceiver.PendingResult? = goAsync() // null when a test calls the receiver itself
    graph.whenLoaded {
        try {
            graph.work()
        } finally {
            held?.finish()
        }
    }
}
