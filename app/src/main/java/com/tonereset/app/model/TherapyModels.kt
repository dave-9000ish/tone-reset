package com.tonereset.app.model

import kotlin.math.abs
import kotlin.math.roundToInt

enum class TherapyMode(val label: String) {
    ACOUSTIC_CR("Acoustic CR"),
    NOTCHED_NOISE("Notched Noise")
}

enum class SpacingModel(val label: String, val subtitle: String) {
    CLASSIC_TASS_2012(
        label = "Classic Tass (2012)",
        subtitle = "0.766×, 0.90×, 1.10×, 1.40× fT"
    ),
    ERB_TASS_2019(
        label = "ERB Scale (2019)",
        subtitle = "Symmetric ±1, ±2 ERB around fT"
    )
}

enum class EarChannel(val label: String) {
    LEFT("Left"),
    BOTH("Both"),
    RIGHT("Right")
}

data class ToneGainDb(
    val leftDb: Float = 0f,
    val rightDb: Float = 0f
) {
    fun clamped(): ToneGainDb = ToneGainDb(
        leftDb = leftDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB),
        rightDb = rightDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
    )

    companion object {
        const val MIN_GAIN_DB = -24f
        const val MAX_GAIN_DB = 12f
    }
}

data class TherapySettings(
    val leftTinnitusFreqHz: Float = 6000f,
    val rightTinnitusFreqHz: Float = 6000f,
    val linkEarPitch: Boolean = false,
    val mode: TherapyMode = TherapyMode.ACOUSTIC_CR,
    val spacingModel: SpacingModel = SpacingModel.CLASSIC_TASS_2012,
    val cycleRateHz: Float = 1.5f,
    val onCycles: Int = 3,
    val offCycles: Int = 2,
    val notchWidthOctaves: Float = 0.5f,
    val masterVolume: Float = 0.45f,
    val toneGains: List<ToneGainDb> = List(4) { ToneGainDb() },
    val linkEarGains: Boolean = false,
    val noiseBalanceLeftDb: Float = 0f,
    val noiseBalanceRightDb: Float = 0f,
    val sessionMinutes: Int = 60
) {
    val isSymmetricPitch: Boolean
        get() = abs(leftTinnitusFreqHz - rightTinnitusFreqHz) < 1f

    fun freqForEar(ear: EarChannel): Float = when (ear) {
        EarChannel.RIGHT -> rightTinnitusFreqHz
        EarChannel.LEFT, EarChannel.BOTH -> leftTinnitusFreqHz
    }

    fun formatPitchSummary(): String = if (isSymmetricPitch) {
        "${leftTinnitusFreqHz.roundToInt()} Hz"
    } else {
        "L ${leftTinnitusFreqHz.roundToInt()} / R ${rightTinnitusFreqHz.roundToInt()} Hz"
    }

    fun sanitized(): TherapySettings {
        val safeGains = (0 until 4).map { idx ->
            (toneGains.getOrNull(idx) ?: ToneGainDb()).clamped()
        }
        return copy(
            leftTinnitusFreqHz = leftTinnitusFreqHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ),
            rightTinnitusFreqHz = rightTinnitusFreqHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ),
            cycleRateHz = cycleRateHz.coerceIn(1.0f, 2.0f),
            onCycles = onCycles.coerceIn(1, 6),
            offCycles = offCycles.coerceIn(1, 6),
            notchWidthOctaves = if (notchWidthOctaves >= 0.75f) 1.0f else 0.5f,
            masterVolume = masterVolume.coerceIn(0f, 1f),
            toneGains = safeGains,
            noiseBalanceLeftDb = noiseBalanceLeftDb.coerceIn(ToneGainDb.MIN_GAIN_DB, ToneGainDb.MAX_GAIN_DB),
            noiseBalanceRightDb = noiseBalanceRightDb.coerceIn(ToneGainDb.MIN_GAIN_DB, ToneGainDb.MAX_GAIN_DB),
            sessionMinutes = sessionMinutes.coerceAtLeast(0)
        )
    }

    companion object {
        const val MIN_FREQ_HZ = 200f
        const val MAX_FREQ_HZ = 14000f
    }
}

data class PlaybackState(
    val isPlaying: Boolean = false,
    val mode: TherapyMode = TherapyMode.ACOUSTIC_CR,
    val activeToneIndex: Int = -1,
    val isOnPhase: Boolean = true,
    val phaseCycleNumber: Int = 1,
    val totalPhaseCycles: Int = 3,
    val elapsedSeconds: Long = 0L,
    val remainingSeconds: Long? = null
)

data class SessionRecord(
    val id: Long,
    val timestampMs: Long,
    val mode: TherapyMode,
    val durationSeconds: Long,
    val leftFreqHz: Float,
    val rightFreqHz: Float
) {
    fun formatFreqLabel(): String = if (abs(leftFreqHz - rightFreqHz) < 1f) {
        "${leftFreqHz.roundToInt()} Hz"
    } else {
        "L ${leftFreqHz.roundToInt()} / R ${rightFreqHz.roundToInt()} Hz"
    }
}

data class SymptomEntry(
    val id: Long,
    val timestampMs: Long,
    val loudness: Int,
    val annoyance: Int,
    val note: String,
    val matchedSlDb: Int? = null,
    val matchedSlFreqHz: Float? = null
)

data class SyncPrivacyState(
    val syncCode: String? = null,
    val lastSyncDay: String? = null,
    val studyOptIn: Boolean = false,
    val studyId: String? = null,
    val studyDeleteToken: String? = null,
    val studyBaselineMs: Long? = null
)

data class CommunityStats(
    val ready: Boolean,
    val participantCount: Int,
    val totalCheckins: Int,
    val minRequired: Int,
    val baselineLoudness: Double = 0.0,
    val latestLoudness: Double = 0.0,
    val baselineAnnoyance: Double = 0.0,
    val latestAnnoyance: Double = 0.0
)
