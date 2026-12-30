package com.starception.submission.util

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class DetectedPrayerSessionsTest {
    private lateinit var context: Application
    private lateinit var store: DetectedPrayerSessions
    private val today get() = LocalDate.now()

    @Before fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("prayer_tracker_prefs", 0).edit().clear().commit()
        context.getSharedPreferences(DetectedPrayerSessions.PREFERENCES, 0).edit().clear().commit()
        PrayerTracker.initialize(context)
        store = DetectedPrayerSessions(context)
    }

    private fun session(date: LocalDate = today, method: PrayerDetectionMethod = PrayerDetectionMethod.MOTION_PATTERN) =
        DetectedPrayerSession(UUID.randomUUID().toString(), System.currentTimeMillis()-300_000,
            System.currentTimeMillis(), date, 4, method, method == PrayerDetectionMethod.MOTION_PATTERN)

    @Test fun recordingAnEndedSessionNeverMarksAnyPrayerWithoutUserConfirmation() {
        val row = session()
        assertTrue(store.addEnded(row))
        assertEquals(listOf(row), store.pending())
        assertEquals(emptySet<String>(), PrayerTracker.getPrayedPrayersToday())
        assertTrue(PrayerTracker.detectedCompletionsToday.value.isEmpty())
    }

    @Test fun explicitConfirmationMarksOnlyTheChosenPrayerAndSavesTruthfulProvenance() {
        val row = session()
        store.addEnded(row)
        assertEquals(DetectedPrayerConfirmationResult.MARKED, store.confirm(row.id, "Asr", today))
        assertEquals(setOf("Asr"), PrayerTracker.getPrayedPrayersToday())
        val origin = requireNotNull(PrayerTracker.detectedCompletionsToday.value["Asr"])
        assertEquals(row.id, origin.sessionId)
        assertEquals(PrayerDetectionMethod.MOTION_PATTERN, origin.method)
        assertTrue(origin.experimental)
        assertEquals(4, origin.estimatedRakahs)
        assertTrue(origin.completionConfirmedByUser)
        assertTrue(origin.toJson().contains("completion_confirmed_by_user"))
        assertFalse(origin.toJson().contains("human_reviewed"))
        assertTrue(store.pending().isEmpty())
        assertEquals(DetectedPrayerReviewState.CONFIRMED, store.find(row.id)?.reviewState)
    }

    @Test fun automaticDetectionMarkIsRecordedAsAutomaticNotAsUserConfirmation() {
        val row = session()
        store.addEnded(row)

        assertEquals(DetectedPrayerConfirmationResult.MARKED, store.markAutomatically(row.id, "Maghrib", today))
        assertEquals(setOf("Maghrib"), PrayerTracker.getPrayedPrayersToday())
        val completion = requireNotNull(PrayerTracker.detectedCompletionsToday.value["Maghrib"])
        assertEquals(row.id, completion.sessionId)
        assertFalse(completion.completionConfirmedByUser)
        assertEquals(DetectedPrayerReviewState.AUTO_MARKED, store.find(row.id)?.reviewState)
        assertTrue(store.pending().isEmpty())
    }

    @Test fun automaticDetectionNeverReplacesAnExistingManualMarkOrItsProvenance() {
        PrayerTracker.markPrayerAsPrayed("Dhuhr")
        val row = session()
        store.addEnded(row)

        assertEquals(DetectedPrayerConfirmationResult.ALREADY_MARKED, store.markAutomatically(row.id, "Dhuhr", today))
        assertEquals(setOf("Dhuhr"), PrayerTracker.getPrayedPrayersToday())
        assertTrue(PrayerTracker.detectedCompletionsToday.value.isEmpty())
        assertEquals(DetectedPrayerReviewState.ALREADY_MARKED, store.find(row.id)?.reviewState)
        assertTrue(store.pending().isEmpty())
    }

    @Test fun reopeningOrDoubleConfirmingCannotMarkAnotherPrayer() {
        val row = session()
        store.addEnded(row)
        store.confirm(row.id, "Asr", today)
        assertEquals(DetectedPrayerConfirmationResult.ALREADY_REVIEWED, store.confirm(row.id, "Isha", today))
        assertEquals(setOf("Asr"), PrayerTracker.getPrayedPrayersToday())
    }

    @Test fun aManualCompletionIsNotRelabelledAsAnAiOrMotionCompletion() {
        PrayerTracker.markPrayerAsPrayed("Dhuhr")
        val row = session(method = PrayerDetectionMethod.AI_MODEL)
        store.addEnded(row)
        assertEquals(DetectedPrayerConfirmationResult.ALREADY_MARKED, store.confirm(row.id, "Dhuhr", today))
        assertEquals(setOf("Dhuhr"), PrayerTracker.getPrayedPrayersToday())
        assertTrue(PrayerTracker.detectedCompletionsToday.value.isEmpty())
    }

    @Test fun dismissAndInvalidChoicesNeverWriteCompletion() {
        val row = session()
        store.addEnded(row)
        assertEquals(DetectedPrayerConfirmationResult.INVALID, store.confirm(row.id, "Sunrise", today))
        assertEquals(DetectedPrayerConfirmationResult.INVALID, store.confirm(row.id, "Fajr", today.plusDays(1)))
        assertEquals(DetectedPrayerConfirmationResult.INVALID, store.confirm("unknown", "Fajr", today))
        assertTrue(store.dismiss(row.id))
        assertEquals(DetectedPrayerConfirmationResult.ALREADY_REVIEWED, store.confirm(row.id, "Fajr", today))
        assertTrue(PrayerTracker.getPrayedPrayersToday().isEmpty())
    }

    @Test fun aYesterdaySessionConfirmedTodayDoesNotCheckOffTodaysPrayer() {
        val row = session(today.minusDays(1))
        store.addEnded(row)
        assertEquals(DetectedPrayerConfirmationResult.MARKED, store.confirm(row.id, "Isha", row.prayerDate))
        assertEquals(setOf("Isha"), PrayerTracker.getPrayedPrayers(row.prayerDate))
        assertTrue(PrayerTracker.getPrayedPrayersToday().isEmpty())
        assertTrue(PrayerTracker.detectedCompletionsToday.value.isEmpty())
    }

    @Test fun legacyMarksAndNewProvenanceSurviveStoreRecreationAndUnmarkRemovesTheBadge() {
        context.getSharedPreferences("prayer_tracker_prefs", 0).edit()
            .putStringSet("prayed_prayers_$today", setOf("Fajr")).commit()
        PrayerTracker.refreshToday()
        val row = session()
        store.addEnded(row)
        store = DetectedPrayerSessions(context)
        store.confirm(row.id, "Asr", today)
        PrayerTracker.initialize(context)
        assertEquals(setOf("Fajr", "Asr"), PrayerTracker.getPrayedPrayersToday())
        assertEquals(setOf("Asr"), PrayerTracker.detectedCompletionsToday.value.keys)
        PrayerTracker.unmarkPrayerAsPrayed("Asr")
        assertTrue(PrayerTracker.detectedCompletionsToday.value.isEmpty())
        PrayerTracker.markPrayerAsPrayed("Asr")
        assertTrue(PrayerTracker.detectedCompletionsToday.value.isEmpty())
    }

    @Test fun estimatedCountNeverChoosesOrForcesThePrayer() {
        val row = session().copy(estimatedRakahs = 2)
        store.addEnded(row)
        assertEquals(DetectedPrayerConfirmationResult.MARKED, store.confirm(row.id, "Asr", today))
        assertEquals(setOf("Asr"), PrayerTracker.getPrayedPrayersToday())
    }

    @Test fun manualAndDetectionCompletionsPreserveEachOther() {
        val row = session()
        store.addEnded(row)
        PrayerTracker.markPrayerAsPrayed("Fajr")
        store.confirm(row.id, "Dhuhr", today)
        PrayerTracker.markPrayerAsPrayed("Asr")
        assertEquals(setOf("Fajr", "Dhuhr", "Asr"), PrayerTracker.getPrayedPrayersToday())
        assertEquals(setOf("Dhuhr"), PrayerTracker.detectedCompletionsToday.value.keys)
    }

    @Test fun completionConfirmationNeverReviewsOrRewritesTheSensorRecording() {
        val recording = java.io.File(context.getExternalFilesDir(null), "salah_training_data/salah_live_unreviewed.jsonl")
        recording.parentFile!!.mkdirs()
        val original = """{"session_id":"raw-session","posture":"NOT_PRAYING","human_reviewed":false,"label_source":"motion_pattern"}""" + "\n"
        recording.writeText(original)
        val row = session()
        store.addEnded(row)
        store.confirm(row.id, "Asr", today)
        assertEquals(original, recording.readText())
    }

    @Test fun modelSuggestionsAreDistinguishedFromExperimentalMotionSuggestions() {
        val row = session(method = PrayerDetectionMethod.AI_MODEL)
        store.addEnded(row)
        store.confirm(row.id, "Isha", today)
        val completion = requireNotNull(PrayerTracker.detectedCompletionsToday.value["Isha"])
        assertEquals(PrayerDetectionMethod.AI_MODEL, completion.method)
        assertFalse(completion.experimental)
    }
}
