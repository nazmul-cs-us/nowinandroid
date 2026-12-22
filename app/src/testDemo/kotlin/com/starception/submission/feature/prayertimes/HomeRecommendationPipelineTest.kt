package com.starception.submission.feature.prayertimes

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.core.model.deenly.GroundedReadingChoice
import com.starception.submission.core.ui.SurahReadingProgressRepository
import com.starception.submission.ml.DeenlyKnowledgeDecision
import com.starception.submission.ml.DeenlyKnowledgeTask
import com.starception.submission.ml.DeenlySourceEnvelope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class HomeRecommendationPipelineTest {
    @Test fun bundledRankingUsesTheCorrectDayAndProtectsReadingProgress() {
        val index = HomeSemanticRankings.read(ApplicationProvider.getApplicationContext())
        val date = LocalDate.of(2026, 12, 22)
        val context = NowNudgeKnowledgeRankingContext(currentPrayer = "Dhuhr")
        val kind = KnowledgeSourceKind.HADITH
        assertEquals("salah/dhuhr", index.route(1, date, context, kind))
        assertEquals("prayer/friday", index.route(0, date.plusDays(3), context, kind))
        assertNull(index.route(2, date, context, KnowledgeSourceKind.SURAH))
        val qibla = index.forKind("qibla/qibla", kind).map { it.id }
        assertTrue("sunan_nasai-490" in qibla)
        assertTrue("sunan_nasai-747" in qibla)
        assertFalse("sunan_nasai-2902" in qibla)
        assertFalse(index.forKind("salah/fajr", kind).any { it.id == "sahih_bukhari-1037" })
    }

    @Test fun localRankerChecksFingerprintsAndDismissalsBeforeDisplayingThePassage() = runBlocking {
        val record = GroundedKnowledgeSource(
            "sahih_bukhari-566", "sahih_al_bukhari", "Record 566", "Prayer",
            "Narrated Abu Huraira:\n\nAllah's Messenger (ﷺ) said, \"Whoever could get one rak`a (of the Fajr prayer) before sunrise, he has got the \n(morning) prayer and whoever could get one rak`a of the `Asr prayer before sunset, he has got the \n(`Asr) prayer.\"",
            NowNudgeKnowledgeTarget.Hadith("Sahih al-Bukhari", "sahih_bukhari.db", 566),
        )
        var current = record
        val provider = NowNudgeKnowledgeProvider(
            sourceLoader = object : GroundedKnowledgeSourceLoader {
                override suspend fun load(date: LocalDate, variation: Int) = error("Unexpected fallback")
                override suspend fun rankedHomeSources(entries: List<HomeSemanticRankings.Entry>) = listOf(current)
            },
            decisionGenerator = KnowledgeDecisionGenerator { _, _ -> error("Unexpected generation") },
            semantic = lazy { HomeSemanticRankings.read(ApplicationProvider.getApplicationContext()) },
        )
        suspend fun choose(exclude: Set<String> = emptySet()) = provider.load(
            LocalDate.of(2026, 12, 22), rankingContext = NowNudgeKnowledgeRankingContext(currentPrayer = "Fajr"),
            sourceKind = KnowledgeSourceKind.HADITH, homePage = 1, generateHeading = false,
            requiredTopic = HomeRecommendationTopic.PRAYER, excludedSourceIds = exclude,
        )
        val chosen = requireNotNull(choose())
        assertTrue(chosen.modelRanked)
        assertEquals(record.sourceText, chosen.nudge.supportingText)
        assertNull(choose(setOf(record.id)))
        current = record.copy(sourceText = "Different source text")
        assertNull(choose())
    }

    private val sources = listOf("a", "b", "c").mapIndexed { i, id ->
        GroundedKnowledgeSource(id, "quran", "Reference $id", "Prayer",
            "Prayer teaches gratitude and mercy. Verified passage $id.", NowNudgeKnowledgeTarget.QuranAyah(1, i+1))
    }
    private fun provider(selection: String) = NowNudgeKnowledgeProvider(
        object : GroundedKnowledgeSourceLoader {
            override suspend fun load(date: LocalDate, variation: Int) = error("Use the topical corpus")
            override suspend fun search(query: String, limit: Int) = sources
        },
        object : KnowledgeDecisionGenerator {
            override suspend fun generate(task: DeenlyKnowledgeTask, source: DeenlySourceEnvelope): DeenlyKnowledgeDecision? =
                error("Selecting a reading does not manufacture its heading/body")
            override suspend fun selectReading(situation: String, candidates: List<GroundedReadingChoice>): String? {
                assertTrue(situation.contains("midday"))
                return selection
            }
        },
    )
    @Test fun modelCanChooseOnlyAnEligibleRecordAndCannotChangeItsSource() = runBlocking {
        val result = provider("b").load(LocalDate.of(2026,12,17), appSituation = "midday after Dhuhr",
            query = "salah prayer", sourceKind = KnowledgeSourceKind.SURAH, requiredTopic = HomeRecommendationTopic.PRAYER,
            generateHeading = false, rerankForHome = true)!!
        assertEquals("b", result.sourceId)
        assertEquals(sources[1].target, result.target)
        assertEquals(sources[1].sourceText, result.nudge.supportingText)
        assertFalse("Model source selection is not a generated heading", result.modelGenerated)
        assertTrue(result.modelRanked)
        assertTrue(PreparedInsightReadings.decodeAiCandidate(PreparedInsightReadings.encodeAiCandidate(result)).modelRanked)
    }
    @Test fun forgedOrExcludedModelSelectionFallsBackToAnEligibleSource() = runBlocking {
        val result = provider("a").load(LocalDate.of(2026,12,17), appSituation = "midday",
            query = "salah prayer", sourceKind = KnowledgeSourceKind.SURAH, requiredTopic = HomeRecommendationTopic.PRAYER,
            excludedSourceIds = setOf("a"), generateHeading = false, rerankForHome = true)!!
        assertTrue(result.sourceId in setOf("b", "c"))
        assertFalse(result.modelRanked)
        assertEquals(sources.first { it.id == result.sourceId }.sourceText, result.nudge.supportingText)
    }
    @Test fun exhaustedHomeCandidatesDoNotSilentlyClearTheUsersDismissals() = runBlocking {
        val date = LocalDate.of(2026,12,17)
        val dismissed = sources.map { "model-knowledge-$date-${it.id}" }.toSet()
        assertNull(provider("b").load(date, appSituation = "midday", query = "salah prayer",
            rankingContext = NowNudgeKnowledgeRankingContext(dismissedNudgeIds = dismissed),
            sourceKind = KnowledgeSourceKind.SURAH, requiredTopic = HomeRecommendationTopic.PRAYER,
            generateHeading = false, rerankForHome = true))
    }
    @Test fun unfinishedReadingSuggestionIsReadOnlyAndIgnoresCompletedOldOrFutureProgress() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("quran_prefs", 0)
        val now = 1_800_000_000_000L
        val original = """{"2":{"last":4,"max":6,"total":286,"ts":${now-60_000}},"18":{"last":110,"max":110,"total":110,"ts":${now-1000}},"36":{"last":2,"max":2,"total":83,"ts":${now-40L*86400000}},"67":{"last":2,"max":2,"total":30,"ts":${now+86400000}}}"""
        prefs.edit().putString("surah_progress_json", original).commit()
        assertEquals(2, SurahReadingProgressRepository.latestIncomplete(context, now)?.surahNumber)
        assertEquals(original, prefs.getString("surah_progress_json", null))
    }
}
