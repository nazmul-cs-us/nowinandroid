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

/** Use the same limit for a reading surface and its floating controls. */
@Composable
internal fun readerLimit(phone: Dp): Dp =
    if (LocalNativeDesktopNavigation.current) desktopFormWidth else phone

@Composable
internal fun readerSheetWidth(phone: Dp = 640.dp): Dp =
    if (LocalNativeDesktopNavigation.current) 960.dp else phone

internal fun desktopGridColumns(available: Float, fontScale: Float): Int {
    val width = available.coerceAtLeast(0f) / fontScale.coerceAtLeast(1f)
    return when {
        width >= 1440f -> 4
        width >= 1120f -> 3
        width >= 680f -> 2
        else -> 1
    }
}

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
