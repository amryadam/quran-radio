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
import java.nio.ShortBuffer

/** Puts [SteadyVolume] into Media3's sound path. The switch works while the radio plays. */
@OptIn(UnstableApi::class)
class SteadyVolumeProcessor(private val enabled: () -> Boolean) : BaseAudioProcessor() {
    private var volume: SteadyVolume? = null

    // Reused for every buffer, because this runs all the time while the radio plays.
    private var pcm = ShortArray(0)
    private var samples = FloatArray(0)
    private var outputBytes: ByteBuffer? = null
    private var outputShorts = ShortBuffer.allocate(0)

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
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val output = replaceOutputBuffer(inputBuffer.remaining())
        val steady = volume
        if (steady == null || !enabled()) {
            output.put(inputBuffer)
            output.flip()
        } else {
            process(steady, inputBuffer, output)
        }
    }

    /** Moves the samples in bulk, because one by one through the buffers costs several times as much. */
    private fun process(steady: SteadyVolume, input: ByteBuffer, output: ByteBuffer) {
        val bytes = input.remaining() / inputAudioFormat.bytesPerFrame * inputAudioFormat.bytesPerFrame
        val count = bytes / Short.SIZE_BYTES
        if (pcm.size < count) {
            pcm = ShortArray(count)
            samples = FloatArray(count)
        }
        input.asShortBuffer().get(pcm, 0, count)
        input.position(input.position() + bytes)
        for (i in 0 until count) samples[i] = pcm[i] / 32768f
        steady.process(samples, count)
        for (i in 0 until count) pcm[i] = toPcm(samples[i])
        shortsOf(output).put(pcm, 0, count)
        output.limit(bytes)
    }

    /** Media3 hands out the same output buffer until a larger one is needed, so one view of it lasts. */
    private fun shortsOf(output: ByteBuffer): ShortBuffer {
        if (output !== outputBytes) {
            outputBytes = output
            outputShorts = output.asShortBuffer()
        }
        outputShorts.clear()
        return outputShorts
    }

    /** Rounds by cutting off a number above 0, which is lighter than `roundToInt`: 1 -> 32767, -1 -> -32768. */
    private fun toPcm(sample: Float) = ((sample * 32768f + 32768.5f).toInt() - 32768).coerceAtMost(32767).toShort()
}
