package com.tonereset.app.audio

import com.tonereset.app.model.TherapySettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin stereo PCM float synthesizer for Acoustic Coordinated Reset (CR) tones.
 * Supports independent Left & Right target tinnitus frequencies in lockstep with the
 * 3-ON / 2-OFF CR cadence and click-free Hann-windowed sine bursts at 48 kHz.
 */
class CrToneSynthesizer(
    val sampleRate: Int = 48000,
    random: Random = Random.Default
) {
    private val sequence = CrSequenceGenerator(random)

    @Volatile
    private var settings: TherapySettings = TherapySettings()

    @Volatile
    private var leftFrequencies: List<Float> = ToneFrequencyCalculator.calculateCrFrequencies(
        settings.leftTinnitusFreqHz,
        settings.spacingModel
    )

    @Volatile
    private var rightFrequencies: List<Float> = ToneFrequencyCalculator.calculateCrFrequencies(
        settings.rightTinnitusFreqHz,
        settings.spacingModel
    )

    private var currentSlot = sequence.nextSlot()
    private var sampleInSlot: Int = 0
    private var phaseLeft: Double = 0.0
    private var phaseRight: Double = 0.0

    var currentToneIndex: Int = currentSlot.toneIndex
        private set
    var isOnPhase: Boolean = currentSlot.isOnPhase
        private set
    var phaseCycleNumber: Int = currentSlot.phaseCycleNumber
        private set
    var totalPhaseCycles: Int = currentSlot.totalPhaseCycles
        private set

    fun updateSettings(newSettings: TherapySettings) {
        val sanitized = newSettings.sanitized()
        settings = sanitized
        leftFrequencies = ToneFrequencyCalculator.calculateCrFrequencies(
            sanitized.leftTinnitusFreqHz,
            sanitized.spacingModel
        )
        rightFrequencies = ToneFrequencyCalculator.calculateCrFrequencies(
            sanitized.rightTinnitusFreqHz,
            sanitized.spacingModel
        )
        sequence.configure(sanitized.onCycles, sanitized.offCycles)
    }

    fun reset() {
        sequence.reset()
        currentSlot = sequence.nextSlot()
        sampleInSlot = 0
        phaseLeft = 0.0
        phaseRight = 0.0
        publishSlotState()
    }

    private fun publishSlotState() {
        currentToneIndex = currentSlot.toneIndex
        isOnPhase = currentSlot.isOnPhase
        phaseCycleNumber = currentSlot.phaseCycleNumber
        totalPhaseCycles = currentSlot.totalPhaseCycles
    }

    /**
     * Renders [frameCount] stereo frames into [outInterleaved] (size >= frameCount * 2).
     */
    fun render(outInterleaved: FloatArray, frameCount: Int) {
        val currentSettings = settings
        val lFreqs = leftFrequencies
        val rFreqs = rightFrequencies
        val slotSamples = (sampleRate / (currentSettings.cycleRateHz * 4f)).roundToInt().coerceAtLeast(64)
        val fadeSamples = ((sampleRate * 0.015).roundToInt()).coerceAtMost(slotSamples / 3)

        for (frame in 0 until frameCount) {
            if (sampleInSlot >= slotSamples) {
                sampleInSlot = 0
                phaseLeft = 0.0
                phaseRight = 0.0
                currentSlot = sequence.nextSlot()
                publishSlotState()
            }

            val toneIdx = currentSlot.toneIndex
            if (toneIdx in 0..3 && currentSlot.isOnPhase) {
                val freqL = lFreqs[toneIdx].toDouble()
                val freqR = rFreqs[toneIdx].toDouble()

                val sampleSineL = sin(phaseLeft).toFloat()
                phaseLeft += 2.0 * PI * freqL / sampleRate
                if (phaseLeft >= 2.0 * PI) phaseLeft -= 2.0 * PI

                val sampleSineR = sin(phaseRight).toFloat()
                phaseRight += 2.0 * PI * freqR / sampleRate
                if (phaseRight >= 2.0 * PI) phaseRight -= 2.0 * PI

                val env = when {
                    sampleInSlot < fadeSamples -> {
                        val t = sampleInSlot.toDouble() / fadeSamples
                        (0.5 * (1.0 - cos(PI * t))).toFloat()
                    }
                    sampleInSlot >= slotSamples - fadeSamples -> {
                        val remaining = (slotSamples - 1 - sampleInSlot).coerceAtLeast(0)
                        val t = remaining.toDouble() / fadeSamples
                        (0.5 * (1.0 - cos(PI * t))).toFloat()
                    }
                    else -> 1.0f
                }

                val toneGain = currentSettings.toneGains[toneIdx]
                val leftAmp = ToneFrequencyCalculator.dbToLinearSafe(
                    toneGain.leftDb,
                    currentSettings.masterVolume
                )
                val rightAmp = ToneFrequencyCalculator.dbToLinearSafe(
                    toneGain.rightDb,
                    currentSettings.masterVolume
                )

                val outIdx = frame * 2
                outInterleaved[outIdx] = (sampleSineL * env * leftAmp).coerceIn(-0.95f, 0.95f)
                outInterleaved[outIdx + 1] = (sampleSineR * env * rightAmp).coerceIn(-0.95f, 0.95f)
            } else {
                val outIdx = frame * 2
                outInterleaved[outIdx] = 0.0f
                outInterleaved[outIdx + 1] = 0.0f
            }

            sampleInSlot++
        }
    }
}
