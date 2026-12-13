package com.tonereset.app.audio

import com.tonereset.app.model.EarChannel
import com.tonereset.app.model.ToneGainDb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationSessionTest {

    private val sampleFreqs = listOf(5263f, 6184f, 7558f, 9619f)

    @Test
    fun nudgeBalance_isHeadroomAware_atMaxGain() {
        val controller = CalibrationController()
        controller.start(
            leftFreqs = sampleFreqs,
            rightFreqs = sampleFreqs,
            initialGains = listOf(ToneGainDb(leftDb = 10f, rightDb = 0f), ToneGainDb(), ToneGainDb(), ToneGainDb())
        )

        // First +2 dB uses remaining +2 dB headroom on Left -> L=+12, R=0
        val s1 = controller.nudgeBalance(BalanceDirection.LEFT_QUIETER, stepDb = 2f)
        assertEquals(12f, s1.gains[0].leftDb, 0.01f)
        assertEquals(0f, s1.gains[0].rightDb, 0.01f)

        // Next +2 dB cannot raise Left past +12 dB, so it lowers Right by 2 dB -> L=+12, R=-2
        val s2 = controller.nudgeBalance(BalanceDirection.LEFT_QUIETER, stepDb = 2f)
        assertEquals(12f, s2.gains[0].leftDb, 0.01f)
        assertEquals(-2f, s2.gains[0].rightDb, 0.01f)
    }

    @Test
    fun nudgeToneLevel_preservesLeftRightDifference_evenAtRails() {
        val controller = CalibrationController()
        controller.start(
            leftFreqs = sampleFreqs,
            rightFreqs = sampleFreqs,
            initialGains = listOf(ToneGainDb(leftDb = 11f, rightDb = 3f), ToneGainDb(), ToneGainDb(), ToneGainDb())
        )
        // Advance to EQUALIZE_TONES
        repeat(4) { controller.nextStep() }
        assertEquals(CalibrationPhase.EQUALIZE_TONES, controller.currentState().phase)

        // Nudge +4 dB: Left only has +1 dB room to +12 dB rail, so both move +1 dB -> L=12, R=4 (diff still 8 dB)
        val afterUp = controller.nudgeToneLevel(4f)
        assertEquals(12f, afterUp.gains[0].leftDb, 0.01f)
        assertEquals(4f, afterUp.gains[0].rightDb, 0.01f)
        assertEquals(8f, afterUp.gains[0].leftDb - afterUp.gains[0].rightDb, 0.01f)
    }

    @Test
    fun stageNavigation_walksThroughAllTonesAndEqualizePhase() {
        val controller = CalibrationController()
        val s0 = controller.start(sampleFreqs, sampleFreqs, List(4) { ToneGainDb() })
        assertTrue(s0.isActive)
        assertEquals(CalibrationPhase.LR_BALANCE, s0.phase)
        assertEquals(0, s0.toneIndex)
        assertEquals(EarChannel.LEFT, s0.listeningEar)

        val s1 = controller.nextStep()
        assertEquals(1, s1.toneIndex)
        val s2 = controller.nextStep()
        assertEquals(2, s2.toneIndex)
        val s3 = controller.nextStep()
        assertEquals(3, s3.toneIndex)

        val sEq = controller.nextStep()
        assertEquals(CalibrationPhase.EQUALIZE_TONES, sEq.phase)
        assertEquals(0, sEq.toneIndex)
        assertEquals(EarChannel.BOTH, sEq.listeningEar)

        val backTo3 = controller.previousStep()
        assertEquals(CalibrationPhase.LR_BALANCE, backTo3.phase)
        assertEquals(3, backTo3.toneIndex)
    }

    @Test
    fun setStepDb_changesFineBalanceStepTo1Db() {
        val controller = CalibrationController()
        controller.start(sampleFreqs, sampleFreqs, List(4) { ToneGainDb() })
        controller.setStepDb(1f)
        val after = controller.nudgeBalance(BalanceDirection.LEFT_QUIETER)
        assertEquals(1f, after.gains[0].leftDb, 0.01f)
        assertEquals(0f, after.gains[0].rightDb, 0.01f)
    }
}
