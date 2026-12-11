package com.starception.submission.feature.search

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceBannerFeedbackTest {
    @Test fun capturePhasesAreImmediateAndOnlyFailuresOfferRetry() = runTest {
        val feedback = VoiceBannerFeedback(backgroundScope)
        feedback.starting()
        assertEquals(VoiceBannerPhase.STARTING, feedback.state.value.phase)
        assertFalse(feedback.state.value.canRetry)
        feedback.listening()
        assertEquals(VoiceBannerPhase.LISTENING, feedback.state.value.phase)
        feedback.captureStopped()
        assertEquals(VoiceBannerPhase.PROCESSING, feedback.state.value.phase)
        feedback.retry()
        assertTrue(feedback.state.value.canRetry)
        // A late recorder-stop publication must not replace the completed result.
        feedback.captureStopped()
        assertEquals(VoiceBannerPhase.RETRY, feedback.state.value.phase)
        feedback.result("Paused")
        assertEquals("Paused", feedback.state.value.message)
        assertFalse(feedback.state.value.canRetry)
    }

    @Test fun transientFeedbackExpiresButAnActiveCaptureDoesNot() = runTest {
        val feedback = VoiceBannerFeedback(backgroundScope)
        feedback.retry()
        runCurrent()
        advanceTimeBy(9_999)
        assertTrue(feedback.state.value.canRetry)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(VoiceBannerPhase.IDLE, feedback.state.value.phase)
        feedback.listening()
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(VoiceBannerPhase.LISTENING, feedback.state.value.phase)
    }

    @Test fun retryingCancelsThePreviousResultsExpiration() = runTest {
        val feedback = VoiceBannerFeedback(backgroundScope)
        feedback.failed()
        runCurrent()
        advanceTimeBy(9_000)
        feedback.starting()
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(VoiceBannerPhase.STARTING, feedback.state.value.phase)
    }

    @Test fun lifecycleCancellationClearsOnlyAnActiveCapture() = runTest {
        val feedback = VoiceBannerFeedback(backgroundScope)
        feedback.processing()
        feedback.cancelActive()
        assertEquals(VoiceBannerPhase.IDLE, feedback.state.value.phase)
        feedback.retry()
        feedback.cancelActive()
        assertTrue(feedback.state.value.canRetry)
        feedback.result("Playing Al-Kahf")
        feedback.cancelActive()
        assertEquals(VoiceBannerPhase.RESULT, feedback.state.value.phase)
    }
}
