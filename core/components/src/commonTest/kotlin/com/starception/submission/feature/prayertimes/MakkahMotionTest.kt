package com.starception.submission.feature.prayertimes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.test.*

class MakkahMotionTest {
    @Test fun valleyTracksTheWholeOrbitAcrossBothWrapPoints() {
        val opening = .035f
        assertEquals(.5f, valleyLongitude(opening, opening), .00001f)
        var previous = valleyLongitude(opening, opening)
        for (i in 1..128) {
            val turn = (opening + i / 64f).mod(1f)
            val next = valleyLongitude(turn, opening)
            assertEquals(1f / 64f, (next - previous).mod(1f), .00001f)
            previous = next
        }
        assertEquals(.5f, previous, .00001f)
    }

    @Test fun prayerArrivalsUseOnlyFiveScheduledTimesAndWrapAtMidnight() {
        fun activity(now: Int) = valleySky(now).withPrayerActivity(now,
            18000, 43200, 54000, 64800, 86340).prayerActivity
        for (start in listOf(18000, 43200, 54000, 64800, 86340)) {
            assertEquals(0f, activity(start - 300))
            assertEquals(.5f, activity(start - 150))
            assertEquals(1f, activity(start))
            assertEquals(.5f, activity((start + 450) % 86400))
            assertEquals(0f, activity((start + 900) % 86400))
        }
        assertEquals(0f, activity(6 * 3600))
        assertEquals(0f, valleySky(0).withPrayerActivity(0, null, null, null, null, null).prayerActivity)
    }

    @Test fun residentStartsAtHomeAndReachesTheGateBeforeTawaf() {
        val home = Offset(63f, 6f)
        val start = 10f - (1040 * 17 % 41)
        fun location(seconds: Float) = pilgrimPosition(1040, start + seconds, 0f, 0f, home)
        assertEquals(home, location(0f))
        assertEquals(36f, location(36f).x, .001f)
        assertEquals(0f, location(36f).y, .001f)
        assertTrue(location(60f).getDistance() < 36f)
        assertTrue(location(60f).y > 0f)
        val camp = pilgrimPosition(1040, start, 0f, 0f, home, 31f, 1f)
        assertEquals(31f, camp.x, .001f)
    }

    @Test fun residentsKeepTheirAppearanceWhenTheProcessionChangesSize() {
        for (count in listOf(0, 11, 76, 181, 91, 641, 91, 11)) {
            for (j in 0 until 192) assertEquals(1000 + j, walkerId(count + j, count))
            for (i in 0 until count) assertEquals(i, walkerId(i, count))
        }
    }

    @Test fun populationTransitionsAreGradualAndReversible() {
        for (capacity in listOf(641, 192)) {
            for (i in listOf(0, 8, 29, 64, capacity - 1)) {
                var previous = 0f
                var partial = false
                for (step in 0..capacity * 10) {
                    val alpha = walkerOpacity(i, step / 10f, capacity)
                    assertTrue(alpha >= previous && alpha <= 1f)
                    if (alpha > 0f && alpha < 1f) partial = true
                    previous = alpha
                }
                assertTrue(partial)
                assertEquals(1f, previous, .0001f)
            }
        }
    }

    @Test fun caravanCrossesTheEdgeBeforeEnteringOrLeavingTheEra() {
        for (visitor in 0..5) {
            fun foot(time: Float) = caravanFootY(visitor, time, 380f, 500f, 10f)
            assertTrue(foot(0f) - 32f > 500f)
            assertEquals(380f, foot(5f))
            assertTrue(foot(8.2f) - 32f > 500f)
            for (frame in 1..492) {
                assertTrue(kotlin.math.abs(foot(frame / 60f) - foot((frame - 1) / 60f)) < 2f)
            }
        }
    }

    @Test fun caravanKeepsWalkingWhenAncientChapterIsSelected() {
        val time = CityTimeline()
        time.buildings = listOf(Landmark('K', 0f, 0f, 16f, 14f, 16f, 0f, 0))
        time.seek(0)
        val start = caravanPosition(0, time.walkingSeconds)
        time.advance(1f)
        assertEquals(5f, time.seconds)
        assertEquals(start.x - 2.6f, caravanPosition(0, time.walkingSeconds).x, .001f)
        for (second in 0..75) {
            val positions = (0 until 6).map { caravanPosition(it, second.toFloat()) }
            assertTrue(positions.any { it.x in -15f..15f })
            assertTrue(positions.all { it.y > 16f })
        }
    }

    @Test fun walkersContinueThroughPauseSeekAndEnd() {
        val time = CityTimeline()
        time.buildings = listOf(Landmark('K', 0f, 0f, 10f, 10f, 10f, 0f, 0))
        time.seek(3)
        val before = pilgrimPosition(4, time.walkingSeconds, 0f, 1f)
        time.advance(1f)
        assertEquals(19.5f, time.seconds)
        assertNotEquals(before, pilgrimPosition(4, time.walkingSeconds, 0f, 1f))
        time.playing = true
        time.advance(33f)
        assertFalse(time.playing)
        assertEquals(HISTORY_END, time.seconds)
        time.advance(2f)
        assertEquals(HISTORY_END, time.seconds)
        time.seek(1)
        assertEquals(36f, time.walkingSeconds)
    }

    @Test fun pausesBetweenErasAndReplaysOnlyOnRequest() {
        val timeline = CityTimeline()
        timeline.buildings = listOf(Landmark('K', 0f, 0f, 10f, 10f, 10f, 0f, 0))
        for (stop in listOf(5f, 10f, 15f, 19.5f, 25f, 27.5f, 30.5f, 33.5f)) {
            timeline.advance(stop - timeline.seconds + .5f)
            assertTrue(timeline.holding)
            assertEquals(stop, timeline.seconds)
            val walking = timeline.walkingSeconds
            timeline.togglePlayback()
            timeline.advance(4f)
            timeline.togglePlayback()
            timeline.advance(2f)
            assertEquals(stop, timeline.seconds)
            assertEquals(walking + 6f, timeline.walkingSeconds)
            timeline.advance(.75f)
            assertEquals(stop + .25f, timeline.seconds)
        }
        timeline.advance(100f)
        assertFalse(timeline.playing)
        assertEquals(HISTORY_END, timeline.seconds)
        timeline.togglePlayback()
        assertEquals(0f, timeline.seconds)
        timeline.advance(5.5f)
        timeline.seek(2)
        timeline.togglePlayback()
        timeline.advance(.25f)
        assertEquals(15.25f, timeline.seconds)
    }

    @Test fun visitorEntersCirclesSevenTimesAndLeaves() {
        var previous = Offset.Unspecified
        var rotation = 0.0
        var nearest = Float.MAX_VALUE
        var departed = false
        // Start before the next visitor enters, then follow one uninterrupted visit.
        for (second in 0..1800) {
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

    @Test fun walkersChangePaceAndRadiusWithoutSpinningTogether() {
        val speeds = mutableListOf<Float>()
        val radii = mutableListOf<Float>()
        for (i in 0 until 100) {
            val first = pilgrimPosition(i, 50f, 1f, 0f)
            val second = pilgrimPosition(i, 51f, 1f, 0f)
            if (!first.isSpecified || !second.isSpecified) continue
            val step = (second - first).getDistance()
            assertTrue(step < 2.1f, "Walker $i moved $step metres in a second")
            if (first.getDistance() in 15f..28f) speeds.add(step)
        }
        assertTrue(speeds.max() - speeds.min() > .35f)
        for (second in 60..110) {
            val point = pilgrimPosition(0, second.toFloat(), 1f, 0f)
            radii.add(point.getDistance())
        }
        assertTrue(radii.max() - radii.min() > .4f)
    }

    @Test fun acceleratedPlaybackDoesNotSpeedUpWalking() {
        val timeline = CityTimeline()
        timeline.buildings = listOf(Landmark('K', 0f, 0f, 10f, 10f, 10f, 0f, 0))
        timeline.advance(2f, walkingDelta = 1f)
        assertEquals(1f, timeline.walkingSeconds)
        assertEquals(2f, timeline.seconds)
    }

    @Test fun cityZoomKeepsThePinchedPointAnchored() {
        val camera = HaramPanorama()
        val focus = Offset(.55f, .66f)
        camera.zoomBy(10f, focus)
        assertEquals(3f, camera.zoom)
        camera.timeline.buildings = listOf(Landmark('K', 0f, 0f, 10f, 10f, 10f, 0f, 0))
        camera.zoomBy(10f, focus)
        assertEquals(10f, camera.zoom)
        assertEquals(focus.x, camera.offsetX + focus.x * camera.zoom, .001f)
        assertEquals(focus.y, camera.offsetY + focus.y * camera.zoom, .001f)
        camera.resetZoom()
        assertEquals(1f, camera.zoom)
        assertEquals(0f, camera.offsetX)
        assertEquals(0f, camera.offsetY)

        val ridge = Offset(.5f, .1f)
        camera.zoomBy(10f, ridge)
        assertEquals(ridge.y, camera.offsetY + ridge.y * camera.zoom, .001f)
    }

    @Test fun clockFaceRunsClockwiseFromTwelve() {
        assertEquals(Offset(0f, 1f), clockHand(0f, 1f))
        assertEquals(1f, clockHand(.25f, 1f).x, .001f)
        assertEquals(-1f, clockHand(.5f, 1f).y, .001f)
        assertEquals(-1f, clockHand(.75f, 1f).x, .001f)
    }
}
