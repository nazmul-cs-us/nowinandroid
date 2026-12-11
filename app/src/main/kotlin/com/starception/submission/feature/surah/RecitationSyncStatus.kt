package com.starception.submission.feature.surah

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.starception.submission.download.DownloadCardState
import com.starception.submission.download.MissingContentCard
import com.starception.submission.download.isMissingContentDownloadMetered
import com.starception.submission.feature.quran.MatchedAudioDownloadState

/** The offer is promotional; a user who declined it must not be nagged on every screen. */
internal const val MATCHED_AUDIO_PROMO_DISMISSED = "matched_audio_promo_dismissed"

@Composable
internal fun RecitationSyncStatus(message: String?, download: MatchedAudioDownloadState,
    onEnable: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    if (message == null && !download.downloading && download.error == null) return
    val context = LocalContext.current
    val preferences = remember {
        context.applicationContext.getSharedPreferences("quran_reciter", Context.MODE_PRIVATE)
    }
    var dismissed by remember {
        mutableStateOf(preferences.getBoolean(MATCHED_AUDIO_PROMO_DISMISSED, false))
    }
    DisposableEffect(preferences) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == MATCHED_AUDIO_PROMO_DISMISSED) {
                dismissed = preferences.getBoolean(MATCHED_AUDIO_PROMO_DISMISSED, false)
            }
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        dismissed = preferences.getBoolean(MATCHED_AUDIO_PROMO_DISMISSED, false)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    // A transfer in progress must stay visible: its Cancel button is the only way
    // to stop it. Everything else is an offer the user already declined.
    if (!download.downloading && dismissed) return
    MissingContentCard(
        resourceName = "Ayah-synced Mishary audio",
        description = "Download a full-Surah recording with matching timestamps for accurate ayah highlighting and auto-follow.",
        downloadState = when {
            download.downloading -> DownloadCardState.Downloading(download.progress)
            download.error != null -> DownloadCardState.Failed(download.error)
            else -> DownloadCardState.Idle
        },
        onDownload = {
            preferences.edit().putBoolean(MATCHED_AUDIO_PROMO_DISMISSED, false).apply()
            dismissed = false
            onEnable()
        },
        onRetry = onEnable,
        onCancel = onCancel,
        onCellularData = isMissingContentDownloadMetered(LocalContext.current),
        modifier = modifier.testTag("recitation-sync-card"),
        compact = true,
        onDismiss = if (download.downloading) null else ({
            dismissed = true
            preferences.edit().putBoolean(MATCHED_AUDIO_PROMO_DISMISSED, true).apply()
        }),
    )
}
