package com.starception.submission.prayer.motion

import kotlin.test.Test
import kotlin.test.assertEquals

/** Representative holds from raw window means, not a replacement for raw replay. */
class RelativeSalahSmallInitialBowTest {
    @Test fun aLongUnconfirmedSetupTiltDoesNotBlockTheFirstActualCycle() {
        val d = RelativeSalahMotionDetector()
        var t = 1000L
        fun hold(x: Double, y: Double, z: Double, n: Int = 20) {
            val scale = 9.8 / kotlin.math.sqrt(x*x + y*y + z*z)
            repeat(n) { d.detect(t, x*scale, y*scale, z*scale, .02); t += 100 }
        }
        // Synthetic representative directions from the evening diagnostic log,
        // not original five-sample arrays or human-reviewed posture labels.
        hold(.219, -.972, -.082)
        hold(.121, -.992, .036)
        hold(.107, -.992, .062, 510)
        assertEquals(0, d.completedCycles)
        hold(.017, -.993, -.117)
        hold(.057, -.998, -.031)
        hold(.54, -.84, -.02)
        hold(-.65, -.61, -.453)
        hold(.454, -.881, -.135)
        assertEquals(1, d.completedCycles)
    }

    @Test fun aLegitimateLongBowCanStillReturnToItsOriginalStandingFrame() {
        val d = RelativeSalahMotionDetector()
        var t = 1000L
        fun hold(x: Double, y: Double, z: Double, n: Int = 20) {
            repeat(n) { d.detect(t, x, y, z, .02); t += 100 }
        }
        hold(-4.16, -8.8, .73)
        hold(-3.21, -9.22, .26, 300)
        hold(-3.86, -8.95, .70)
        hold(.56, -9.72, -.81)
        hold(-8.56, -2.51, -3.9)
        hold(.33, -9.64, -1.52)
        assertEquals(1, d.completedCycles)
    }

    @Test fun anEarlySidewaysReturnDoesNotHideTheLaterSettledStandingFrame() {
        val d = RelativeSalahMotionDetector()
        var t = 1000L
        fun hold(x: Double, y: Double, z: Double, windows: Int = 20): RelativeSalahMotionDetector.Posture? {
            var pose: RelativeSalahMotionDetector.Posture? = null
            repeat(windows) { pose = d.detect(t, x, y, z, .02); t += 100 }
            return pose
        }
        hold(-4.16, -8.8, .73); hold(-3.21, -9.22, .26); hold(-3.86, -8.95, .70)
        hold(.56, -9.72, -.81); hold(-8.56, -2.51, -3.9); hold(.33, -9.64, -1.52)
        assertEquals(1, d.completedCycles)
        hold(-3.166, -9.21, .62, 200)
        hold(-2.2, -9.5, -.22)
        hold(-1.5, -9.62, .15)
        hold(-1.95, -9.57, .05)
        assertEquals(RelativeSalahMotionDetector.Posture.UPRIGHT, hold(-3.85, -8.98, .3))
        hold(.9, -9.7, -.7); hold(-7.9, -3.0, -4.4); hold(.9, -9.65, -1.1)
        assertEquals(2, d.completedCycles)
    }

    @Test fun floorMovementCanBeLateralToTheBowButStillNeedsTwoSeparateProstrations() {
        val d = RelativeSalahMotionDetector()
        var t = 1000L
        fun hold(x: Double, y: Double, z: Double) {
            val scale = 9.8 / kotlin.math.sqrt(x*x + y*y + z*z)
            repeat(20) { d.detect(t, x*scale, y*scale, z*scale, .02); t += 100 }
        }
        hold(0.0, -9.8, 0.0)
        hold(-1.5, -9.5, -.4)
        hold(0.0, -9.8, 0.0)
        hold(4.0, -8.8, -.4)
        hold(-6.0, -5.0, -6.0)
        assertEquals(0, d.completedCycles)
        hold(4.0, -8.8, -1.0)
        assertEquals(1, d.completedCycles)
    }

    @Test fun aSmallInitialBowStillRequiresAReturnAndTwoDistinctFloorHolds() {
        val detector = RelativeSalahMotionDetector()
        var time = 1000L
        fun hold(x: Double, y: Double, z: Double, windows: Int) {
            repeat(windows) { detector.detect(time, x, y, z, .02); time += 100 }
        }
        hold(-3.821, -8.980, .278, 580)
        hold(-3.887, -8.949, -.303, 48)
        assertEquals(0, detector.completedCycles)
        hold(-3.969, -8.916, .450, 13)
        hold(.718, -9.753, -.379, 44)
        hold(-7.614, -2.758, -5.400, 35)
        assertEquals(0, detector.completedCycles)
        hold(.793, -9.689, -1.052, 87)
        assertEquals(1, detector.completedCycles)
    }
}
