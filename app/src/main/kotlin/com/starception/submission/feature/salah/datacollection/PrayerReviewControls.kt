package com.starception.submission.feature.salah.datacollection

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun PrayerReviewReadinessCard(state: PrayerReviewState, onAcknowledge: (Boolean) -> Unit) {
    val assessment = remember(state.segments, state.totalSamples, state.targetRakahCount) {
        assessPrayerReview(state.segments, state.totalSamples, state.targetRakahCount)
    }
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Review before training", style = MaterialTheme.typography.titleMedium)
            Text(state.targetRakahCount?.let { "Labels: ${assessment.completedCycles} complete cycles · Target: $it rak'ahs" }
                ?: "Single-posture or partial recording · No complete-prayer target", style = MaterialTheme.typography.bodyMedium)
            Text("Pocket: ${state.pocketPlacement.replace('_', ' ')} · Participant: ${state.participantCode ?: "not recorded"}",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            state.loadError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            assessment.errors.take(3).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            assessment.warnings.take(1).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (assessment.canConfirm && state.loadError == null) Text("Label structure is ready for your confirmation.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = state.reviewAcknowledged, onCheckedChange = onAcknowledge,
                    enabled = !state.isSaving && state.loadError == null)
                Text("I checked these labels against the actual movements—not just the model's predictions.",
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            }
            Text("Save a draft if you need to continue later. Draft labels are excluded from training.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SegmentSplitControls(segment: PostureSegment, timestamps: List<Long>, onSplit: (Int) -> Unit,
    enabled: Boolean = true) {
    if (segment.endIndex <= segment.startIndex) return
    val minimum = segment.startIndex + 1
    val maximum = segment.endIndex
    var point by remember(segment.startIndex, segment.endIndex) { mutableFloatStateOf(((minimum + maximum) / 2).toFloat()) }
    val index = point.toInt().coerceIn(minimum, maximum)
    val timeMs = ((timestamps.getOrNull(index) ?: 0L) - (timestamps.firstOrNull() ?: 0L)).coerceAtLeast(0L)
    val seconds = timeMs / 1000
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Split this segment", style = MaterialTheme.typography.titleSmall)
        Text("Use this when one long predicted label contains several real postures.", style = MaterialTheme.typography.bodySmall)
        Text("Split at ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}.${(timeMs % 1000) / 100}s · window $index",
            style = MaterialTheme.typography.labelMedium)
        if (minimum < maximum) Slider(value = point, onValueChange = { point = it },
            valueRange = minimum.toFloat()..maximum.toFloat(), enabled = enabled)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { point = (index - 1).coerceAtLeast(minimum).toFloat() }, enabled = enabled && index > minimum) { Text("Earlier") }
            TextButton(onClick = { point = (index + 1).coerceAtMost(maximum).toFloat() }, enabled = enabled && index < maximum) { Text("Later") }
            OutlinedButton(onClick = { onSplit(index) }, enabled = enabled) { Text("Split here") }
        }
    }
}
