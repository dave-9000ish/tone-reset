package com.tonereset.app.audio

import com.tonereset.app.model.EarChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln
import kotlin.random.Random

class PitchMatchSessionTest {

    @Test
    fun pairwiseAB_convergesNear6500Hz_within9Steps() {
        val controller = PitchMatchController(Random(11))
        var state = controller.start(EarChannel.LEFT)
        val targetHz = 6500.0

        var guard = 0
        while (state.phase == PitchMatchPhase.PAIRWISE_AB && guard < 15) {
            assertTrue("tone1Hz (${state.tone1Hz}) must be < tone2Hz (${state.tone2Hz})", state.tone1Hz < state.tone2Hz)
            val d1 = abs(ln(state.tone1Hz.toDouble()) - ln(targetHz))
            val d2 = abs(ln(state.tone2Hz.toDouble()) - ln(targetHz))
            val choice = if (d1 <= d2) PairwiseChoice.TONE_1_CLOSER else PairwiseChoice.TONE_2_CLOSER
            state = controller.respond(choice)
            guard++
        }

        assertEquals(PitchMatchPhase.OCTAVE_CHECK, state.phase)
        assertTrue(state.stepNumber <= 9)
        assertTrue(
            "Expected candidate within ±6% of 6500 Hz, got ${state.tone1Hz}",
            abs(state.tone1Hz - 6500f) / 6500f <= 0.06f
        )
    }

    @Test
    fun cantHearTone2_lowersUpperBoundCleanly() {
        val controller = PitchMatchController(Random(3))
        val initial = controller.start(EarChannel.LEFT, maxCeilingHz = 14000f)
        val next = controller.respond(PairwiseChoice.CANT_HEAR_TONE_2)
        assertEquals(initial.tone2Hz, next.highHz, 0.5f)
        assertTrue(next.tone2Hz < initial.tone2Hz)
    }

    @Test
    fun undo_restoresPreviousPairAndBracket() {
        val controller = PitchMatchController(Random(7))
        val initial = controller.start(EarChannel.LEFT)
        val afterOne = controller.respond(PairwiseChoice.TONE_2_CLOSER)
        assertTrue(afterOne.canUndo)
        assertEquals(2, afterOne.stepNumber)

        val undone = controller.undo()
        assertEquals(initial.stepNumber, undone.stepNumber)
        assertEquals(initial.lowHz, undone.lowHz, 0.01f)
        assertEquals(initial.highHz, undone.highHz, 0.01f)
        assertEquals(initial.tone1Hz, undone.tone1Hz, 0.01f)
        assertEquals(initial.tone2Hz, undone.tone2Hz, 0.01f)
        assertFalse(undone.canUndo)
    }

    @Test
    fun octaveCheck_respects10kHzDefaultCeiling_and14kHzExtendedCeiling() {
        val controller = PitchMatchController(Random(5))
        val options10k = controller.buildOctaveOptions(6400f, maxCeilingHz = 10000f)
        assertEquals(2, options10k.size)
        assertEquals(setOf(3200f, 6400f), options10k.map { it.freqHz }.toSet())

        val options14k = controller.buildOctaveOptions(6400f, maxCeilingHz = 14000f)
        assertEquals(3, options14k.size)
        assertEquals(setOf(3200f, 6400f, 12800f), options14k.map { it.freqHz }.toSet())
    }

    @Test
    fun contralateralPlaybackEarSwitch_preservesBracketProgress() {
        val controller = PitchMatchController(Random(9))
        controller.start(EarChannel.LEFT)
        val step2 = controller.respond(PairwiseChoice.TONE_2_CLOSER)
        val switched = controller.setPlaybackEar(EarChannel.RIGHT)
        assertEquals(EarChannel.LEFT, switched.targetEar)
        assertEquals(EarChannel.RIGHT, switched.playbackEar)
        assertEquals(step2.stepNumber, switched.stepNumber)
        assertEquals(step2.tone1Hz, switched.tone1Hz, 0.01f)
        assertEquals(step2.tone2Hz, switched.tone2Hz, 0.01f)
    }

    @Test
    fun multiPass_computesGeometricMeanAndSpread() {
        val controller = PitchMatchController(Random(19))
        controller.start(EarChannel.LEFT)
        var s = controller.currentState()
        while (s.phase == PitchMatchPhase.PAIRWISE_AB) {
            s = controller.respond(PairwiseChoice.TONE_2_CLOSER)
        }
        val res1 = controller.confirmOctave()
        assertEquals(PitchMatchPhase.RESULT, res1.phase)
        assertEquals(1, res1.completedPassesHz.size)

        s = controller.startNextPass()
        while (s.phase == PitchMatchPhase.PAIRWISE_AB) {
            s = controller.respond(PairwiseChoice.TONE_1_CLOSER)
        }
        val res2 = controller.confirmOctave()
        assertEquals(2, res2.completedPassesHz.size)
        assertNotNull(res2.spreadPercent)
    }

    @Test
    fun rightInBetween_zoomsDirectlyToTone1Tone2Range() {
        val controller = PitchMatchController(Random(42))
        val initial = controller.start(EarChannel.LEFT)
        val next = controller.respond(PairwiseChoice.RIGHT_IN_BETWEEN)
        assertEquals(initial.tone1Hz, next.lowHz, 0.5f)
        assertEquals(initial.tone2Hz, next.highHz, 0.5f)
        assertEquals(1, next.listeningSlot)
    }
}
