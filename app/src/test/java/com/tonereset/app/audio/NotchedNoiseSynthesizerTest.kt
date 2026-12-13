package com.tonereset.app.audio

import com.tonereset.app.model.TherapySettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.random.Random

class NotchedNoiseSynthesizerTest {

    @Test
    fun render_attenuatesTarget6000HzAnd7400HzNotchesIndependently() {
        val sampleRate = 48000
        val synth = NotchedNoiseSynthesizer(sampleRate = sampleRate, random = Random(99))
        synth.updateSettings(
            TherapySettings(
                leftTinnitusFreqHz = 6000f,
                rightTinnitusFreqHz = 7400f,
                notchWidthOctaves = 0.5f,
                masterVolume = 0.8f
            )
        )

        val totalFrames = sampleRate * 2
        val interleaved = FloatArray(totalFrames * 2)
        synth.render(interleaved, totalFrames)

        val analysisStart = sampleRate
        val n = sampleRate
        val left = DoubleArray(n)
        val right = DoubleArray(n)
        var sumSqL = 0.0
        var sumSqR = 0.0
        for (i in 0 until n) {
            val l = interleaved[(analysisStart + i) * 2]
            val r = interleaved[(analysisStart + i) * 2 + 1]
            assertFalse(l.isNaN() || l.isInfinite() || r.isNaN() || r.isInfinite())
            assertTrue(abs(l) <= 0.95f && abs(r) <= 0.95f)
            left[i] = l.toDouble()
            right[i] = r.toDouble()
            sumSqL += l * l
            sumSqR += r * r
        }
        assertTrue(sqrt(sumSqL / n) > 0.005)
        assertTrue(sqrt(sumSqR / n) > 0.005)

        val left1500 = goertzelPower(left, 1500.0, sampleRate)
        val left6000 = goertzelPower(left, 6000.0, sampleRate)
        val left11000 = goertzelPower(left, 11000.0, sampleRate)

        val right1500 = goertzelPower(right, 1500.0, sampleRate)
        val right7400 = goertzelPower(right, 7400.0, sampleRate)
        val right11000 = goertzelPower(right, 11000.0, sampleRate)

        assertTrue(10.0 * log10((left1500 + 1e-18) / (left6000 + 1e-18)) > 20.0)
        assertTrue(10.0 * log10((left11000 + 1e-18) / (left6000 + 1e-18)) > 15.0)
        assertTrue(10.0 * log10((right1500 + 1e-18) / (right7400 + 1e-18)) > 20.0)
        assertTrue(10.0 * log10((right11000 + 1e-18) / (right7400 + 1e-18)) > 15.0)
    }

    private fun goertzelPower(samples: DoubleArray, targetHz: Double, sampleRate: Int): Double {
        val k = (0.5 + (samples.size * targetHz) / sampleRate).toInt()
        val omega = (2.0 * PI * k) / samples.size
        val coeff = 2.0 * cos(omega)
        var q0 = 0.0
        var q1 = 0.0
        var q2 = 0.0
        for (x in samples) {
            q0 = coeff * q1 - q2 + x
            q2 = q1
            q1 = q0
        }
        return q1 * q1 + q2 * q2 - q1 * q2 * coeff
    }
}
