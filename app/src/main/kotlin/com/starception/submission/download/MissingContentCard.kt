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

package com.starception.submission.download

import android.util.Log
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.starception.submission.core.designsystem.animation.NiaTransitions
import com.starception.submission.core.designsystem.component.NiaOutlinedButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reusable composable that shows an inline download prompt when a CDN resource is missing.
 * Displays resource name, size, description, a download button, and progress during download.
 * Calls [onDownloadComplete] when the download finishes so the parent can reload content.
 */
@Composable
fun MissingContentCard(
    resourceName: String,
    category: String,
    description: String,
    downloadManager: AssetDownloadManager,
    onDownloadComplete: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    var downloadState by remember(category) {
        mutableStateOf<DownloadCardState>(DownloadCardState.Idle)
    }
    var categorySize by remember(category) { mutableLongStateOf(0L) }
    val completeCallback by rememberUpdatedState(onDownloadComplete)

    // Reattach to the app-owned transfer whenever the sheet is reopened.
    LaunchedEffect(category, downloadManager) {
        downloadManager.categoryTransfers.collect { transfers ->
            when (val transfer = transfers[category]) {
                is AssetDownloadManager.DownloadState.Downloading ->
                    downloadState = DownloadCardState.Downloading(transfer.progress)
                is AssetDownloadManager.DownloadState.Failed ->
                    downloadState = DownloadCardState.Failed(transfer.error)
                else -> Unit
            }
        }
    }
    LaunchedEffect(category, downloadManager) {
        downloadManager.categoryCompleted.collect { completed ->
            if (completed == category) {
                downloadState = DownloadCardState.Completed
                completeCallback()
            }
        }
    }

    // Load manifest to get size info
    LaunchedEffect(category) {
        categorySize = 0L
        withContext(Dispatchers.IO) {
            try {
                val manifest = downloadManager.loadManifest()
                if (manifest != null) {
                    categorySize = manifest.categories[category]?.totalSize ?: 0L
                }
            } catch (e: Exception) {
                Log.e("MissingContentCard", "Failed to load manifest", e)
            }
        }
    }

    MissingContentCard(
        resourceName = resourceName,
        description = description,
        downloadState = downloadState,
        onDownload = {
            downloadState = DownloadCardState.Downloading(0f)
            scope.launch {
                try {
                    val manifest = withContext(Dispatchers.IO) { downloadManager.loadManifest() }
                    if (manifest == null) {
                        downloadState = DownloadCardState.Failed("No manifest available")
                        return@launch
                    }
                    downloadManager.launchCategoryDownload(category, manifest)
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (e: Exception) {
                    Log.e("MissingContentCard", "Download failed", e)
                    downloadState = DownloadCardState.Failed(e.message ?: "Download failed")
                }
            }
        },
        onRetry = { downloadState = DownloadCardState.Idle },
        categorySize = categorySize,
        onCellularData = downloadManager.isOnCellularData(),
        modifier = modifier,
        compact = compact,
    )
}

/** Shared missing-asset presentation for app-owned transfers outside the CDN manifest too. */
@Composable
internal fun MissingContentCard(
    resourceName: String,
    description: String,
    downloadState: DownloadCardState,
    onDownload: () -> Unit,
    onRetry: () -> Unit = onDownload,
    onCancel: (() -> Unit)? = null,
    categorySize: Long = 0L,
    onCellularData: Boolean = false,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onDismiss: (() -> Unit)? = null,
) {
    val latestState by rememberUpdatedState(downloadState)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (compact) 20.dp else 24.dp)
            .animateContentSize(animationSpec = tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)),
        shape = RoundedCornerShape(if (compact) 20.dp else 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (compact) MaterialTheme.colorScheme.surfaceContainerHigh
                else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = if (compact) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f)) else null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (compact) 16.dp else 24.dp),
            horizontalAlignment = if (compact) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (compact) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(42.dp).background(
                            MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(13.dp),
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null,
                            modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Text(resourceName.removePrefix("Now Nudge "),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Icon(
                    imageVector = Icons.Default.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )

                Text(
                    text = resourceName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            AnimatedContent(
                targetState = downloadState,
                // Percent updates stay in the same screen. Only animate the
                // transitions between prompt, progress, success and error.
                contentKey = { it::class },
                transitionSpec = {
                    NiaTransitions.fadeThroughEnter() togetherWith NiaTransitions.fadeThroughExit()
                },
                label = "download_state",
            ) { state ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (state) {
                        is DownloadCardState.Idle -> {
                            val sizeText = if (categorySize > 0) {
                                " (${formatSize(categorySize)})"
                            } else {
                                ""
                            }

                            if (onCellularData) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SignalCellularAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Text(
                                        text = "You're on mobile data — this download will use your data plan.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }

                            DownloadCardActions(onDismiss, "Download$sizeText", Icons.Default.CloudDownload, onDownload)
                        }

                        is DownloadCardState.Downloading -> {
                            val progress = (latestState as? DownloadCardState.Downloading)?.progress
                                ?: state.progress
                            if (compact) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(if (progress >= 1f) "Verifying files" else "Downloading",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().then(if (compact) Modifier.height(6.dp) else Modifier),
                            )
                            if (!compact) {
                                Text(
                                    text = "Downloading... ${(progress * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            onCancel?.let { cancel ->
                                androidx.compose.material3.TextButton(onClick = cancel) { Text("Cancel download") }
                            }
                        }

                        is DownloadCardState.Completed -> {
                            // Brief completion state - onDownloadComplete already called
                            Text(
                                text = "Download complete",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        is DownloadCardState.Failed -> {
                            Text(
                                text = (latestState as? DownloadCardState.Failed)?.error ?: state.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            DownloadCardActions(onDismiss, "Retry", Icons.Default.Refresh, onRetry)
                        }
                    }
                }
            }
        }
    }
}

/** Equal, touch-sized actions stay inside the card; large text gets a stacked footer. */
@Composable
private fun DownloadCardActions(
    onDismiss: (() -> Unit)?,
    primaryLabel: String,
    primaryIcon: ImageVector,
    onPrimaryClick: () -> Unit,
) {
    val primaryContent: @Composable () -> Unit = {
        Icon(primaryIcon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(primaryLabel, textAlign = TextAlign.Center)
    }
    if (onDismiss == null) {
        NiaOutlinedButton(onClick = onPrimaryClick,
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)) { primaryContent() }
    } else {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 280.dp || LocalDensity.current.fontScale > 1.3f
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onPrimaryClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        primaryContent()
                    }
                    NiaOutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Not now", textAlign = TextAlign.Center)
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NiaOutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("Not now", textAlign = TextAlign.Center)
                    }
                    Button(onClick = onPrimaryClick, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        primaryContent()
                    }
                }
            }
        }
    }
}

internal sealed class DownloadCardState {
    data object Idle : DownloadCardState()
    data class Downloading(val progress: Float) : DownloadCardState()
    data object Completed : DownloadCardState()
    data class Failed(val error: String) : DownloadCardState()
}

internal fun isMissingContentDownloadMetered(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
        !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes.toFloat() / (1024 * 1024))
    else -> "%.2f GB".format(bytes.toFloat() / (1024 * 1024 * 1024))
}
