package com.starception.submission.shared.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.ui.FlaticonIcon
import com.starception.submission.core.ui.FlaticonIcons
import com.starception.submission.shared.ml.ForegroundSalahMonitoring
import com.starception.submission.shared.ml.SalahContinuedProcessing
import com.starception.submission.shared.ml.SalahHistory
import com.starception.submission.shared.salah.DetectedPrayerReviews
import com.starception.submission.shared.salah.PrayerDetectionSource

@Composable
internal fun SalahTrainingEntry(onOpen: () -> Unit) {
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth().testTag("salah-training-entry"),
        shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                FlaticonIcon(FlaticonIcons.POSTURE_TRAINING, null, Modifier.padding(12.dp).size(24.dp), fontSize = 22.sp)
            }
            Column(Modifier.weight(1f)) {
                Text("Salah Training", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Record, review and test prayer detection", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlaticonIcon(FlaticonIcons.ANGLE_RIGHT, null, fontSize = 18.sp)
        }
    }
}

@Composable
internal fun ForegroundPrayerMonitoringSettings() {
    val state by ForegroundSalahMonitoring.status.collectAsState()
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Automatic prayer estimates", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(state.enabled, ForegroundSalahMonitoring::setEnabled)
            }
            Text("App-open monitoring only. iOS can suspend motion sensors when the app is backgrounded or the phone is locked.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(state.message ?: when (state.mode) {
                ForegroundSalahMonitoring.Mode.DISABLED -> "Off"
                ForegroundSalahMonitoring.Mode.STARTING -> "Preparing motion detection…"
                ForegroundSalahMonitoring.Mode.MONITORING -> if (state.praying) "Prayer estimated · ${state.rakahs} rak’ahs observed" else "Monitoring · waiting for a prayer pattern"
                ForegroundSalahMonitoring.Mode.PAUSED -> "Paused while the app is inactive"
                ForegroundSalahMonitoring.Mode.UNAVAILABLE -> "Motion sensors unavailable"
            }, style = MaterialTheme.typography.labelMedium)
            Text("Estimates do not mark prayers complete or change Focus, notification or audio settings.", style = MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            val history by SalahHistory.status.collectAsState()
            history?.let { recovery ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Recover prayers after locking", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = recovery.enabled,
                        onCheckedChange = SalahHistory::enable,
                        enabled = recovery.available || recovery.enabled,
                        modifier = Modifier.testTag("prayer-motion-recovery"),
                    )
                }
                Text("Experimental. Carry your iPhone in a trouser pocket. Each time you open the app, iOS can record motion for up to 12 hours. Reopen to review estimated counts near prayer times. Nothing is marked automatically.",
                    style = MaterialTheme.typography.bodySmall)
                Text("Motion stays on this device. Turning this off stops analysis and renewal. iOS may finish the current recording and keep samples for up to 3 days.",
                    style = MaterialTheme.typography.bodySmall)
                Text(recovery.message, style = MaterialTheme.typography.labelMedium)
                val pending by DetectedPrayerReviews.pending.collectAsState()
                pending.firstOrNull { it.source == PrayerDetectionSource.RECORDED_MOTION }?.let { review ->
                    OutlinedButton(onClick = { DetectedPrayerReviews.open(review) }) {
                        Text("Review recovered prayer · ${review.rakahs} rak’ahs")
                    }
                }
                HorizontalDivider()
            }
            val experiment by SalahContinuedProcessing.status.collectAsState()
            Text("Background sensor experiment · iOS 26+", style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = PrayerSensorGuide::show,
                modifier = Modifier.heightIn(min = 48.dp).testTag("prayer-sensor-user-guide")) {
                FlaticonIcon(FlaticonIcons.INFO, null, Modifier.size(18.dp), fontSize = 18.sp)
                Spacer(Modifier.width(8.dp))
                Text("User guide")
            }
            Text("Start a session here before locking the phone. Up to 15 minutes; iOS may refuse or end it. Locked-screen sensor capture is not yet verified.",
                style = MaterialTheme.typography.bodySmall)
            Text(experiment.message, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.testTag("continued-prayer-status"))
            OutlinedButton(onClick = { if (experiment.running) SalahContinuedProcessing.stop() else SalahContinuedProcessing.start() },
                enabled = experiment.available, modifier = Modifier.heightIn(min = 48.dp).testTag("continued-prayer-toggle")) {
                Text(if (experiment.running) "Stop sensor experiment" else "Start sensor experiment")
            }
        }
    }
}

@Composable
internal fun ForegroundPrayerEstimateLabel(color: androidx.compose.ui.graphics.Color) {
    val state by ForegroundSalahMonitoring.status.collectAsState()
    if (state.praying) Text("Prayer estimate · ${state.posture?.displayName.orEmpty()} · ${state.rakahs} rak’ahs observed",
        style = MaterialTheme.typography.labelMedium, color = color, modifier = Modifier.padding(top = 6.dp)
            .testTag("foreground-prayer-estimate"))
}
