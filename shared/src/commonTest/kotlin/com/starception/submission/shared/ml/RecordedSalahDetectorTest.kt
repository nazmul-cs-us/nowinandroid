package com.starception.submission.shared.ml

import kotlin.math.*
import kotlin.test.*

class RecordedSalahDetectorTest {
    private val detector = RecordedSalahDetector()
    private var time = 10_000L
    private fun hold(degrees: Int) {
        val angle = degrees * PI / 180
        repeat(100) {
            detector.sample(time, sin(angle), cos(angle), 0.0)
            time += 20
        }
    }
    private fun cycle() = listOf(0, 14, 0, 28, -55, 28).forEach(::hold)

    @Test fun recoversDifferentCountsAcrossDisconnectedSessions() {
        for (count in 2..4) {
            repeat(count) { cycle() }
            hold(-55)
            time += 600_000
        }
        assertEquals(listOf(2, 3, 4), detector.finish().map { it.rakahs })
        assertTrue(detector.finish().isEmpty())
    }
    @Test fun rejectsMissingSitIncompleteAndUnrelatedMovement() {
        repeat(3) { listOf(0, 14, 0, 28, 28, 0).forEach(::hold) }
        time += 30_000
        cycle()
        hold(-55)
        time += 30_000
        repeat(2) { cycle() }
        assertTrue(detector.finish().isEmpty())
    }
    @Test fun neverJoinsPartialCyclesAcrossSampleOutages() {
        repeat(3) {
            hold(0); hold(15); hold(0)
            time += 5_000
            hold(30); hold(-55); hold(30)
        }
        hold(-55)
        assertTrue(detector.finish().isEmpty())
    }

    @Test fun shallowBowAndDistinctReturnSurviveHoldMerging() {
        repeat(2) { listOf(0, 5, 0, 28, -55, 28).forEach(::hold) }
        hold(-55)
        assertEquals(listOf(2), detector.finish().map { it.rakahs })
    }

    @Test fun smallStandingDriftIsNotABow() {
        repeat(2) { listOf(0, 3, 0, 28, -55, 28).forEach(::hold) }
        hold(-55)
        assertTrue(detector.finish().isEmpty())
    }
}
