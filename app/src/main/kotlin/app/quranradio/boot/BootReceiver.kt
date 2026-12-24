// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import app.quranradio.graph
import app.quranradio.holdWhile

/** Runs before the user is unlocked, so it touches no normal storage until then. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val trigger = when (intent.action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> BootTrigger.LOCKED_BOOT_COMPLETED
            Intent.ACTION_BOOT_COMPLETED -> BootTrigger.BOOT_COMPLETED
            else -> return
        }
        val app = context.applicationContext
        if (app.getSystemService(UserManager::class.java).isUserUnlocked) {
            holdWhile(app.graph) { bootStart.onTrigger(trigger) }
        } else {
            waitForUnlock(app, trigger, goAsync())
        }
    }

    /** Holding the broadcast for a moment keeps the process alive until the unlock, which follows at once. */
    private fun waitForUnlock(app: Context, trigger: BootTrigger, broadcast: PendingResult?) {
        var held = broadcast
        val handler = Handler(Looper.getMainLooper())
        fun letGo() {
            held?.finish()
            held = null
        }
        handler.postDelayed(::letGo, HOLD_MS)
        var done = false
        fun start() {
            if (done) return
            done = true
            app.graph.whenLoaded {
                app.graph.bootStart.onTrigger(trigger)
                letGo()
            }
        }
        val unlocked = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                app.unregisterReceiver(this)
                start()
            }
        }
        app.registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_UNLOCKED)) // only Android can send it
        // The unlock may have come between the first look and the registration.
        if (app.getSystemService(UserManager::class.java).isUserUnlocked) start()
    }

    private companion object {
        const val HOLD_MS = 5_000L
    }
}
