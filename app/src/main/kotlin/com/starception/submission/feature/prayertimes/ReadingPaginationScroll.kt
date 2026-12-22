package com.starception.submission.feature.prayertimes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

/** A restored scroll offset or a horizontal tile swipe must not request another batch. */
internal class ReadingPaginationScroll(private val stepPx: Int) : NestedScrollConnection {
    private var distance = 0f
    var requested by mutableStateOf(false)
        private set

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) {
            // Observe even at the end of a short feed, where no more pixels can be consumed.
            distance = if (available.y > 0f) 0f else distance - available.y
            requested = distance >= stepPx
        }
        return Offset.Zero
    }

    fun consumeRequest() {
        distance = 0f
        requested = false
    }
}
