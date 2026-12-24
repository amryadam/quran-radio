// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.VoiceSnapshot

interface VoiceWatch {
    fun start()
    fun stop()
    fun snapshot(): VoiceSnapshot
}

/** Android lists every started player with its usage, but not its app. No permission is needed. */
class AndroidVoiceWatch(
    private val audio: AudioManager,
    private val handler: Handler,
    private val emit: (RadioEvent) -> Unit,
) : VoiceWatch {
    private var last = VoiceSnapshot()

    private val callback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            val new = read(configs)
            if (new == last) return
            last = new
            emit(RadioEvent.VoiceChanged(new))
        }
    }

    override fun start() {
        last = read(audio.activePlaybackConfigurations)
        audio.registerAudioPlaybackCallback(callback, handler)
    }

    override fun stop() = audio.unregisterAudioPlaybackCallback(callback)

    override fun snapshot(): VoiceSnapshot = last

    private fun read(configs: List<AudioPlaybackConfiguration>): VoiceSnapshot {
        val usages = configs.map { it.audioAttributes.usage }
        return VoiceSnapshot(
            callOrAssistant = AudioAttributes.USAGE_VOICE_COMMUNICATION in usages ||
                AudioAttributes.USAGE_ASSISTANT in usages,
            guidance = AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE in usages,
        )
    }
}
