// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

interface StreamPlayer {
    fun connect(source: StreamSource) // replaces any connection, starts unmuted
    fun setMuted(muted: Boolean)
    fun disconnect()
}
