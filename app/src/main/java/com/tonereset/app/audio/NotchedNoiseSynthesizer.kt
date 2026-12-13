package com.tonereset.app.audio

import com.tonereset.app.model.TherapySettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.random.Random

/**
 * Pure Kotlin stereo Notched Pink Noise synthesizer at 48 kHz.
 * Uses Paul Kellet's 7-stage pink noise filter per channel followed by
 * two cascaded RBJ biquad band-stop (notch) filters centered independently
 * at leftTinnitusFreqHz and rightTinnitusFreqHz.
 */
class NotchedNoiseSynthesizer(
    val sampleRate: Int = 48000,
    private val random: Random = Random.Default
) {
    private class PinkNoiseChannel(private val rng: Random) {
        private var b0 = 0.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var b3 = 0.0
        private var b4 = 0.0
        private var b5 = 0.0
        private var b6 = 0.0

        fun nextSample(): Double {
            val white = rng.nextDouble() * 2.0 - 1.0
            b0 = 0.99886 * b0 + white * 0.0555179
            b1 = 0.99332 * b1 + white * 0.0750759
            b2 = 0.96900 * b2 + white * 0.1538520
            b3 = 0.86650 * b3 + white * 0.3104856
            b4 = 0.55000 * b4 + white * 0.5329522
            b5 = -0.7616 * b5 - white * 0.0168980
            val pink = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362
            b6 = white * 0.115926
            return pink * 0.11
        }

        fun reset() {
            b0 = 0.0; b1 = 0.0; b2 = 0.0; b3 = 0.0; b4 = 0.0; b5 = 0.0; b6 = 0.0
        }
    }

    private class BiquadNotch {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 1.0
        private var a1 = 0.0
        private var a2 = 0.0

        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun configure(centerFreqHz: Double, bandwidthOctaves: Double, sampleRate: Int) {
            val safeFreq = centerFreqHz.coerceIn(100.0, sampleRate * 0.45)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val sinW0 = sin(w0).coerceAtLeast(1e-6)
            val cosW0 = cos(w0)
            val alpha = sinW0 * sinh(ln(2.0) / 2.0 * bandwidthOctaves * w0 / sinW0)
            val a0 = 1.0 + alpha

            b0 = 1.0 / a0
            b1 = (-2.0 * cosW0) / a0
            b2 = 1.0 / a0
            a1 = (-2.0 * cosW0) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun process(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }

        fun reset() {
            x1 = 0.0; x2 = 0.0; y1 = 0.0; y2 = 0.0
        }
    }

    private val leftPink = PinkNoiseChannel(random)
    private val rightPink = PinkNoiseChannel(random)

    private val leftNotch1 = BiquadNotch()
    private val leftNotch2 = BiquadNotch()
    private val rightNotch1 = BiquadNotch()
    private val rightNotch2 = BiquadNotch()

    @Volatile
    private var settings: TherapySettings = TherapySettings()
    private var renderedFrames: Long = 0L

    init {
        configureFilters(settings)
    }

    fun updateSettings(newSettings: TherapySettings) {
        val sanitized = newSettings.sanitized()
        val freqChanged = sanitized.leftTinnitusFreqHz != settings.leftTinnitusFreqHz ||
            sanitized.rightTinnitusFreqHz != settings.rightTinnitusFreqHz ||
            sanitized.notchWidthOctaves != settings.notchWidthOctaves
        settings = sanitized
        if (freqChanged) {
            configureFilters(sanitized)
        }
    }

    private fun configureFilters(s: TherapySettings) {
        val leftFreq = s.leftTinnitusFreqHz.toDouble()
        val rightFreq = s.rightTinnitusFreqHz.toDouble()
        val bw = s.notchWidthOctaves.toDouble()
        leftNotch1.configure(leftFreq, bw, sampleRate)
        leftNotch2.configure(leftFreq, bw, sampleRate)
        rightNotch1.configure(rightFreq, bw, sampleRate)
        rightNotch2.configure(rightFreq, bw, sampleRate)
    }

    fun reset() {
        leftPink.reset()
        rightPink.reset()
        leftNotch1.reset()
        leftNotch2.reset()
        rightNotch1.reset()
        rightNotch2.reset()
        renderedFrames = 0L
        configureFilters(settings)
    }

    fun render(outInterleaved: FloatArray, frameCount: Int) {
        val s = settings
        val leftAmp = ToneFrequencyCalculator.dbToLinearSafe(
            s.noiseBalanceLeftDb,
            s.masterVolume,
            ceiling = 0.25f
        )
        val rightAmp = ToneFrequencyCalculator.dbToLinearSafe(
            s.noiseBalanceRightDb,
            s.masterVolume,
            ceiling = 0.25f
        )
        val fadeInFrames = (sampleRate * 0.5).toLong()

        for (frame in 0 until frameCount) {
            val env = if (renderedFrames < fadeInFrames) {
                (renderedFrames.toDouble() / fadeInFrames).toFloat()
            } else {
                1.0f
            }

            val lFiltered = leftNotch2.process(leftNotch1.process(leftPink.nextSample())).toFloat()
            val rFiltered = rightNotch2.process(rightNotch1.process(rightPink.nextSample())).toFloat()

            val outIdx = frame * 2
            outInterleaved[outIdx] = (lFiltered * leftAmp * env).coerceIn(-0.95f, 0.95f)
            outInterleaved[outIdx + 1] = (rFiltered * rightAmp * env).coerceIn(-0.95f, 0.95f)
            renderedFrames++
        }
    }
}
