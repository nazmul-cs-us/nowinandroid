package com.starception.submission.prayer.motion

import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Synthetic holds based on derived log directions, not a raw sensor replay. */
class RelativeSalahContinuationTest {
    private class Session(val rotate: (DoubleArray) -> DoubleArray = { it }) {
        val detector = RelativeSalahMotionDetector()
        var time = 1_000L

        fun hold(x: Double, y: Double, z: Double, seconds: Double = 1.5) {
            val scale = 9.8 / sqrt(x * x + y * y + z * z)
            val direction = rotate(doubleArrayOf(x * scale, y * scale, z * scale))
            repeat((seconds * 10).toInt()) {
                detector.detect(time, direction[0], direction[1], direction[2], .02)
                time += 100
            }
        }

        fun firstCycle() {
            hold(-4.16, -8.8, .73)
            hold(-3.21, -9.22, .26)
            hold(-3.86, -8.95, .70)
            hold(.56, -9.72, -.81)
            hold(-8.56, -2.51, -3.9)
            hold(.33, -9.64, -1.52)
            assertEquals(1, detector.completedCycles)
        }
    }

    @Test fun smallButDistinctContinuationBowAndReturnDoNotLoseTheSecondCycle() {
        val s = Session()
        s.firstCycle()
        s.hold(-.3364, -.9402, .0542, 28.0)
        s.hold(-.3150, -.9486, .0298, 6.0)
        s.hold(-.3863, -.9220, .0271)
        s.hold(.1826, -.9803, -.0755, 5.0)
        s.hold(-.7911, -.3265, -.5173, 3.0)
        s.hold(.1742, -.9744, -.1422, 8.0)
        assertEquals(2, s.detector.completedCycles)
    }

    @Test fun continuationCarriesCountAcrossLateralStandingAndReturnDrift() {
        val s = Session()
        s.firstCycle()
        // A later standing frame is about 12 degrees sideways from the previous
        // return, while remaining distinct from both learned floor families.
        s.hold(-.1764, -.9824, .0618, 18.0)
        s.hold(-.2343, -.9720, .0170, 5.0)
        s.hold(-.1217, -.9919, .0363, 2.0)
        s.hold(.1787, -.9831, -.0395, 4.0)
        s.hold(-.7926, -.3392, -.5067, 3.0)
        s.hold(.0652, -.9799, -.1887, 7.0)
        assertEquals(2, s.detector.completedCycles)

        s.hold(-.2211, -.9731, .0645, 18.0)
        s.hold(-.3162, -.9487, .0067, 4.0)
        // This distinct return is farther from the old standing frame, not
        // closer. It must still precede two separate floor holds and a sit.
        s.hold(-.3585, -.9330, .0334)
        s.hold(-.0842, -.9964, -.0104, 4.0)
        s.hold(-.6716, -.1130, -.7323, 3.0)
        s.hold(-.0824, -.9892, -.1215, 6.0)
        assertEquals(3, s.detector.completedCycles)
    }

    @Test fun aHeldShallowBowCannotAlsoBecomeItsOwnReturnAndConfirmAnotherCycle() {
        val s = Session()
        s.firstCycle()
        s.hold(-.3364, -.9402, .0542, 10.0)
        s.hold(-.3150, -.9486, .0298, 10.0)
        s.hold(.1826, -.9803, -.0755, 5.0)
        s.hold(-.7911, -.3265, -.5173, 3.0)
        s.hold(.1742, -.9744, -.1422, 8.0)
        assertEquals(1, s.detector.completedCycles)
    }

    @Test fun floorMovementsWithoutANewBowAndReturnCannotIncrementAnExistingPrayer() {
        val s = Session()
        s.firstCycle()
        repeat(4) {
            s.hold(.1826, -.9803, -.0755, 5.0)
            s.hold(-.7911, -.3265, -.5173, 3.0)
            s.hold(.1742, -.9744, -.1422, 8.0)
        }
        assertEquals(1, s.detector.completedCycles)
    }

    @Test fun allThreeContinuationMotifsRetainOneFourCycleSessionAcrossFixedRotations() {
        for (rotation in listOf<(DoubleArray) -> DoubleArray>(
            { it }, { doubleArrayOf(-it[0], it[1], -it[2]) },
            { doubleArrayOf(it[2], it[0], it[1]) }, { doubleArrayOf(-it[1], it[0], it[2]) },
        )) {
            val s = Session(rotation)
            s.firstCycle()
            s.hold(-.3364, -.9402, .0542, 28.0)
            s.hold(-.3150, -.9486, .0298, 6.0)
            s.hold(-.3863, -.9220, .0271)
            s.hold(.1826, -.9803, -.0755, 5.0)
            s.hold(-.7911, -.3265, -.5173, 3.0)
            s.hold(.1742, -.9744, -.1422, 8.0)
            s.hold(-.7911, -.3265, -.5173, 18.0)
            s.hold(-.1764, -.9824, .0618, 18.0)
            s.hold(-.2343, -.9720, .0170, 5.0)
            s.hold(-.1217, -.9919, .0363, 2.0)
            s.hold(.1787, -.9831, -.0395, 4.0)
            s.hold(-.7926, -.3392, -.5067, 3.0)
            s.hold(.0652, -.9799, -.1887, 7.0)
            s.hold(-.2211, -.9731, .0645, 18.0)
            s.hold(-.3162, -.9487, .0067, 4.0)
            s.hold(-.3585, -.9330, .0334)
            s.hold(-.0842, -.9964, -.0104, 4.0)
            s.hold(-.6716, -.1130, -.7323, 3.0)
            s.hold(-.0824, -.9892, -.1215, 6.0)
            assertEquals(4, s.detector.completedCycles)
            s.hold(-.6716, -.1130, -.7323, 60.0)
            assertEquals(4, s.detector.completedCycles)
        }
    }

    @Test fun aNewPrayerCannotUseTheMorePermissiveContinuationGateWithoutFirstConfirmingACycle() {
        val s = Session()
        repeat(3) {
            s.hold(-.3364, -.9402, .0542, 28.0)
            s.hold(-.3150, -.9486, .0298, 6.0)
            s.hold(-.3863, -.9220, .0271)
            s.hold(.1826, -.9803, -.0755, 5.0)
            s.hold(-.7911, -.3265, -.5173, 3.0)
            s.hold(.1742, -.9744, -.1422, 8.0)
        }
        assertEquals(0, s.detector.completedCycles)
    }

    @Test fun wobbleWithinALargerBowIsNotAcceptedAsTheUprightReturn() {
        val s = Session()
        s.firstCycle()
        s.hold(-4.16, -8.8, .73, 10.0)
        s.hold(-3.21, -9.22, .26, 3.0)
        s.hold(-3.3, -9.18, .0, 3.0)
        assertTrue(s.detector.diagnosticSummary().contains("relative_stage=RETURN"))
        assertEquals(1, s.detector.completedCycles)
    }

    @Test fun aSensorGapClearsLearnedContinuationFramesAndTheReducedBowGate() {
        val s = Session()
        s.firstCycle()
        s.time += 3_000
        s.hold(-.3364, -.9402, .0542, 28.0)
        s.hold(-.3150, -.9486, .0298, 6.0)
        s.hold(-.3863, -.9220, .0271)
        s.hold(.1826, -.9803, -.0755, 5.0)
        s.hold(-.7911, -.3265, -.5173, 3.0)
        s.hold(.1742, -.9744, -.1422, 8.0)
        assertEquals(0, s.detector.completedCycles)
    }
}
