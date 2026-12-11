package com.starception.submission.feature.prayertimes

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal enum class PrayerArcStyle(
    val title: String,
    val description: String,
    val sweepDegrees: Float,
    val tickIntervals: Int,
) {
    PRECISION("Precision dial", "Elapsed time with a precise scale and named endpoints", 140f, 12),
    MINIMAL("Minimal arc", "A quiet arc with only endpoint marks", 150f, 1),
    COUNTDOWN("Countdown first", "Time until the next prayer takes priority", 140f, 6),
}

/** Presentation preferences only. Deliberately separate from calculation and alarm settings. */
internal object PrayerArcStyles {
    const val FILE = "prayer_presentation"
    const val KEY = "arc_style"
    fun preferences(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    fun read(preferences: SharedPreferences): PrayerArcStyle =
        PrayerArcStyle.entries.firstOrNull { it.name == preferences.getString(KEY, null) } ?: PrayerArcStyle.PRECISION
    fun select(context: Context, style: PrayerArcStyle) {
        preferences(context).edit().putString(KEY, style.name).apply()
    }
}

@Composable
internal fun rememberPrayerArcStyle(): State<PrayerArcStyle> {
    val context = LocalContext.current
    val preferences = remember(context.applicationContext) { PrayerArcStyles.preferences(context) }
    val style = remember(preferences) { mutableStateOf(PrayerArcStyles.read(preferences)) }
    DisposableEffect(preferences) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == PrayerArcStyles.KEY) style.value = PrayerArcStyles.read(preferences)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        style.value = PrayerArcStyles.read(preferences)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return style
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrayerArcStyleSheet(selected: PrayerArcStyle, onSelect: (PrayerArcStyle) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * .75f).dp)
            .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Prayer display style", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close display styles") }
            }
            Text("Only the display changes. Prayer times and alarms stay the same.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            Column(Modifier.selectableGroup()) {
                PrayerArcStyle.entries.forEach { style ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp)
                        .selectable(selected = selected == style, role = Role.RadioButton) { onSelect(style) }
                        .testTag("prayerStyle-${style.name}").padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selected == style, onClick = null)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(style.title, style = MaterialTheme.typography.titleMedium)
                            Text(style.description, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
