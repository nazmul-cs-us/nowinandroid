package com.starception.submission.ml

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AutomaticSalahRecognitionTest {
    private class Session(val enabled: Boolean = true, val mirror: Boolean = false, val upsideDown: Boolean = false) {
        val detector = AutomaticSalahRecognition(enabled)
        var timestamp = 1_000L
        val results = mutableListOf<AutomaticSalahRecognition.Result>()

        fun hold(x: Float, y: Float, z: Float, spin: Float = 0f,
            model: SalahPosture? = SalahPosture.NOT_PRAYING): AutomaticSalahRecognition.Result? {
            repeat(15) {
                var ax = x; var ay = y; var az = z
                if (mirror) { ax = -ax; az = -az }
                if (upsideDown) { ax = -ax; ay = -ay }
                val sample = SalahDataSample(timestamp, "unit-test", SalahPosture.NOT_PRAYING,
                    FloatArray(5) { ax }, FloatArray(5) { ay }, FloatArray(5) { az },
                    FloatArray(5) { spin }, FloatArray(5), FloatArray(5), 0f, 0f, 9.8f, spin)
                detector.process(sample, model, model?.let { .95f })?.let(results::add)
                timestamp += 100
            }
            return results.lastOrNull()
        }

        fun cycle() {
            hold(-4.4f, -8.7f, .45f)
            hold(-3.25f, -9.21f, -.41f)
            hold(-4.26f, -8.77f, .46f)
            hold(.02f, -9.77f, -.57f)
            hold(-7.7f, -2.24f, -5.51f)
            hold(.82f, -9.7f, -.96f)
        }
        fun confirmed() = results.any { it.validation.prayerState == SalahSequenceValidator.PrayerState.CONFIRMED }
    }

    @Test fun sharedLivePathConfirmsAndCountsTwoCyclesEvenWhenTheModelKeepsSayingNotPraying() {
        val session = Session()
        repeat(2) { session.cycle() }
        val final = session.hold(-9.66f, -.28f, -1.09f)
        assertTrue(session.confirmed())
        assertEquals(2, final?.validation?.rakahCount)
        assertEquals(2, session.detector.completedRakahs)
        assertEquals(SalahPosture.TASHAHHUD, final?.posture)
        assertEquals("motion_pattern", final?.labelSource)
        assertNull("A motion estimate must not invent a model probability", final?.confidence)
    }

    @Test fun axisSignsAreInferredWithoutUserPocketSelection() {
        for (mirror in listOf(false, true)) for (upsideDown in listOf(false, true)) {
            val session = Session(mirror = mirror, upsideDown = upsideDown)
            repeat(2) { session.cycle() }
            assertTrue(session.confirmed())
            assertEquals(2, session.detector.completedRakahs)
        }
    }

    @Test fun ordinaryStandingChairSittingDeskRestAndWalkingDoNotConfirmPrayer() {
        val session = Session()
        repeat(8) {
            session.hold(-4.4f, -8.7f, .45f)
            session.hold(-7.7f, -2.24f, -5.51f)
            session.hold(0f, 0f, 9.8f)
            session.hold(-4.4f, -8.7f, .45f, spin = 1f)
        }
        assertFalse(session.confirmed())
        assertEquals(0, session.detector.completedRakahs)
    }

    @Test fun aBowWithoutReturningUprightOrTwoProstrationsWithoutSittingCannotCountACycle() {
        val session = Session()
        session.hold(-4.4f, -8.7f, .45f)
        session.hold(-3.25f, -9.21f, -.41f)
        session.hold(.02f, -9.77f, -.57f)
        assertFalse(session.confirmed())
        session.hold(-4.26f, -8.77f, .46f)
        session.hold(.02f, -9.77f, -.57f)
        session.hold(.82f, -9.7f, -.96f)
        assertEquals(0, session.detector.completedRakahs)
    }

    @Test fun featureCanRemainDisabledForTheUnchangedReleaseModelPath() {
        val session = Session(enabled = false)
        repeat(2) { session.cycle() }
        assertFalse(session.confirmed())
        assertEquals(0, session.detector.completedRakahs)
    }

    @Test fun existingModelConfirmationStillWorksWithoutThePatternFallback() {
        val session = Session(enabled = false)
        for (posture in listOf(SalahPosture.QIYAM, SalahPosture.RUKU, SalahPosture.QIYAM_RISING,
            SalahPosture.GOING_TO_SUJUD, SalahPosture.SUJUD, SalahPosture.JALSA, SalahPosture.SUJUD)) {
            session.hold(0f, 0f, 9.8f, model = posture)
        }
        assertTrue(session.confirmed())
        assertEquals("model_prediction", session.results.last().labelSource)
        assertEquals(.95f, session.results.last().confidence)
    }

    @Test fun anUnreliableModelCannotConfirmExperimentalPrayerWithoutAnOrderedMotionCycle() {
        val session = Session(enabled = true)
        for (posture in listOf(SalahPosture.QIYAM, SalahPosture.RUKU, SalahPosture.QIYAM_RISING,
            SalahPosture.GOING_TO_SUJUD, SalahPosture.SUJUD, SalahPosture.JALSA, SalahPosture.SUJUD)) {
            // The model claims a full prayer, but the phone has not moved.
            session.hold(0f, 0f, 9.8f, model = posture)
        }
        assertFalse(session.confirmed())
        assertEquals(0, session.detector.completedRakahs)
    }

    @Test fun experimentalConfirmationWaitsForBothProstrationsAndTheInterveningSit() {
        val session = Session()
        session.hold(-4.4f, -8.7f, .45f)
        session.hold(-3.25f, -9.21f, -.41f)
        session.hold(-4.26f, -8.77f, .46f)
        session.hold(.02f, -9.77f, -.57f)
        session.hold(-7.7f, -2.24f, -5.51f)
        assertFalse(session.confirmed())
        session.hold(.82f, -9.7f, -.96f)
        assertTrue(session.confirmed())
        assertEquals(1, session.detector.completedRakahs)
    }

    @Test fun puttingThePhoneDownEndsTheSessionInsteadOfRecalibratingTheDeskAsPrayer() {
        val session = Session()
        session.cycle()
        assertEquals(1, session.detector.completedRakahs)
        repeat(10) { session.hold(0f, 0f, 9.8f) }
        assertEquals(0, session.detector.completedRakahs)
        assertTrue(session.results.any { it.validation.prayerState == SalahSequenceValidator.PrayerState.COMPLETED && it.validation.rakahCount == 1 })
    }

    @Test fun vehicleContextVetoesEvenPrayerLookingSensorDataAndNeverEmitsCompletion() {
        val detector = AutomaticSalahRecognition(true)
        var time = 1_000L
        repeat(4) {
            for ((x, y, z) in listOf(Triple(-4.16f, -8.8f, .73f), Triple(-3.21f, -9.22f, .26f),
                Triple(-3.86f, -8.95f, .70f), Triple(.56f, -9.72f, -.81f),
                Triple(-8.56f, -2.51f, -3.9f), Triple(.33f, -9.64f, -1.52f))) {
                repeat(15) {
                    val sample = SalahDataSample(time, "vehicle", SalahPosture.NOT_PRAYING,
                        FloatArray(5) { x }, FloatArray(5) { y }, FloatArray(5) { z },
                        FloatArray(5), FloatArray(5), FloatArray(5), 0f, 0f, 9.8f, 0f)
                    val result = detector.process(sample, SalahPosture.SUJUD, .99f, vehicleSuppressed = true)
                    assertEquals(SalahSequenceValidator.PrayerState.IDLE, result?.validation?.prayerState)
                    assertEquals(0, detector.completedRakahs)
                    assertEquals("vehicle_suppressed", result?.labelSource)
                    time += 100
                }
            }
        }
    }

    @Test fun enteringVehicleContextAbortsAnActiveCandidateInsteadOfOfferingItAsCompletedPrayer() {
        val session = Session()
        session.cycle()
        val sample = SalahDataSample(session.timestamp, "vehicle", SalahPosture.NOT_PRAYING,
            FloatArray(5), FloatArray(5), FloatArray(5) { 9.8f }, FloatArray(5), FloatArray(5), FloatArray(5), 0f, 0f, 9.8f, 0f)
        val aborted = session.detector.process(sample, null, null, true)
        assertEquals(SalahSequenceValidator.PrayerState.IDLE, aborted?.validation?.prayerState)
        assertEquals(0, session.detector.completedRakahs)
    }

    @Test fun invalidSensorWindowsCannotAdvanceAPrayerEvenIfTheModelSuppliesAPosture() {
        val session = Session()
        session.cycle()
        val invalid = SalahDataSample(session.timestamp, "invalid", SalahPosture.SUJUD,
            FloatArray(0), FloatArray(0), FloatArray(0), FloatArray(0), FloatArray(0), FloatArray(0), 0f, 0f, 0f, 0f)
        val result = session.detector.process(invalid, SalahPosture.SUJUD, .99f)
        assertEquals(SalahSequenceValidator.PrayerState.COMPLETED, result?.validation?.prayerState)
        assertEquals(1, result?.validation?.rakahCount)
        assertEquals(0, session.detector.completedRakahs)
    }

    @Test fun aShallowerCombinedAxisBowDoesNotSplitAFourCycleSession() {
        val session = Session()
        repeat(4) {
            session.hold(-4.16f, -8.8f, .73f)
            session.hold(-3.21f, -9.22f, .26f)
            session.hold(-3.86f, -8.95f, .70f)
            session.hold(.56f, -9.72f, -.81f)
            session.hold(-8.56f, -2.51f, -3.9f)
            session.hold(.33f, -9.64f, -1.52f)
        }
        assertEquals(4, session.detector.completedRakahs)
        assertTrue(session.confirmed())
    }

    @Test fun lossOfStableEvidenceEndsTheMotionSessionAndADataGapCannotCompleteAnOldCycle() {
        val session = Session()
        session.cycle()
        repeat(9) { session.hold(-4.4f, -8.7f, .45f, spin = 1f) }
        assertTrue(session.results.any { it.validation.prayerState == SalahSequenceValidator.PrayerState.COMPLETED && it.validation.rakahCount == 1 })
        assertEquals(0, session.detector.completedRakahs)
        session.timestamp += 3_000
        session.hold(.82f, -9.7f, -.96f)
        assertEquals(0, session.detector.completedRakahs)
    }

    @Test fun aQuietFirstTashahhudAfterTwoCyclesCanContinueIntoTheThirdCycle() {
        val session = Session()
        repeat(2) { session.cycle() }
        assertEquals(2, session.detector.completedRakahs)

        // More than the ordinary 10-second evidence timeout, as when the first
        // sitting is prolonged before rising for rak'ah three.
        repeat(12) { session.hold(0f, 0f, 9.8f, spin = 1f) }
        assertFalse(session.results.any {
            it.validation.prayerState == SalahSequenceValidator.PrayerState.COMPLETED
        })
        assertEquals(2, session.detector.completedRakahs)

        session.cycle()
        assertEquals(3, session.detector.completedRakahs)
        assertFalse(session.results.any {
            it.validation.prayerState == SalahSequenceValidator.PrayerState.COMPLETED
        })
    }

    @Test fun aTwoCycleSessionStillCompletesAfterTheContinuationGracePeriod() {
        val session = Session()
        repeat(2) { session.cycle() }
        repeat(42) { session.hold(0f, 0f, 9.8f, spin = 1f) }

        val completion = session.results.lastOrNull {
            it.validation.prayerState == SalahSequenceValidator.PrayerState.COMPLETED
        }
        assertNotNull(completion)
        assertEquals(2, completion?.validation?.rakahCount)
        assertEquals(0, session.detector.completedRakahs)
    }

    @Test fun diagnosticsAreReadOnlyAndDoNotTurnMissingPredictionsIntoNegativeOrPrayerLabels() {
        val detector = AutomaticSalahRecognition(true)
        repeat(200) { index ->
            val sample = SalahDataSample(1000L + index * 100, "no-model-prediction", SalahPosture.NOT_PRAYING,
                FloatArray(5), FloatArray(5), FloatArray(5) { 9.8f },
                FloatArray(5), FloatArray(5), FloatArray(5), 0f, 0f, 9.8f, 0f)
            val result = detector.process(sample, null, null)
            assertNotEquals(SalahSequenceValidator.PrayerState.CONFIRMED, result?.validation?.prayerState)
            assertNull(result?.confidence)
            val before = detector.diagnosticSummary()
            repeat(3) { assertEquals(before, detector.diagnosticSummary()) }
            assertTrue(before.contains("relative_stage="))
            assertEquals(0, detector.completedRakahs)
        }
        val session = Session()
        repeat(3) {
            session.cycle()
            val before = session.detector.completedRakahs
            repeat(20) { session.detector.diagnosticSummary() }
            assertEquals(before, session.detector.completedRakahs)
        }
        assertEquals(3, session.detector.completedRakahs)
    }

    @Test fun aShallowContinuationBowDoesNotEndTheSessionDuringItsSecondFloorSequence() {
        val session = Session()
        session.cycle()
        repeat(20) { session.hold(-3.297f, -9.214f, .531f) }
        repeat(4) { session.hold(-3.087f, -9.296f, .292f) }
        session.hold(-3.786f, -9.035f, .265f)
        repeat(3) { session.hold(1.790f, -9.607f, -.739f) }
        repeat(2) { session.hold(-7.753f, -3.200f, -5.069f) }
        repeat(5) { session.hold(1.707f, -9.549f, -1.394f) }
        assertEquals(2, session.detector.completedRakahs)
        repeat(12) { session.hold(-7.753f, -3.200f, -5.069f) }
        repeat(12) { session.hold(-1.729f, -9.627f, .606f) }
        repeat(3) { session.hold(-2.296f, -9.526f, .166f) }
        session.hold(-1.193f, -9.721f, .355f)
        repeat(3) { session.hold(1.751f, -9.635f, -.387f) }
        repeat(2) { session.hold(-7.767f, -3.324f, -4.966f) }
        repeat(5) { session.hold(.639f, -9.603f, -1.849f) }
        assertEquals(3, session.detector.completedRakahs)
        repeat(12) { session.hold(-2.167f, -9.537f, .632f) }
        repeat(3) { session.hold(-3.099f, -9.297f, .065f) }
        session.hold(-3.513f, -9.143f, .327f)
        repeat(3) { session.hold(-.825f, -9.765f, -.102f) }
        repeat(2) { session.hold(-6.581f, -1.108f, -7.176f) }
        repeat(4) { session.hold(-.807f, -9.694f, -1.190f) }
        repeat(40) { session.hold(-6.581f, -1.108f, -7.176f) }
        assertEquals(4, session.detector.completedRakahs)
        assertFalse(session.results.any {
            it.validation.prayerState == SalahSequenceValidator.PrayerState.COMPLETED
        })
    }
}
