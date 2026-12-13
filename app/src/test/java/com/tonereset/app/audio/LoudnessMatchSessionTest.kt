package com.tonereset.app.audio

import com.tonereset.app.model.EarChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoudnessMatchSessionTest {

    @Test
    fun ascendingThresholdAndMatch_computesExactSensationLevelDb() {
        val controller = LoudnessMatchController()
        val s0 = controller.start(EarChannel.LEFT, 6871f)
        assertTrue(s0.isActive)
        assertEquals(LoudnessMatchPhase.FIND_THRESHOLD, s0.phase)
        assertEquals(-48f, s0.currentDbfs, 0.01f)

        // Step up +6 dB to -42 dBFS and lock threshold
        controller.nudgeDb(2f)
        controller.nudgeDb(2f)
        controller.nudgeDb(2f)
        val locked = controller.lockThreshold()
        assertEquals(LoudnessMatchPhase.MATCH_RINGING, locked.phase)
        assertEquals(-42f, locked.thresholdDbfs!!, 0.01f)

        // Ascend +11 dB above threshold to -31 dBFS and confirm
        repeat(5) { controller.nudgeDb(2f) }
        controller.nudgeDb(1f)
        val result = controller.confirmMatch()
        assertEquals(LoudnessMatchPhase.RESULT, result.phase)
        assertEquals(11, result.matchedSlDb)
    }

    @Test
    fun matchPhase_cannotDropBelowThreshold_andClampsUpperRail() {
        val controller = LoudnessMatchController()
        controller.start(EarChannel.RIGHT, 6000f)
        controller.nudgeDb(8f) // -40 dBFS
        controller.lockThreshold()

        // Trying to nudge down below threshold stays clamped at -40 dBFS
        val atFloor = controller.nudgeDb(-5f)
        assertEquals(-40f, atFloor.currentDbfs, 0.01f)

        // Pushing far up clamps safely at MAX_DBFS (-2 dBFS)
        val atCeiling = controller.nudgeDb(100f)
        assertEquals(LoudnessMatchController.MAX_DBFS, atCeiling.currentDbfs, 0.01f)
    }

    @Test
    fun backToThreshold_restoresThresholdLevel() {
        val controller = LoudnessMatchController()
        controller.start(EarChannel.LEFT, 6871f)
        controller.nudgeDb(4f) // -44 dBFS
        controller.lockThreshold()
        controller.nudgeDb(10f) // -34 dBFS

        val back = controller.backToThreshold()
        assertEquals(LoudnessMatchPhase.FIND_THRESHOLD, back.phase)
        assertEquals(-44f, back.currentDbfs, 0.01f)
    }
}
