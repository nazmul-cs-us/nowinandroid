package com.starception.submission.feature.salah.datacollection

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Direct navigation, not an expandable settings group with a second entry button. */
@Composable
internal fun SalahTrainingEntry(onOpen: () -> Unit) {
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth().testTag("salah-training-entry"),
        shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(Icons.Default.Science, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp).size(24.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Salah Training", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Record, review and test prayer detection", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}

/** Coverage is a data inventory, never a claim about detection accuracy. */
@Composable
internal fun SalahLabOverview(state: SalahDataCollectionUiState, simulations: Int, onLibrary: () -> Unit) {
    val real = state.dataFiles.count { it.totalSamples > 0 }
    val pending = state.dataFiles.count { it.isPendingReview }
    Column(Modifier.fillMaxWidth().testTag("salah-lab-overview"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your research data", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        val metrics = listOf("Real recordings" to real, "Needs review" to pending, "Simulations" to simulations)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 320.dp || LocalDensity.current.fontScale > 1.4f) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    metrics.forEach { (label, count) -> SalahLabMetric(label, count, Modifier.fillMaxWidth()) }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    metrics.forEach { (label, count) -> SalahLabMetric(label, count, Modifier.weight(1f)) }
                }
            }
        }
        Text(when {
            pending > 0 -> "Next step: review the estimated labels in your recordings before training."
            real == 0 -> "Start with a complete prayer recording. Simulations do not replace real-world evidence."
            else -> "Add different people and pocket placements. Data coverage is not model accuracy."
        }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onLibrary) { Text(if (pending > 0) "Review recordings" else "Explore library") }
    }
}

@Composable
private fun SalahLabMetric(label: String, count: Int, modifier: Modifier) {
    Surface(modifier = modifier.testTag("lab-metric-$label"), shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(count.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun SalahLabSectionHeading(title: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
