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
                "Capture one paper-defined event in a separate dataset. Each clip records raw motion for 12.5 seconds and is not used by prayer detection or posture training.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SarmEventLabel.entries.forEach { label ->
                    FilterChip(
                        selected = selectedLabel == label,
                        onClick = { if (!captureActive) onSelectLabel(label) },
                        enabled = !captureActive,
                        label = { Text("${label.code} · ${label.title}") },
                    )
                }
            }
            Text(selectedLabel.instruction, style = MaterialTheme.typography.bodyMedium)
            Text(
                "Use Recording details for pocket and participant code. One event per take. The selected label is provisional; independent review is required before SARM evaluation.",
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
            savedMessage?.let { message ->
                Text(message, style = MaterialTheme.typography.bodySmall,
                    color = if (message.startsWith("Saved")) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            }

            NiaOutlinedButton(
                onClick = if (captureActive) onCancel else onStart,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                enabled = true,
            ) {
                Text(if (captureActive) "Cancel and discard" else "Capture ${selectedLabel.code} · 12.5 sec")
            }
        }
    }
}
