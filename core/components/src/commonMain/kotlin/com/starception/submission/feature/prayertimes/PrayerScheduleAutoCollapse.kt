package com.starception.submission.feature.prayertimes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

/** Observe a deliberate drag toward the top without consuming the Home scroll gesture. */
class PrayerScheduleAutoCollapse(
    private val thresholdPx: Float,
    private val isExpanded: () -> Boolean,
    private val onCollapse: () -> Unit,
) : NestedScrollConnection {
    private var distanceTowardTop = 0f

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!isExpanded()) {
            distanceTowardTop = 0f
        } else if (source == NestedScrollSource.UserInput) {
            if (available.y > 0f) {
                distanceTowardTop += available.y
                if (distanceTowardTop >= thresholdPx) {
                    distanceTowardTop = 0f
                    onCollapse()
                }
            } else if (available.y < 0f) {
                distanceTowardTop = 0f
            }
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        distanceTowardTop = 0f
        return Velocity.Zero
    }
}
