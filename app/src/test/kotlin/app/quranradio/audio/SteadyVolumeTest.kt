// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SteadyVolumeTest {
    private val rate = 44_100

    /** Runs a stereo tone for some seconds and returns every output frame. */
    private fun tone(volume: SteadyVolume, rmsDb: Double, seconds: Int, left: Double = 1.0): List<FloatArray> {
        val peak = fromDb(rmsDb) * sqrt(2.0)
        return List(rate * seconds) { i ->
            val value = peak * sin(2 * PI * 440 * i / rate)
            floatArrayOf((value * left).toFloat(), value.toFloat()).also(volume::process)
        }
    }

    private fun rmsDb(frames: List<FloatArray>) =
        toDb(sqrt(frames.takeLast(rate).sumOf { it[1].toDouble() * it[1] } / rate))

    @Test fun quietIsRaisedAndLoudIsLowered() {
        val quiet = rmsDb(tone(SteadyVolume(rate, 2), -38.0, 12))
        val loud = rmsDb(tone(SteadyVolume(rate, 2), -5.0, 12))
        assertTrue("quiet came out at $quiet dB", quiet > -38.0 + 15)
        assertTrue("loud came out at $loud dB", loud < -5.0 - 2)
        assertTrue("33 dB apart became ${loud - quiet} dB", loud - quiet < 8)
    }

    @Test fun silenceStaysSilentAndDoesNotRaiseTheGain() {
        val volume = SteadyVolume(rate, 2)
        assertTrue(List(rate) { FloatArray(2).also(volume::process) }.all { it[0] == 0f && it[1] == 0f })
        // Below -48 dB the slow gain stays where it was, so only the two make-up gains remain.
        assertEquals(-60 + 12.1, rmsDb(tone(volume, -60.0, 10)), 0.2)
    }

    @Test fun nothingExceedsFullScale() {
        val volume = SteadyVolume(rate, 2)
        tone(volume, -40.0, 8)
        assertTrue(tone(volume, -3.1, 2).all { frame -> frame.all { abs(it) <= 1f } })
    }

    @Test fun allChannelsGetTheSameGain() {
        val frames = tone(SteadyVolume(rate, 2), -30.0, 3, left = 0.5)
        assertTrue(frames.all { abs(it[0] - it[1] * 0.5f) < 1e-6 })
    }

    @Test fun makeUpGainIsSixTenthsOfTheReductionAtFullScale() {
        val compressor = Dynamics(rate, -22.0, 10.0, 6.0, 0.005, 0.200, 11.0)
        val limiter = Dynamics(rate, -2.0, 0.0, 20.0, 0.002, 0.050, 1.1)
        assertEquals(11.0, compressor.reductionAt(0.0) * 0.6, 0.05)
        assertEquals(1.1, limiter.reductionAt(0.0) * 0.6, 0.05)
        assertEquals(0.0, compressor.reductionAt(-27.0), 1e-9)
    }
}
