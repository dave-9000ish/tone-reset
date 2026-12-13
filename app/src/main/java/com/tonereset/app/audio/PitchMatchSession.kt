package com.tonereset.app.audio

import com.tonereset.app.model.EarChannel
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.random.Random

enum class PitchMatchPhase {
    PAIRWISE_AB,
    OCTAVE_CHECK,
    RESULT
}

enum class PairwiseChoice {
    TONE_1_CLOSER,
    RIGHT_IN_BETWEEN,
    TONE_2_CLOSER,
    CANT_HEAR_TONE_2
}

data class OctaveOption(
    val label: String,
    val freqHz: Float,
    val ratioLabel: String
)

data class PitchMatchUiState(
    val isActive: Boolean = false,
    val targetEar: EarChannel = EarChannel.LEFT,
    val playbackEar: EarChannel = EarChannel.LEFT,
    val maxCeilingHz: Float = 10000f,
    val phase: PitchMatchPhase = PitchMatchPhase.PAIRWISE_AB,
    val passNumber: Int = 1,
    val stepNumber: Int = 1,
    val maxSteps: Int = 9,
    val lowHz: Float = 500f,
    val highHz: Float = 10000f,
    val tone1Hz: Float = 1357f,
    val tone2Hz: Float = 3684f,
    val listeningSlot: Int = 1,
    val canUndo: Boolean = false,
    val revealHz: Boolean = false,
    val octaveOptions: List<OctaveOption> = emptyList(),
    val selectedOctaveIndex: Int = -1,
    val completedPassesHz: List<Float> = emptyList(),
    val recommendedHz: Float = 6000f,
    val spreadPercent: Float? = null
)

/**
 * 2AFC A/B pairwise comparison pitch-matching engine with blinded octave check,
 * contralateral ear playback support, and "Can't hear Tone 2" upper-bound escape.
 */
class PitchMatchController(
    private val random: Random = Random.Default
) {
    private data class Snapshot(
        val phase: PitchMatchPhase,
        val stepNumber: Int,
        val lowHz: Float,
        val highHz: Float,
        val tone1Hz: Float,
        val tone2Hz: Float
    )

    private val undoStack = ArrayDeque<Snapshot>()
    private var state = PitchMatchUiState()

    fun currentState(): PitchMatchUiState = state

    fun start(
        targetEar: EarChannel,
        playbackEar: EarChannel = targetEar,
        maxCeilingHz: Float = 10000f
    ): PitchMatchUiState {
        undoStack.clear()
        val safeTarget = if (targetEar == EarChannel.BOTH) EarChannel.LEFT else targetEar
        val safePlayback = if (playbackEar == EarChannel.BOTH) safeTarget else playbackEar
        val low = 500f
        val high = maxCeilingHz
        val t1 = logInterp(low, high, 1.0 / 3.0).roundToInt().toFloat()
        val t2 = logInterp(low, high, 2.0 / 3.0).roundToInt().toFloat()
        state = PitchMatchUiState(
            isActive = true,
            targetEar = safeTarget,
            playbackEar = safePlayback,
            maxCeilingHz = maxCeilingHz,
            phase = PitchMatchPhase.PAIRWISE_AB,
            passNumber = 1,
            stepNumber = 1,
            maxSteps = 9,
            lowHz = low,
            highHz = high,
            tone1Hz = t1,
            tone2Hz = t2,
            listeningSlot = 1,
            canUndo = false,
            revealHz = false,
            octaveOptions = emptyList(),
            selectedOctaveIndex = -1,
            completedPassesHz = emptyList(),
            recommendedHz = 6000f,
            spreadPercent = null
        )
        return state
    }

    fun setPlaybackEar(ear: EarChannel): PitchMatchUiState {
        if (ear == EarChannel.BOTH) return state
        state = state.copy(playbackEar = ear)
        return state
    }

    fun setMaxCeilingHz(ceilingHz: Float): PitchMatchUiState {
        undoStack.clear()
        val low = 500f
        val t1 = logInterp(low, ceilingHz, 1.0 / 3.0).roundToInt().toFloat()
        val t2 = logInterp(low, ceilingHz, 2.0 / 3.0).roundToInt().toFloat()
        state = state.copy(
            maxCeilingHz = ceilingHz,
            phase = PitchMatchPhase.PAIRWISE_AB,
            stepNumber = 1,
            lowHz = low,
            highHz = ceilingHz,
            tone1Hz = t1,
            tone2Hz = t2,
            listeningSlot = 1,
            canUndo = false,
            octaveOptions = emptyList(),
            selectedOctaveIndex = -1
        )
        return state
    }

    fun startNextPass(): PitchMatchUiState {
        undoStack.clear()
        val nextPass = state.passNumber + 1
        val low = if (nextPass % 2 == 0) 450f else 580f
        val high = state.maxCeilingHz
        val t1 = logInterp(low, high, 1.0 / 3.0).roundToInt().toFloat()
        val t2 = logInterp(low, high, 2.0 / 3.0).roundToInt().toFloat()
        state = state.copy(
            phase = PitchMatchPhase.PAIRWISE_AB,
            passNumber = nextPass,
            stepNumber = 1,
            lowHz = low,
            highHz = high,
            tone1Hz = t1,
            tone2Hz = t2,
            listeningSlot = 1,
            canUndo = false,
            octaveOptions = emptyList(),
            selectedOctaveIndex = -1
        )
        return state
    }

    fun selectListeningSlot(slot: Int): PitchMatchUiState {
        if (slot != 1 && slot != 2) return state
        state = state.copy(listeningSlot = slot)
        return state
    }

    fun respond(choice: PairwiseChoice): PitchMatchUiState {
        if (!state.isActive || state.phase != PitchMatchPhase.PAIRWISE_AB) return state

        undoStack.addLast(
            Snapshot(
                phase = state.phase,
                stepNumber = state.stepNumber,
                lowHz = state.lowHz,
                highHz = state.highHz,
                tone1Hz = state.tone1Hz,
                tone2Hz = state.tone2Hz
            )
        )

        val (newLow, newHigh) = when (choice) {
            PairwiseChoice.TONE_1_CLOSER ->
                state.lowHz to logInterp(state.lowHz, state.highHz, 0.60).roundToInt().toFloat()
            PairwiseChoice.RIGHT_IN_BETWEEN ->
                state.tone1Hz to state.tone2Hz
            PairwiseChoice.TONE_2_CLOSER ->
                logInterp(state.lowHz, state.highHz, 0.40).roundToInt().toFloat() to state.highHz
            PairwiseChoice.CANT_HEAR_TONE_2 ->
                state.lowHz to state.tone2Hz
        }

        val nextT1 = logInterp(newLow, newHigh, 1.0 / 3.0).roundToInt().toFloat()
        val nextT2 = logInterp(newLow, newHigh, 2.0 / 3.0).roundToInt().toFloat()

        val converged = (newHigh / newLow) <= 1.09f || state.stepNumber >= state.maxSteps
        return if (converged) {
            val candidate = logInterp(newLow, newHigh, 0.50).roundToInt().toFloat()
            val options = buildOctaveOptions(candidate, state.maxCeilingHz)
            state = state.copy(
                phase = PitchMatchPhase.OCTAVE_CHECK,
                lowHz = newLow,
                highHz = newHigh,
                tone1Hz = candidate,
                tone2Hz = candidate,
                listeningSlot = 1,
                octaveOptions = options,
                selectedOctaveIndex = 0,
                canUndo = undoStack.isNotEmpty()
            )
            state
        } else {
            state = state.copy(
                stepNumber = state.stepNumber + 1,
                lowHz = newLow,
                highHz = newHigh,
                tone1Hz = nextT1,
                tone2Hz = nextT2,
                listeningSlot = 1,
                canUndo = undoStack.isNotEmpty()
            )
            state
        }
    }

    fun undo(): PitchMatchUiState {
        val prev = undoStack.removeLastOrNull() ?: return state
        state = state.copy(
            phase = prev.phase,
            stepNumber = prev.stepNumber,
            lowHz = prev.lowHz,
            highHz = prev.highHz,
            tone1Hz = prev.tone1Hz,
            tone2Hz = prev.tone2Hz,
            listeningSlot = 1,
            octaveOptions = emptyList(),
            selectedOctaveIndex = -1,
            canUndo = undoStack.isNotEmpty()
        )
        return state
    }

    fun buildOctaveOptions(candidateHz: Float, maxCeilingHz: Float = state.maxCeilingHz): List<OctaveOption> {
        val raw = mutableListOf<Pair<Float, String>>()
        val lower = candidateHz * 0.5f
        if (lower >= 200f) {
            raw.add(lower.roundToInt().toFloat() to "½×")
        }
        raw.add(candidateHz.roundToInt().toFloat() to "1×")
        val upper = candidateHz * 2.0f
        if (upper <= maxCeilingHz) {
            raw.add(upper.roundToInt().toFloat() to "2×")
        }
        raw.shuffle(random)
        val labels = listOf("Tone A", "Tone B", "Tone C")
        return raw.mapIndexed { idx, (freq, ratio) ->
            OctaveOption(
                label = labels[idx],
                freqHz = freq,
                ratioLabel = ratio
            )
        }
    }

    fun selectOctave(index: Int): PitchMatchUiState {
        if (index !in state.octaveOptions.indices) return state
        state = state.copy(selectedOctaveIndex = index)
        return state
    }

    fun confirmOctave(): PitchMatchUiState {
        if (state.phase != PitchMatchPhase.OCTAVE_CHECK) return state
        val chosen = state.octaveOptions.getOrNull(state.selectedOctaveIndex)?.freqHz ?: state.tone1Hz
        val passes = state.completedPassesHz + chosen
        val meanLog = passes.map { ln(it.toDouble()) }.average()
        val geoMean = exp(meanLog).roundToInt().toFloat()
        val spread = if (passes.size >= 2) {
            val minF = passes.min()
            val maxF = passes.max()
            (((maxF - minF) / geoMean) * 100f)
        } else null

        state = state.copy(
            phase = PitchMatchPhase.RESULT,
            completedPassesHz = passes,
            recommendedHz = geoMean,
            spreadPercent = spread
        )
        return state
    }

    fun toggleRevealHz(): PitchMatchUiState {
        state = state.copy(revealHz = !state.revealHz)
        return state
    }

    fun dismiss(): PitchMatchUiState {
        undoStack.clear()
        state = PitchMatchUiState(isActive = false)
        return state
    }

    private fun logInterp(low: Float, high: Float, fraction: Double): Double {
        val lLow = ln(low.toDouble())
        val lHigh = ln(high.toDouble())
        return exp(lLow + (lHigh - lLow) * fraction)
    }
}
