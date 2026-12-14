package com.starception.submission.ml

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Exercises live preprocessing too, rather than feeding already-prepared JSONL windows only. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class SalahBufferedLiveInputTest {
    private data class Raw(val x: Float, val y: Float, val z: Float, val spin: Float = 0f)

    @Test fun continuousAndBatchedCallbacksCountFourCyclesWithHardwareTimeAndNoTargetSetting() {
        val raw = buildList {
            // A continuous background session before the prayer, including a
            // previously held phone and walking. The detector does not start fresh
            // merely because the known prayer fixture begins.
            repeat(250) { add(Raw(-3.5f, -9f, 1.2f)) }
            repeat(750) { add(Raw(-3.5f, -9f, 1.2f, 1f)) }
            repeat(4) {
                for (pose in listOf(Raw(-4.16f, -8.8f, .73f), Raw(-3.21f, -9.22f, .26f),
                    Raw(-3.86f, -8.95f, .70f), Raw(.56f, -9.72f, -.81f),
                    Raw(-8.56f, -2.51f, -3.9f), Raw(.33f, -9.64f, -1.52f))) {
                    repeat(80) { add(pose) }
                }
            }
        }
        for (batch in listOf(1, 10)) {
            val buffer = SalahSensorWindowBuffer()
            val detector = AutomaticSalahRecognition(true)
            val base = 1_000_000_000L
            var windows = 0
            var confirmed = false
            for (start in raw.indices step batch) {
                val end = minOf(start + batch, raw.size)
                val arrival = base + (end - 1) * 20_000_000L
                fun process(window: SalahSensorWindowBuffer.Window?) {
                    if (window == null) return
                    windows++
                    val result = detector.process(window.asSample(10_000L, base), SalahPosture.NOT_PRAYING, .99f)
                    if (result?.validation?.prayerState == SalahSequenceValidator.PrayerState.CONFIRMED) confirmed = true
                }
                // Android can dispatch a batch from one sensor before the other.
                for (i in start until end) {
                    val pose = raw[i]
                    process(buffer.addAccelerometer(base + i * 20_000_000L, pose.x, pose.y, pose.z, arrival))
                }
                for (i in start until end) {
                    val pose = raw[i]
                    process(buffer.addGyroscope(base + i * 20_000_000L, pose.spin, 0f, 0f, arrival))
                }
            }
            assertTrue(confirmed)
            assertEquals("Callback batching must not reset or speed up posture durations", 4, detector.completedRakahs)
            assertEquals(raw.size / 5, windows)
        }
    }
}
