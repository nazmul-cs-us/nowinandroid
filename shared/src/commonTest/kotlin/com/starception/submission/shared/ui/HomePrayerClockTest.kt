package com.starception.submission.shared.ui

import com.starception.submission.shared.SharedPrayerSlot
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class HomePrayerClockTest {
    private val slots = listOf(
        SharedPrayerSlot("Fajr", hour = 5, minute = 30),
        SharedPrayerSlot("Sunrise", hour = 6, minute = 40),
        SharedPrayerSlot("Dhuhr", hour = 12, minute = 15),
        SharedPrayerSlot("Isha", hour = 19, minute = 0),
    )
    private val dubai = TimeZone.of("Asia/Dubai")

    @Test fun midnightWrapAndSeconds() {
        val now = Instant.parse("2026-12-24T19:59:59Z")
        assertEquals(ValleyReading("5:30:01", "Until Fajr · 5:30 AM"), valleyReading(slots, now, dubai))
        assertEquals("00:01", valleyReading(slots, Instant.parse("2026-12-25T01:29:59Z"), dubai).text)
    }

    @Test fun fajrBoundarySkipsSunriseAndUsesFridayName() {
        val now = Instant.parse("2026-12-25T01:30:00Z")
        assertEquals(ValleyReading("6:45:00", "Until Jumu'ah · 12:15 PM"), valleyReading(slots, now, dubai))
    }

    @Test fun missingScheduleShowsClockInSelectedZone() {
        assertEquals(ValleyReading("05:30", "Local time"),
            valleyReading(emptyList(), Instant.parse("2026-12-25T01:30:00Z"), dubai))
    }
}
