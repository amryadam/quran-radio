// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** Puts [SteadyVolume] into Media3's sound path. The switch works while the radio plays. */
@OptIn(UnstableApi::class)
class SteadyVolumeProcessor(private val enabled: () -> Boolean) : BaseAudioProcessor() {
    private var volume: SteadyVolume? = null
    private var frame = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: StreamMetadata) = start()

    override fun onReset() {
        volume = null
    }

    private fun start() {
        val format = inputAudioFormat
        if (format == AudioFormat.NOT_SET) return
        volume = SteadyVolume(format.sampleRate, format.channelCount)
        frame = FloatArray(format.channelCount)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val output = replaceOutputBuffer(inputBuffer.remaining())
        val steady = volume
        if (steady == null || !enabled()) {
            output.put(inputBuffer)
        } else {
            while (inputBuffer.remaining() >= frame.size * 2) {
                for (i in frame.indices) frame[i] = inputBuffer.short / 32768f
                steady.process(frame)
                for (sample in frame) {
                    output.putShort((sample * 32768f).roundToInt().coerceIn(-32768, 32767).toShort())
                }
            }
        }
        output.flip()
    }
}
