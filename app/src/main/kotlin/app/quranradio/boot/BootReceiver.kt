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

/** Runs before the user is unlocked, so it touches no normal storage until then. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val trigger = when (intent.action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> BootTrigger.LOCKED_BOOT_COMPLETED
            Intent.ACTION_BOOT_COMPLETED -> BootTrigger.BOOT_COMPLETED
            else -> return
        }
        val app = context.applicationContext
        val letGo = hold()
        onceUnlocked(app) {
            app.graph.whenLoaded {
                try {
                    app.graph.bootStart.onTrigger(trigger)
                } finally {
                    letGo()
                }
            }
        }
    }

    /**
     * Holding the broadcast keeps the process alive until the unlock, which follows at once, and until the start.
     * Other apps wait for their turn meanwhile, so it ends after 5 s. The work goes on without it.
     */
    private fun hold(): () -> Unit {
        var held: PendingResult? = goAsync() // null when a test calls the receiver itself
        val letGo = {
            held?.finish()
            held = null
        }
        Handler(Looper.getMainLooper()).postDelayed(letGo, HOLD_MS)
        return letGo
    }

    private fun onceUnlocked(app: Context, work: () -> Unit) {
        val users = app.getSystemService(UserManager::class.java)
        if (users.isUserUnlocked) return work()
        var done = false
        fun start() {
            if (done) return
            done = true
            work()
        }
        val unlocked = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                app.unregisterReceiver(this)
                start()
            }
        }
        app.registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_UNLOCKED)) // only Android can send it
        // The unlock may have come between the first look and the registration.
        if (users.isUserUnlocked) start()
    }

    private companion object {
        const val HOLD_MS = 5_000L
    }
}
