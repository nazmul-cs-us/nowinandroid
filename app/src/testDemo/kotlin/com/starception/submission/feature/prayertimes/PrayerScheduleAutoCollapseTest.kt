package com.starception.submission.feature.prayertimes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class PrayerScheduleAutoCollapseTest {
    private var expanded = true
    private var collapses = 0
    private val connection = PrayerScheduleAutoCollapse(32f, { expanded }) {
        collapses++
        expanded = false
    }

    @Test fun deliberateDragTowardTopCollapsesOnceAndDoesNotConsumeScroll() {
        assertEquals(Offset.Zero, drag(14f))
        assertEquals(0, collapses)
        assertEquals(Offset.Zero, drag(18f))
        drag(40f)
        assertEquals(1, collapses)
    }

    @Test fun automaticScrollingAndFlingMovementDoNotCollapse() {
        connection.onPreScroll(Offset(0f, 100f), NestedScrollSource.SideEffect)
        assertEquals(0, collapses)
    }

    @Test fun scrollingTowardBottomResetsTheUpwardThreshold() {
        drag(24f)
        drag(-8f)
        drag(16f)
        assertEquals(0, collapses)
        drag(16f)
        assertEquals(1, collapses)
    }

    @Test fun separateShortDragsDoNotAccumulate() = runTest {
        drag(24f)
        assertEquals(Velocity.Zero, connection.onPreFling(Velocity.Zero))
        drag(24f)
        assertEquals(0, collapses)
    }

    @Test fun collapsedPanelDoesNotReactToScrolling() {
        expanded = false
        drag(100f)
        assertEquals(0, collapses)
    }

    private fun drag(y: Float): Offset =
        connection.onPreScroll(Offset(0f, y), NestedScrollSource.UserInput)
}
