package com.starception.submission.feature.prayertimes

import kotlin.math.abs
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf

internal typealias ExpandedHeaderAction = @Composable () -> Unit

/** Loop copies of the same tile have separate lifetimes and must not unregister each other. */
internal class ExpandedHeaderActionRegistry {
    private data class Registration(val owner: Any, val action: ExpandedHeaderAction)
    private val actions = mutableStateMapOf<Int, Registration>()

    fun update(page: Int, owner: Any, action: ExpandedHeaderAction?) {
        if (action != null) {
            actions[page] = Registration(owner, action)
        } else if (actions[page]?.owner === owner) {
            actions.remove(page)
        }
    }

    operator fun get(page: Int): ExpandedHeaderAction? = actions[page]?.action
}

/** Match the Home contour morph, driven directly by the finger in either swipe direction. */
internal fun expandedHeaderSwipeProgress(pageOffset: Float): Float =
    if (pageOffset.isFinite()) (1f - abs(pageOffset) * 2f).coerceIn(0f, 1f) else 1f

/** Titles leave before they can slide through the fixed actions, then return near their slot. */
internal fun expandedHeaderLabelVisibility(pageOffset: Float): Float {
    val phase = ((expandedHeaderSwipeProgress(pageOffset) - .6f) / .4f).coerceIn(0f, 1f)
    return phase * phase * (3f - 2f * phase)
}
