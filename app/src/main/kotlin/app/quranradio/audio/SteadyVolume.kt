// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** Evens out loud and quiet programmes. All channels get the same gain. Samples run from -1 to 1. */
class SteadyVolume(sampleRate: Int, private val channels: Int) {
    private val blockFrames = sampleRate / 10
    private val slide = 1 - exp(-1.0 / (0.08 * sampleRate))
    private val compressor = Dynamics(sampleRate, -22.0, 10.0, 6.0, 0.005, 0.200, 11.0)
    private val limiter = Dynamics(sampleRate, -2.0, 0.0, 20.0, 0.002, 0.050, 1.1)

    private val makeUpDb = compressor.makeUpDb + limiter.makeUpDb

    private var blockPower = 0.0
    private var blockCount = 0
    private var slowGainDb = 0.0
    private var slowTarget = 1.0
    private var slowGain = 1.0

    /** Changes whole frames in place. The samples of a frame stand side by side, one for each channel. */
    fun process(samples: FloatArray, count: Int = samples.size) {
        for (start in 0 until count step channels) {
            var peak = 0f
            for (i in start until start + channels) {
                val sample = samples[i]
                blockPower += sample.toDouble() * sample
                peak = max(peak, abs(sample))
            }
            if (++blockCount == blockFrames) endBlock()
            slowGain += (slowTarget - slowGain) * slide
            val gain = gainFor(peak).toFloat()
            for (i in start until start + channels) samples[i] = (samples[i] * gain).coerceIn(-1f, 1f)
        }
    }

    /** All stages add up in decibels, so a frame needs one logarithm and one power, both from [Decibels]. */
    private fun gainFor(peak: Float): Double {
        val levelDb = Decibels.of((peak * slowGain).toFloat())
        val compressedDb = compressor.reduce(levelDb)
        val limitedDb = limiter.reduce(levelDb + compressor.makeUpDb - compressedDb)
        return slowGain * Decibels.gain(makeUpDb - compressedDb - limitedDb)
    }

    private fun endBlock() {
        val levelDb = toDb((blockPower / (blockCount * channels)).pow(0.5))
        blockPower = 0.0
        blockCount = 0
        if (levelDb < SILENCE_DB) return
        val wanted = (TARGET_DB - levelDb).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        val change = wanted - slowGainDb
        if (abs(change) < DEAD_BAND_DB) return
        slowGainDb += change * if (change < 0) 0.30 else 0.08
        slowTarget = fromDb(slowGainDb)
    }

    private companion object {
        const val TARGET_DB = -22.0
        const val MIN_GAIN_DB = -14.0
        const val MAX_GAIN_DB = 18.0
        const val SILENCE_DB = -48.0
        const val DEAD_BAND_DB = 0.8
    }
}

/** A compressor with a soft knee and a fixed make-up gain. With a high ratio it is a limiter. */
internal class Dynamics(
    sampleRate: Int,
    private val thresholdDb: Double,
    private val kneeDb: Double,
    ratio: Double,
    attackSeconds: Double,
    releaseSeconds: Double,
    val makeUpDb: Double,
) {
    private val slope = 1 - 1 / ratio
    private val attack = 1 - exp(-1.0 / (attackSeconds * sampleRate))
    private val release = 1 - exp(-1.0 / (releaseSeconds * sampleRate))
    private var reductionDb = 0.0

    /** Moves the reduction by one frame towards the one for this level, and returns it. */
    fun reduce(levelDb: Double): Double {
        val wanted = reductionAt(levelDb)
        reductionDb += (wanted - reductionDb) * if (wanted > reductionDb) attack else release
        return reductionDb
    }

    fun reductionAt(levelDb: Double): Double {
        val over = levelDb - thresholdDb
        return when {
            over <= -kneeDb / 2 -> 0.0
            over < kneeDb / 2 -> slope * (over + kneeDb / 2) * (over + kneeDb / 2) / (2 * kneeDb)
            else -> slope * over
        }
    }
}

/**
 * Decibels of every frame, read from two small tables with a straight line between their entries.
 * They are within 0.0001 dB of the real functions, at a small part of their cost.
 *
 * ```text
 * float = 2^exponent * mantissa      dB = exponent * 6.02 + table[mantissa]
 * ```
 */
internal object Decibels {
    private const val STEPS = 256
    private const val REST_BITS = 15 // a float has 23 bits of mantissa, and the first 8 choose the step
    private const val EXPONENT_ZERO = 127
    private const val REST_SHARE = 1.0 / (1 shl REST_BITS)
    private val octaveDb = toDb(2.0)
    private val stepsPerDb = STEPS / octaveDb
    private val levels = DoubleArray(STEPS + 1) { toDb(1.0 + it.toDouble() / STEPS) - EXPONENT_ZERO * octaveDb }
    private val gains = DoubleArray(STEPS + 1) { 2.0.pow(it.toDouble() / STEPS) }

    /** The level of a value that is not negative. For 0 it is far below every threshold. */
    fun of(value: Float): Double {
        val bits = value.toRawBits()
        val step = (bits ushr REST_BITS) and (STEPS - 1)
        val rest = (bits and ((1 shl REST_BITS) - 1)) * REST_SHARE
        val low = levels[step]
        return (bits ushr (REST_BITS + 8)) * octaveDb + low + (levels[step + 1] - low) * rest
    }

    /** The factor for a gain between -700 and +700 dB. */
    fun gain(db: Double): Double {
        val position = db * stepsPerDb + EXPONENT_ZERO * STEPS // above 0, so cutting it off rounds it down
        val index = position.toInt()
        val step = index and (STEPS - 1)
        val low = gains[step]
        return (low + (gains[step + 1] - low) * (position - index)) * Float.fromBits((index / STEPS) shl 23)
    }
}

internal fun toDb(value: Double): Double = 20 * log10(max(value, 1e-9))

internal fun fromDb(db: Double): Double = 10.0.pow(db / 20)
