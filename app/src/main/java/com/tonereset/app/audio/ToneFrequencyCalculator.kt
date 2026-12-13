package com.tonereset.app.audio

import com.tonereset.app.model.SpacingModel
import com.tonereset.app.model.ToneGainDb
import kotlin.math.log10
import kotlin.math.pow

object ToneFrequencyCalculator {

    private const val MIN_TONE_HZ = 200f
    private const val MAX_TONE_HZ = 16000f

    fun calculateCrFrequencies(
        tinnitusFreqHz: Float,
        spacing: SpacingModel
    ): List<Float> {
        val fT = tinnitusFreqHz.coerceIn(200f, 14000f)
        val raw = when (spacing) {
            SpacingModel.CLASSIC_TASS_2012 -> listOf(
                0.766f * fT,
                0.900f * fT,
                1.100f * fT,
                1.400f * fT
            )
            SpacingModel.ERB_TASS_2019 -> {
                val centerErb = hzToErbNumber(fT.toDouble())
                val offsets = listOf(-2.0, -1.0, 1.0, 2.0)
                offsets.map { delta -> erbNumberToHz(centerErb + delta).toFloat() }
            }
        }
        return raw.map { it.coerceIn(MIN_TONE_HZ, MAX_TONE_HZ) }
    }

    /**
     * Glasberg & Moore (1990) ERB-number scale.
     */
    fun hzToErbNumber(freqHz: Double): Double {
        return 21.4 * log10(4.37 * (freqHz / 1000.0) + 1.0)
    }

    fun erbNumberToHz(erbNumber: Double): Double {
        return ((10.0.pow(erbNumber / 21.4) - 1.0) / 4.37) * 1000.0
    }

    /**
     * Gentle starting compensation curve reflecting a mild Left-ear high-frequency roll-off
     * (~3-8 kHz) while keeping Right-ear slightly attenuated for headroom.
     * Intended as an initial estimate to fine-tune by ear on the user's headphones.
     */
    fun audiogramPresetGains(
        leftFrequencies: List<Float>,
        rightFrequencies: List<Float>
    ): List<ToneGainDb> {
        return (0 until 4).map { idx ->
            val lFreq = leftFrequencies.getOrElse(idx) { 6000f }
            val leftBoost = when {
                lFreq < 2000f -> 0f
                lFreq < 3000f -> 3f * ((lFreq - 2000f) / 1000f)
                lFreq < 4000f -> 3f + 3f * ((lFreq - 3000f) / 1000f)
                lFreq < 6000f -> 6f + 6f * ((lFreq - 4000f) / 2000f)
                else -> 12f
            }
            val rFreq = rightFrequencies.getOrElse(idx) { 6000f }
            val rightTrim = if (rFreq >= 6000f) -2f else -3f
            ToneGainDb(
                leftDb = leftBoost.coerceIn(ToneGainDb.MIN_GAIN_DB, ToneGainDb.MAX_GAIN_DB),
                rightDb = rightTrim
            ).clamped()
        }
    }

    fun audiogramPresetGains(frequencies: List<Float>): List<ToneGainDb> {
        return audiogramPresetGains(frequencies, frequencies)
    }

    /**
     * Converts per-ear dB trim (-24..+12 dB) + perceptual masterVolume (0..1)
     * into a safe linear amplitude bounded by [0f, 0.90f] so boosted tones remain
     * clearly audible for high-frequency hearing loss without digital clipping.
     */
    fun dbToLinearSafe(
        db: Float,
        masterVolume: Float,
        ceiling: Float = 0.50f
    ): Float {
        val clampedMaster = masterVolume.coerceIn(0f, 1f)
        if (clampedMaster <= 0f) return 0f
        val perceptualMaster = clampedMaster.toDouble().pow(1.6).toFloat()
        val clampedDb = db.coerceIn(ToneGainDb.MIN_GAIN_DB, ToneGainDb.MAX_GAIN_DB)
        val linearGain = 10.0.pow(clampedDb / 20.0).toFloat()
        return (perceptualMaster * linearGain * ceiling).coerceIn(0f, 0.90f)
    }
}
