package com.starception.submission.feature.prayertimes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeInterestRoutineStoreTest {
    private fun candidate(routine: HomeInterestRoutine) = NowNudgeKnowledgeProvider.buildCandidate(LocalDate.of(2026, 12, 14),
        requireNotNull(interestTestDua(chapter = routine.chapterId).asGroundedInterestSource()), null,
        interestRoutine = routine)

    @Test fun exactDuaIdentityAudioMetadataAndRoutineSurviveCaching() {
        val original = candidate(HomeInterestRoutine.MORNING)
        val restored = PreparedInsightReadings.decodeAiCandidate(PreparedInsightReadings.encodeAiCandidate(original))
        assertEquals(original, restored)
        assertEquals("Original instruction", (restored.target as NowNudgeKnowledgeTarget.FortressDua).dua.instruction)
        assertFalse(restored.modelGenerated)
    }

    @Test fun morningHeadingsCannotBeRestoredAsEveningOrBedtimeSuggestions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("home_routine_temporal_test", 0)
        prefs.edit().clear().commit()
        val store = HomePageRecommendationStore(prefs)
        val slot = homeRecommendationSlot(0, KnowledgeSourceKind.DUA)
        val morning = candidate(HomeInterestRoutine.MORNING)
        store.save("2026-12-14", slot, morning, "morning", "session")
        val same = HomePageGenerationState()
        store.restore("2026-12-14", same, "morning", "session", NowNudgeKnowledgeRankingContext(nowMinute = 360))
        assertEquals(morning, same.generated[slot])
        assertFalse(same.needsSource(slot))
        for (minute in listOf(780, 1080, 1380)) {
            val changed = HomePageGenerationState()
            store.restore("2026-12-14", changed, "other", "session", NowNudgeKnowledgeRankingContext(nowMinute = minute))
            assertNull(changed.generated[slot])
            assertTrue(changed.needsSource(slot))
        }
    }

    @Test fun legacyBedtimeRecordsDoNotFlashOnTheMorningHomeCover() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = HomePageRecommendationStore(context.getSharedPreferences("legacy_routine_test", 0))
        val slot = homeRecommendationSlot(4, KnowledgeSourceKind.DUA)
        val legacy = candidate(HomeInterestRoutine.BEDTIME).copy(interestRoutine = null)
        store.save("2026-12-14", slot, legacy, "night")
        val morning = HomePageGenerationState()
        store.restore("2026-12-14", morning, "morning", rankingContext = NowNudgeKnowledgeRankingContext(nowMinute = 360))
        assertNull(morning.generated[slot])
    }
}
