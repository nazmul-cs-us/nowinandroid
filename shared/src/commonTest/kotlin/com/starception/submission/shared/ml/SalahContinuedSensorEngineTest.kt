package com.starception.submission.shared.ml

import kotlin.test.*

class SalahContinuedSensorEngineTest {
    private val base = 1_000_000_000L
    private fun window(engine: SalahContinuedSensorEngine, start: Long, arrival: Long? = null) {
        repeat(5) { index ->
            val t = start + index * 20_000_000
            engine.accelerometer(t, 0.0, 0.0, -1.0, arrival ?: t)
            engine.gyroscope(t, 0.0, 0.0, 0.0, arrival ?: t)
        }
    }

    @Test fun progressReflectsPairedFreshWindowsNotElapsedTimeOrOneSensor() {
        val engine = SalahContinuedSensorEngine(1000, base)
        repeat(100) { i -> engine.accelerometer(base + i * 20_000_000, 0.0, 0.0, -1.0, base + i * 20_000_000) }
        assertEquals(0L, engine.processedWindows)
        window(engine, base + 3_000_000_000)
        assertEquals(1L, engine.processedWindows)
        assertEquals(0, engine.observedRakahs)
    }

    @Test fun staleSamplesDoNotAdvanceProgressOrClaimFreshSensorHealth() {
        val engine = SalahContinuedSensorEngine(1000, base)
        window(engine, base, base + 2_000_000_000)
        assertEquals(0L, engine.processedWindows)
        assertEquals(0L, engine.lastWindowArrivalNs)
        assertTrue(engine.staleSamples > 0)
    }

    @Test fun returningFromSuspensionCannotHideAnInterruptedSensorTimeline() {
        val engine = SalahContinuedSensorEngine(1000, base)
        window(engine, base)
        window(engine, base + 4_000_000_000)
        assertNotNull(engine.failureMessage)
        assertEquals(1L, engine.processedWindows)
        window(engine, base + 4_100_000_000)
        assertEquals(1L, engine.processedWindows)
    }

    @Test fun validBatchedSamplesUseHardwareTimeAndCannotInventPrayerFromStillness() {
        val engine = SalahContinuedSensorEngine(1000, base)
        repeat(30) { i -> window(engine, base + i * 100_000_000L, base + i * 100_000_000L + 100_000_000L) }
        assertEquals(30L, engine.processedWindows)
        assertEquals(0, engine.observedRakahs)
        assertNull(engine.failureMessage)
    }
}
