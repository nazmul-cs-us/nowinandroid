package com.starception.submission.feature.salah.datacollection

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.ui.FlaticonIcon
import com.starception.submission.core.ui.FlaticonIcons
import com.starception.submission.ml.SalahExperimentalSettings
import com.starception.submission.ml.SalahTestAnnouncementMode
import com.starception.submission.ml.SalahTestOptions

@Composable
internal fun rememberSalahTestOptions(): State<SalahTestOptions> {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.getSharedPreferences(SalahExperimentalSettings.PREFERENCES, Context.MODE_PRIVATE) }
    val state = remember(context) { mutableStateOf(SalahExperimentalSettings.read(context)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> state.value = SalahExperimentalSettings.read(context) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        state.value = SalahExperimentalSettings.read(context)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return state
}

@Composable
internal fun SalahExperimentSettingsCard() {
    val context = LocalContext.current
    val options by rememberSalahTestOptions()
    val hasDndAccess by com.starception.submission.settings.components.rememberDndAccess()
    fun changed() = com.starception.submission.util.ActivityTracker.refreshSalahExperimentOptions()

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.padding(16.dp)) {
            SalahExperimentControls(options, hasDndAccess,
                onDetection = { SalahExperimentalSettings.setDetection(context, it); changed() },
                onDnd = { SalahExperimentalSettings.setDnd(context, it); changed() },
                onAnnouncements = { SalahExperimentalSettings.setAnnouncements(context, it); changed() },
                onAnnouncementMode = { SalahExperimentalSettings.setAnnouncementMode(context, it) },
                onGrantDnd = { com.starception.submission.prayer.silent.openDndAccessSettings(context) },
                onStop = { SalahExperimentalSettings.stopAll(context); changed() })
        }
    }
}

@Composable
internal fun SalahExperimentControls(options: SalahTestOptions, hasDndAccess: Boolean,
    onDetection: (Boolean) -> Unit, onDnd: (Boolean) -> Unit, onAnnouncements: (Boolean) -> Unit,
    onAnnouncementMode: (SalahTestAnnouncementMode) -> Unit, onGrantDnd: () -> Unit, onStop: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Test controls", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
                Text(if (options.detection) "Enabled" else "Off", style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
        Text("False detections can silence your phone. Estimates are not verified prayer records.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        ExperimentSwitch("Automatic detection", "Postures and rak’ah estimates", FlaticonIcons.SALAH_TRAINING,
            options.detection, onDetection, accessibilityLabel = "Automatic prayer detection")
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ExperimentSwitch("Do Not Disturb", if (hasDndAccess) "Android access granted" else "Requires Android access", FlaticonIcons.DARK_THEME,
            options.dnd, onDnd, options.detection, accessibilityLabel = "Experimental Do Not Disturb")
        if (options.detection && options.dnd && !hasDndAccess) {
            OutlinedButton(onClick = onGrantDnd, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Text("Allow DND access")
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ExperimentSwitch("Announcements", "Prayer alerts only", FlaticonIcons.VOLUME,
            options.announcements, onAnnouncements, options.detection, accessibilityLabel = "Prayer test announcements")
        if (options.announcements) {
            Text("Alert style", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (mode in SalahTestAnnouncementMode.entries) FilterChip(
                    selected = options.announcementMode == mode, enabled = options.detection,
                    onClick = { onAnnouncementMode(mode) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    label = {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(if (mode == SalahTestAnnouncementMode.SPEAK) "Speak" else "Vibrate",
                                fontWeight = if (options.announcementMode == mode) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    })
            }
        }
        OutlinedButton(onClick = onStop,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp)) {
            Text("Stop all prayer testing")
        }
    }
}

@Composable
private fun ExperimentSwitch(label: String, detail: String, glyph: String, checked: Boolean, onChange: (Boolean) -> Unit,
    enabled: Boolean = true, accessibilityLabel: String = label) {
    Row(Modifier.fillMaxWidth()
        .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
        .semantics(mergeDescendants = true) { contentDescription = accessibilityLabel }
        .heightIn(min = 64.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FlaticonIcon(glyph, contentDescription = null, fontSize = 20.sp,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.38f),
            modifier = Modifier.size(24.dp).clearAndSetSemantics {})
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f))
            Text(detail, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f))
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled,
            modifier = Modifier.clearAndSetSemantics {})
    }
}
