package com.starception.submission.feature.prayertimes

import kotlin.math.abs
import androidx.compose.runtime.Composable

internal typealias ExpandedHeaderAction = @Composable () -> Unit

/** Match the Home contour morph, driven directly by the finger in either swipe direction. */
internal fun expandedHeaderSwipeProgress(pageOffset: Float): Float =
    if (pageOffset.isFinite()) (1f - abs(pageOffset) * 2f).coerceIn(0f, 1f) else 1f

/** Titles leave before they can slide through the fixed actions, then return near their slot. */
internal fun expandedHeaderLabelVisibility(pageOffset: Float): Float {
    val phase = ((expandedHeaderSwipeProgress(pageOffset) - .6f) / .4f).coerceIn(0f, 1f)
    return phase * phase * (3f - 2f * phase)
}
