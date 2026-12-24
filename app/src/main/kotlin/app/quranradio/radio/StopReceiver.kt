// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.quranradio.graph
import app.quranradio.holdWhile

/** Stop from a widget or the notification. It never starts the radio. */
class StopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = holdWhile(context.graph) {
        controller.stop()
        redrawWidgets().join()
    }
}
