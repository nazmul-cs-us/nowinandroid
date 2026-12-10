package com.starception.submission.feature.surah

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.starception.submission.download.DownloadCardState
import com.starception.submission.download.MissingContentCard
import com.starception.submission.download.isMissingContentDownloadMetered
import com.starception.submission.feature.quran.MatchedAudioDownloadState

@Composable
internal fun RecitationSyncStatus(message: String?, download: MatchedAudioDownloadState,
    onEnable: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    if (message == null && !download.downloading && download.error == null) return
    MissingContentCard(
        resourceName = "Ayah-synced Mishary audio",
        description = "Download a full-Surah recording with matching timestamps for accurate ayah highlighting and auto-follow.",
        downloadState = when {
            download.downloading -> DownloadCardState.Downloading(download.progress)
            download.error != null -> DownloadCardState.Failed(download.error)
            else -> DownloadCardState.Idle
        },
        onDownload = onEnable,
        onRetry = onEnable,
        onCancel = onCancel,
        onCellularData = isMissingContentDownloadMetered(LocalContext.current),
        modifier = modifier,
        compact = true,
    )
}
