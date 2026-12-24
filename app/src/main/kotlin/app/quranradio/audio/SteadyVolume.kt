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

    private var blockPower = 0.0
    private var blockCount = 0
    private var slowGainDb = 0.0
    private var slowTarget = 1.0
    private var slowGain = 1.0

    /** Changes one frame, one sample for each channel, in place. */
    fun process(frame: FloatArray) {
        var peak = 0.0
        for (i in 0 until channels) {
            val sample = frame[i].toDouble()
            blockPower += sample * sample
            peak = max(peak, abs(sample))
        }
        if (++blockCount == blockFrames) endBlock()
        slowGain += (slowTarget - slowGain) * slide
        val compressed = slowGain * compressor.gainFor(peak * slowGain)
        val gain = compressed * limiter.gainFor(peak * compressed)
        for (i in 0 until channels) frame[i] = (frame[i] * gain).coerceIn(-1.0, 1.0).toFloat()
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
    makeUpDb: Double,
) {
    private val slope = 1 - 1 / ratio
    private val attack = 1 - exp(-1.0 / (attackSeconds * sampleRate))
    private val release = 1 - exp(-1.0 / (releaseSeconds * sampleRate))
    private val makeUp = fromDb(makeUpDb)
    private var reductionDb = 0.0

    /** The gain for a sample with this peak level. */
    fun gainFor(peak: Double): Double {
        val wanted = reductionAt(toDb(peak))
        reductionDb += (wanted - reductionDb) * if (wanted > reductionDb) attack else release
        return makeUp * fromDb(-reductionDb)
    }

    fun reductionAt(levelDb: Double): Double {
        val over = levelDb - thresholdDb
        return when {
            over <= -kneeDb / 2 -> 0.0
            over < kneeDb / 2 -> slope * (over + kneeDb / 2).pow(2) / (2 * kneeDb)
            else -> slope * over
        }
    }
}

internal fun toDb(value: Double): Double = 20 * log10(max(value, 1e-9))

internal fun fromDb(db: Double): Double = 10.0.pow(db / 20)
