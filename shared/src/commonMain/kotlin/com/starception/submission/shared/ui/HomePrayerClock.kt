package com.starception.submission.shared.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import com.starception.submission.feature.prayertimes.ValleyClockFace
import com.starception.submission.feature.prayertimes.valleyDuration
import com.starception.submission.shared.SharedPrayerSlot
import kotlinx.coroutines.delay
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

internal data class ValleyReading(val text: String, val subtitle: String)

internal fun valleyReading(slots: List<SharedPrayerSlot>, instant: Instant, zone: TimeZone): ValleyReading {
    val now = instant.toLocalDateTime(zone)
    val seconds = now.time.toSecondOfDay()
    fun remaining(slot: SharedPrayerSlot): Int {
        val gap = (slot.hour * 3600 + slot.minute * 60 - seconds).mod(86400)
        return if (gap == 0) 86400 else gap
    }
    val next = slots.filter { it.name != "Sunrise" }.minByOrNull(::remaining)
        ?: return ValleyReading(now.time.toString().take(5), "Local time")
    val delta = remaining(next)
    val friday = now.dayOfWeek == if (seconds + delta >= 86400) DayOfWeek.THURSDAY else DayOfWeek.FRIDAY
    val name = if (friday && next.name == "Dhuhr") "Jumu'ah" else next.name
    return ValleyReading(valleyDuration(delta.toLong()), "Until $name · ${next.scheduleTime} ${next.schedulePeriod}")
}

@Composable
internal fun HomePrayerClock(
    slots: List<SharedPrayerSlot>,
    zone: TimeZone,
    modifier: Modifier,
    dashboard: Boolean = false,
) {
    val instant by produceState(Clock.System.now()) {
        while (true) {
            value = Clock.System.now()
            delay(1000L - value.nanosecondsOfSecond / 1_000_000)
        }
    }
    val reading = valleyReading(slots, instant, zone)
    ValleyClockFace(reading.text, reading.subtitle, modifier, dashboard)
}
