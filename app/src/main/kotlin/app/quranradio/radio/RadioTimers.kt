// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.os.Handler

interface RadioTimers {
    fun start(timer: Timer, delayMs: Long) // replaces a running one
    fun cancel(timer: Timer)
}

/** Runs on the main thread, so a cancelled or replaced timer can never fire. */
class HandlerTimers(
    private val handler: Handler,
    private val emit: (RadioEvent) -> Unit,
) : RadioTimers {
    private val fire = Timer.entries.associateWith { Runnable { emit(RadioEvent.TimerFired(it)) } }

    override fun start(timer: Timer, delayMs: Long) {
        cancel(timer)
        handler.postDelayed(fire.getValue(timer), delayMs)
    }

    override fun cancel(timer: Timer) = handler.removeCallbacks(fire.getValue(timer))
}
