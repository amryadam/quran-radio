// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.boot

import app.quranradio.log.EventLog
import app.quranradio.radio.RadioStore

enum class BootTrigger { LOCKED_BOOT_COMPLETED, BOOT_COMPLETED, WIDGET_UPDATE }

/** Turns the first boot trigger into one automatic start. Used only after the user is unlocked. */
class BootStart(
    private val store: RadioStore,
    private val startWithCar: () -> Boolean,
    private val elapsedMs: () -> Long,
    private val log: EventLog,
    private val withoutRadio: () -> Unit,     // the driver does not want the radio to start with the car
    private val showScreen: () -> Unit,
    private val startRadio: () -> Unit,
) {
    /** The mark is on the disk before the radio starts. Otherwise a crash could start it again and again. */
    suspend fun onTrigger(trigger: BootTrigger) {
        // The same update also arrives when a widget is placed or the app is replaced.
        if (trigger == BootTrigger.WIDGET_UPDATE && elapsedMs() >= WIDGET_WINDOW_MS) return
        log.add("Boot trigger $trigger")
        if (!startWithCar()) return withoutRadio()
        if (store.bootHandled()) return
        store.saveBootHandled()
        showScreen()
        startRadio()
    }

    private companion object {
        const val WIDGET_WINDOW_MS = 180_000L
    }
}
