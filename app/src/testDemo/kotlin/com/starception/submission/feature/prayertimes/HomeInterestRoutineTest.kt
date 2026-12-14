package com.starception.submission.feature.prayertimes

import com.starception.submission.core.duadatabase.Dua
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

internal fun interestTestDua(id: Int = 79, chapter: Int = 27, arabic: String = "اللهم أنت ربي",
    text: String = "O Allah, You are my Lord and I seek Your forgiveness."): Dua = Dua(
    id = id, chapterId = chapter, chapterTitle = if (chapter == 28) "Before sleeping" else "In the morning and evening",
    position = id, arabic = arabic, transliteration = "Original transliteration", translation = text,
    context = "Original context", instruction = "Original instruction", note = "Original source reference",
    postContext = "Original post-context", description = "Original description", audioUrl = "https://example.org/duas/$id.mp3",
)

class HomeInterestRoutineTest {
    private val timetable = HomeRoutinePrayerSchedule(250, 350, 750, 910, 1070, 1160)
    private fun routine(minute: Int, schedule: HomeRoutinePrayerSchedule? = timetable) =
        NowNudgeKnowledgeRankingContext(nowMinute = minute, routinePrayerSchedule = schedule).interestRoutine

    @Test fun actualFajrSunriseAsrAndIshaDetermineTheDiscoveryWindows() {
        assertEquals(HomeInterestRoutine.BEDTIME, routine(249))
        assertEquals(HomeInterestRoutine.MORNING, routine(250))
        assertEquals(HomeInterestRoutine.MORNING, routine(469))
        assertNull(routine(470))
        assertNull(routine(909))
        assertEquals(HomeInterestRoutine.EVENING, routine(910))
        assertEquals(HomeInterestRoutine.EVENING, routine(1159))
        assertEquals(HomeInterestRoutine.BEDTIME, routine(1160))
        assertEquals(HomeInterestRoutine.BEDTIME, routine(0))
        val lateDawn = HomeRoutinePrayerSchedule(500, 590, 800, 940, 1110, 1200)
        assertEquals(HomeInterestRoutine.MORNING, routine(660, lateDawn))
        assertEquals(HomeInterestRoutine.BEDTIME, routine(499, lateDawn))
    }

    @Test fun ishaAfterMidnightAndTheNextFajrAreHandledWithoutChangingTheDeviceClock() {
        val schedule = HomeRoutinePrayerSchedule(300, 390, 720, 900, 1200, 30)
        assertTrue(schedule.valid)
        assertEquals(HomeInterestRoutine.EVENING, routine(15, schedule))
        assertEquals(HomeInterestRoutine.BEDTIME, routine(30, schedule))
        assertEquals(HomeInterestRoutine.BEDTIME, routine(299, schedule))
        assertEquals(HomeInterestRoutine.MORNING, routine(300, schedule))
    }

    @Test fun missingOrInvalidCalculationsFallBackSafelyAndUpcomingFajrIsNotMorningYet() {
        assertEquals(HomeInterestRoutine.MORNING, routine(360, null))
        assertEquals(HomeInterestRoutine.EVENING, routine(1080, null))
        assertEquals(HomeInterestRoutine.BEDTIME, routine(1380, null))
        assertNull(routine(780, null))
        assertNull(routine(-1, null))
        val invalid = timetable.copy(sunrise = 200)
        assertFalse(invalid.valid)
        assertNull(routine(780, invalid))
        assertEquals(HomeInterestRoutine.BEDTIME,
            NowNudgeKnowledgeRankingContext(nowMinute = 120, nextPrayer = "Fajr").interestRoutine)
    }

    @Test fun morningAndEveningVariantsAreNotSilentlyRewrittenOrSwapped() {
        val morning = interestTestDua(arabic = "اللَّهُمَّ إِنِّي أَصْبَحْتُ", text = "O Allah, I have entered a new morning.")
        val evening = interestTestDua(arabic = "اللَّهُمَّ إِنِّي أَمْسَيْتُ", text = "O Allah, I have ended another day.")
        val shared = interestTestDua()
        assertTrue(HomeInterestRoutine.MORNING.accepts(morning))
        assertFalse(HomeInterestRoutine.EVENING.accepts(morning))
        assertTrue(HomeInterestRoutine.EVENING.accepts(evening))
        assertFalse(HomeInterestRoutine.MORNING.accepts(evening))
        assertTrue(HomeInterestRoutine.MORNING.accepts(shared))
        assertTrue(HomeInterestRoutine.EVENING.accepts(shared))
        assertFalse(HomeInterestRoutine.BEDTIME.accepts(shared))
        assertTrue(HomeInterestRoutine.BEDTIME.accepts(interestTestDua(chapter = 28)))
    }

    @Test fun fajrInterestsDuaIsRetrievedDirectlyWithoutGenericPrayerKeywordRequirementsOrInference() = runBlocking {
        val dua = interestTestDua()
        val source = requireNotNull(dua.asGroundedInterestSource())
        var requestedChapter = 0
        val provider = NowNudgeKnowledgeProvider(object : GroundedKnowledgeSourceLoader {
            override suspend fun load(date: LocalDate, variation: Int) = error("Do not rotate to a random source")
            override suspend fun interestDuas(chapterId: Int): List<GroundedKnowledgeSource> {
                requestedChapter = chapterId
                return listOf(source)
            }
        }, KnowledgeDecisionGenerator { _, _ -> error("Preparing a Home source must not run heavy inference") })
        val result = requireNotNull(provider.load(LocalDate.of(2026, 12, 11), query = "salah prayer",
            rankingContext = NowNudgeKnowledgeRankingContext(nowMinute = 270, routinePrayerSchedule = timetable),
            sourceKind = KnowledgeSourceKind.DUA, requiredTopic = HomeRecommendationTopic.PRAYER,
            preferTimelyInterests = true, generateHeading = false))
        assertEquals(27, requestedChapter)
        assertEquals(HomeInterestRoutine.MORNING, result.interestRoutine)
        assertEquals("Morning remembrance", homeReflectionHeading("Fallback", result))
        assertEquals("fortress-dua-${dua.id}", result.sourceId)
        assertEquals(dua.translation, result.nudge.supportingText)
        assertSame(dua, (result.target as NowNudgeKnowledgeTarget.FortressDua).dua)
        assertFalse(result.modelGenerated)
    }

    @Test fun bedtimeSelectionHonorsExcludedIdsAndSkipsMorningOnlyRecords() = runBlocking {
        val morning = requireNotNull(interestTestDua().asGroundedInterestSource())
        val first = requireNotNull(interestTestDua(100, 28).asGroundedInterestSource())
        val second = requireNotNull(interestTestDua(101, 28).asGroundedInterestSource())
        val provider = NowNudgeKnowledgeProvider(object : GroundedKnowledgeSourceLoader {
            override suspend fun load(date: LocalDate, variation: Int) = error("Expected Interests records")
            override suspend fun interestDuas(chapterId: Int) = listOf(morning, first, second)
        }, KnowledgeDecisionGenerator { _, _ -> null })
        val result = provider.load(LocalDate.of(2026, 12, 14), query = "guidance faith",
            rankingContext = NowNudgeKnowledgeRankingContext(nowMinute = 1300, routinePrayerSchedule = timetable),
            sourceKind = KnowledgeSourceKind.DUA, requiredTopic = HomeRecommendationTopic.GUIDANCE,
            preferTimelyInterests = true, generateHeading = false, excludedSourceIds = setOf(first.id))
        assertEquals(second.id, result?.sourceId)
        assertEquals(HomeInterestRoutine.BEDTIME, result?.interestRoutine)
    }

    @Test fun unavailableInterestsContentFallsBackAndTypedQuestionsKeepTheirExplicitIntent() = runBlocking {
        val prayer = requireNotNull(interestTestDua(50, 22, text = "O Allah, guide me in my prayer and worship.").asGroundedInterestSource())
        val bedtime = requireNotNull(interestTestDua(100, 28, text = "Before sleep, O Allah, in Your name I live and die.").asGroundedInterestSource())
        val provider = NowNudgeKnowledgeProvider(object : GroundedKnowledgeSourceLoader {
            override suspend fun load(date: LocalDate, variation: Int) = prayer
            override suspend fun interestDuas(chapterId: Int): List<GroundedKnowledgeSource> = throw java.io.IOException("Not downloaded")
            override suspend fun search(query: String, limit: Int) = if (query == "sleep") listOf(bedtime) else listOf(prayer)
        }, KnowledgeDecisionGenerator { _, _ -> null })
        val context = NowNudgeKnowledgeRankingContext(nowMinute = 270, routinePrayerSchedule = timetable)
        val fallback = provider.load(LocalDate.of(2026, 12, 14), query = "salah prayer", rankingContext = context,
            sourceKind = KnowledgeSourceKind.DUA, requiredTopic = HomeRecommendationTopic.PRAYER,
            preferTimelyInterests = true, generateHeading = false)
        assertEquals(prayer.id, fallback?.sourceId)
        assertNull(fallback?.interestRoutine)
        val explicit = provider.load(LocalDate.of(2026, 12, 14), query = "sleep", rankingContext = context,
            sourceKind = KnowledgeSourceKind.DUA, generateHeading = false)
        assertEquals(bedtime.id, explicit?.sourceId)
    }

    @Test fun timedInterestSuggestionsHaveAUsefulOfflineFallbackEvenOnFriday() {
        val dua = interestTestDua()
        val date = LocalDate.of(2026, 12, 11)
        val timely = buildContextualInsightRecommendation(date, LocalTime.of(6, 0), mapOf(27 to listOf(dua)),
            preferredRoutine = HomeInterestRoutine.MORNING)
        assertEquals(ContextualRecommendationTarget.FortressDua(dua), timely.target)
        assertEquals("Morning remembrance", timely.title)
        val missing = buildContextualInsightRecommendation(date, LocalTime.of(6, 0), emptyMap(),
            preferredRoutine = HomeInterestRoutine.MORNING)
        assertEquals(18, (missing.target as ContextualRecommendationTarget.Surah).number)
    }

    @Test fun routinePriorityDoesNotAlterSlotIdentitiesAndMissingContentUsesTheNormalFeaturedSource() {
        assertEquals(KnowledgeSourceKind.DUA, homeFeaturedRecommendationKind(0, HomeInterestRoutine.MORNING))
        assertEquals(KnowledgeSourceKind.DUA, homeFeaturedRecommendationKind(4, HomeInterestRoutine.BEDTIME))
        assertEquals(KnowledgeSourceKind.HADITH, homeFeaturedRecommendationKind(1, HomeInterestRoutine.MORNING))
        assertEquals(KnowledgeSourceKind.HADITH, homeFeaturedRecommendationKind(2, HomeInterestRoutine.MORNING))
        assertTrue(isHomeFeaturedRecommendation(homeRecommendationSlot(0, KnowledgeSourceKind.DUA)))
        val fallback = NowNudgeKnowledgeProvider.buildCandidate(LocalDate.of(2026, 12, 14),
            requireNotNull(interestTestDua(50, 22).asGroundedInterestSource()), null)
        assertSame(fallback, homeFeaturedReading(0, mapOf(homeRecommendationSlot(0, KnowledgeSourceKind.HADITH) to fallback), HomeInterestRoutine.MORNING))
    }
}
