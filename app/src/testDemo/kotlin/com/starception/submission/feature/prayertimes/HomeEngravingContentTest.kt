package com.starception.submission.feature.prayertimes

import com.starception.submission.core.model.deenly.DeenlyNudge
import com.starception.submission.core.model.deenly.DeenlyNudgeAction
import org.junit.Assert.*
import org.junit.Test

class HomeEngravingContentTest {
    private fun candidate(text: String, excerpt: String? = null) = NowNudgeKnowledgeCandidate(
        nudge = DeenlyNudge(id = "engraving", action = DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
            label = "A teaching", supportingText = text),
        target = NowNudgeKnowledgeTarget.Hadith("Sahih Muslim", "muslim.db", 223),
        sourceId = "hadith-223", collection = "Sahih Muslim", topic = "Prayer", rankingScore = 1f,
        hadithExcerpt = excerpt,
    )

    @Test fun prayerPrioritizesTheUpcomingCountdown() {
        val detail = HomeCoverSkyInformation(prayerTime = "Asr began at 3:09 PM",
            nextPrayerTime = "Maghrib starts at 5:29 PM", prayerCountdown = "Maghrib in 42m").detailFor(0)
        assertEquals(HomeCoverSkyDetail("Maghrib starts at 5:29 PM"), detail)
        assertEquals(HomeCoverSkyDetail("Maghrib · 5:29 PM", "Next prayer"),
            HomeCoverSkyInformation(nextPrayerName = "Maghrib", nextPrayerClock = "5:29 PM",
                prayerCountdown = "Maghrib in 42m").detailFor(0))
    }

    @Test fun aShortTeachingIsCopiedFromTheSourceInsteadOfInvented() {
        val quote = homeEngravingTeaching(candidate("The Prophet said: \"Prayer is light.\""))
        assertEquals("Prayer is light.", quote)
        assertEquals(HomeCoverSkyDetail("Prayer is light."), HomeCoverSkyInformation(salahTeaching = quote).detailFor(1))
    }

    @Test fun unverifiedModelExcerptsCannotReplaceTheSource() {
        assertEquals("Prayer is light.", homeEngravingTeaching(candidate(
            "The Prophet said: \"Prayer is light.\"", "An invented religious instruction.",
        )))
    }

    @Test fun longOrIncompleteTeachingsAreNotCutOffToFitTheEngraving() {
        assertNull(homeEngravingTeaching(candidate("The Prophet said: \"" + "A long complete thought ".repeat(8) + ".\"")))
        assertNull(homeEngravingTeaching(candidate("A sentence without its ending")))
        assertNull(homeEngravingTeaching(candidate("shortened the Asr prayer).")))
        assertNull(homeEngravingTeaching(candidate("Shortened the Asr prayer).")))
        assertNull(homeEngravingTeaching(candidate("a fragment of a longer sentence.")))
    }

    @Test fun readingUsesTheActualSavedPositionAndFurthestReachedAyah() {
        assertEquals(HomeCoverSkyDetail("Resume at ayah 3", "6 of 110 ayahs reached"),
            HomeCoverSkyInformation(readingSurahName = "Al-Kahf", readingResumeAyah = 3,
                readingFurthestAyah = 6, readingTotalAyahs = 110).detailFor(2))
    }

    @Test fun readingWithoutHistoryDoesNotInventProgress() {
        val verse = HomeCoverSkyDetail("The Sovereign of mankind,", "Quran 114:2", headlineMaxLines = 2)
        assertEquals(verse, HomeCoverSkyInformation(readingSurahName = "An-Nas", readingInsight = verse).detailFor(2))
        assertNull("No generic instruction when the source is unavailable",
            HomeCoverSkyInformation(readingSurahName = "An-Nas").detailFor(2))
    }

    @Test fun readingUsesSurahMetadataWhenNoVerseOrProgressIsAvailable() {
        val reading = HomeCoverSkyInformation(readingSurahName = "Al-Kahf",
            surahArabicName = "ٱلْكَهْف", revelationType = "Meccan")
        assertEquals(HomeCoverSkyDetail("ٱلْكَهْف", "Meccan"), reading.detailFor(2))
    }

    @Test fun corruptReadingPositionsAreNotPresentedAsRealProgress() {
        assertNull(HomeCoverSkyInformation(readingSurahName = "Al-Falaq", readingResumeAyah = 20,
            readingFurthestAyah = 20, readingTotalAyahs = 5).detailFor(2))
    }

    @Test fun rawCollectionTopicsAreNotPresentedAsTeachings() {
        assertNull(homeEngravingHeading(candidate("A source sentence.").copy(topic = "Prayer at Night (Tahajjud)")))
        val prepared = candidate("A source sentence.").copy(modelGenerated = true)
        assertNull(homeEngravingHeading(prepared.copy(topic = prepared.nudge.label)))
        assertNull(homeEngravingHeading(prepared.copy(nudge = prepared.nudge.copy(label = "Which prayer is mentioned?"))))
        assertEquals("A teaching", homeEngravingHeading(prepared))
        assertNull(HomeCoverSkyInformation().detailFor(1))
        assertNull(HomeCoverSkyInformation(suggestionSource = "Quran 27:3").detailFor(4))
    }

    @Test fun qiblaUsesTheShortestTurnAcrossNorthInBothDirections() {
        assertEquals("Turn 20° right", HomeCoverSkyInformation(qiblaBearing = 10.0, qiblaHeading = 350.0).detailFor(3)?.headline)
        assertEquals("Turn 20° left", HomeCoverSkyInformation(qiblaBearing = 350.0, qiblaHeading = 10.0).detailFor(3)?.headline)
    }

    @Test fun alignmentRequiresAnActualFiniteHeadingWithinFiveDegrees() {
        assertEquals("You're aligned", HomeCoverSkyInformation(qiblaBearing = 2.0, qiblaHeading = 358.0).detailFor(3)?.headline)
        assertEquals("Face west", HomeCoverSkyInformation(qiblaBearing = 258.0).detailFor(3)?.headline)
        assertEquals("Face west", HomeCoverSkyInformation(qiblaBearing = 258.0, qiblaHeading = Double.NaN).detailFor(3)?.headline)
    }

    @Test fun missingLocationDoesNotProduceAnInventedBearing() {
        assertEquals("Enable location", HomeCoverSkyInformation().detailFor(3)?.headline)
        assertEquals("Enable location", HomeCoverSkyInformation(qiblaBearing = Double.NaN).detailFor(3)?.headline)
    }

    @Test fun suggestionsPreferASourceTeachingInsteadOfOnlyACitation() {
        assertEquals(HomeCoverSkyDetail("Prayer is light."), HomeCoverSkyInformation(
            suggestionTeaching = "Prayer is light.", suggestionSource = "Sahih Muslim 223",
        ).detailFor(4))
    }

    @Test fun artworkUsesAnotherAvailableReadingOnTheSamePage() {
        val reading = candidate("Prayer is light.")
        assertEquals(KnowledgeSourceKind.HADITH, homeFeaturedRecommendationKind(3))
        val slots = mapOf(homeRecommendationSlot(0, KnowledgeSourceKind.HADITH) to reading)
        assertNull(homeArtworkReading(1, slots, null))
        assertEquals("Prayer is light.", homeArtworkTeaching(homeArtworkReading(0, slots, HomeInterestRoutine.BEDTIME)))
    }

    @Test fun artworkKeepsLiveInformationWithTheTeaching() {
        val info = HomeCoverSkyInformation(
            prayerTeaching = "Prayer is light.", nextPrayerTime = "Asr starts at 3 PM",
            qiblaTeaching = "Prayer is light.", qiblaBearing = 10.0, qiblaHeading = 350.0,
        )
        assertEquals("Prayer is light.", info.detailFor(0)?.headline)
        assertEquals("Asr starts at 3 PM", info.detailFor(0)?.supporting)
        assertEquals("Turn 20° right", info.detailFor(3)?.supporting)
    }

    @Test fun longNarrationOffersAPromptBasedOnTheSourceInsteadOfTheCollection() {
        val reading = candidate("He described the Fajr prayer.")
        assertEquals("What does this Hadith teach about Fajr?", homeArtworkTeaching(reading))
        assertEquals("What does this Hadith teach about prayer?", homeArtworkTeaching(reading.copy(topic = "Witr Prayer")))
        assertEquals("What does this Hadith teach about prayer?",
            homeArtworkTeaching(candidate("He described Fajr and Maghrib.")))
        assertEquals("What can you learn from this narration?", homeArtworkTeaching(candidate("He left.")))
    }

    @Test fun artworkAvoidsQuotingFragmentsAndKeepsVerseReferences() {
        assertEquals("What can you learn from this narration?",
            homeArtworkTeaching(candidate("We have entered a new day 1 and with it all dominion is Allah’s.")))
        val fragment = candidate("Allah! This is a longer passage.")
        assertEquals("What can you learn from this narration?", homeArtworkTeaching(fragment))
        assertEquals("Reflect on Quran 16:1", homeArtworkTeaching(fragment.copy(
            target = NowNudgeKnowledgeTarget.QuranAyah(16, 1),
        )))
    }
}
