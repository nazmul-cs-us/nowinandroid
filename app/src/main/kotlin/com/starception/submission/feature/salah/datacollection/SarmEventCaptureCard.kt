/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.feature.salah.datacollection

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.starception.submission.core.designsystem.component.NiaOutlinedButton
import com.starception.submission.ml.SarmEventLabel

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun SarmEventCaptureCard(
    clips: List<SarmClip>,
    signal: SarmSignal,
    report: SarmEvaluation?,
    busy: Boolean,
    onReview: (SarmClip, SarmReview) -> Unit,
    selectedLabel: SarmEventLabel,
    isCountingDown: Boolean,
    countdownSeconds: Int,
    isRecording: Boolean,
    secondsRemaining: Int,
    savedMessage: String?,
    onSelectLabel: (SarmEventLabel) -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
) {
    var reviewing by rememberSaveable { mutableStateOf(false) }
    val captureActive = isCountingDown || isRecording
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("SARM research capture", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold)
            Text(
                "Aim for 10 approved takes per activity. Record one movement per clip. These clips stay separate from live detection.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SarmEventLabel.entries.forEach { label ->
                    val count = clips.count { it.label == label && it.review == SarmReview.APPROVED }
                    FilterChip(
                        selected = selectedLabel == label,
                        onClick = { if (!captureActive) onSelectLabel(label) },
                        enabled = !captureActive && !busy,
                        label = { Text("${label.title}  $count/10") },
                    )
                }
            }
            Text(selectedLabel.instruction, style = MaterialTheme.typography.bodyMedium)
            Text(
                "Set pocket and participant code in Recording details below. Labels need independent review.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            when {
                isCountingDown -> Text(
                    "Starting in ${countdownSeconds}s. Secure the phone in the selected pocket.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
                isRecording -> Text(
                    "Recording ${selectedLabel.code} · ${secondsRemaining}s remaining",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (isRecording) {
                LinearProgressIndicator(progress = { signal.count.toFloat() / SARM_WINDOW },
                    modifier = Modifier.fillMaxWidth())
                val quality = signal.issue ?: when {
                    signal.count == 0 -> "Waiting for sensors"
                    signal.count == SARM_WINDOW -> "Timing OK"
                    else -> "Longest gap ${signal.largestGap} ms"
                }
                Text("${signal.count}/$SARM_WINDOW windows · $quality",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (signal.issue == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            }
            savedMessage?.let { message ->
                Text(message, style = MaterialTheme.typography.bodySmall,
                    color = if (message.startsWith("Saved")) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            }

            NiaOutlinedButton(
                onClick = if (captureActive) onCancel else onStart,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                enabled = !busy,
            ) {
                Text(if (captureActive) "Cancel and discard" else "Capture ${selectedLabel.code} · 12.5 sec")
            }
            if (!captureActive) {
                val pending = clips.count { it.review == SarmReview.PENDING }
                TextButton(onClick = { reviewing = true }, enabled = clips.isNotEmpty() && !busy) {
                    Text("Review clips · $pending pending · ${clips.size} total")
                }
                HorizontalDivider()
                Text("Offline preview", style = MaterialTheme.typography.titleSmall)
                if (report == null) {
                    Text("No evaluation report available.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("%.1f%% accuracy · %d held-out sessions".format(
                        100.0 * report.correct / report.total, report.sessions),
                        style = MaterialTheme.typography.titleMedium)
                    Text("${report.hits}/${report.events} prayer events classified correctly",
                        color = if (report.hits == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    Text("${report.falseAlarms}/${report.total - report.events} background clips flagged as prayer")
                    Text("Saved evaluation with provisional labels. New captures do not update these results.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (reviewing && !captureActive) {
        SarmReviewDialog(clips, busy, onReview, onClose = { reviewing = false })
    }
}

@Composable
private fun SarmReviewDialog(
    clips: List<SarmClip>,
    busy: Boolean,
    onReview: (SarmClip, SarmReview) -> Unit,
    onClose: () -> Unit,
) {
    val color = MaterialTheme.colorScheme.primary
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Review SARM clips") },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text("Check the pitch trace against the activity. Approval keeps a take for independent review. Exclusion keeps the raw file.")
                }
                items(clips, key = { it.name }) { clip ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        HorizontalDivider()
                        Text(clip.label.title, style = MaterialTheme.typography.titleSmall)
                        Text("${clip.session} · ${clip.pocket.replace('_', ' ')} · ${clip.review.name.lowercase()}")
                        Text("Pitch · ${clip.signal.span} ms · max gap ${clip.signal.largestGap} ms",
                            style = MaterialTheme.typography.labelSmall)
                        Canvas(Modifier.fillMaxWidth().height(56.dp)) {
                            fun point(i: Int) = Offset(size.width * i / clip.trace.lastIndex,
                                size.height * (0.5f - clip.trace[i] / 360f))
                            drawLine(color.copy(alpha = 0.25f), Offset(0f, center.y), Offset(size.width, center.y))
                            for (i in 1..clip.trace.lastIndex) drawLine(color, point(i - 1), point(i), 2.dp.toPx())
                        }
                        Row {
                            if (clip.review == SarmReview.PENDING) {
                                TextButton(enabled = !busy, onClick = { onReview(clip, SarmReview.APPROVED) }) { Text("Approve") }
                                TextButton(enabled = !busy, onClick = { onReview(clip, SarmReview.EXCLUDED) }) { Text("Exclude") }
                            } else {
                                TextButton(enabled = !busy, onClick = { onReview(clip, SarmReview.PENDING) }) { Text("Undo review") }
                            }
                        }
                    }
                }
            }
        },
    )
}
