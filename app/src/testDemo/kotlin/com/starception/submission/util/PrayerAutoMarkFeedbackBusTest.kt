package com.starception.submission.util

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class PrayerAutoMarkFeedbackBusTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    @Before fun clearPreviousEvent() {
        PrayerAutoMarkFeedbackBus.state.value?.let { PrayerAutoMarkFeedbackBus.consume(it.sessionId) }
    }

    @Test fun bannerNamesThePrayerAndDetectedRakahCount() {
        val event = PrayerAutoMarkFeedback(
            sessionId = "session-1",
            prayerName = "Asr",
            estimatedRakahs = 4,
            markedAtMillis = 10_000L,
        )

        val feedback = event.toSyncBarFeedback(context)

        assertEquals("Prayer complete · 4 rak’ahs counted as Asr.", feedback.text)
        assertEquals("auto-prayer-mark:session-1", feedback.episodeKey)
    }

    @Test fun expiredBannerDoesNotReplayAfterTheActivityReturns() {
        val event = PrayerAutoMarkFeedback("session-2", "Fajr", 2, 10_000L)

        assertEquals(PRAYER_AUTO_MARK_FEEDBACK_DURATION_MS, event.remainingVisibleMillis(10_000L))
        assertEquals(3_000L, event.remainingVisibleMillis(15_000L))
        assertEquals(0L, event.remainingVisibleMillis(18_000L))
    }

    @Test fun consumingAnOlderEventDoesNotClearANewerCompletion() {
        val first = PrayerAutoMarkFeedback("session-3", "Dhuhr", 4, 10_000L)
        val second = PrayerAutoMarkFeedback("session-4", "Maghrib", 3, 11_000L)
        PrayerAutoMarkFeedbackBus.publish(first)
        PrayerAutoMarkFeedbackBus.publish(second)

        PrayerAutoMarkFeedbackBus.consume(first.sessionId)

        assertSame(second, PrayerAutoMarkFeedbackBus.state.value)
        PrayerAutoMarkFeedbackBus.consume(second.sessionId)
        assertNull(PrayerAutoMarkFeedbackBus.state.value)
    }
}
