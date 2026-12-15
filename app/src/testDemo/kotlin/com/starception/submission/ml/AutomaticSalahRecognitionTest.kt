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
            SalahPosture.GOING_TO_SUJUD, SalahPosture.SUJUD)) {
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
}
