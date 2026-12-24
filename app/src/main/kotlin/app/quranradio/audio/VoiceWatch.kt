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

/**
 * Android lists every started player with its usage, but not its app. No permission is needed.
 *
 * | Player | Reported as |
 * | --- | --- |
 * | Call, assistant, navigation voice | Themselves |
 * | The radio's own attributes | Nothing, because the radio cannot tell itself from another app that has them |
 * | Any other music or speech | `media` |
 * | All the rest, also a usage that Android hides | `other` |
 */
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
        val usages = configs.map { it.audioAttributes }.filterNot(::isLikeOurs).map { it.usage }
        return VoiceSnapshot(
            callOrAssistant = AudioAttributes.USAGE_VOICE_COMMUNICATION in usages ||
                AudioAttributes.USAGE_ASSISTANT in usages,
            guidance = AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE in usages,
            media = AudioAttributes.USAGE_MEDIA in usages,
            other = usages.any { it !in KNOWN },
        )
    }

    private fun isLikeOurs(player: AudioAttributes) =
        player.usage == AudioAttributes.USAGE_MEDIA && player.contentType == AudioAttributes.CONTENT_TYPE_SPEECH

    private companion object {
        val KNOWN = setOf(
            AudioAttributes.USAGE_VOICE_COMMUNICATION, AudioAttributes.USAGE_ASSISTANT,
            AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE, AudioAttributes.USAGE_MEDIA,
        )
    }
}
