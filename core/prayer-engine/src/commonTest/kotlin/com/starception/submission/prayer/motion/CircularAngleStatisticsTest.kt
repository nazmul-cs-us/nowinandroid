package com.starception.submission.prayer.motion

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CircularAngleStatisticsTest {
    @Test fun branchCrossingIsASmallSpreadNotAFullRotation() {
        val stats = CircularAngleStatistics.calculate(doubleArrayOf(178.0, 179.0, -180.0, -179.0, -178.0))
        assertEquals(4.0, stats.rangeDegrees, 1e-9)
        assertEquals(2.0, stats.varianceDegreesSquared, 1e-9)
        assertEquals(180.0, abs(stats.meanDegrees), 1e-9)
    }

    @Test fun equivalentRepresentationsAndConstantAnglesHaveZeroSpread() {
        val stats = CircularAngleStatistics.calculate(doubleArrayOf(-180.0, 180.0, 540.0))
        assertEquals(0.0, stats.rangeDegrees, 1e-9)
        assertEquals(0.0, stats.varianceDegreesSquared, 1e-9)
    }

    @Test fun ordinaryAnglesRetainTheirPhysicalVariance() {
        val stats = CircularAngleStatistics.calculate(doubleArrayOf(8.0, 9.0, 10.0, 11.0, 12.0))
        assertEquals(10.0, stats.meanDegrees, 1e-9)
        assertEquals(2.0, stats.varianceDegreesSquared, 1e-9)
        assertEquals(4.0, stats.rangeDegrees, 1e-9)
        assertTrue(CircularAngleStatistics.calculate(doubleArrayOf(90.0, -90.0)).meanDegrees.isFinite())
    }

    @Test fun invalidInputIsRejected() {
        assertFailsWith<IllegalArgumentException> { CircularAngleStatistics.calculate(doubleArrayOf()) }
        assertFailsWith<IllegalArgumentException> { CircularAngleStatistics.calculate(doubleArrayOf(Double.NaN)) }
    }
}
