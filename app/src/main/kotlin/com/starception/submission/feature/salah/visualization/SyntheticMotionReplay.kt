package com.starception.submission.feature.salah.visualization

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.starception.submission.ml.SalahDataSample
import org.json.JSONObject
import java.io.File

internal const val SYNTHETIC_REPLAY_DIRECTORY = "salah_simulations"

internal data class SyntheticReplayInfo(val fileName: String, val title: String)

/** Private replay data only; never reads/writes the real training-recording directory. */
internal class SyntheticMotionReplayStore(private val directory: File) {
    private val namePattern = Regex("synthetic_front_trouser_([234])r_seed([0-9]+)\\.jsonl")

    fun list(): List<SyntheticReplayInfo> = directory.listFiles().orEmpty()
        .filter { it.isFile && namePattern.matches(it.name) && it.canonicalFile.parentFile == directory.canonicalFile }
        .sortedBy { it.name }.map { file ->
            val match = namePattern.matchEntire(file.name)!!
            SyntheticReplayInfo(file.name, "${match.groupValues[1]} rak'ahs · seed ${match.groupValues[2]}")
        }

    fun load(fileName: String): List<SalahDataSample> {
        require(namePattern.matches(fileName)) { "Invalid simulation filename" }
        val file = File(directory, fileName).canonicalFile
        require(file.parentFile == directory.canonicalFile && file.isFile) { "Simulation file not found" }
        require(file.length() in 1..20_000_000) { "Simulation file is empty or too large" }
        val samples = mutableListOf<SalahDataSample>()
        file.bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() }.forEach { line ->
                require(samples.size < 50_000) { "Simulation contains too many windows" }
                val json = JSONObject(line)
                require(json.optString("collection_mode") == "synthetic" && json.optBoolean("synthetic")) {
                    "Only explicitly synthetic motion belongs in this viewer"
                }
                require(!json.optBoolean("human_reviewed", true) && json.optBoolean("training_only") && json.optString("dataset_split") == "train" &&
                    !json.optBoolean("evaluation_allowed", true) && !json.optBoolean("deployment_allowed", true)) {
                    "Simulation provenance restrictions are missing"
                }
                val sample = SalahDataSample.fromJson(json)
                require(sample.sessionId == fileName.removeSuffix(".jsonl")) { "Simulation filename/session identity mismatch" }
                val axes = listOf(sample.accelX, sample.accelY, sample.accelZ, sample.gyroX, sample.gyroY, sample.gyroZ)
                require(axes.all { it.size == 5 && it.all(Float::isFinite) } &&
                    listOf(sample.pitch, sample.roll, sample.accelMagnitude, sample.gyroMagnitude).all(Float::isFinite)) {
                    "Invalid simulated sensor window"
                }
                require(sample.timestamp >= 0 && sample.sessionId.isNotBlank()) { "Invalid simulation identity/time" }
                samples.lastOrNull()?.let { previous ->
                    require(previous.sessionId == sample.sessionId && sample.timestamp - previous.timestamp == 100L) {
                        "Simulation must contain one ordered 100ms-window session"
                    }
                }
                samples.add(sample)
            }
        }
        require(samples.isNotEmpty()) { "Simulation has no windows" }
        return samples
    }
}

@Composable
internal fun SyntheticMotionReplayCard(
    sessions: List<SyntheticReplayInfo>, error: String?, onRefresh: () -> Unit, onReplay: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().testTag("synthetic-motion-card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Simulated motion", style = MaterialTheme.typography.titleMedium)
            Text("Synthetic sensor data driving scripted humanoid poses—not a real recording or proof of model accuracy.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            if (sessions.isEmpty()) {
                Text("No simulation files have been copied to this device yet.", style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (sessions.isNotEmpty()) TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Hide simulations" else "Choose simulation (${sessions.size})")
                }
                TextButton(onClick = onRefresh) { Text("Refresh simulations") }
            }
            if (expanded) sessions.forEach { session ->
                OutlinedButton(onClick = { onReplay(session.fileName) }, modifier = Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp).testTag("replay-${session.fileName}")) {
                    Text("Replay ${session.title}")
                }
            }
        }
    }
}
