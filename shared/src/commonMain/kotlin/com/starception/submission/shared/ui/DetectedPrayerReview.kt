package com.starception.submission.shared.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.starception.submission.shared.salah.DetectedPrayerReviews
import com.starception.submission.shared.salah.FARD_PRAYERS
import com.starception.submission.shared.salah.SalahTracker
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

@Composable
internal fun DetectedPrayerStatus(sources: Map<String, String>, today: LocalDate, timeZone: TimeZone) {
    val pending by DetectedPrayerReviews.pending.collectAsState()
    val recent = pending.filter { today.toEpochDays() - it.date(timeZone).toEpochDays() in -1..7 }
    if (recent.isNotEmpty()) {
        TextButton(
            onClick = { DetectedPrayerReviews.open(recent.first()) },
            modifier = Modifier.fillMaxWidth().testTag("detected-prayer-pending-reviews"),
        ) {
            Text(
                if (recent.size == 1) "Review detected prayer" else "Review ${recent.size} detected prayers",
                color = Color.White,
            )
        }
    }
    sources.entries.groupBy({ it.value }, { it.key }).forEach { (source, prayers) ->
        Text(
            "$source · ${prayers.joinToString()}",
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
internal fun DetectedPrayerReviewHost(
    tracker: SalahTracker,
    today: LocalDate,
    timeZone: TimeZone,
    onConfirmed: () -> Unit,
) {
    val selected by DetectedPrayerReviews.selected.collectAsState()
    val review = selected ?: return
    val dates = remember(today) {
        (0..7).map { LocalDate.fromEpochDays(today.toEpochDays() - it) }
    }
    var date by remember(review, dates, timeZone) {
        mutableStateOf(review.date(timeZone).takeIf { it in dates } ?: today)
    }
    var datesOpen by remember(review) { mutableStateOf(false) }
    var prayer by remember(review, date) { mutableStateOf<String?>(null) }
    val completed = tracker.completed(date)
    AlertDialog(
        onDismissRequest = DetectedPrayerReviews::close,
        modifier = Modifier.testTag("detected-prayer-review"),
        title = { Text("Review detected prayer") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val time = Instant.fromEpochMilliseconds(review.startedAt).toLocalDateTime(timeZone)
                Text("${review.source.label} · ${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}",
                    style = MaterialTheme.typography.labelLarge)
                Text("${review.rakahs} estimated rak’ah${if (review.rakahs == 1) "" else "s"}")
                Text("Choose a prayer to mark it complete.")
                Box {
                    TextButton(onClick = { datesOpen = true }) { Text("Prayer date · $date") }
                    DropdownMenu(expanded = datesOpen, onDismissRequest = { datesOpen = false }) {
                        dates.forEach { option ->
                            DropdownMenuItem(text = { Text(option.toString()) }, onClick = {
                                date = option
                                datesOpen = false
                            })
                        }
                    }
                }
                Column(Modifier.selectableGroup()) {
                    FARD_PRAYERS.forEach { name ->
                        val marked = name in completed
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(prayer == name, enabled = !marked, role = Role.RadioButton) { prayer = name }
                                .testTag("detected-prayer-choice-$name"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RadioButton(prayer == name, onClick = null, enabled = !marked)
                            Text(name, Modifier.weight(1f))
                            if (marked) Text("Already marked", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                TextButton(onClick = { DetectedPrayerReviews.resolve(review) }) { Text("Not a daily prayer") }
            }
        },
        confirmButton = {
            TextButton(
                enabled = prayer?.let { it !in completed } == true && date in dates,
                onClick = {
                    val name = prayer ?: return@TextButton
                    tracker.markDetected(date, name, review.source)
                    DetectedPrayerReviews.resolve(review)
                    onConfirmed()
                },
                modifier = Modifier.testTag("detected-prayer-confirm"),
            ) { Text(prayer?.let { "Mark $it complete" } ?: "Choose prayer") }
        },
        dismissButton = { TextButton(onClick = DetectedPrayerReviews::close) { Text("Not now") } },
    )
}
