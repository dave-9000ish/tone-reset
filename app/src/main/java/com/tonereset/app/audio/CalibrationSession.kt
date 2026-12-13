package com.tonereset.app.audio

import com.tonereset.app.model.EarChannel
import com.tonereset.app.model.ToneGainDb
import kotlin.math.max
import kotlin.math.min

enum class CalibrationPhase {
    LR_BALANCE,
    EQUALIZE_TONES
}

enum class BalanceDirection {
    LEFT_QUIETER,
    RIGHT_QUIETER
}

data class CalibrationUiState(
    val isActive: Boolean = false,
    val phase: CalibrationPhase = CalibrationPhase.LR_BALANCE,
    val toneIndex: Int = 0,
    val listeningEar: EarChannel = EarChannel.LEFT,
    val stepDb: Float = 2f,
    val leftFreqs: List<Float> = emptyList(),
    val rightFreqs: List<Float> = emptyList(),
    val gains: List<ToneGainDb> = List(4) { ToneGainDb() }
)

/**
 * Two-stage guided loudness calibration:
 * Stage 1 (LR_BALANCE): center each of f1..f4 between Left and Right using headroom-aware +/-2 dB nudges.
 * Stage 2 (EQUALIZE_TONES): equalize overall softness across f1..f4 while locking each tone's L/R difference.
 */
class CalibrationController {

    private var state = CalibrationUiState()

    fun currentState(): CalibrationUiState = state

    fun start(
        leftFreqs: List<Float>,
        rightFreqs: List<Float>,
        initialGains: List<ToneGainDb>
    ): CalibrationUiState {
        val safeGains = (0 until 4).map { idx ->
            (initialGains.getOrNull(idx) ?: ToneGainDb()).clamped()
        }
        state = CalibrationUiState(
            isActive = true,
            phase = CalibrationPhase.LR_BALANCE,
            toneIndex = 0,
            listeningEar = EarChannel.LEFT,
            leftFreqs = leftFreqs,
            rightFreqs = rightFreqs,
            gains = safeGains
        )
        return state
    }

    fun selectListeningEar(ear: EarChannel): CalibrationUiState {
        if (!state.isActive) return state
        state = state.copy(listeningEar = ear)
        return state
    }

    fun setStepDb(step: Float): CalibrationUiState {
        if (!state.isActive) return state
        state = state.copy(stepDb = if (step <= 1.5f) 1f else 2f)
        return state
    }

    fun nudgeBalance(direction: BalanceDirection, stepDb: Float = state.stepDb): CalibrationUiState {
        if (!state.isActive || state.phase != CalibrationPhase.LR_BALANCE) return state
        val idx = state.toneIndex.coerceIn(0, 3)
        val cur = state.gains[idx]

        val updated = when (direction) {
            BalanceDirection.LEFT_QUIETER -> {
                val roomUp = (ToneGainDb.MAX_GAIN_DB - cur.leftDb).coerceAtLeast(0f)
                val up = min(stepDb, roomUp)
                val rem = stepDb - up
                ToneGainDb(
                    leftDb = cur.leftDb + up,
                    rightDb = cur.rightDb - rem
                ).clamped()
            }
            BalanceDirection.RIGHT_QUIETER -> {
                val roomUp = (ToneGainDb.MAX_GAIN_DB - cur.rightDb).coerceAtLeast(0f)
                val up = min(stepDb, roomUp)
                val rem = stepDb - up
                ToneGainDb(
                    leftDb = cur.leftDb - rem,
                    rightDb = cur.rightDb + up
                ).clamped()
            }
        }

        val nextGains = state.gains.toMutableList().apply { this[idx] = updated }
        state = state.copy(gains = nextGains)
        return state
    }

    fun resetCurrentTone(): CalibrationUiState {
        if (!state.isActive) return state
        val idx = state.toneIndex.coerceIn(0, 3)
        val nextGains = state.gains.toMutableList().apply { this[idx] = ToneGainDb(0f, 0f) }
        state = state.copy(gains = nextGains)
        return state
    }

    fun nextStep(): CalibrationUiState {
        if (!state.isActive || state.phase != CalibrationPhase.LR_BALANCE) return state
        state = if (state.toneIndex < 3) {
            state.copy(
                toneIndex = state.toneIndex + 1,
                listeningEar = EarChannel.LEFT
            )
        } else {
            state.copy(
                phase = CalibrationPhase.EQUALIZE_TONES,
                toneIndex = 0,
                listeningEar = EarChannel.BOTH
            )
        }
        return state
    }

    fun previousStep(): CalibrationUiState {
        if (!state.isActive) return state
        state = when (state.phase) {
            CalibrationPhase.EQUALIZE_TONES -> state.copy(
                phase = CalibrationPhase.LR_BALANCE,
                toneIndex = 3,
                listeningEar = EarChannel.BOTH
            )
            CalibrationPhase.LR_BALANCE -> if (state.toneIndex > 0) {
                state.copy(
                    toneIndex = state.toneIndex - 1,
                    listeningEar = EarChannel.LEFT
                )
            } else {
                state
            }
        }
        return state
    }

    fun selectEqualizeTone(index: Int): CalibrationUiState {
        if (!state.isActive || state.phase != CalibrationPhase.EQUALIZE_TONES) return state
        if (index !in 0..3) return state
        state = state.copy(toneIndex = index, listeningEar = EarChannel.BOTH)
        return state
    }

    fun nudgeToneLevel(deltaDb: Float): CalibrationUiState {
        if (!state.isActive || state.phase != CalibrationPhase.EQUALIZE_TONES) return state
        val idx = state.toneIndex.coerceIn(0, 3)
        val cur = state.gains[idx]
        val maxDown = max(ToneGainDb.MIN_GAIN_DB - cur.leftDb, ToneGainDb.MIN_GAIN_DB - cur.rightDb)
        val maxUp = min(ToneGainDb.MAX_GAIN_DB - cur.leftDb, ToneGainDb.MAX_GAIN_DB - cur.rightDb)
        val effectiveDelta = deltaDb.coerceIn(maxDown, maxUp)
        val updated = ToneGainDb(
            leftDb = cur.leftDb + effectiveDelta,
            rightDb = cur.rightDb + effectiveDelta
        ).clamped()
        val nextGains = state.gains.toMutableList().apply { this[idx] = updated }
        state = state.copy(gains = nextGains)
        return state
    }

    fun dismiss(): CalibrationUiState {
        state = CalibrationUiState(isActive = false)
        return state
    }
}
