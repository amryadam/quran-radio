// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import app.quranradio.radio.StreamPlayer
import app.quranradio.radio.StreamSource
import app.quranradio.update.UpdateSource
import java.io.IOException

class SilentPlayer : StreamPlayer {
    val calls = mutableListOf<String>()
    override fun connect(source: StreamSource) { calls += "connect" }
    override fun setMuted(muted: Boolean) { calls += "mute $muted" }
    override fun hold() { calls += "hold" }
    override fun disconnect() { calls += "disconnect" }
}

/** The real app without the four parts that reach the internet. robolectric.properties gives it to every test. */
open class TestApp : QuranRadioApp() {
    val player = SilentPlayer()

    /** What the service for the approximate place says. */
    @Volatile var place: () -> String = { throw IOException("no internet") }

    protected fun graph(updateRepository: String, updates: UpdateSource? = null) = AppGraph(
        this, player, { throw IOException("no internet") }, { throw IOException("no internet") }, { place() },
        updates, updateRepository,
    )

    override fun newGraph() = graph(updateRepository = "")
}
