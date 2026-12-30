package com.starception.submission.feature.prayertimes

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.starception.submission.R
import com.starception.submission.core.ui.FlaticonIcon
import com.starception.submission.core.ui.FlaticonIcons
import com.starception.submission.util.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
internal fun DetectedPrayerReviewHost() {
    val requested by PrayerDetectionReviewBus.sessionId.collectAsState()
    requested?.let { id -> key(id) { DetectedPrayerReviewDialog(id, PrayerDetectionReviewBus::dismiss) } }
}

@Composable
internal fun DetectedPrayerReviewDialog(id: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { DetectedPrayerSessions(context) }
    val revision by DetectedPrayerSessions.changes.collectAsState()
    val originalSession = remember(id) { store.find(id) }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val session = remember(id, revision, saving) {
        store.find(id)?.takeIf { it.reviewState == DetectedPrayerReviewState.PENDING }
            ?: originalSession?.takeIf { saving }
    }
    var selectedPrayer by rememberSaveable { mutableStateOf<String?>(null) }
    val today = LocalDate.now()
    var dateString by rememberSaveable {
        mutableStateOf((session?.prayerDate?.takeIf { it <= today && it >= today.minusDays(7) } ?: today).toString())
    }
    val date = LocalDate.parse(dateString)
    var datesOpen by remember { mutableStateOf(false) }
    val currentMarks by PrayerTracker.prayedPrayersToday.collectAsState()
    val marked = remember(date, currentMarks, revision) { PrayerTracker.getPrayedPrayers(date) }
    LaunchedEffect(context) { PrayerTracker.initialize(context) }
    val dismiss = { if (!saving) onDismiss() }
    if (session == null) {
        AlertDialog(onDismissRequest = dismiss, title = { Text(context.getString(R.string.detected_prayer_review_title)) },
            text = { Text(context.getString(R.string.detected_prayer_unavailable)) },
            confirmButton = { TextButton(onClick = dismiss) { Text(context.getString(R.string.detected_prayer_not_now)) } })
        return
    }
    fun consumeNotification() { SalahDetectionNotifier.cancelReview(context, id) }
    AlertDialog(
        onDismissRequest = dismiss,
        modifier = Modifier.testTag("detected-prayer-review"),
        icon = { FlaticonIcon(FlaticonIcons.POSTURE_TRAINING, null, Modifier.size(28.dp)) },
        title = { Text(context.getString(R.string.detected_prayer_review_title)) },
        text = {
            Column(Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SuggestionSourceLabel(session.method)
                Text(context.resources.getQuantityString(R.plurals.detected_prayer_estimated_cycles,
                    session.estimatedRakahs, session.estimatedRakahs), style = MaterialTheme.typography.titleSmall)
                Text(context.getString(R.string.detected_prayer_review_explanation), style = MaterialTheme.typography.bodySmall)
                Box {
                    TextButton(onClick = { datesOpen = true }, enabled = !saving, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(context.getString(R.string.detected_prayer_review_date, dateString))
                    }
                    DropdownMenu(expanded = datesOpen, onDismissRequest = { datesOpen = false }) {
                        (0L..7L).forEach { ago ->
                            val option = today.minusDays(ago)
                            DropdownMenuItem(text = { Text(option.toString()) }, onClick = {
                                dateString = option.toString(); selectedPrayer = null; datesOpen = false
                            })
                        }
                    }
                }
                Text(context.getString(R.string.detected_prayer_review_question), style = MaterialTheme.typography.titleSmall)
                Column(Modifier.selectableGroup()) {
                    DetectedPrayerSessions.DAILY_PRAYERS.forEach { prayer ->
                        val alreadyMarked = prayer in marked
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selectedPrayer == prayer, enabled = !saving && !alreadyMarked,
                                role = Role.RadioButton, onClick = { selectedPrayer = prayer })
                            .testTag("detected-prayer-choice-$prayer"), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedPrayer == prayer, onClick = null, enabled = !saving && !alreadyMarked)
                            Text(prayer, Modifier.weight(1f))
                            if (alreadyMarked) Text(context.getString(R.string.detected_prayer_already_marked), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                TextButton(enabled = !saving, onClick = {
                    saving = true
                    scope.launch {
                        withContext(Dispatchers.IO) { store.dismiss(id) }
                        withContext(Dispatchers.Main.immediate) { consumeNotification(); onDismiss() }
                    }
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(context.getString(R.string.detected_prayer_not_daily))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && selectedPrayer?.let { it !in marked } == true,
                modifier = Modifier.testTag("detected-prayer-confirm"), onClick = {
                    val prayer = selectedPrayer ?: return@TextButton
                    saving = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            try { store.confirm(id, prayer, date) }
                            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                            catch (_: Exception) { DetectedPrayerConfirmationResult.FAILED }
                        }
                        val text = when (result) {
                            DetectedPrayerConfirmationResult.MARKED -> context.getString(R.string.detected_prayer_marked, prayer, dateString)
                            DetectedPrayerConfirmationResult.ALREADY_MARKED -> context.getString(R.string.detected_prayer_already_saved, prayer, dateString)
                            DetectedPrayerConfirmationResult.FAILED -> context.getString(R.string.detected_prayer_save_failed)
                            else -> context.getString(R.string.detected_prayer_unavailable)
                        }
                        withContext(Dispatchers.Main.immediate) {
                            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                            if (result != DetectedPrayerConfirmationResult.FAILED) { consumeNotification(); onDismiss() }
                            else saving = false
                        }
                    }
                }) {
                Text(selectedPrayer?.let { context.getString(R.string.detected_prayer_confirm, it) }
                    ?: context.getString(R.string.detected_prayer_choose))
            }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = dismiss) { Text(context.getString(R.string.detected_prayer_not_now)) } },
    )
}

@Composable
private fun SuggestionSourceLabel(method: PrayerDetectionMethod) {
    val context = LocalContext.current
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(context.getString(if (method == PrayerDetectionMethod.MOTION_PATTERN) R.string.detected_prayer_source_motion
            else R.string.detected_prayer_source_ai), Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium)
    }
}

/** Shows unresolved prayer-name/date suggestions and provenance without fabricating an AI label. */
@Composable
internal fun DetectedPrayerStatusSummary(onArtwork: Boolean = false) {
    val context = LocalContext.current
    val store = remember(context) { DetectedPrayerSessions(context) }
    val revision by DetectedPrayerSessions.changes.collectAsState()
    val pending = remember(revision) { store.pending() }
    val origins by PrayerTracker.detectedCompletionsToday.collectAsState()
    if (pending.isEmpty() && origins.isEmpty()) return
    val ink = if (onArtwork) Color.White else MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (pending.isNotEmpty()) TextButton(onClick = { PrayerDetectionReviewBus.request(pending.first().id) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("detected-prayer-pending-reviews")) {
            FlaticonIcon(FlaticonIcons.POSTURE_TRAINING, null, Modifier.size(20.dp), tint = ink)
            Spacer(Modifier.width(8.dp))
            Text(context.resources.getQuantityString(R.plurals.detected_prayer_pending_reviews, pending.size, pending.size), color = ink)
        }
        origins.entries.groupBy { it.value.method }.forEach { (method, entries) ->
            val label = context.getString(if (method == PrayerDetectionMethod.MOTION_PATTERN)
                R.string.detected_prayer_provenance_motion else R.string.detected_prayer_provenance_ai)
            Text(context.getString(R.string.detected_prayer_provenance_names, label, entries.joinToString { it.key }),
                style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = .85f))
        }
    }
}
