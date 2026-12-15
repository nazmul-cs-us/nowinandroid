package com.starception.submission.shared.ml

import kotlin.test.*

class SalahParityTest {
    private fun sample(time: Long, x: Float, y: Float, z: Float, spin: Float = 0f) =
        SalahDataSample(time, "test", SalahPosture.NOT_PRAYING, FloatArray(5) { x }, FloatArray(5) { y },
            FloatArray(5) { z }, FloatArray(5) { spin }, FloatArray(5), FloatArray(5), 0f, 0f, 9.8f, spin)

    @Test fun automaticCoreCountsTwoThreeAndFourWithoutUsingATarget() {
        for (count in listOf(2, 3, 4)) for (mirror in listOf(false, true)) {
            val recognition = AutomaticSalahRecognition()
            var time = 1000L
            fun hold(x: Float, y: Float, z: Float, spin: Float = 0f) {
                repeat(15) {
                    recognition.process(sample(time, if (mirror) -x else x, y, if (mirror) -z else z, spin), SalahPosture.NOT_PRAYING, .99f)
                    time += 100
                }
            }
            repeat(count) {
                hold(-4.16f, -8.8f, .73f); hold(-3.21f, -9.22f, .26f); hold(-3.86f, -8.95f, .70f)
                hold(.56f, -9.72f, -.81f); hold(-8.56f, -2.51f, -3.9f); hold(.33f, -9.64f, -1.52f)
            }
            hold(-9.66f, -.28f, -1.09f)
            assertEquals(count, recognition.completedRakahs)
        }
    }

    @Test fun standingSittingAndWalkingDoNotConfirmPrayer() {
        val recognition = AutomaticSalahRecognition()
        var time = 1000L
        repeat(10) { phase -> repeat(20) {
            val row = if (phase % 2 == 0) sample(time, -4.4f, -8.7f, .45f) else sample(time, -8f, -2f, -5f, 1f)
            val result = recognition.process(row, SalahPosture.NOT_PRAYING, .99f)
            assertNotEquals(SalahSequenceValidator.PrayerState.CONFIRMED, result?.validation?.prayerState)
            time += 100
        } }
        assertEquals(0, recognition.completedRakahs)
    }

    @Test fun portableSessionRetainsLaterCyclesWithShallowBowsAndLateralPocketDrift() {
        val recognition = AutomaticSalahRecognition()
        var time = 1000L
        fun hold(x: Float, y: Float, z: Float, windows: Int = 15) {
            repeat(windows) {
                val result = recognition.process(sample(time, x, y, z), null, null)
                assertNotEquals(SalahSequenceValidator.PrayerState.COMPLETED, result?.validation?.prayerState)
                time += 100
            }
        }
        // Known ordered first-cycle fixture, followed by synthetic holds derived
        // from the later-cycle failure. This is not an iPhone hardware replay.
        hold(-4.16f, -8.8f, .73f); hold(-3.21f, -9.22f, .26f); hold(-3.86f, -8.95f, .70f)
        hold(.56f, -9.72f, -.81f); hold(-8.56f, -2.51f, -3.9f); hold(.33f, -9.64f, -1.52f)
        hold(-3.297f, -9.214f, .531f, 280); hold(-3.087f, -9.296f, .292f, 60)
        hold(-3.786f, -9.035f, .265f); hold(1.790f, -9.607f, -.739f, 50)
        hold(-7.753f, -3.200f, -5.069f, 30); hold(1.707f, -9.549f, -1.394f, 80)
        hold(-7.753f, -3.200f, -5.069f, 180)
        hold(-1.729f, -9.627f, .606f, 180); hold(-2.296f, -9.526f, .166f, 50)
        hold(-1.193f, -9.721f, .355f, 20); hold(1.751f, -9.635f, -.387f, 40)
        hold(-7.767f, -3.324f, -4.966f, 30); hold(.639f, -9.603f, -1.849f, 70)
        hold(-2.167f, -9.537f, .632f, 180); hold(-3.099f, -9.297f, .065f, 40)
        hold(-3.513f, -9.143f, .327f); hold(-.825f, -9.765f, -.102f, 40)
        hold(-6.581f, -1.108f, -7.176f, 30); hold(-.807f, -9.694f, -1.190f, 60)
        hold(-6.581f, -1.108f, -7.176f, 600)
        assertEquals(4, recognition.completedRakahs)
    }

    @Test fun coreMotionGravityIsConvertedToAndroidSpecificForceUnits() {
        assertEquals(9.80665f, SalahSensorWindowBuffer.coreMotionAcceleration(-1.0), .00001f)
        assertEquals(-9.80665f, SalahSensorWindowBuffer.coreMotionAcceleration(1.0), .00001f)
    }

    @Test fun batchedSensorCallbacksKeepHardwareTimeAndBoundedPairing() {
        val buffer = SalahSensorWindowBuffer(); val base = 1_000_000_000L
        val windows = mutableListOf<SalahSensorWindowBuffer.Window>()
        repeat(20) { i -> buffer.addAccelerometer(base + i * 20_000_000L, i.toFloat(), 0f, 9.8f, base + 380_000_000)?.let(windows::add) }
        repeat(20) { i -> buffer.addGyroscope(base + i * 20_000_000L, i.toFloat(), 0f, 0f, base + 380_000_000)?.let(windows::add) }
        assertEquals(4, windows.size)
        windows.forEach { assertContentEquals(it.accelX, it.gyroX) }
        assertEquals(listOf(100_000_000L, 100_000_000L, 100_000_000L), windows.zipWithNext().map { (a, b) -> b.sensorTimestampNs - a.sensorTimestampNs })
        val row = windows.first().asSample(10_000, base, "test")
        assertEquals(10_040L, row.timestamp); assertEquals("m_s2", row.sensorUnits)
        assertFalse(SalahSensorWindowBuffer.isCurrent(base, base + 800_000_000))
    }

    @Test fun canonicalExportRoundTripsAndLegacyRecordingsAreNotSilentlyConverted() {
        val row = sample(1000, -4f, -8f, 1f).copy(sessionId = "a\"b", labelSource = "motion_pattern", targetRakahCount = 3)
        val parsed = assertNotNull(parseSalahSampleLine(row.toJson()))
        assertEquals(row.sessionId, parsed.sessionId); assertEquals(3, parsed.targetRakahCount)
        assertContentEquals(row.accelX, parsed.accelX)
        assertFalse(parsed.humanReviewed); assertEquals("motion_pattern", parsed.labelSource)
        val legacy = """{"timestamp":1,"session_id":"old","posture":"QIYAM","accelX":[0,0,0,0,0],"accelY":[0,0,0,0,0],"accelZ":[-1,-1,-1,-1,-1],"gyroX":[0,0,0,0,0],"gyroY":[0,0,0,0,0],"gyroZ":[0,0,0,0,0],"pitch":0,"roll":0,"accelMagnitude":1,"gyroMagnitude":0}"""
        val old = assertNotNull(parseSalahSampleLine(legacy))
        assertEquals("legacy_unspecified", old.sensorUnits); assertEquals(1, old.schemaVersion)
        assertEquals(-1f, old.accelZ.first())
    }

    @Test fun stalledAndUnpairedInputCannotBuildUnboundedQueuesOrOldWindows() {
        val buffer = SalahSensorWindowBuffer(); val base = 1_000_000_000L
        repeat(100) { i -> buffer.addAccelerometer(base + i * 20_000_000L, 0f, 0f, 9.8f, base + i * 20_000_000L) }
        assertTrue(buffer.pendingAccel <= 32)
        assertEquals(0, buffer.pendingGyro)
        assertNull(buffer.addGyroscope(base, 0f, 0f, 0f, base + 3_000_000_000))
        assertTrue(buffer.staleSamples > 0)
        assertEquals(0, buffer.pendingAccel)
        assertNull(buffer.addAccelerometer(base + 4_000_000_000, Float.NaN, 0f, 0f, base + 4_000_000_000))
    }
}
