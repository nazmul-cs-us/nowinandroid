package com.starception.submission.feature.prayertimes

import org.junit.Assert.*
import org.junit.Test

class HomeRecommendationTimeTest {
    @Test fun aMidnightOrForegroundChangeCannotReplaceAnOpenReading() {
        val old = HomePresentationWindow("2026-12-17", "first")
        assertEquals(old, old.refresh("2026-12-18", "second", readingOpen = true))
        assertEquals(HomePresentationWindow("2026-12-18", "second"), old.refresh("2026-12-18", "second", readingOpen = false))
    }
    @Test fun aKnownPrayerKeepsFallbackContextConsistentWithoutPromotingUpcomingFajr() {
        assertEquals("night", NowNudgeKnowledgeRankingContext(nowMinute = 240, currentPrayer = "Isha", nextPrayer = "Fajr").homeReadingTime)
        assertEquals("morning", NowNudgeKnowledgeRankingContext(nowMinute = 360, currentPrayer = "Fajr").homeReadingTime)
        assertEquals("midday", NowNudgeKnowledgeRankingContext(nowMinute = 720, currentPrayer = "Dhuhr").homeReadingTime)
        assertEquals("evening", NowNudgeKnowledgeRankingContext(nowMinute = 990, currentPrayer = "Asr").homeReadingTime)
        assertEquals("night", NowNudgeKnowledgeRankingContext(nowMinute = 180, nextPrayer = "Fajr").homeReadingTime)
    }
    @Test fun everyPrayerBasedWindowAndMidnightUsesOneConsistentContext() {
        val schedule = HomeRoutinePrayerSchedule(330, 390, 735, 930, 1050, 1140)
        val expected = mapOf(0 to "night", 329 to "night", 330 to "morning", 509 to "morning", 510 to "midday",
            929 to "midday", 930 to "evening", 1139 to "evening", 1140 to "night", 1439 to "night")
        for ((minute, label) in expected) {
            assertEquals("minute $minute", label, NowNudgeKnowledgeRankingContext(nowMinute = minute, routinePrayerSchedule = schedule).homeReadingTime)
        }
    }
    @Test fun anIshaAfterMidnightDoesNotBecomeMorningBeforeFajr() {
        val schedule = HomeRoutinePrayerSchedule(330, 390, 735, 930, 1050, 30)
        assertTrue(schedule.valid)
        for ((minute, label) in mapOf(0 to "evening", 29 to "evening", 30 to "night", 329 to "night", 330 to "morning")) {
            assertEquals(label, NowNudgeKnowledgeRankingContext(nowMinute = minute, routinePrayerSchedule = schedule).homeReadingTime)
        }
    }
    @Test fun missingCalculationsHaveDefinedFallbacksForAllClockWindows() {
        for ((hour, label) in mapOf(0 to "night", 4 to "morning", 10 to "morning", 11 to "midday", 15 to "midday", 16 to "evening", 20 to "evening", 21 to "night", 23 to "night")) {
            assertEquals(label, NowNudgeKnowledgeRankingContext(nowMinute = hour * 60).homeReadingTime)
        }
    }
}
