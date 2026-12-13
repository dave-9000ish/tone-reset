package com.tonereset.app.audio

import com.tonereset.app.model.EarChannel
import kotlin.math.roundToInt

enum class LoudnessMatchPhase {
    FIND_THRESHOLD,
    MATCH_RINGING,
    RESULT
}

data class LoudnessMatchUiState(
    val isActive: Boolean = false,
    val ear: EarChannel = EarChannel.LEFT,
    val freqHz: Float = 6000f,
    val phase: LoudnessMatchPhase = LoudnessMatchPhase.FIND_THRESHOLD,
    val currentDbfs: Float = -48f,
    val thresholdDbfs: Float? = null,
    val matchedSlDb: Int? = null,
    val revealDb: Boolean = false
)

/**
 * Henry & Meikle / OHSU ascending Sensation Level (dB SL) loudness matching protocol:
 * 1) Ascend from quiet (-48 dBFS) in 1-2 dB steps until just barely audible (0 dB SL threshold).
 * 2) Ascend from threshold until external pulsed tone matches tinnitus loudness (dB SL = match - threshold).
 */
class LoudnessMatchController {

    private var state = LoudnessMatchUiState()

    fun currentState(): LoudnessMatchUiState = state

    fun start(ear: EarChannel, freqHz: Float): LoudnessMatchUiState {
        val safeEar = if (ear == EarChannel.BOTH) EarChannel.LEFT else ear
        state = LoudnessMatchUiState(
            isActive = true,
            ear = safeEar,
            freqHz = freqHz,
            phase = LoudnessMatchPhase.FIND_THRESHOLD,
            currentDbfs = START_DBFS,
            thresholdDbfs = null,
            matchedSlDb = null,
            revealDb = false
        )
        return state
    }

    fun selectEar(ear: EarChannel, freqHz: Float): LoudnessMatchUiState {
        if (!state.isActive || ear == EarChannel.BOTH) return state
        return start(ear, freqHz)
    }

    fun nudgeDb(deltaDb: Float): LoudnessMatchUiState {
        if (!state.isActive || state.phase == LoudnessMatchPhase.RESULT) return state
        val minBound = if (state.phase == LoudnessMatchPhase.MATCH_RINGING) {
            state.thresholdDbfs ?: MIN_DBFS
        } else {
            MIN_DBFS
        }
        val next = (state.currentDbfs + deltaDb).coerceIn(minBound, MAX_DBFS)
        state = state.copy(currentDbfs = next)
        return state
    }

    fun lockThreshold(): LoudnessMatchUiState {
        if (!state.isActive || state.phase != LoudnessMatchPhase.FIND_THRESHOLD) return state
        state = state.copy(
            phase = LoudnessMatchPhase.MATCH_RINGING,
            thresholdDbfs = state.currentDbfs
        )
        return state
    }

    fun confirmMatch(): LoudnessMatchUiState {
        if (!state.isActive || state.phase != LoudnessMatchPhase.MATCH_RINGING) return state
        val thresh = state.thresholdDbfs ?: state.currentDbfs
        val sl = (state.currentDbfs - thresh).roundToInt().coerceAtLeast(0)
        state = state.copy(
            phase = LoudnessMatchPhase.RESULT,
            matchedSlDb = sl
        )
        return state
    }

    fun backToThreshold(): LoudnessMatchUiState {
        if (!state.isActive) return state
        state = state.copy(
            phase = LoudnessMatchPhase.FIND_THRESHOLD,
            currentDbfs = state.thresholdDbfs ?: START_DBFS
        )
        return state
    }

    fun toggleRevealDb(): LoudnessMatchUiState {
        state = state.copy(revealDb = !state.revealDb)
        return state
    }

    fun dismiss(): LoudnessMatchUiState {
        state = LoudnessMatchUiState(isActive = false)
        return state
    }

    companion object {
        const val START_DBFS = -48f
        const val MIN_DBFS = -54f
        const val MAX_DBFS = -2f
    }
}
