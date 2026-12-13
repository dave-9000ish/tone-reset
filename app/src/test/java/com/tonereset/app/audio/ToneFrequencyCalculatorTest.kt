package com.tonereset.app.audio

import com.tonereset.app.model.SpacingModel
import com.tonereset.app.model.ToneGainDb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToneFrequencyCalculatorTest {

    @Test
    fun classicTass2012_at6000Hz_producesExactRatios() {
        val freqs = ToneFrequencyCalculator.calculateCrFrequencies(
            tinnitusFreqHz = 6000f,
            spacing = SpacingModel.CLASSIC_TASS_2012
        )
        assertEquals(4, freqs.size)
        assertEquals(4596f, freqs[0], 0.5f)
        assertEquals(5400f, freqs[1], 0.5f)
        assertEquals(6600f, freqs[2], 0.5f)
        assertEquals(8400f, freqs[3], 0.5f)
    }

    @Test
    fun erbTass2019_at6000Hz_isStrictlyAscendingAndSymmetricInErbSpace() {
        val fT = 6000f
        val freqs = ToneFrequencyCalculator.calculateCrFrequencies(
            tinnitusFreqHz = fT,
            spacing = SpacingModel.ERB_TASS_2019
        )
        assertEquals(4, freqs.size)
        assertTrue(freqs[0] < freqs[1])
        assertTrue(freqs[1] < fT)
        assertTrue(fT < freqs[2])
        assertTrue(freqs[2] < freqs[3])

        val eT = ToneFrequencyCalculator.hzToErbNumber(fT.toDouble())
        val e1 = ToneFrequencyCalculator.hzToErbNumber(freqs[0].toDouble())
        val e2 = ToneFrequencyCalculator.hzToErbNumber(freqs[1].toDouble())
        val e3 = ToneFrequencyCalculator.hzToErbNumber(freqs[2].toDouble())
        val e4 = ToneFrequencyCalculator.hzToErbNumber(freqs[3].toDouble())

        assertEquals(2.0, eT - e1, 0.01)
        assertEquals(1.0, eT - e2, 0.01)
        assertEquals(1.0, e3 - eT, 0.01)
        assertEquals(2.0, e4 - eT, 0.01)
    }

    @Test
    fun extremeInputs_stayClampedWithinAudibleSafeRange() {
        val low = ToneFrequencyCalculator.calculateCrFrequencies(200f, SpacingModel.CLASSIC_TASS_2012)
        val high = ToneFrequencyCalculator.calculateCrFrequencies(14000f, SpacingModel.CLASSIC_TASS_2012)
        assertTrue(low.all { it in 200f..16000f })
        assertTrue(high.all { it in 200f..16000f })
    }

    @Test
    fun audiogramPresetGains_boostsLeftHighFreqsAndStaysBounded() {
        val freqs = ToneFrequencyCalculator.calculateCrFrequencies(6000f, SpacingModel.CLASSIC_TASS_2012)
        val gains = ToneFrequencyCalculator.audiogramPresetGains(freqs)
        assertEquals(4, gains.size)
        gains.forEach { g ->
            assertTrue(g.leftDb > g.rightDb)
            assertTrue(g.leftDb in ToneGainDb.MIN_GAIN_DB..ToneGainDb.MAX_GAIN_DB)
            assertTrue(g.rightDb in ToneGainDb.MIN_GAIN_DB..ToneGainDb.MAX_GAIN_DB)
        }
    }
}
