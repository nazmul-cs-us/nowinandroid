package com.starception.submission.feature.prayertimes

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Give scrolling content a soft edge immediately above the floating navigation. */
fun Modifier.homeNavigationReveal(
    background: Color,
    clearance: Dp,
    fadeAbove: Dp = 0.dp,
): Modifier = drawWithCache {
    val dockHeight = clearance.toPx().coerceIn(0f, size.height)
    val dockTop = size.height - dockHeight
    val blendAbove = fadeAbove > 0.dp
    val top = if (blendAbove) (dockTop - fadeAbove.toPx()).coerceAtLeast(0f) else dockTop
    val end = if (blendAbove) dockTop else size.height
    val height = end - top
    val reveal = Brush.verticalGradient(
        0f to background.copy(alpha = 0f),
        .48f to background.copy(alpha = .28f),
        .80f to background.copy(alpha = .78f),
        1f to background,
        startY = top,
        endY = end,
    )
    onDrawWithContent {
        drawContent()
        if (dockHeight > 0f) {
            if (height > 0f) drawRect(reveal, topLeft = Offset(0f, top), size = Size(size.width, height))
            if (blendAbove) drawRect(background, topLeft = Offset(0f, dockTop), size = Size(size.width, dockHeight))
        }
    }
}
