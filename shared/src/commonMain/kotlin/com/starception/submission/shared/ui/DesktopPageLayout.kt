package com.starception.submission.shared.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val desktopGutter = 24.dp
internal val desktopPaneGap = 24.dp
internal val desktopReaderWidth = 1640.dp
internal val desktopListWidth = 1440.dp
internal val desktopFormWidth = 1120.dp

/** Keep a full-window background while centering the controls inside it. */
@Composable
internal fun Modifier.desktopPageWidth(limit: Dp): Modifier =
    if (LocalNativeDesktopNavigation.current) {
        fillMaxWidth().wrapContentWidth().widthIn(max = limit).fillMaxWidth()
    } else this

internal fun hasRoomForReaderPanes(width: Float, fontScale: Float): Boolean =
    width >= 960f * fontScale.coerceAtLeast(1f)

internal fun hasRoomForSettingsColumns(width: Float, fontScale: Float): Boolean =
    width >= 1100f * fontScale.coerceAtLeast(1f)
