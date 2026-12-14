package com.starception.submission.ml

import org.junit.Assert.*
import org.junit.Test

class SalahSensorWindowBufferTest {
    private val base = 1_000_000_000L
    private val step = 20_000_000L

    @Test fun normalFiftyHzSamplesProducePairedFivePointWindows() {
        val buffer = SalahSensorWindowBuffer()
        val windows = mutableListOf<SalahSensorWindowBuffer.Window>()
        repeat(20) { i ->
            val time = base + i * step
            buffer.addAccelerometer(time, i.toFloat(), 0f, 9.8f, time)?.let(windows::add)
            buffer.addGyroscope(time + 2_000_000, i.toFloat(), 0f, 0f, time + 2_000_000)?.let(windows::add)
        }
        assertEquals(4, windows.size)
        windows.forEach { assertArrayEquals(it.accelX, it.gyroX, 0f) }
        assertEquals(100_000_000, windows[1].sensorTimestampNs - windows[0].sensorTimestampNs)
        assertEquals(2_000_000, windows.first().centerSkewNs)
    }

    @Test fun aFasterSensorCannotBuildAnUnboundedOrStaleFifo() {
        val buffer = SalahSensorWindowBuffer()
        repeat(3000) { i ->
            val time = base + i * step
            buffer.addGyroscope(time, i.toFloat(), 0f, 0f, time)
        }
        assertTrue(buffer.pendingGyro <= 32)
        val windows = mutableListOf<SalahSensorWindowBuffer.Window>()
        repeat(20) { i ->
            val time = base + (3000 + i) * step
            buffer.addAccelerometer(time, (3000 + i).toFloat(), 0f, 9.8f, time)?.let(windows::add)
            buffer.addGyroscope(time + 1_000_000, (3000 + i).toFloat(), 0f, 0f, time + 1_000_000)?.let(windows::add)
        }
        assertTrue(windows.isNotEmpty())
        windows.forEach { assertArrayEquals(it.accelX, it.gyroX, 0f) }
        assertTrue(buffer.staleSamples > 0)
    }

    @Test fun batchedDeliveryStillUsesSensorTimeInsteadOfIdenticalCallbackWallTimes() {
        val buffer = SalahSensorWindowBuffer()
        val arrival = base + 380_000_000
        val windows = mutableListOf<SalahSensorWindowBuffer.Window>()
        repeat(20) { i -> buffer.addAccelerometer(base + i * step, i.toFloat(), 0f, 9.8f, arrival)?.let(windows::add) }
        repeat(20) { i -> buffer.addGyroscope(base + i * step, i.toFloat(), 0f, 0f, arrival)?.let(windows::add) }
        assertEquals(4, windows.size)
        assertEquals(4, windows.map { it.sensorTimestampNs }.distinct().size)
        assertEquals(listOf(100_000_000L, 100_000_000L, 100_000_000L),
            windows.zipWithNext().map { (a, b) -> b.sensorTimestampNs - a.sensorTimestampNs })
        assertEquals(10_040L, windows.first().asSample(10_000, base).timestamp)
    }

    @Test fun oldBatchesAndSlowUiRateWindowsCannotProduceLatePrayerEvidence() {
        val buffer = SalahSensorWindowBuffer()
        repeat(20) { i ->
            val time = base + i * step
            assertNull(buffer.addAccelerometer(time, 0f, 0f, 9.8f, time + 2_000_000_000))
            assertNull(buffer.addGyroscope(time, 0f, 0f, 0f, time + 2_000_000_000))
        }
        assertEquals(40L, buffer.staleSamples)
        buffer.reset()
        repeat(20) { i ->
            val time = base + i * 66_666_667L
            assertNull(buffer.addAccelerometer(time, 0f, 0f, 9.8f, time))
            assertNull(buffer.addGyroscope(time, 0f, 0f, 0f, time))
        }
    }

    @Test fun missingGyroAndInvalidNumbersCannotCreateAWindow() {
        val buffer = SalahSensorWindowBuffer()
        repeat(50) { i -> assertNull(buffer.addAccelerometer(base + i * step, 0f, 0f, 9.8f, base + i * step)) }
        assertNull(buffer.addGyroscope(base + 50 * step, Float.NaN, 0f, 0f, base + 50 * step))
        assertTrue(buffer.pendingAccel <= 32)
        assertEquals(0, buffer.pendingGyro)
    }

    @Test fun anInferenceThatFinishesTooLateMustNotChangeTheLiveActivity() {
        assertTrue(SalahSensorWindowBuffer.isCurrent(base, base + 50_000_000L))
        assertFalse(SalahSensorWindowBuffer.isCurrent(base, base + 800_000_000L))
        assertFalse(SalahSensorWindowBuffer.isCurrent(base, base - 1L))
    }
}
