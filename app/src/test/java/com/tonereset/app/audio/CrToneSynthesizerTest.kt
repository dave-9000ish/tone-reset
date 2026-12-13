package com.tonereset.app.audio

import com.tonereset.app.model.SpacingModel
import com.tonereset.app.model.TherapySettings
import com.tonereset.app.model.ToneGainDb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.random.Random

class CrToneSynthesizerTest {

    @Test
    fun render_producesBoundedClickFreeAudioAndExactZeroDuringOffCycles() {
        val synth = CrToneSynthesizer(sampleRate = 48000, random = Random(123))
        synth.updateSettings(
            TherapySettings(
                leftTinnitusFreqHz = 6000f,
                rightTinnitusFreqHz = 6000f,
                masterVolume = 1.0f,
                cycleRateHz = 1.5f,
                onCycles = 3,
                offCycles = 2,
                toneGains = List(4) { ToneGainDb(leftDb = 12f, rightDb = 12f) }
            )
        )

        val slotFrames = 8000
        val buf = FloatArray(slotFrames * 2)

        synth.render(buf, slotFrames)
        assertEquals(0f, buf[0], 1e-6f)
        assertEquals(0f, buf[1], 1e-6f)

        var maxPeak = 0f
        var sawOffZero = false

        repeat(19) {
            synth.render(buf, slotFrames)
            var slotPeak = 0f
            for (v in buf) {
                assertFalse(v.isNaN() || v.isInfinite())
                val a = abs(v)
                if (a > slotPeak) slotPeak = a
                if (a > maxPeak) maxPeak = a
            }
            if (!synth.isOnPhase) {
                assertEquals(0f, slotPeak, 0f)
                sawOffZero = true
            } else {
                assertTrue(slotPeak > 0.01f)
            }
        }

        assertTrue("Expected peak <= 0.95f, got $maxPeak", maxPeak <= 0.95f)
        assertTrue("Expected to observe silent OFF cycles", sawOffZero)
    }

    @Test
    fun render_asymmetricLeftRightFrequencies_producesDistinctChannelFrequencies() {
        val sampleRate = 48000
        val synth = CrToneSynthesizer(sampleRate = sampleRate, random = Random(7))
        synth.updateSettings(
            TherapySettings(
                leftTinnitusFreqHz = 6000f,
                rightTinnitusFreqHz = 7400f,
                spacingModel = SpacingModel.CLASSIC_TASS_2012,
                masterVolume = 0.8f
            )
        )

        val slotFrames = 8000
        val buf = FloatArray(slotFrames * 2)
        synth.render(buf, slotFrames)

        val toneIdx = synth.currentToneIndex
        assertTrue(toneIdx in 0..3)
        val expectedLeftHz = ToneFrequencyCalculator.calculateCrFrequencies(6000f, SpacingModel.CLASSIC_TASS_2012)[toneIdx]
        val expectedRightHz = ToneFrequencyCalculator.calculateCrFrequencies(7400f, SpacingModel.CLASSIC_TASS_2012)[toneIdx]

        val leftSamples = DoubleArray(slotFrames) { buf[it * 2].toDouble() }
        val rightSamples = DoubleArray(slotFrames) { buf[it * 2 + 1].toDouble() }

        val leftAtExpectedLeft = goertzelPower(leftSamples, expectedLeftHz.toDouble(), sampleRate)
        val leftAtExpectedRight = goertzelPower(leftSamples, expectedRightHz.toDouble(), sampleRate)
        val rightAtExpectedRight = goertzelPower(rightSamples, expectedRightHz.toDouble(), sampleRate)
        val rightAtExpectedLeft = goertzelPower(rightSamples, expectedLeftHz.toDouble(), sampleRate)

        assertTrue(leftAtExpectedLeft > leftAtExpectedRight * 100.0)
        assertTrue(rightAtExpectedRight > rightAtExpectedLeft * 100.0)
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
