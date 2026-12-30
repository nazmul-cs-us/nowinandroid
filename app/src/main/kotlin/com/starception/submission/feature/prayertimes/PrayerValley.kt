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

internal fun prayerValleySky(
    time: LocalTime, times: DayPrayerTimes?, offsets: PrayerTimeOffsets = PrayerTimeOffsets(),
) = valleySky(
    time.toSecondOfDay(), times?.sunrise?.toSecondOfDay(), times?.dhuhr?.toSecondOfDay(),
    times?.asr?.toSecondOfDay(), times?.maghrib?.toSecondOfDay(),
    season = valleySeason(times?.date?.monthValue ?: LocalDateTime.now().monthValue, times?.location?.latitude ?: 0.0),
).withPrayerActivity(
    time.toSecondOfDay(),
    times?.fajr?.plusMinutes(offsets.fajr.toLong())?.toSecondOfDay(),
    times?.dhuhr?.plusMinutes(offsets.dhuhr.toLong())?.toSecondOfDay(),
    times?.asr?.plusMinutes(offsets.asr.toLong())?.toSecondOfDay(),
    times?.maghrib?.plusMinutes(offsets.maghrib.toLong())?.toSecondOfDay(),
    times?.isha?.plusMinutes(offsets.isha.toLong())?.toSecondOfDay(),
)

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
