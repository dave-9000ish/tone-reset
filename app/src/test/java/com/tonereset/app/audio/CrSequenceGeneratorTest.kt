package com.tonereset.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CrSequenceGeneratorTest {

    @Test
    fun sequenceFollows3On2OffCadenceWithValidPermutationsAndNoBoundaryRepeat() {
        val gen = CrSequenceGenerator(Random(42))
        gen.configure(onCycles = 3, offCycles = 2)

        var lastOnTone = -1
        repeat(20) { // 20 full 5-cycle blocks = 100 cycles
            // 3 ON cycles
            repeat(3) { cycleIdx ->
                val tonesInCycle = mutableListOf<Int>()
                repeat(4) {
                    val ev = gen.nextSlot()
                    assertTrue(ev.isOnPhase)
                    assertEquals(cycleIdx + 1, ev.phaseCycleNumber)
                    assertEquals(3, ev.totalPhaseCycles)
                    assertTrue(ev.toneIndex in 0..3)
                    tonesInCycle.add(ev.toneIndex)
                }
                assertEquals(setOf(0, 1, 2, 3), tonesInCycle.toSet())
                if (lastOnTone != -1 && cycleIdx > 0) {
                    assertNotEquals(lastOnTone, tonesInCycle.first())
                }
                lastOnTone = tonesInCycle.last()
            }

            // 2 OFF cycles
            repeat(2) { cycleIdx ->
                repeat(4) {
                    val ev = gen.nextSlot()
                    assertFalse(ev.isOnPhase)
                    assertEquals(cycleIdx + 1, ev.phaseCycleNumber)
                    assertEquals(2, ev.totalPhaseCycles)
                    assertEquals(-1, ev.toneIndex)
                }
            }
        }
    }
}
