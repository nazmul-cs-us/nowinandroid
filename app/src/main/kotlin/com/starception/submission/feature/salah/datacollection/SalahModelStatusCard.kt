package com.starception.submission.feature.salah.datacollection

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.ui.FlaticonIcon
import com.starception.submission.core.ui.FlaticonIcons
import com.starception.submission.ml.SalahModelStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun rememberSalahModelStatus(): State<SalahModelStatus?> {
    val context = LocalContext.current.applicationContext
    return produceState<SalahModelStatus?>(null, context) {
        value = withContext(Dispatchers.IO) { runCatching { SalahModelStatus.read(context) }.getOrNull() }
    }
}

@Composable
internal fun SalahModelStatusCard(status: SalahModelStatus?, compact: Boolean = false) {
    status ?: return
    var expanded by rememberSaveable(status.version) { mutableStateOf(false) }
    val title = "${if (status.experimental) "Experimental model" else "Salah model"} v${status.version}"
    val summary = if (status.experimental) "Relative-motion estimates · live verification pending"
        else "${status.labels} posture classes"
    if (compact) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FlaticonIcon(glyph = FlaticonIcons.INFO, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(summary, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        SalahTrainingDisclosureHeader(title, summary, FlaticonIcons.DEVELOPER, expanded,
            onClick = { expanded = !expanded })
        if (expanded) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HorizontalDivider()
            Text("${status.labels} posture classes", style = MaterialTheme.typography.bodySmall)
            Text("Feature contract v${status.featureContractVersion}", style = MaterialTheme.typography.labelSmall)
            if (status.experimental) Text("Counts require a complete ordered motion cycle. Model output is diagnostic only; estimates can still be wrong.",
                style = MaterialTheme.typography.bodySmall)
            status.localTestAccuracy?.let { Text("Measured local test accuracy: ${(it * 100).roundToInt()}% · " +
                if (it <= .90) "Below the >90% target" else "Classification score only—not a rak'ah guarantee",
                style = MaterialTheme.typography.bodySmall) }
            status.experimentId?.let { Text(it, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
