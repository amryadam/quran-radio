// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SteadyVolumeProcessorTest {
    private var enabled = false
    private val processor = SteadyVolumeProcessor { enabled }
    private val input = ShortArray(8_820) { if (it / 100 % 2 == 0) 3_000 else -3_000 }

    private fun run(): ShortArray {
        val buffer = ByteBuffer.allocateDirect(input.size * 2).order(ByteOrder.nativeOrder())
        buffer.asShortBuffer().put(input)
        processor.queueInput(buffer)
        assertFalse(buffer.hasRemaining())
        val output = processor.output
        return ShortArray(output.remaining() / 2).also { output.asShortBuffer().get(it) }
    }

    private fun configure(encoding: Int) {
        processor.configure(AudioFormat(44_100, 2, encoding))
        processor.flush(StreamMetadata.DEFAULT)
    }

    @Test fun offPassesTheSoundThroughUnchanged() {
        configure(C.ENCODING_PCM_16BIT)
        assertArrayEquals(input, run())
    }

    @Test fun theSwitchWorksWhilePlaying() {
        configure(C.ENCODING_PCM_16BIT)
        run()
        enabled = true
        assertFalse(input.contentEquals(run()))
        assertTrue(processor.isActive)
        enabled = false
        assertArrayEquals(input, run())
    }

    @Test fun otherEncodingsAreRefused() {
        assertThrows(UnhandledAudioFormatException::class.java) { configure(C.ENCODING_PCM_FLOAT) }
    }
}
