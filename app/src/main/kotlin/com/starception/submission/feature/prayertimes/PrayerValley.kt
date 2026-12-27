package com.starception.submission.feature.prayertimes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.starception.submission.feature.prayertimes.weather.getUpcomingPrayerForecastTarget
import com.starception.submission.prayer.model.DayPrayerTimes
import com.starception.submission.prayer.model.PrayerTimeOffsets
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

internal fun prayerValleySky(time: LocalTime, times: DayPrayerTimes?) = valleySky(
    time.toSecondOfDay(), times?.sunrise?.toSecondOfDay(), times?.dhuhr?.toSecondOfDay(),
    times?.asr?.toSecondOfDay(), times?.maghrib?.toSecondOfDay(),
    season = valleySeason(times?.date?.monthValue ?: LocalDateTime.now().monthValue, times?.location?.latitude ?: 0.0),
)

internal fun ValleySky.withDayEffect(enabled: Boolean): ValleySky =
    if (enabled) copy(night = false, daylight = 1f, warmth = 0f) else this

@Composable
internal fun ValleyClock(
    times: DayPrayerTimes?,
    offsets: PrayerTimeOffsets,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val now by produceState(LocalDateTime.now(), active) {
        while (active) {
            value = LocalDateTime.now()
            delay(1000L - value.nano / 1_000_000)
        }
    }
    val target = times?.let { getUpcomingPrayerForecastTarget(it, offsets, now) }
    val clock = remember { DateTimeFormatter.ofPattern("h:mm a") }
    val text = target?.let {
        valleyDuration(Duration.between(now.withNano(0), it.date.atTime(it.time)).seconds)
    } ?: now.format(DateTimeFormatter.ofPattern("HH:mm"))
    val subtitle = target?.let {
        "Until ${getPrayerDisplayName(it.prayerName, it.date)} · ${it.time.format(clock)}"
    } ?: "Local time"
    ValleyClockFace(text, subtitle, modifier)
}
