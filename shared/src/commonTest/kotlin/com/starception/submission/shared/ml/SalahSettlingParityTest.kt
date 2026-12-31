package com.starception.submission.shared.ml

import kotlin.test.*

class SalahSettlingParityTest {
    private class Session {
        val detector = AutomaticSalahRecognition()
        var time = 1000L
        val states = mutableListOf<SalahSequenceValidator.PrayerState>()
        fun feed(x: Float, y: Float, z: Float, n: Int = 15, spin: Float = 0f, vehicle: Boolean = false) {
            repeat(n) {
                val sample = SalahDataSample(time, "settling-parity", SalahPosture.NOT_PRAYING,
                    FloatArray(5) { x }, FloatArray(5) { y }, FloatArray(5) { z },
                    FloatArray(5) { spin }, FloatArray(5), FloatArray(5), 0f, 0f, 9.8f, spin)
                detector.process(sample, null, null, vehicle)?.let { states += it.validation.prayerState }
                time += 100
            }
        }
        fun bowAndReturn() { feed(-4.16f, -8.8f, .73f); feed(-3.21f, -9.22f, .26f); feed(-3.86f, -8.95f, .70f) }
        fun cycle() {
            bowAndReturn()
            feed(.56f, -9.72f, -.81f)
            feed(-8.56f, -2.51f, -3.9f)
            feed(.33f, -9.64f, -1.52f)
        }
        fun firstCycle() {
            cycle()
            assertEquals(1, detector.completedRakahs)
        }
    }

    @Test fun portablePathLetsAnActualFloorCandidateFinishSettling() {
        val s = Session(); s.firstCycle(); s.bowAndReturn()
        s.feed(.56f, -9.72f, -.81f, 97, spin = 1f); s.feed(.56f, -9.72f, -.81f)
        s.feed(-8.56f, -2.51f, -3.9f); s.feed(.33f, -9.64f, -1.52f)
        assertEquals(2, s.detector.completedRakahs)
        assertFalse(SalahSequenceValidator.PrayerState.COMPLETED in s.states)
    }

    @Test fun portablePathStillExpiresRepeatedUnstableCandidates() {
        val s = Session(); s.firstCycle(); s.bowAndReturn()
        s.feed(.56f, -9.72f, -.81f, 97, spin = 1f)
        repeat(20) { s.feed(.56f, -9.72f, -.81f, 2); s.feed(.56f, -9.72f, -.81f, 1, spin = 1f) }
        assertTrue(SalahSequenceValidator.PrayerState.COMPLETED in s.states)
        assertEquals(0, s.detector.completedRakahs)
    }

    @Test fun portableVehicleSuppressionDoesNotBecomeACompletedPrayer() {
        val s = Session(); s.firstCycle(); s.bowAndReturn()
        s.feed(.56f, -9.72f, -.81f, 97, spin = 1f); s.feed(.56f, -9.72f, -.81f, 3)
        s.feed(.56f, -9.72f, -.81f, 1, vehicle = true)
        assertEquals(0, s.detector.completedRakahs)
        assertEquals(SalahSequenceValidator.PrayerState.IDLE, s.states.last())
        assertFalse(SalahSequenceValidator.PrayerState.COMPLETED in s.states)
    }

    @Test fun briefUnclassifiedMotionAfterTwoCyclesDoesNotSplitTheThird() {
        val s = Session()
        repeat(2) { s.cycle() }
        assertEquals(2, s.detector.completedRakahs)
        s.feed(-8.56f, -2.51f, -3.9f, 150, spin = 1f)
        s.cycle()
        assertEquals(3, s.detector.completedRakahs)
        assertFalse(SalahSequenceValidator.PrayerState.COMPLETED in s.states)
        s.feed(-8.56f, -2.51f, -3.9f, 620, spin = 1f)
        assertTrue(SalahSequenceValidator.PrayerState.COMPLETED in s.states)
    }
}
