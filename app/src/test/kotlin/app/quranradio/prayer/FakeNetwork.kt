// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import app.quranradio.radio.NetworkWatch
import app.quranradio.radio.RadioEvent

/** Tells its state at the start, and each change only while it is watched, as Android does. */
class FakeNetwork(private var online: Boolean, private val emit: (RadioEvent) -> Unit) : NetworkWatch {
    var watched = false

    override fun start() {
        watched = true
        tell()
    }

    override fun stop() {
        watched = false
    }

    fun change(online: Boolean) {
        this.online = online
        if (watched) tell()
    }

    private fun tell() = emit(if (online) RadioEvent.NetworkAvailable else RadioEvent.NetworkLost)
}
