package com.tonereset.app.audio

import kotlin.random.Random

/**
 * State machine for Acoustic CR Neuromodulation's M-ON / N-OFF cycle cadence
 * (default 3 ON cycles of 4 randomized tones, followed by 2 silent OFF cycles).
 */
class CrSequenceGenerator(
    private val random: Random = Random.Default
) {
    data class SlotEvent(
        val toneIndex: Int, // 0..3 during ON, -1 during OFF
        val isOnPhase: Boolean,
        val phaseCycleNumber: Int,
        val totalPhaseCycles: Int
    )

    private var onCycles: Int = 3
    private var offCycles: Int = 2
    private var isOnPhase: Boolean = true
    private var cycleInPhase: Int = 0
    private var slotInCycle: Int = 0
    private var currentOrder: IntArray = intArrayOf(0, 1, 2, 3)
    private var lastToneIndex: Int = -1

    init {
        shuffleCycleOrder()
    }

    fun configure(onCycles: Int, offCycles: Int) {
        this.onCycles = onCycles.coerceIn(1, 6)
        this.offCycles = offCycles.coerceIn(1, 6)
    }

    fun reset() {
        isOnPhase = true
        cycleInPhase = 0
        slotInCycle = 0
        lastToneIndex = -1
        shuffleCycleOrder()
    }

    fun nextSlot(): SlotEvent {
        val event = if (isOnPhase) {
            val tone = currentOrder[slotInCycle]
            lastToneIndex = tone
            SlotEvent(
                toneIndex = tone,
                isOnPhase = true,
                phaseCycleNumber = cycleInPhase + 1,
                totalPhaseCycles = onCycles
            )
        } else {
            SlotEvent(
                toneIndex = -1,
                isOnPhase = false,
                phaseCycleNumber = cycleInPhase + 1,
                totalPhaseCycles = offCycles
            )
        }

        slotInCycle++
        if (slotInCycle >= 4) {
            slotInCycle = 0
            cycleInPhase++
            if (isOnPhase && cycleInPhase >= onCycles) {
                isOnPhase = false
                cycleInPhase = 0
            } else if (!isOnPhase && cycleInPhase >= offCycles) {
                isOnPhase = true
                cycleInPhase = 0
            }
            if (isOnPhase) {
                shuffleCycleOrder()
            }
        }
        return event
    }

    private fun shuffleCycleOrder() {
        val pool = mutableListOf(0, 1, 2, 3)
        pool.shuffle(random)
        // Avoid immediate back-to-back tone repeat across cycle boundaries
        if (lastToneIndex in 0..3 && pool[0] == lastToneIndex) {
            val swapIdx = 1 + random.nextInt(3)
            val tmp = pool[0]
            pool[0] = pool[swapIdx]
            pool[swapIdx] = tmp
        }
        for (i in 0 until 4) {
            currentOrder[i] = pool[i]
        }
    }
}
