package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.util.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import android.os.Looper
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class DetectedPrayerReviewTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var context: Application
    private lateinit var store: DetectedPrayerSessions
    private lateinit var session: DetectedPrayerSession

    @Before fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("prayer_tracker_prefs", 0).edit().clear().commit()
        context.getSharedPreferences(DetectedPrayerSessions.PREFERENCES, 0).edit().clear().commit()
        PrayerTracker.initialize(context)
        store = DetectedPrayerSessions(context)
        session = DetectedPrayerSession(UUID.randomUUID().toString(), System.currentTimeMillis()-300_000,
            System.currentTimeMillis(), LocalDate.now(), 4, PrayerDetectionMethod.MOTION_PATTERN, true)
        store.addEnded(session)
    }

    @Test fun motionSuggestionIsLabelledHonestlyAndRequiresSelectionAndExplicitConfirmation() {
        compose.setContent { MaterialTheme { DetectedPrayerReviewDialog(session.id) {} } }
        compose.onNodeWithText("Automatic detection · experimental").assertIsDisplayed()
        compose.onNodeWithTag("detected-prayer-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("detected-prayer-choice-Asr").performScrollTo().performClick()
        assertTrue(PrayerTracker.getPrayedPrayersToday().isEmpty())
        compose.onNodeWithTag("detected-prayer-confirm").assertIsEnabled().performClick()
        compose.waitUntil(10_000) { PrayerTracker.isPrayerMarkedToday("Asr") }
        assertEquals(setOf("Asr"), PrayerTracker.getPrayedPrayersToday())
        assertEquals(PrayerDetectionMethod.MOTION_PATTERN, PrayerTracker.detectedCompletionsToday.value["Asr"]?.method)
    }

    @Test fun dismissingTheDialogDoesNotMarkOrConsumeTheSuggestion() {
        var dismissed = false
        compose.setContent { MaterialTheme { DetectedPrayerReviewDialog(session.id) { dismissed = true } } }
        compose.onNodeWithText("Not now").performClick()
        assertTrue(dismissed)
        assertTrue(PrayerTracker.getPrayedPrayersToday().isEmpty())
        assertEquals(1, store.pending().size)
    }

    @Test fun aNonDailyPrayerCanBeDismissedWithoutMarkingAnyDailyPrayer() {
        val dismissed = AtomicBoolean(false)
        compose.setContent { MaterialTheme { DetectedPrayerReviewDialog(session.id) { dismissed.set(true) } } }
        compose.onNodeWithText("Not a daily prayer / dismiss suggestion").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            // Persistence runs on IO, dismissal explicitly returns to Android
            // Main. Drain that real Looper rather than racing a plain Boolean
            // against the Compose test scheduler.
            shadowOf(Looper.getMainLooper()).idle()
            dismissed.get()
        }
        assertTrue(PrayerTracker.getPrayedPrayersToday().isEmpty())
        assertTrue(store.pending().isEmpty())
    }

    @Test fun anExistingManualMarkCannotBeSelectedOrRelabelled() {
        PrayerTracker.markPrayerAsPrayed("Fajr")
        compose.setContent { MaterialTheme { DetectedPrayerReviewDialog(session.id) {} } }
        compose.onNodeWithTag("detected-prayer-choice-Fajr").assertIsNotEnabled()
        assertTrue(PrayerTracker.detectedCompletionsToday.value.isEmpty())
    }

    @Test fun completedProvenanceIsVisibleAndDoesNotClaimTheAiConfirmedThePrayer() {
        store.confirm(session.id, "Asr", LocalDate.now())
        compose.setContent { MaterialTheme { DetectedPrayerStatusSummary() } }
        compose.onNodeWithText("Suggested by automatic detection · confirmed by you: Asr").assertIsDisplayed()
        compose.onNodeWithText("Suggested by AI detection · confirmed by you: Asr").assertDoesNotExist()
    }

    @Test fun reviewingAYesterdaySessionKeepsYesterdayAsTheDefaultCompletionDate() {
        val prior = session.copy(id = UUID.randomUUID().toString(), prayerDate = LocalDate.now().minusDays(1))
        store.addEnded(prior)
        compose.setContent { MaterialTheme { DetectedPrayerReviewDialog(prior.id) {} } }
        compose.onNodeWithText("Prayer date: ${prior.prayerDate}").assertIsDisplayed()
        compose.onNodeWithTag("detected-prayer-choice-Isha").performScrollTo().performClick()
        compose.onNodeWithTag("detected-prayer-confirm").performClick()
        compose.waitUntil(10_000) { "Isha" in PrayerTracker.getPrayedPrayers(prior.prayerDate) }
        assertTrue(PrayerTracker.getPrayedPrayersToday().isEmpty())
    }
}
