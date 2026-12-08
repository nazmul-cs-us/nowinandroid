package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.prayer.model.DayPrayerTimes
import com.starception.submission.prayer.model.PrayerTime
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

/** Sunrise is an astronomical event, not the next obligatory prayer. */
internal fun nextExpandedPrayer(times: DayPrayerTimes, now: LocalTime): PrayerTime? =
    times.getAllPrayers(now).firstOrNull { it.name != "Sunrise" && !it.time.isBefore(now) }

internal fun expandedPrayerCountdown(now: LocalTime, next: LocalTime): String {
    val seconds = Duration.between(now, next).seconds
    if (seconds <= 0) return "Starting now"
    val minutes = (seconds + 59) / 60
    return if (minutes < 60) "Starts in ${minutes}m" else "Starts in ${minutes / 60}h ${minutes % 60}m"
}

/** Expressive prayer copy over the photograph, balanced above the old bottom-pinned footer. */
@Composable
internal fun ExpandedPrayerNowStage(
    prayerTimes: DayPrayerTimes?,
    currentTime: LocalTime,
    today: LocalDate = LocalDate.now(),
    displayName: (String) -> String = { it },
    displayTime: (String) -> String,
    timelineProgress: Float? = null,
) {
    val ink = Color.White
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val breathingRoom = (maxHeight * .2f).coerceAtMost(120.dp)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = breathingRoom)
                .testTag("expandedPrayerCopy"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (prayerTimes == null || prayerTimes.date.toLocalDate() != today) {
                Text("Today's prayer times are not available", color = ink, style = MaterialTheme.typography.headlineSmall)
                return@Column
            }
            val prayers = prayerTimes.getAllPrayers(currentTime)
            val current = prayers.firstOrNull { it.isCurrently && it.name != "Sunrise" }
            val next = nextExpandedPrayer(prayerTimes, currentTime)
            val featured = current ?: next
            Text(featured?.let { "Make time for ${displayName(it.name)}" } ?: "A moment to reflect",
                color = ink, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp, lineHeight = 38.sp),
                fontWeight = FontWeight.Medium)
            val context = when {
                current != null -> {
                    val minutes = Duration.between(current.time, currentTime).toMinutes().coerceAtLeast(0)
                    when {
                        minutes == 0L -> "Just started"
                        minutes < 60 -> "${minutes}m since ${displayName(current.name)}"
                        else -> "${minutes / 60}h ${minutes % 60}m since ${displayName(current.name)}"
                    }
                }
                next != null -> expandedPrayerCountdown(currentTime, next.time)
                else -> "Isha began at ${displayTime("Isha")}"
            }
            Text(context, color = ink.copy(alpha = .9f), style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium)
            timelineProgress?.let { progress ->
                LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("expandedPrayerProgress"),
                    color = ink.copy(alpha = .92f), trackColor = ink.copy(alpha = .22f),
                    strokeCap = StrokeCap.Round, gapSize = 4.dp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (next != null) "Next prayer" else "Last prayer today", color = ink.copy(alpha = .76f),
                    style = MaterialTheme.typography.labelLarge)
                val upcoming = next ?: prayers.last()
                Text("${displayName(upcoming.name)} · ${displayTime(upcoming.name)}", color = ink,
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
            }
        }
    }
}
