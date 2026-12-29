package com.starception.submission.feature.prayertimes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.test.*

class MakkahMotionTest {
    @Test fun walkersContinueThroughPauseSeekAndEnd() {
        val time = CityTimeline()
        time.buildings = listOf(Landmark('K', 0f, 0f, 10f, 10f, 10f, 0f, 0))
        time.seek(3)
        val before = pilgrimPosition(4, time.walkingSeconds, 0f, 1f)
        time.advance(1f)
        assertEquals(19.5f, time.seconds)
        assertNotEquals(before, pilgrimPosition(4, time.walkingSeconds, 0f, 1f))
        time.playing = true
        time.advance(21f)
        assertFalse(time.playing)
        time.advance(2f)
        assertEquals(HISTORY_END, time.seconds)
        time.seek(1)
        assertEquals(24f, time.walkingSeconds)
    }

    @Test fun visitorEntersCirclesSevenTimesAndLeaves() {
        var previous = Offset.Unspecified
        var rotation = 0.0
        var nearest = Float.MAX_VALUE
        var departed = false
        // Start before the next visitor enters, then follow one uninterrupted visit.
        for (second in 0..500) {
            val point = pilgrimPosition(0, second.toFloat(), 1f, 0f)
            if (!point.isSpecified) {
                if (departed && previous.isSpecified) break
                departed = true
                continue
            }
            if (!departed) continue
            if (previous.isSpecified) {
                val cross = previous.x * point.y - previous.y * point.x
                val dot = previous.x * point.x + previous.y * point.y
                assertTrue(cross > 0f)
                rotation += atan2(cross, dot)
            } else assertTrue(point.x > 40f)
            nearest = minOf(nearest, point.getDistance())
            previous = point
        }
        assertTrue(previous.y > 40f)
        assertEquals(13f, nearest, .001f)
        assertEquals(7.25, rotation / (2 * PI), .04)
    }

    @Test fun clockFaceRunsClockwiseFromTwelve() {
        assertEquals(Offset(0f, 1f), clockHand(0f, 1f))
        assertEquals(1f, clockHand(.25f, 1f).x, .001f)
        assertEquals(-1f, clockHand(.5f, 1f).y, .001f)
        assertEquals(-1f, clockHand(.75f, 1f).x, .001f)
    }
}
