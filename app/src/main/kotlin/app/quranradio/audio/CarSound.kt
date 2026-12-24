// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.media.AudioManager
import android.view.KeyEvent

/** Facts about the car's sound that send no event on Android 9, and the ordinary pause key. */
interface CarSound {
    val musicActive: Boolean
    val mode: Int // of AudioManager
    val inCall: Boolean get() = mode != AudioManager.MODE_NORMAL
    fun sendPauseKey()
}

class AndroidCarSound(private val audio: AudioManager) : CarSound {
    override val musicActive: Boolean get() = audio.isMusicActive
    override val mode: Int get() = audio.mode

    override fun sendPauseKey() {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
    }
}
