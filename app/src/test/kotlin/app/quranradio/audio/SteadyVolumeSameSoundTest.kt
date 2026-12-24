// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Holds the light arithmetic of [SteadyVolume] against the plain formula, sample by sample. */
class SteadyVolumeSameSoundTest {
    private val rates = listOf(44_100, 48_000)

    @Test fun tonesSoundTheSame() = sameSound { rate ->
        listOf(60.0, 440.0, 1_000.0, 3_700.0, 11_000.0).flatMap { pitch ->
            listOf(-55.0, -30.0, -12.0, -1.0).map { tone(rate, 1.5, pitch, it) }
        }.join()
    }

    @Test fun stepsInLevelSoundTheSame() = sameSound { rate ->
        listOf(-40.0, -6.0, -28.0, 0.0, -45.0, -15.0, -50.0, -3.0).map { tone(rate, 2.0, 700.0, it) }.join()
    }

    @Test fun burstsLikeSpeechSoundTheSame() = sameSound { rate ->
        val random = Random(7)
        DoubleArray(rate * 20) { i ->
            val t = i / rate.toDouble()
            val loudness = max(0.0, sin(2 * PI * 3 * t)) * (0.05 + 0.4 * (t.toInt() / 5 % 3))
            loudness * (0.6 * sin(2 * PI * 170 * t) + 0.3 * sin(2 * PI * 2_100 * t) + 0.2 * random.nextGaussian())
        }
    }

    @Test fun fullScalePeaksSoundTheSame() = sameSound { rate ->
        // Quiet sound first, so that the peaks meet the highest gain.
        val quiet = tone(rate, 10.0, 300.0, -42.0)
        val peaks = DoubleArray(rate * 4) { i ->
            if (i % (rate / 3) < rate / 500) (if (i / 20 % 2 == 0) 1.0 else -1.0) else quiet[i]
        }
        listOf(quiet, peaks).join()
    }

    @Test fun silenceSoundsTheSame() = sameSound { rate ->
        listOf(
            DoubleArray(rate * 2), tone(rate, 3.0, 440.0, -10.0), DoubleArray(rate * 4),
            tone(rate, 1.0, 440.0, -70.0), tone(rate, 2.0, 440.0, -20.0),
        ).join()
    }

    @Test fun theSizeOfTheBuffersChangesNothing() {
        val sound = interleave(tone(48_000, 3.0, 440.0, -9.0), 2)
        val random = Random(3)
        val whole = play(sound, 48_000, 2) { sound.size / 2 }
        assertArrayEquals(whole, play(sound, 48_000, 2) { 1 })
        assertArrayEquals(whole, play(sound, 48_000, 2) { 1 + random.nextInt(3_000) })
    }

    /** At most one step of 16 bits for the rounding, and [SAME_DB] for the gain, at every single sample. */
    private fun sameSound(make: (rate: Int) -> DoubleArray) {
        for (rate in rates) for (channels in 1..2) {
            val sound = interleave(make(rate), channels)
            val actual = play(sound, rate, channels) { 1_024 }
            val expected = PlainSteadyVolume(rate, channels).play(sound)
            for (i in sound.indices) {
                val allowed = 1 + abs(expected[i].toInt()) * (10.0.pow(SAME_DB / 20) - 1)
                assertTrue(
                    "$rate Hz, $channels channels, sample $i: ${actual[i]} instead of ${expected[i]}",
                    abs(actual[i] - expected[i]) <= allowed,
                )
            }
        }
    }

    private fun play(sound: ShortArray, rate: Int, channels: Int, frames: () -> Int): ShortArray {
        val processor = SteadyVolumeProcessor { true }
        processor.configure(AudioFormat(rate, channels, C.ENCODING_PCM_16BIT))
        processor.flush(StreamMetadata.DEFAULT)
        val played = ShortArray(sound.size)
        var at = 0
        while (at < sound.size) {
            val size = min(frames() * channels, sound.size - at)
            val input = ByteBuffer.allocateDirect(size * 2).order(ByteOrder.nativeOrder())
            input.asShortBuffer().put(sound, at, size)
            processor.queueInput(input)
            processor.output.asShortBuffer().get(played, at, size)
            at += size
        }
        return played
    }

    private fun tone(rate: Int, seconds: Double, pitch: Double, peakDb: Double) =
        DoubleArray((rate * seconds).toInt()) { fromDb(peakDb) * sin(2 * PI * pitch * it / rate) }

    private fun List<DoubleArray>.join() = flatMap { it.asList() }.toDoubleArray()

    /** The second channel is quieter, so that the channels differ. */
    private fun interleave(sound: DoubleArray, channels: Int) = ShortArray(sound.size * channels) { i ->
        val share = if (i % channels == 0) 1.0 else 0.6
        (sound[i / channels] * share * 32_767).roundToInt().coerceIn(-32_768, 32_767).toShort()
    }

    private companion object {
        const val SAME_DB = 0.01
    }
}

/** The formula of steady volume in its plainest form: every logarithm and power for every frame. */
private class PlainSteadyVolume(private val rate: Int, private val channels: Int) {
    private var power = 0.0
    private var count = 0
    private var slowGainDb = 0.0
    private var slowGain = 1.0
    private var compressorDb = 0.0
    private var limiterDb = 0.0

    fun play(sound: ShortArray): ShortArray {
        val played = ShortArray(sound.size)
        for (start in sound.indices step channels) {
            val frame = DoubleArray(channels) { sound[start + it] / 32_768.0 }
            val gain = gain(frame)
            for (i in frame.indices) {
                played[start + i] = (frame[i] * gain * 32_768).roundToInt().coerceIn(-32_768, 32_767).toShort()
            }
        }
        return played
    }

    private fun gain(frame: DoubleArray): Double {
        val peak = frame.maxOf { abs(it) }
        power += frame.sumOf { it * it }
        if (++count == rate / 10) moveSlowGain()
        slowGain += (gainOf(slowGainDb) - slowGain) * share(0.08)

        val over = levelOf(peak * slowGain) + 22
        val compress = 5.0 / 6 * when {
            over <= -5 -> 0.0
            over < 5 -> (over + 5).pow(2) / 20
            else -> over
        }
        compressorDb += (compress - compressorDb) * share(if (compress > compressorDb) 0.005 else 0.200)
        val compressed = slowGain * gainOf(11.0 - compressorDb)

        val limit = 0.95 * max(0.0, levelOf(peak * compressed) + 2)
        limiterDb += (limit - limiterDb) * share(if (limit > limiterDb) 0.002 else 0.050)
        return compressed * gainOf(1.1 - limiterDb)
    }

    private fun moveSlowGain() {
        val level = levelOf((power / (count * channels)).pow(0.5))
        power = 0.0
        count = 0
        val change = (-22 - level).coerceIn(-14.0, 18.0) - slowGainDb
        if (level >= -48 && abs(change) >= 0.8) slowGainDb += change * if (change < 0) 0.30 else 0.08
    }

    private fun share(seconds: Double) = 1 - exp(-1 / (seconds * rate))
    private fun levelOf(value: Double) = 20 * log10(max(value, 1e-9))
    private fun gainOf(db: Double) = 10.0.pow(db / 20)
}
