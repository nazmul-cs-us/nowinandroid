package com.starception.submission.util

import com.starception.submission.prayer.model.DayPrayerTimes
import com.starception.submission.prayer.model.Location
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ScheduledDetectedPrayerNameResolverTest {
    private val schedule = DayPrayerTimes(
        date = LocalDate.of(2026, 12, 30).atStartOfDay(),
        fajr = LocalTime.of(5, 0),
        sunrise = LocalTime.of(6, 0),
        dhuhr = LocalTime.of(12, 0),
        asr = LocalTime.of(15, 0),
        maghrib = LocalTime.of(18, 0),
        isha = LocalTime.of(20, 0),
        location = Location(23.8, 90.4, 6.0, city = "Dhaka", countryCode = "BD"),
    )

    @Test fun resolvesOnlyTheScheduledObligatoryPrayerWindow() {
        assertEquals("Fajr", activeObligatoryPrayerAt(schedule, LocalTime.of(5, 30)))
        assertNull(activeObligatoryPrayerAt(schedule, LocalTime.of(6, 30)))
        assertEquals("Dhuhr", activeObligatoryPrayerAt(schedule, LocalTime.of(12, 30)))
        assertEquals("Isha", activeObligatoryPrayerAt(schedule, LocalTime.of(21, 0)))
        assertNull(activeObligatoryPrayerAt(schedule, LocalTime.of(22, 30)))
    }
}
