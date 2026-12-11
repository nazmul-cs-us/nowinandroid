package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.starception.submission.prayer.model.DayPrayerTimes
import com.starception.submission.prayer.model.PrayerTime
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

/** Sunrise is an astronomical event, not the next obligatory prayer. */
internal fun nextExpandedPrayer(times: DayPrayerTimes, now: LocalTime): PrayerTime? =
    times.getAllPrayers(now).firstOrNull { it.name != "Sunrise" && it.time.isAfter(now) }

internal fun expandedPrayerCountdown(now: LocalTime, next: LocalTime): String {
    val seconds = Duration.between(now, next).seconds
    if (seconds <= 0) return "Starting now"
    return "Starts in ${prayerArcDurationText(prayerArcMinutes(seconds, roundUp = true))}"
}

/** Reference-led, unboxed prayer clock. Scrubbing is local presentation state only. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun ExpandedPrayerNowStage(
    prayerTimes: DayPrayerTimes?,
    currentTime: LocalTime,
    today: LocalDate = LocalDate.now(),
    displayName: (String) -> String = { it },
    displayTime: (String) -> String,
    timelineProgress: Float? = null,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val bottomSpace = (maxHeight * .08f).coerceIn(24.dp, 64.dp)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight).padding(top = 8.dp, bottom = bottomSpace).testTag("expandedPrayerCopy"),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
            if (prayerTimes == null || prayerTimes.date.toLocalDate() != today) {
                Text("Today's prayer times are not available", color = Color.White,
                    style = MaterialTheme.typography.headlineSmall)
                return@Column
            }
            val events = prayerTimes.getAllPrayers(currentTime)
            val next = nextExpandedPrayer(prayerTimes, currentTime)
            val window = expandedPrayerArcWindow(prayerTimes, currentTime)
            var previewTime by remember(prayerTimes, window) { mutableStateOf<LocalTime?>(null) }
            val shownTime = previewTime ?: currentTime
            val current = window?.start ?: events.lastOrNull { !it.time.isAfter(currentTime) }
            val elapsed = current?.let { prayerArcMinutes(Duration.between(it.time, shownTime).seconds) }
            val until = next?.let { prayerArcMinutes(Duration.between(shownTime, it.time).seconds, roundUp = true) }
            val label = current?.let { "since ${displayName(it.name)}" } ?: next?.let { "until ${displayName(it.name)}" }.orEmpty()

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                if (window != null) {
                    PrayerWindowArc(window, window.fraction(shownTime), label, elapsed ?: 0,
                        startLabel = displayTime(window.start.name), endLabel = displayTime(window.end.name),
                        previewDescription = (if (previewTime != null) "Preview. " else "Now. ") +
                            "${prayerArcDurationText(elapsed ?: 0)} $label. ${until?.let(::prayerArcDurationText).orEmpty()}" +
                            next?.let { " until ${displayName(it.name)}" }.orEmpty(),
                        onPreview = { previewTime = window.timeAt(it) })
                } else {
                    Spacer(Modifier.height(32.dp))
                    PrayerArcDuration(elapsed ?: until ?: 0, true, Modifier.testTag("prayerArcElapsed"))
                    Text(label.ifEmpty { "A moment to reflect" }, color = PrayerArcGold,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Light)
                }
                Box(Modifier.fillMaxWidth().heightIn(min = 72.dp), contentAlignment = Alignment.Center) {
                    previewTime?.let { time ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                            Text("Preview · ${time.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))}",
                                color = PrayerArcGold, style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.testTag("prayerArcPreview"))
                            TextButton(onClick = { previewTime = null }) { Text("Back to now", color = PrayerArcGold) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()
                .testTag("expandedPrayerCountdown")) {
                if (next != null) {
                    PrayerArcDuration(until ?: 0, false, Modifier.testTag("prayerArcRemaining"))
                    Text("until ${displayName(next.name)}", color = PrayerArcGold,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Light,
                        textAlign = TextAlign.Center)
                } else {
                    Text("Last prayer today", color = PrayerArcGold, style = MaterialTheme.typography.titleMedium)
                    Text("Isha · ${displayTime("Isha")}", color = PrayerArcGold.copy(alpha = .8f),
                        style = MaterialTheme.typography.bodyLarge)
                    Text("Next prayer time unavailable", color = PrayerArcGold.copy(alpha = .7f),
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
