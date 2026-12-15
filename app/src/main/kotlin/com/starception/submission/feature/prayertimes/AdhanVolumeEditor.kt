package com.starception.submission.feature.prayertimes

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.starception.submission.R
import com.starception.submission.core.ui.FlaticonIcon
import com.starception.submission.core.ui.FlaticonIcons
import com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint
import com.starception.submission.prayer.model.PrayerNotificationPreferences
import com.starception.submission.prayer.service.ADHAN_AUDIO_STREAM
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private sealed interface VolumeEditorLoad {
    data object Loading : VolumeEditorLoad
    data object Failed : VolumeEditorLoad
    data class Ready(val preferences: PrayerNotificationPreferences, val deviceAlarmMuted: Boolean) : VolumeEditorLoad
}

/** One editor used by both Home and Settings. No audio previews or stream writes. */
@Composable
internal fun AdhanVolumeEditorHost() {
    val prayer by AdhanVolumeCapture.requests.collectAsState()
    prayer?.let { name -> key(name) { LoadedAdhanVolumeEditor(name) } }
}

@Composable
private fun LoadedAdhanVolumeEditor(prayer: String) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var failedSave by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val load by produceState<VolumeEditorLoad>(VolumeEditorLoad.Loading, context, prayer, retry) {
        value = withContext(Dispatchers.IO) {
            try {
                val repository = EntryPointAccessors.fromApplication(context, PrayerTimeCalculatorEntryPoint::class.java).prayerSettingsRepository()
                val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                VolumeEditorLoad.Ready(repository.getNotificationPreferencesFromStorage(),
                    manager.getStreamVolume(ADHAN_AUDIO_STREAM) == 0 || manager.isStreamMute(ADHAN_AUDIO_STREAM))
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { VolumeEditorLoad.Failed }
        }
    }
    fun dismiss() { if (!saving && AdhanVolumeCapture.prayer == prayer) AdhanVolumeCapture.endSession() }
    when (val loaded = load) {
        is VolumeEditorLoad.Ready -> AdhanVolumeEditorDialog(prayer, loaded.preferences, saving, failedSave,
            loaded.deviceAlarmMuted, onDismiss = ::dismiss, onSave = { percent ->
                saving = true; failedSave = false
                scope.launch {
                    val success = withContext(Dispatchers.IO) {
                        try {
                            EntryPointAccessors.fromApplication(context, PrayerTimeCalculatorEntryPoint::class.java)
                                .prayerSettingsRepository().setAdhanVolumeForPrayer(prayer, percent)
                            true
                        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                        catch (_: Exception) { false }
                    }
                    withContext(Dispatchers.Main.immediate) {
                        saving = false
                        if (success) dismiss() else failedSave = true
                    }
                }
            })
        else -> AlertDialog(onDismissRequest = ::dismiss,
            title = { Text(context.getString(R.string.adhan_prayer_volume_title, prayer)) },
            text = { if (loaded == VolumeEditorLoad.Loading) CircularProgressIndicator()
                else Text(context.getString(R.string.adhan_prayer_volume_load_failed)) },
            confirmButton = { if (loaded == VolumeEditorLoad.Failed) TextButton(onClick = { retry++ }) {
                Text(context.getString(R.string.adhan_prayer_volume_retry))
            } },
            dismissButton = { TextButton(onClick = ::dismiss) { Text(context.getString(R.string.adhan_prayer_volume_cancel)) } })
    }
}

@Composable
internal fun AdhanVolumeEditorDialog(
    prayer: String,
    initialPreferences: PrayerNotificationPreferences,
    saving: Boolean = false,
    failedSave: Boolean = false,
    deviceAlarmMuted: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (Int?) -> Unit,
) {
    val context = LocalContext.current
    var draft by rememberSaveable(prayer) { mutableIntStateOf(initialPreferences.getAdhanVolumeForPrayer(prayer)) }
    var followDefault by rememberSaveable(prayer) { mutableStateOf(!initialPreferences.hasAdhanVolumeOverride(prayer)) }
    val master = initialPreferences.adhanVolume.coerceIn(0, 100)
    AlertDialog(onDismissRequest = { if (!saving) onDismiss() },
        modifier = Modifier.testTag("adhan-volume-editor-$prayer"),
        icon = { FlaticonIcon(FlaticonIcons.VOLUME, null, Modifier.size(26.dp)) },
        title = { Text(context.getString(R.string.adhan_prayer_volume_title, prayer)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (draft == 0) context.getString(R.string.adhan_prayer_volume_muted)
                    else context.getString(R.string.adhan_prayer_volume_percent, draft),
                    style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag("adhan-volume-value"))
                Slider(value = draft.toFloat(), valueRange = 0f..100f, enabled = !saving,
                    onValueChange = { draft = it.roundToInt().coerceIn(0, 100); followDefault = false },
                    modifier = Modifier.fillMaxWidth().testTag("adhan-volume-slider"))
                Text(context.getString(R.string.adhan_prayer_volume_independent, prayer), style = MaterialTheme.typography.bodySmall)
                if (followDefault) Text(context.getString(R.string.adhan_prayer_volume_following_default, master), style = MaterialTheme.typography.labelMedium)
                if (!initialPreferences.isAdhanEnabledForPrayer(prayer))
                    Text(context.getString(R.string.adhan_prayer_volume_disabled), style = MaterialTheme.typography.bodySmall)
                if (deviceAlarmMuted) Text(context.getString(R.string.adhan_prayer_volume_device_muted),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = !saving && !followDefault,
                    onClick = { followDefault = true; draft = master }, modifier = Modifier.heightIn(min = 48.dp).testTag("adhan-volume-default")) {
                    Text(context.getString(R.string.adhan_prayer_volume_use_default, master))
                }
                if (failedSave) Text(context.getString(R.string.adhan_prayer_volume_save_failed),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = !saving, onClick = { onSave(if (followDefault) null else draft) },
            modifier = Modifier.testTag("adhan-volume-save")) { Text(context.getString(R.string.adhan_prayer_volume_save, prayer)) } },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) {
            Text(context.getString(R.string.adhan_prayer_volume_cancel))
        } },
    )
}
