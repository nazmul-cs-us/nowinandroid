package com.starception.submission.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrontPocketSalahDetectorTest {
    private class Session(target: Int) {
        val detector = FrontPocketSalahDetector(target)
        private var timestamp = 1_000L

        fun hold(x: Float, y: Float, z: Float, spin: Float = 0f): SalahPosture? {
            var last: SalahPosture? = null
            repeat(12) {
                val sample = SalahDataSample(
                    timestamp = timestamp,
                    sessionId = "test",
                    posture = SalahPosture.NOT_PRAYING,
                    accelX = floatArrayOf(x),
                    accelY = floatArrayOf(y),
                    accelZ = floatArrayOf(z),
                    gyroX = floatArrayOf(spin),
                    gyroY = floatArrayOf(0f),
                    gyroZ = floatArrayOf(0f),
                    pitch = 0f,
                    roll = 0f,
                    accelMagnitude = 0f,
                    gyroMagnitude = 0f,
                )
                timestamp += 100
                last = detector.detect(sample)
            }
            return last
        }

        fun stand() = hold(-3.2f, -9.2f, .4f)
        fun bow() = hold(-3.5f, -9f, -1.2f)
        fun prostrate(spin: Float = 0f) = hold(1.5f, -9.6f, -.8f, spin)
        fun sit() = hold(-7.5f, -3f, -5.4f)
        fun gap() { timestamp += 3_000L }
    }

    @Test fun countsEachCompletedCycleWithoutUsingTheTargetAsTheCount() {
        val session = Session(target = 3)
        repeat(4) { index ->
            assertEquals(SalahPosture.QIYAM, session.stand())
            assertEquals(SalahPosture.RUKU, session.bow())
            assertEquals(SalahPosture.QIYAM, session.stand())
            assertEquals(SalahPosture.SUJUD, session.prostrate())
            assertEquals(index, session.detector.completedRakahs)
            assertEquals(SalahPosture.JALSA, session.sit())
            assertEquals(SalahPosture.SUJUD, session.prostrate())
            assertEquals(index + 1, session.detector.completedRakahs)
            session.sit()
        }
    }

    @Test fun missingBowOrInterveningSitCannotCompleteACycle() {
        val session = Session(target = 3)
        session.stand()
        session.prostrate()
        session.sit()
        session.prostrate()
        assertEquals(0, session.detector.completedRakahs)
        assertFalse(session.detector.hasDetectedPrayer)

        session.bow()
        session.stand()
        session.prostrate(1f)
        assertEquals(0, session.detector.completedRakahs)
        assertFalse(session.detector.hasDetectedPrayer)
        session.prostrate()
        assertTrue(session.detector.hasDetectedPrayer)
        session.prostrate()
        assertEquals(0, session.detector.completedRakahs)
        session.sit()
        session.gap()
        session.prostrate()
        assertEquals(0, session.detector.completedRakahs)
    }
}
