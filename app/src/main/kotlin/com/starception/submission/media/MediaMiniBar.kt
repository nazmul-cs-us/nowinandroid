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

package com.starception.submission.media

import androidx.compose.foundation.clickable
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import com.starception.submission.ui.MiniBarShell

@Composable
fun mediaMiniBarHeight(): Dp = maxOf(44.dp, with(LocalDensity.current) {
    MaterialTheme.typography.labelLarge.lineHeight.toDp() +
        MaterialTheme.typography.labelMedium.lineHeight.toDp()
} + 8.dp)

/**
 * Media mini-bar for the PullToSyncContainer sage area.
 * Single-row layout matching the same height as download/sync banners.
 *
 * Layout: [Title/Subtitle]  [◀◀] [▶❚❚] [▶▶]
 * Playback progress is shown via the PullToSyncContainer horizontal sweep.
 *
 * Renders with transparent background so it blends into the sage background,
 * using onPrimaryContainer colors to match the indicator style.
 *
 * Pull up on the sage area to dismiss.
 */
@Composable
fun MediaMiniBar(
    state: MediaControllerUiState,
    onAction: (MediaAction) -> Unit,
    modifier: Modifier = Modifier,
    titleDragModifier: Modifier = Modifier,
    onTitleClick: () -> Unit = {},
    preparingAudio: Boolean = false,
    /**
     * Optional strip status (prayer alert, sync, Islamic event, …) shown in place
     * of the track subtitle. The strip has exactly one row, so a status that is
     * live at the same time as playback rides here instead of claiming a row of
     * its own.
     */
    statusText: String? = null,
    /** See [MiniBarShell]; off while reading Mushaf so the page stays uncluttered. */
    showProgressLine: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val playback = state.playback

    // Use sage-area colors so the mini-bar blends into PullToSyncContainer
    val contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    val subtitleColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.70f)
    val progress = if (playback.duration > 0) {
        playback.currentPosition.toFloat() / playback.duration.toFloat()
    } else {
        0f
    }

    MiniBarShell(
        progress = progress,
        modifier = modifier,
        showProgressLine = showProgressLine,
        rowHeight = mediaMiniBarHeight(),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp)
                .clickable(onClick = onTitleClick)
                .then(titleDragModifier),
        ) {
            Text(
                text = playback.bannerTitle,
                modifier = Modifier.fillMaxWidth().basicMarquee(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = playback.bannerSubtitle(statusText, preparingAudio),
                modifier = Modifier.fillMaxWidth().basicMarquee(),
                style = MaterialTheme.typography.labelMedium,
                color = subtitleColor,
                maxLines = 1,
            )
        }

        (playback.source as? MediaSource.Quran)?.let { source ->
            com.starception.submission.feature.quran.PlaybackReciterButton(
                surahNumber = source.surahIndex + 1, autoPlay = playback.isPlaying,
                contentColor = contentColor,
                onPreviewStart = { if (playback.isPlaying) onAction(MediaAction.Pause) })
        }

        // Controls: skip prev, play/pause, skip next
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onAction(MediaAction.SkipPrevious)
            },
            modifier = Modifier.size(28.dp),
        ) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = "Previous",
                modifier = Modifier.size(20.dp),
                tint = contentColor.copy(alpha = 0.78f),
            )
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (playback.isPlaying) {
                    onAction(MediaAction.Pause)
                } else {
                    onAction(MediaAction.Play)
                }
            },
            modifier = Modifier.size(28.dp),
        ) {
            Icon(
                imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (playback.isPlaying) "Pause" else "Play",
                modifier = Modifier.size(22.dp),
                tint = contentColor,
            )
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onAction(MediaAction.SkipNext)
            },
            modifier = Modifier.size(28.dp),
        ) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = "Next",
                modifier = Modifier.size(20.dp),
                tint = contentColor.copy(alpha = 0.78f),
            )
        }
    }
}
