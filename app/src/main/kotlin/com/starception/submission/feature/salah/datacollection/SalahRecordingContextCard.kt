package com.starception.submission.feature.salah.datacollection

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.ui.FlaticonIcons
import com.starception.submission.ml.SalahPocketPlacement
import com.starception.submission.ml.SalahRecordingContext

@Composable
internal fun SalahRecordingContextCard(enabled: Boolean = true, forLivePrayer: Boolean = false) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        SalahRecordingContextSection(enabled, forLivePrayer)
    }
}

@Composable
internal fun SalahRecordingTools(enabled: Boolean, postureExpanded: Boolean, onTogglePosture: () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Text("TRAINING TOOLS", style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
        SalahRecordingContextSection(enabled)
        HorizontalDivider(Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        SalahTrainingDisclosureHeader("Posture training", "Manual capture or voice-guided practice",
            FlaticonIcons.POSTURE_TRAINING, postureExpanded, onTogglePosture)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SalahRecordingContextSection(enabled: Boolean, forLivePrayer: Boolean = false) {
    val context = LocalContext.current
    val prefs = remember(context) { context.applicationContext.getSharedPreferences(SalahRecordingContext.PREFERENCES, Context.MODE_PRIVATE) }
    var selection by remember(context) { mutableStateOf(SalahRecordingContext.capture(context)) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var pocketMenuExpanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> selection = SalahRecordingContext.capture(context) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        selection = SalahRecordingContext.capture(context)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    Column {
        SalahTrainingDisclosureHeader(
            title = "Recording details",
            summary = if (!enabled) "Locked for this recording" else
                "${selection.pocket.label} · ${selection.participantCode ?: "No participant code"}",
            glyph = FlaticonIcons.SETTINGS,
            expanded = expanded,
            onClick = {
                expanded = !expanded
                if (!expanded) focusManager.clearFocus()
            },
        )
        if (expanded) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (forLivePrayer) "Select Front trouser pocket to use posture sequence detection."
                else "For training recordings only. Automatic prayer detection needs no pocket selection.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ExposedDropdownMenuBox(
                expanded = pocketMenuExpanded && enabled,
                onExpandedChange = { if (enabled) pocketMenuExpanded = it },
            ) {
                OutlinedTextField(value = selection.pocket.label, onValueChange = {}, readOnly = true,
                    enabled = enabled, singleLine = true, label = { Text("Pocket placement") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = pocketMenuExpanded && enabled) },
                    modifier = Modifier.fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled)
                        .testTag("salah-recording-pocket"))
                ExposedDropdownMenu(expanded = pocketMenuExpanded && enabled,
                    onDismissRequest = { pocketMenuExpanded = false }) {
                    SalahPocketPlacement.entries.forEach { pocket ->
                        DropdownMenuItem(text = { Text(pocket.label) }, onClick = {
                            SalahRecordingContext.selectPocket(context, pocket)
                            pocketMenuExpanded = false
                        })
                    }
                }
            }
            OutlinedTextField(value = selection.participantCode.orEmpty(), singleLine = true, enabled = enabled,
                onValueChange = { code ->
                    if (code.isEmpty() || code.matches(Regex("[A-Za-z0-9_-]{1,32}"))) SalahRecordingContext.setParticipantCode(context, code)
                },
                label = { Text("Participant code (optional)") },
                supportingText = { Text("Use a code such as P01, not a name. Reuse it for the same person.") },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth().testTag("salah-recording-participant"))
        }
    }
}
