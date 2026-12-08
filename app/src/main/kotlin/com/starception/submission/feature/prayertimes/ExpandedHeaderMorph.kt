package com.starception.submission.feature.prayertimes

import kotlin.math.abs

/** Match the Home contour morph, driven directly by the finger in either swipe direction. */
internal fun expandedHeaderSwipeProgress(pageOffset: Float): Float =
    if (pageOffset.isFinite()) (1f - abs(pageOffset) * 2f).coerceIn(0f, 1f) else 1f
