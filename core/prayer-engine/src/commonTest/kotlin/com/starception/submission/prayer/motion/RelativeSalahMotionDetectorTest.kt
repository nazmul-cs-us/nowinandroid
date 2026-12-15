package com.starception.submission.prayer.motion

import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RelativeSalahMotionDetectorTest {
    private class Session(val rotate: (DoubleArray) -> DoubleArray = { it }) {
        val detector = RelativeSalahMotionDetector()
        var time = 1_000L
        fun hold(x: Double, y: Double, z: Double, spin: Double = 0.0) {
            val v = rotate(doubleArrayOf(x, y, z))
            repeat(15) { detector.detect(time, v[0], v[1], v[2], spin); time += 100 }
        }
        fun cycle() {
            hold(-4.16, -8.8, .73)
            hold(-3.21, -9.22, .26)
            hold(-3.86, -8.95, .70)
            hold(.56, -9.72, -.81)
            hold(-8.56, -2.51, -3.9)
            hold(.33, -9.64, -1.52)
        }
    }

    @Test fun countsActualCyclesWithoutAnyRequestedCount() {
        for (count in 2..4) {
            val session = Session()
            repeat(count) { session.cycle() }
            session.hold(-9.66, -.28, -1.09)
            assertEquals(count, session.detector.completedCycles)
            assertTrue(session.detector.hasDetectedPrayer)
        }
    }

    @Test fun sameSequenceSurvivesArbitraryFixedPhoneRotationsIncludingUpsideDown() {
        for (x in listOf(0.0, .4, 1.57, 3.14)) for (y in listOf(0.0, .7, 2.1)) for (z in listOf(0.0, .9, 3.14)) {
            val session = Session { v ->
                val a = doubleArrayOf(v[0], cos(x)*v[1]-sin(x)*v[2], sin(x)*v[1]+cos(x)*v[2])
                val b = doubleArrayOf(cos(y)*a[0]+sin(y)*a[2], a[1], -sin(y)*a[0]+cos(y)*a[2])
                doubleArrayOf(cos(z)*b[0]-sin(z)*b[1], sin(z)*b[0]+cos(z)*b[1], b[2])
            }
            repeat(3) { session.cycle() }
            assertEquals(3, session.detector.completedCycles, "rotation $x $y $z")
        }
    }

    @Test fun aBowOrFirstProstrationAloneDoesNotConfirmPrayer() {
        val session = Session()
        session.hold(-4.16, -8.8, .73)
        session.hold(-3.21, -9.22, .26)
        session.hold(-3.86, -8.95, .70)
        session.hold(.56, -9.72, -.81)
        assertFalse(session.detector.hasDetectedPrayer)
        session.hold(.33, -9.64, -1.52)
        assertEquals(0, session.detector.completedCycles)
    }

    @Test fun standingDeskSittingBendingAndWalkingDoNotCompleteAnOrderedCycle() {
        val session = Session()
        repeat(10) {
            session.hold(-4.16, -8.8, .73)
            session.hold(-3.21, -9.22, .26)
            session.hold(-4.16, -8.8, .73)
            session.hold(-8.56, -2.51, -3.9)
            session.hold(-4.16, -8.8, .73, spin = 1.0)
            session.hold(0.0, 0.0, 9.8)
        }
        assertFalse(session.detector.hasDetectedPrayer)
        assertEquals(0, session.detector.completedCycles)
    }

    @Test fun aSensorGapCannotJoinTwoHalvesOfACycle() {
        val session = Session()
        session.hold(-4.16, -8.8, .73)
        session.hold(-3.21, -9.22, .26)
        session.hold(-3.86, -8.95, .70)
        session.hold(.56, -9.72, -.81)
        session.hold(-8.56, -2.51, -3.9)
        session.time += 3_000
        session.hold(.33, -9.64, -1.52)
        assertEquals(0, session.detector.completedCycles)
    }

    @Test fun briefReturnToUprightAllowsLowSpinPocketWobble() {
        val session = Session()
        session.hold(-4.0, -8.9, .44)
        session.hold(-3.4, -9.14, -.38)
        repeat(18) { i ->
            val x = -3.8 + if (i % 3 == 0) .5 else -.2
            session.detector.detect(session.time, x, -9.0, .7, .15)
            session.time += 100
        }
        session.hold(.63, -9.75, -.47)
        session.hold(-7.97, -2.48, -5.0)
        session.hold(.80, -9.71, -.88)
        assertEquals(1, session.detector.completedCycles)
    }

    @Test fun anUnconfirmedOldBowCannotJoinUnrelatedLaterActivity() {
        val session = Session()
        session.hold(-4.16, -8.8, .73)
        session.hold(-3.21, -9.22, .26)
        repeat(90) { session.hold(-4.16, -8.8, .73) }
        session.hold(.56, -9.72, -.81)
        session.hold(-8.56, -2.51, -3.9)
        session.hold(.33, -9.64, -1.52)
        assertEquals(0, session.detector.completedCycles)
        assertFalse(session.detector.hasDetectedPrayer)
    }

    @Test fun automaticallyReacquiresAfterThePhoneIsHeldThenPocketed() {
        val session = Session()
        repeat(2) { session.hold(0.0, 0.0, 9.8) }
        repeat(2) { session.hold(1.7, 0.0, 9.65) }
        assertTrue(session.detector.hasOrderedBow)
        repeat(3) { session.hold(-4.16, -8.8, .73) }
        assertFalse(session.detector.hasOrderedBow)
        repeat(3) { session.cycle() }
        assertEquals(3, session.detector.completedCycles)
    }

    @Test fun aLateralUprightReturnDoesNotLoseTheThirdCycleOrRestartTheFourth() {
        // Regression ranges from the new recorded failure. No requested count or
        // saved posture label is passed to the detector.
        val session = Session()
        repeat(2) { session.cycle() }
        session.hold(-3.7, -9.0, .55)
        session.hold(-2.2, -9.5, -.08)
        session.hold(-2.5, -9.4, 1.0)
        session.hold(-.6, -9.56, -1.85)
        session.hold(-6.1, -3.68, -6.74)
        session.hold(-.9, -9.24, -2.99)
        assertEquals(3, session.detector.completedCycles)
        session.hold(-6.1, -3.68, -6.74)
        session.hold(-3.1, -9.2, .6)
        session.hold(-1.9, -9.5, -.8)
        session.hold(-2.8, -9.3, .8)
        session.hold(-.5, -9.6, -1.4)
        session.hold(-6.5, -3.4, -6.4)
        session.hold(-.3, -9.6, -1.7)
        assertEquals(4, session.detector.completedCycles)
    }

    @Test fun skippingTheUprightReturnStillCannotCompleteACycle() {
        val session = Session()
        session.hold(-3.7, -9.0, .55)
        session.hold(-2.2, -9.5, -.08)
        session.hold(-.6, -9.56, -1.85)
        session.hold(-6.1, -3.68, -6.74)
        session.hold(-.9, -9.24, -2.99)
        assertEquals(0, session.detector.completedCycles)
        assertFalse(session.detector.hasDetectedPrayer)
    }

    @Test fun initialPocketSettlingDoesNotHideASubsequentSmallOrderedBow() {
        val session = Session()
        session.hold(2.5, -9.4, .55)
        repeat(3) { session.hold(2.6, -9.4, .85) }
        session.hold(2.0, -9.57, -.12)
        assertTrue(session.detector.hasOrderedBow)
        session.hold(2.5, -9.4, 1.1)
        session.hold(-.5, -9.7, -.8)
        session.hold(6.1, -3.7, -6.7)
        session.hold(-.3, -9.6, -1.3)
        assertEquals(1, session.detector.completedCycles)
    }

    @Test fun aSlowBowIsNotContinuouslyLearnedAwayAsUprightDrift() {
        val session = Session()
        repeat(3) { session.hold(-4.16, -8.8, .73) }
        repeat(60) { i ->
            val fraction = (i + 1) / 60.0
            session.detector.detect(session.time,
                -4.16 + fraction * .95, -8.8 - fraction * .42, .73 - fraction * .47, .03)
            session.time += 100
        }
        session.hold(-3.21, -9.22, .26)
        assertTrue(session.detector.hasOrderedBow)
        assertEquals(0, session.detector.completedCycles)
    }

    @Test fun aSingleHeldPhoneTiltCannotCountAsBothProstrationsAndTheInterveningSit() {
        val session = Session()
        session.hold(0.0, 0.0, 9.8)
        session.hold(0.0, 2.04, 9.59)
        session.hold(0.0, 0.0, 9.8)
        // Synthetic regression for the logged driving failure: a held phone
        // near 44 degrees satisfied overlapping floor-pose regions. There is
        // no separate sitting/second-prostration movement in this input.
        repeat(5) { session.hold(0.0, 6.81, 7.05) }
        assertEquals(0, session.detector.completedCycles)
        assertFalse(session.detector.hasDetectedPrayer)
    }
}
