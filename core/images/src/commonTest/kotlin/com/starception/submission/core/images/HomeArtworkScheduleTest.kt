/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.core.images

import kotlin.time.Instant
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class HomeArtworkScheduleTest {
    @Test fun selectingAThemeOptsInAndPersistsAnImmediateSyncRequest() {
        var saved = ""
        val settings = HomeArtworkSettings(null) { saved = it }
        assertEquals(ArtworkTheme.NATURE, settings.theme)
        settings.selectTheme(ArtworkTheme.SPACE)
        assertTrue(settings.onlineEnabled)
        assertEquals(1, settings.refreshRevision)
        assertEquals(ArtworkTheme.SPACE, HomeArtworkSettings(saved) {}.theme)
        assertTrue(HomeArtworkSettings(saved) {}.onlineEnabled)
    }
    @Test fun natureUpgradeShowsBundledPortraitsAndPreservesSavedThemeAndCadence() {
        val legacy = "DAILY|1794092400|3|online"
        var migrated = ""
        val settings = HomeArtworkSettings(legacy) { migrated = it }
        assertEquals(ArtworkTheme.NATURE, settings.theme)
        assertEquals(3, settings.schedule.rotation)
        assertEquals(false, settings.onlineEnabled)
        assertTrue(migrated.contains("|offline|NATURE|"))
        for (theme in ArtworkTheme.entries) {
            val saved = "$legacy|${theme.name}"
            val restored = HomeArtworkSettings(saved) {}
            assertEquals(theme, restored.theme)
            assertEquals(settings.schedule, restored.schedule)
            assertEquals(theme != ArtworkTheme.NATURE, restored.onlineEnabled)
        }
    }
    private val dubai = TimeZone.of("Asia/Dubai")
    private val anchor = Instant.parse("2026-11-07T19:30:00Z") // 23:30 locally

    @Test
    fun dailyChangesAtLocalMidnightRatherThanUtcOrAfter24Hours() {
        val schedule = HomeArtworkSchedule(anchor = anchor)
        assertEquals(0, schedule.rotationAt(Instant.parse("2026-11-07T19:59:59Z"), dubai))
        assertEquals(1, schedule.rotationAt(Instant.parse("2026-11-07T20:00:00Z"), dubai))
        assertEquals(1, schedule.rotationAt(Instant.parse("2026-11-08T19:00:00Z"), dubai))
        assertEquals(4, schedule.rotationAt(Instant.parse("2026-11-11T08:00:00Z"), dubai))
    }

    @Test
    fun hourlyWaitsAFullHourAndWeeklyWaitsSevenLocalDays() {
        val hourly = HomeArtworkSchedule(ArtworkFrequency.HOURLY, anchor)
        assertEquals(0, hourly.rotationAt(Instant.parse("2026-11-07T20:29:59Z"), dubai))
        assertEquals(1, hourly.rotationAt(Instant.parse("2026-11-07T20:30:00Z"), dubai))
        val weekly = HomeArtworkSchedule(ArtworkFrequency.WEEKLY, anchor)
        assertEquals(0, weekly.rotationAt(Instant.parse("2026-11-13T19:59:59Z"), dubai))
        assertEquals(1, weekly.rotationAt(Instant.parse("2026-11-13T20:00:00Z"), dubai))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun hourlyStreamUpdatesAtItsExactDeadlineAndCatchesUpWhenRecollected() = runTest {
        val start = Instant.parse("2026-11-09T08:12:17Z")
        val schedule = HomeArtworkSchedule(ArtworkFrequency.HOURLY, start)
        val clock = object : Clock {
            override fun now() = start + testScheduler.currentTime.milliseconds
        }
        val updates = mutableListOf<HomeArtworkState>()
        var observer = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            homeArtworkUpdates(schedule, clock) { dubai }.collect(updates::add)
        }
        assertEquals(0, updates.last().rotation)
        assertEquals(Instant.parse("2026-11-09T09:12:17Z"), updates.last().nextUpdateAt)
        advanceTimeBy(3_599_999)
        runCurrent()
        assertEquals(0, updates.last().rotation)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, updates.last().rotation)
        observer.cancel()
        advanceTimeBy(7_200_000)
        observer = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            homeArtworkUpdates(schedule, clock) { dubai }.collect(updates::add)
        }
        assertEquals(3, updates.last().rotation)
        assertEquals(Instant.parse("2026-11-09T12:12:17Z"), updates.last().nextUpdateAt)
        observer.cancel()
    }

    @Test
    fun nextUpdateUsesTheSameCalendarBoundariesAsRotation() {
        val now = Instant.parse("2026-11-07T19:45:00Z")
        assertEquals(Instant.parse("2026-11-07T20:30:00Z"),
            HomeArtworkSchedule(ArtworkFrequency.HOURLY, anchor).nextUpdateAt(now, dubai))
        assertEquals(Instant.parse("2026-11-07T20:00:00Z"),
            HomeArtworkSchedule(ArtworkFrequency.DAILY, anchor).nextUpdateAt(now, dubai))
        assertEquals(Instant.parse("2026-11-13T20:00:00Z"),
            HomeArtworkSchedule(ArtworkFrequency.WEEKLY, anchor).nextUpdateAt(now, dubai))
        assertEquals(Instant.parse("2026-11-30T20:00:00Z"),
            HomeArtworkSchedule(ArtworkFrequency.MONTHLY, anchor).nextUpdateAt(now, dubai))
        assertEquals(null, HomeArtworkSchedule(ArtworkFrequency.FIXED, anchor).nextUpdateAt(now, dubai))
    }

    @Test
    fun monthlyUsesCalendarMonthsIncludingLeapYears() {
        val schedule = HomeArtworkSchedule(ArtworkFrequency.MONTHLY, Instant.parse("2028-01-31T12:00:00Z"))
        assertEquals(1, schedule.rotationAt(Instant.parse("2028-02-29T12:00:00Z"), dubai))
        assertEquals(2, schedule.rotationAt(Instant.parse("2028-02-29T20:00:00Z"), dubai))
    }

    @Test
    fun dailyStillChangesOnShortDayAcrossDaylightSaving() {
        val zone = TimeZone.of("America/New_York")
        val schedule = HomeArtworkSchedule(anchor = Instant.parse("2026-03-08T05:00:00Z"))
        assertEquals(1, schedule.rotationAt(Instant.parse("2026-03-09T04:00:00Z"), zone))
    }

    @Test
    fun changingFrequencyKeepsCurrentSetAndFixedSurvivesRelaunch() {
        val now = Instant.parse("2026-11-10T10:00:00Z")
        val initial = HomeArtworkSchedule(anchor = anchor)
        val fixed = initial.withFrequency(ArtworkFrequency.FIXED, now, dubai)
        assertEquals(initial.rotationAt(now, dubai), fixed.rotationAt(now, dubai))
        val restored = HomeArtworkSchedule.decode(fixed.encode())
        assertEquals(fixed, restored)
        assertEquals(3, restored.rotationAt(Instant.parse("2027-11-10T10:00:00Z"), dubai))
        val resumed = restored.withFrequency(ArtworkFrequency.DAILY, now, dubai)
        assertEquals(3, resumed.rotationAt(now, dubai))
        assertEquals(4, resumed.rotationAt(Instant.parse("2026-11-11T10:00:00Z"), dubai))
    }

    @Test
    fun manualRefreshPersistsAndPreservesEveryCadenceAndItsNextBoundary() {
        val now = Instant.parse("2026-11-10T10:00:00Z")
        for (frequency in ArtworkFrequency.entries) {
            val original = HomeArtworkSchedule(frequency, anchor, rotation = 2)
            var saved = original.encode()
            val settings = HomeArtworkSettings(saved) { saved = it }
            settings.refreshNow()
            val refreshed = HomeArtworkSchedule.decode(saved)
            assertEquals(original.anchor, refreshed.anchor)
            assertEquals(frequency, refreshed.frequency)
            assertEquals(original.rotationAt(now, dubai) + 1, refreshed.rotationAt(now, dubai))
            val tomorrow = Instant.parse("2026-11-11T10:00:00Z")
            assertEquals(original.rotationAt(tomorrow, dubai) - original.rotationAt(now, dubai),
                refreshed.rotationAt(tomorrow, dubai) - refreshed.rotationAt(now, dubai))
            assertEquals(refreshed, HomeArtworkSettings(saved) {}.schedule)
            for (page in 0..4) {
                assertNotEquals(homeArtworkIndex(page, original.rotationAt(now, dubai)),
                    homeArtworkIndex(page, refreshed.rotationAt(now, dubai)))
            }
        }
    }

    @Test
    fun onlyThemeSelectionCanReusePreviouslyViewedReviewedImages() {
        val settings = HomeArtworkSettings(null) {}
        assertEquals(false, settings.reuseReviewedOnRefresh)
        settings.selectTheme(ArtworkTheme.SPACE)
        assertEquals(true, settings.reuseReviewedOnRefresh)
        settings.refreshNow()
        assertEquals(false, settings.reuseReviewedOnRefresh)
    }

    @Test
    fun missingOrCorruptPreferenceDefaultsToDailyWithoutCrashing() {
        for (saved in listOf(null, "", "WEEKLY|bad|1", "UNKNOWN|0|0", "DAILY|0|-1")) {
            val schedule = HomeArtworkSchedule.decode(saved, anchor)
            assertEquals(ArtworkFrequency.DAILY, schedule.frequency)
            assertEquals(anchor, schedule.anchor)
            assertEquals(0, schedule.rotation)
        }
    }

    @Test
    fun invalidPreferencesNeverOptIntoOnlineDownloads() {
        for (value in listOf(null, "", "WEEKLY|bad|1", "UNKNOWN|0|0", "DAILY|0|-1", "DAILY|0|0|unknown", "UNKNOWN|0|0|online")) {
            var persisted = ""
            val settings = HomeArtworkSettings(value) { persisted = it }
            assertEquals(false, settings.onlineEnabled)
            assertTrue(persisted.contains("|offline|"))
            assertEquals(false, HomeArtworkSettings(persisted) {}.onlineEnabled)
        }
    }

    @Test
    fun legacyCadencesSurviveAndExplicitOptInSurvivesRelaunch() {
        val legacy = HomeArtworkSchedule(anchor = anchor).encode()
        var persisted = ""
        val migrated = HomeArtworkSettings(legacy) { persisted = it }
        assertEquals(false, migrated.onlineEnabled)
        assertEquals(legacy, HomeArtworkSettings(persisted) {}.schedule.encode())
        assertEquals(false, HomeArtworkSettings(persisted) {}.onlineEnabled)

        val fresh = HomeArtworkSettings(null) { persisted = it }
        assertEquals(false, fresh.onlineEnabled)
        fresh.setFrequency(ArtworkFrequency.DAILY)
        assertTrue(HomeArtworkSettings(persisted) {}.onlineEnabled)
        fresh.setFrequency(ArtworkFrequency.FIXED)
        fresh.refreshNow()
        val restored = HomeArtworkSettings(persisted) {}
        assertTrue(restored.onlineEnabled)
        assertEquals(ArtworkFrequency.FIXED, restored.schedule.frequency)
        assertEquals(fresh.schedule.encode(), restored.schedule.encode())
    }

    @Test
    fun clockMovingBackDoesNotProduceInvalidArtwork() {
        val schedule = HomeArtworkSchedule(anchor = anchor, rotation = 2)
        assertEquals(2, schedule.rotationAt(Instant.parse("2025-01-01T00:00:00Z"), dubai))
    }

    @Test
    fun everyPageHasDifferentArtAndAllPagesChangeAtEachRotation() {
        for (rotation in 0..100) {
            val indices = (0..4).map { homeArtworkIndex(it, rotation) }
            assertEquals(5, indices.toSet().size)
            indices.forEachIndexed { page, index ->
                assertTrue(index in homeArtworkGallery.indices)
                assertNotEquals(index, homeArtworkIndex(page, rotation + 1))
            }
        }
        assertTrue(homeArtworkIndex(4, Int.MAX_VALUE) in homeArtworkGallery.indices)
    }
}
