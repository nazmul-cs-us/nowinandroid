package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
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
    val context = LocalContext.current
    val style by rememberPrayerArcStyle()
    var showStyles by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val bottomSpace = (maxHeight * .08f).coerceIn(24.dp, 64.dp)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight).padding(top = 8.dp, bottom = bottomSpace).testTag("expandedPrayerCopy"),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
            if (prayerTimes == null || prayerTimes.date.toLocalDate() != today) {
                Text("Today's prayer times are not available", color = Color.White, modifier = Modifier.padding(end = 48.dp),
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
            val countdownFirst = style == PrayerArcStyle.COUNTDOWN && next != null
            val primaryMinutes = if (countdownFirst) until ?: 0 else elapsed ?: until ?: 0
            val primaryLabel = if (countdownFirst) "until ${displayName(next!!.name)}" else label
            val primaryTag = if (countdownFirst) "prayerArcRemaining" else "prayerArcElapsed"

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                if (window != null) {
                    PrayerWindowArc(window, window.fraction(shownTime), primaryLabel, primaryMinutes,
                        startLabel = displayTime(window.start.name), endLabel = displayTime(window.end.name),
                        previewDescription = (if (previewTime != null) "Preview. " else "Now. ") +
                            "${prayerArcDurationText(elapsed ?: 0)} $label. ${until?.let(::prayerArcDurationText).orEmpty()}" +
                            next?.let { " until ${displayName(it.name)}" }.orEmpty(),
                        onPreview = { previewTime = window.timeAt(it) },
                        style = style, startName = displayName(window.start.name), endName = displayName(window.end.name),
                        counterTag = primaryTag)
                } else {
                    Spacer(Modifier.height(32.dp))
                    PrayerArcDuration(primaryMinutes, true, Modifier.testTag(primaryTag), style)
                    Text(primaryLabel.ifEmpty { "A moment to reflect" }, color = PrayerArcGold,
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
                    when {
                        countdownFirst && current != null -> {
                            Text(displayName(current.name), color = PrayerArcGold.copy(alpha = .75f),
                                style = MaterialTheme.typography.labelMedium)
                            PrayerArcDuration(elapsed ?: 0, false, Modifier.testTag("prayerArcElapsed"), style, suffix = " ago")
                            Text("Started at ${displayTime(current.name)}", color = PrayerArcGold.copy(alpha = .8f),
                                style = MaterialTheme.typography.bodySmall)
                        }
                        countdownFirst -> {
                            Text("Next prayer", color = PrayerArcGold.copy(alpha = .75f), style = MaterialTheme.typography.labelMedium)
                            Text("${displayName(next.name)} · ${displayTime(next.name)}", color = PrayerArcGold,
                                style = MaterialTheme.typography.titleMedium)
                        }
                        style == PrayerArcStyle.MINIMAL -> {
                            Text(displayName(next.name), color = PrayerArcGold.copy(alpha = .8f),
                                style = MaterialTheme.typography.labelMedium)
                            PrayerArcDuration(until ?: 0, false, Modifier.testTag("prayerArcRemaining"), style, prefix = "in ")
                            Text(displayTime(next.name), color = PrayerArcGold.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall)
                        }
                        else -> {
                            PrayerArcDuration(until ?: 0, false, Modifier.testTag("prayerArcRemaining"), style)
                            Text("until ${displayName(next.name)}", color = PrayerArcGold,
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Light,
                                textAlign = TextAlign.Center)
                        }
                    }
                } else {
                    Text("Last prayer today", color = PrayerArcGold, style = MaterialTheme.typography.titleMedium)
                    Text("Isha · ${displayTime("Isha")}", color = PrayerArcGold.copy(alpha = .8f),
                        style = MaterialTheme.typography.bodyLarge)
                    Text("Next prayer time unavailable", color = PrayerArcGold.copy(alpha = .7f),
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        IconButton(onClick = { showStyles = true }, modifier = Modifier.align(Alignment.TopEnd)
            .size(48.dp).testTag("prayerArcStyleButton")) {
            Icon(Icons.Default.Tune, contentDescription = "Prayer display style", tint = PrayerArcGold.copy(alpha = .85f))
        }
    }
    if (showStyles) {
        PrayerArcStyleSheet(style, onSelect = { selected ->
            PrayerArcStyles.select(context, selected)
            showStyles = false
        }, onDismiss = { showStyles = false })
    }
}
