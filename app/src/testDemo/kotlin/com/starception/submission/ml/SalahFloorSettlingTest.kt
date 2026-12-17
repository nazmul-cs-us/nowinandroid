package com.starception.submission.ml

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class SalahFloorSettlingTest {
    private class Session {
        val detector = AutomaticSalahRecognition(true)
        var time = 1000L
        val results = mutableListOf<AutomaticSalahRecognition.Result>()
        fun feed(x: Float, y: Float, z: Float, windows: Int = 15, spin: Float = 0f, vehicle: Boolean = false) {
            repeat(windows) {
                val sample = SalahDataSample(time, "settling-test", SalahPosture.NOT_PRAYING,
                    FloatArray(5) { x }, FloatArray(5) { y }, FloatArray(5) { z },
                    FloatArray(5) { spin }, FloatArray(5), FloatArray(5), 0f, 0f, 9.8f, spin)
                detector.process(sample, null, null, vehicle)?.let(results::add)
                time += 100
            }
        }
        fun bowAndReturn() {
            feed(-4.16f, -8.8f, .73f); feed(-3.21f, -9.22f, .26f); feed(-3.86f, -8.95f, .70f)
        }
        fun firstCycle() {
            bowAndReturn(); feed(.56f, -9.72f, -.81f); feed(-8.56f, -2.51f, -3.9f); feed(.33f, -9.64f, -1.52f)
            assertEquals(1, detector.completedRakahs)
        }
    }

    @Test fun aKnownFloorHoldCanFinishSettlingAcrossTheEvidenceDeadline() {
        val s = Session(); s.firstCycle(); s.bowAndReturn()
        s.feed(.56f, -9.72f, -.81f, 97, spin = 1f)
        s.feed(.56f, -9.72f, -.81f)
        s.feed(-8.56f, -2.51f, -3.9f); s.feed(.33f, -9.64f, -1.52f)
        assertEquals(2, s.detector.completedRakahs)
        assertFalse(s.results.any { it.validation.prayerState == SalahSequenceValidator.PrayerState.COMPLETED })
    }

    @Test fun repeatedUnstableFloorCandidatesCannotExtendTheGraceIndefinitely() {
        val s = Session(); s.firstCycle(); s.bowAndReturn()
        s.feed(.56f, -9.72f, -.81f, 97, spin = 1f)
        repeat(20) { s.feed(.56f, -9.72f, -.81f, 2); s.feed(.56f, -9.72f, -.81f, 1, spin = 1f) }
        assertTrue(s.results.any { it.validation.prayerState == SalahSequenceValidator.PrayerState.COMPLETED && it.validation.rakahCount == 1 })
        assertEquals(0, s.detector.completedRakahs)
    }

    @Test fun aVehicleVetoStillAbortsAPendingFloorWithoutCompletion() {
        val s = Session(); s.firstCycle(); s.bowAndReturn()
        s.feed(.56f, -9.72f, -.81f, 97, spin = 1f); s.feed(.56f, -9.72f, -.81f, 3)
        s.feed(.56f, -9.72f, -.81f, 1, vehicle = true)
        assertEquals("vehicle_suppressed", s.results.last().labelSource)
        assertEquals(0, s.detector.completedRakahs)
        assertFalse(s.results.any { it.validation.prayerState == SalahSequenceValidator.PrayerState.COMPLETED })
    }
}
