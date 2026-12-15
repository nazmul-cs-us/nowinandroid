package com.starception.submission.shared.ui

import com.starception.submission.shared.ml.SalahContinuedProcessing
import kotlin.test.*

class PrayerSensorGuideTest {
    @Test fun guideExplainsReadinessLimitsAndManualCompletionWithoutPromisingLockedCapture() {
        assertEquals(4, PrayerSensorGuide.steps.size)
        assertTrue(PrayerSensorGuide.notice.contains("has not been verified"))
        val text = PrayerSensorGuide.steps.joinToString { it.body }
        assertTrue(text.contains("15 minutes"))
        assertTrue(text.contains("does not mean sensors are working"))
        assertTrue(text.contains("not confirmed prayer completions"))
        assertTrue(PrayerSensorGuide.steps.all { it.title.isNotBlank() && it.body.isNotBlank() })
    }

    @Test fun showingHelpInvokesOnlyPresentationAndDoesNotChangeSensorSessionState() {
        var shown = 0
        val before = SalahContinuedProcessing.status.value
        PrayerSensorGuide.register(object : PrayerSensorGuideProviding {
            override fun showGuide() { shown++ }
        })
        PrayerSensorGuide.show()
        assertEquals(1, shown)
        assertEquals(before, SalahContinuedProcessing.status.value)
    }
}
