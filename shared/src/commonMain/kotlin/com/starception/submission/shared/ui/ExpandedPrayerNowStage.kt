package com.starception.submission.shared.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.starception.submission.shared.SharedPrayerDay
import com.starception.submission.shared.salah.FARD_PRAYERS
import com.starception.submission.shared.storage.platformKeyValueStore

internal enum class PrayerArcStyle(
    val title: String,
    val sweepDegrees: Float,
    val tickIntervals: Int,
) {
    PRECISION("Precision dial", 140f, 12),
    MINIMAL("Minimal arc", 150f, 1),
    COUNTDOWN("Countdown first", 140f, 6),
}

private const val ARC_STYLE_KEY = "home_prayer_arc_style"

@Composable
internal fun ExpandedPrayerNowStage(day: SharedPrayerDay) {
    val store = remember { platformKeyValueStore() }
    var style by remember {
        mutableStateOf(PrayerArcStyle.entries.firstOrNull { it.name == store.getString(ARC_STYLE_KEY) }
            ?: PrayerArcStyle.PRECISION)
    }
    var choosingStyle by remember { mutableStateOf(false) }
    val events = day.slots.sortedBy { it.minuteOfDay }
    val current = events.lastOrNull { it.minuteOfDay <= day.nowMinute }
    val upcoming = events.filter { it.minuteOfDay > day.nowMinute }
    val next = upcoming.firstOrNull { it.name in FARD_PRAYERS }
    val end = upcoming.firstOrNull()
    val window = if (current != null && end != null) PrayerArcWindow(current, end) else null
    var previewMinute by remember(window) { mutableStateOf<Int?>(null) }
    val minute = previewMinute ?: day.nowMinute
    val elapsed = current?.let { (minute - it.minuteOfDay).coerceAtLeast(0).toLong() }
    val remaining = next?.let { (it.minuteOfDay - minute).coerceAtLeast(0).toLong() }
    val countdownFirst = style == PrayerArcStyle.COUNTDOWN && next != null
    fun name(value: String) = if (day.isFriday && value == "Dhuhr") "Jumu’ah" else value
    val primaryLabel = when {
        countdownFirst -> "until ${name(next.name)}"
        current != null -> "since ${name(current.name)}"
        next != null -> "until ${name(next.name)}"
        else -> ""
    }
    val primaryMinutes = if (countdownFirst) remaining else elapsed ?: remaining
    val counterTag = if (countdownFirst || current == null) "prayerArcRemaining" else "prayerArcElapsed"

    BoxWithConstraints(Modifier.fillMaxSize().testTag("expandedPrayerCopy")) {
        val height = maxHeight
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = height)
                .padding(top = 48.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            if (primaryMinutes == null) {
                Text("Today's prayer times are unavailable", color = PrayerArcGold)
            } else if (window != null) {
                PrayerWindowArc(
                    window = window,
                    fraction = window.fraction(minute),
                    label = primaryLabel,
                    minutes = primaryMinutes,
                    startLabel = prayerClockTime(window.start.minuteOfDay),
                    endLabel = prayerClockTime(window.end.minuteOfDay),
                    previewDescription = "${if (previewMinute == null) "Now" else "Preview"} · ${prayerClockTime(minute)} · " +
                        "${prayerArcDurationText(primaryMinutes)} $primaryLabel",
                    onPreview = { previewMinute = window.minuteAt(it) },
                    style = style,
                    startName = name(window.start.name),
                    endName = name(window.end.name),
                    counterTag = counterTag,
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PrayerArcDuration(primaryMinutes, large = true, Modifier.testTag(counterTag), style)
                    Text(primaryLabel, color = PrayerArcGold, style = MaterialTheme.typography.titleMedium)
                }
            }

            previewMinute?.let {
                Text("Preview · ${prayerClockTime(it)}", color = PrayerArcGold, modifier = Modifier.testTag("prayerArcPreview"))
                TextButton(onClick = { previewMinute = null }) { Text("Back to now", color = PrayerArcGold) }
            }
            Column(
                Modifier.fillMaxWidth().padding(top = 24.dp).testTag("expandedPrayerCountdown"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    next == null && current != null -> {
                        Text("Last prayer today", color = PrayerArcGold)
                        Text("${name(current.name)} · ${prayerClockTime(current.minuteOfDay)}", color = PrayerArcGold)
                    }
                    countdownFirst && current != null && elapsed != null -> {
                        PrayerArcDuration(elapsed, large = false, Modifier.testTag("prayerArcElapsed"), style, suffix = " ago")
                        Text("${name(current.name)} · Started at ${prayerClockTime(current.minuteOfDay)}", color = PrayerArcGold)
                    }
                    next != null && remaining != null && current != null -> {
                        PrayerArcDuration(remaining, large = false, Modifier.testTag("prayerArcRemaining"), style)
                        Text("until ${name(next.name)}", color = PrayerArcGold)
                    }
                    next != null -> Text("${name(next.name)} · ${prayerClockTime(next.minuteOfDay)}", color = PrayerArcGold)
                }
            }
        }
        IconButton(
            onClick = { choosingStyle = true },
            modifier = Modifier.align(Alignment.TopEnd).testTag("prayerArcStyleButton"),
        ) {
            Icon(Icons.Default.Tune, contentDescription = "Prayer display style", tint = PrayerArcGold)
        }
    }
    if (choosingStyle) {
        AlertDialog(
            onDismissRequest = { choosingStyle = false },
            title = { Text("Prayer display style") },
            text = {
                Column(Modifier.selectableGroup()) {
                    PrayerArcStyle.entries.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(style == option, role = Role.RadioButton) {
                                    store.putString(ARC_STYLE_KEY, option.name)
                                    style = option
                                    choosingStyle = false
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(style == option, onClick = null)
                            Text(option.title)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosingStyle = false }) { Text("Done") } },
        )
    }
}

private fun prayerClockTime(minute: Int): String {
    val hour = minute / 60
    return "${(hour + 11) % 12 + 1}:${(minute % 60).toString().padStart(2, '0')} ${if (hour < 12) "AM" else "PM"}"
}
