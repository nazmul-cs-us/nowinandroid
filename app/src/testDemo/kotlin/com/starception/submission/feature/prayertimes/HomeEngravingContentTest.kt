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
        assertEquals(HomeCoverSkyDetail("Maghrib in 42m", "Maghrib starts at 5:29 PM"), detail)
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
        assertEquals(HomeCoverSkyDetail("Start with ayah 1", "Al-Falaq"),
            HomeCoverSkyInformation(readingSurahName = "Al-Falaq").detailFor(2))
    }

    @Test fun corruptReadingPositionsAreNotPresentedAsRealProgress() {
        assertEquals(HomeCoverSkyDetail("Start with ayah 1", "Al-Falaq"),
            HomeCoverSkyInformation(readingSurahName = "Al-Falaq", readingResumeAyah = 20,
                readingFurthestAyah = 20, readingTotalAyahs = 5).detailFor(2))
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
}
