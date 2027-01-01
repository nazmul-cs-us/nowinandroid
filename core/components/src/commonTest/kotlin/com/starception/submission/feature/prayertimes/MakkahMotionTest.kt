package com.starception.submission.feature.prayertimes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.test.*

class MakkahMotionTest {
    @Test fun campArrivesInStagesAndClearsBeforeTheVillage() {
        val tents = 0 until 13
        assertTrue(tents.all { tentGrowth(it, 2f) == 0f })
        val midway = tents.map { tentGrowth(it, 3.25f) }
        assertTrue(midway.any { it == 0f })
        assertTrue(midway.any { it > 0f && it < 1f })
        assertTrue(midway.any { it == 1f })
        for (i in tents) {
            assertEquals(1f, tentGrowth(i, 5f))
            assertEquals(.5f, tentGrowth(i, 7f))
            assertEquals(0f, tentGrowth(i, 8f))
        }
    }

    @Test fun visitorsUseTheStepsOnlyDuringTheEarlyChapters() {
        for (time in listOf(5f, 10f)) assertEquals(1f, entryAccess(time))
        for (time in listOf(0f, 11f, 15f, 19.5f, 25f, CLOCK_ERA, HISTORY_END)) {
            assertEquals(0f, entryAccess(time))
        }
        for (step in listOf(.21f, .45f)) {
            assertEquals(0f, doorwayVisitor(4f, step).y)
            val top = doorwayVisitor(6.99f, step)
            assertEquals(-7.01f, top.x, .001f)
            assertEquals(5f * step, top.y, .01f)
            assertFalse(doorwayVisitor(8f, step).isSpecified)
            assertEquals(doorwayVisitor(6f, step), doorwayVisitor(12f, step))
            assertFalse(doorwayVisitor(20f, step).isSpecified)
        }
    }

    @Test fun clockTowerFitsOnBothSidesOfTheKaabaThroughoutTheOrbit() {
        val tower = Landmark('C', 66f, -80f, 18f, 18f, 93f, CLOCK_ERA, 0)
        for ((width, height) in listOf(320f to 600f, 630f to 835f, 744f to 480f, 1200f to 900f)) {
            val requested = minOf(width / 390f, height / 500f) * 1.68f
            assertEquals(requested, towerSafeScale(width, requested, 19.5f, tower))
            assertEquals(requested, towerSafeScale(width, requested, HISTORY_END, null))
            val scale = towerSafeScale(width, requested, HISTORY_END, tower)
            if (width >= height) assertEquals(requested, scale)
            for (degree in 0..360) {
                val a = (degree * PI / 180).toFloat()
                val x = width / 2 + scale * (tower.x * kotlin.math.cos(a) - tower.y * kotlin.math.sin(a))
                val facing = a - .72f
                val edge = 10.5f * scale *
                    (kotlin.math.abs(kotlin.math.cos(facing)) + kotlin.math.abs(kotlin.math.sin(facing)))
                assertTrue(x - edge >= width * .029f && x + edge <= width * .971f)
            }
        }
    }


    @Test fun nearbyHomesAndTentsOrbitTheSameFixedFoundation() {
        val center = Offset(196f, 300f)
        val tent = Offset(-12.6f, 42f)
        val home = Offset(31f, -22f)
        for (step in -72..72) {
            val angle = step * PI.toFloat() / 36f
            val camera = CityProjection(center, angle, 5f, .5f, .866f, 175f)
            assertEquals(center, camera.project(0f, 0f))
            fun ground(point: Offset): Offset {
                val screen = camera.project(point.x, point.y) - center
                return Offset(screen.x / 5f, -screen.y / 2.5f)
            }
            assertEquals(tent.getDistance(), ground(tent).getDistance(), .0001f)
            assertEquals((tent - home).getDistance(), (ground(tent) - ground(home)).getDistance(), .0001f)
        }
    }

    @Test fun sandUnderEachRoadBendStaysFixedDuringTheSwipe() {
        val center = Offset(184f, 318f)
        for (step in -72..72) {
            val camera = CityProjection(center, step * PI.toFloat() / 36f, 4.7f, .45f, .89f, 165f)
            for (bend in listOf(Offset(18f, -.5f), Offset(-2f, 52f), Offset(115f, 3f))) {
                val screen = camera.project(bend.x, bend.y)
                assertEquals(screen, camera.terrain(bend.x, bend.y, 0f))
            }
        }
    }

    @Test fun farHomesKeepTheirStreetAlignmentBelowTheHorizon() {
        val camera = CityProjection(Offset(200f, 300f), 0f, 5f, .5f, .866f, 160f)
        val near = camera.project(15f, 38f)
        val far = camera.project(15f, 110f)
        assertEquals(near.x, far.x)
        assertTrue(far.y in 140f..near.y)
    }

    @Test fun valleyTracksTheWholeOrbitAcrossBothWrapPoints() {
        val campTurn = .104f
        val center = Offset(196f, 301f)
        val point = PassAlignment(campTurn).toCity(0f, 42f)
        for (i in -64..64) {
            val turn = (campTurn + i / 64f).mod(1f)
            val camera = CityProjection(center, turn * 2f * PI.toFloat(), 4.7f, .45f, .89f, 165f)
            val ground = camera.terrain(point.x, point.y, 0f)
            assertEquals(camera.project(point.x, point.y), ground)
            assertEquals(center, camera.terrain(0f, 0f, 0f))
            if (i % 64 == 0) assertEquals(center.x, ground.x, .001f)
        }
    }

    @Test fun campFloorAndFoundationsStayTogetherThroughTheApproach() {
        for (frame in 0..100) {
            val t = frame / 100f
            val camera = CityProjection(Offset(196f, 301f), .58f + .07f * t,
                .9f + 3.74f * t, .4f + .04f * t, .9f, 140f + 28f * t)
            for (site in listOf(Offset.Zero, Offset(8f, 7f), Offset(-12.6f, 42f), Offset(36.8f, 18f))) {
                assertEquals(camera.project(site.x, site.y), camera.terrain(site.x, site.y, 0f))
            }
        }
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

    @Test fun caravanFadesWithoutAPositionJumpAtEitherEnd() {
        for (visitor in 0..5) {
            val p = caravanMotion(visitor, 5f).position
            assertEquals(1f, caravanVisibility(visitor, 5f, p.x))
            assertEquals(0f, caravanVisibility(visitor, 0f, p.x))
            assertEquals(0f, caravanVisibility(visitor, 8.2f, p.x))
            assertEquals(0f, caravanVisibility(visitor, 5f, -48f))
            assertEquals(0f, caravanVisibility(visitor, 5f, 48f))
            var previous = 1f
            for (frame in 0..160) {
                val alpha = caravanVisibility(visitor, 5f + frame / 50f, p.x)
                assertTrue(previous - alpha in 0f..0.015f)
                previous = alpha
            }
        }
    }

    @Test fun humanPrintsAlternateAndRemainFixedUntilTheyFade() {
        val tracks = SandTracks()
        for (frame in 0..120) {
            if (tracks.begin(frame / 60f, true)) {
                tracks.walker(0, 1f) { Offset(it, 3f) }
                tracks.walker(1, 1f) { Offset(0f, 3f) }
            }
        }
        assertEquals(3, tracks.prints.size)
        val first = tracks.prints.first()
        assertFalse(first.camel)
        assertTrue(first.point.y > 3f && tracks.prints[1].point.y < 3f)
        assertEquals(Offset(1f, 0f), first.direction)
        assertFalse(tracks.begin(2f, true))
        assertEquals(3, tracks.prints.size)
        tracks.begin(8f, true)
        assertEquals(first, tracks.prints.first())
        tracks.begin(11f, true)
        assertTrue(tracks.prints.isEmpty())
    }

    @Test fun restingCamelsLeaveNoNewImpressions() {
        val tracks = SandTracks()
        var checked = 0
        for (frame in 0..600) {
            val time = frame / 20f
            if (!tracks.begin(time, true)) continue
            val camel = caravanMotion(0, time)
            tracks.caravan(0, 5f)
            if (camel.stride == 0f) {
                assertTrue(tracks.prints.none { it.time == time })
                checked++
            }
        }
        assertTrue(checked > 20)
    }

    @Test fun camelTracksMatchPlantedPadsAndClearOnPaving() {
        for (id in listOf(0, 3)) {
            val tracks = SandTracks()
            for (frame in 0..240) {
                val seconds = frame / 60f
                if (tracks.begin(seconds, true)) tracks.caravan(id, 5f)
            }
            assertTrue(tracks.prints.size in 8..12)
            for (mark in tracks.prints) {
                assertTrue(mark.camel)
                val camel = caravanMotion(id, mark.time)
                val pads = listOf(-1, 1).flatMap { side ->
                    listOf(false, true).map { front ->
                        val pad = camel.pad(front, side, 1.16f)
                        camel.trailPoint(id, pad.x, side * .22f * 1.16f)
                    }
                }
                assertTrue(mark.point in pads)
                assertTrue(mark.direction.x * camel.heading.x > 0f)
            }
            assertFalse(tracks.begin(4.1f, false))
            assertTrue(tracks.prints.isEmpty())
        }
    }

    @Test fun camelHoovesStayOnOnePatchOfGroundThroughoutStance() {
        for (visitor in 0..5) for (side in listOf(-1, 1)) for (front in listOf(false, true)) {
            val size = 1.16f - .07f * (visitor % 3)
            var plantedAt: Offset? = null
            var contacts = 0
            for (frame in 0..500) {
                val camel = caravanMotion(visitor, frame / 50f)
                val pad = camel.pad(front, side, size)
                if (pad.y > 0f) {
                    plantedAt = null
                    continue
                }
                val point = camel.trailPoint(visitor, pad.x, side * .22f * size)
                val previous = plantedAt
                if (previous != null) assertTrue((point - previous).getDistance() < .0001f)
                else contacts++
                plantedAt = point
            }
            assertTrue(contacts >= 5)
        }
    }

    @Test fun stoppedCamelsRestOnAllFourFeetUnderTheirShouldersAndHips() {
        for (visitor in 0..5) {
            val camel = (0..780).map { caravanMotion(visitor, it / 10f) }.first { it.stride == 0f }
            for (side in listOf(-1, 1)) {
                assertEquals(Offset(.78f, 0f), camel.pad(true, side, 1f))
                assertEquals(Offset(-.73f, 0f), camel.pad(false, side, 1f))
            }
        }
    }

    @Test fun bothSidesOfTheCampHaveTwoWayTraffic() {
        for (second in 4..7) {
            val visible = List(6) { caravanMotion(it, second.toFloat()) }
            for (near in listOf(true, false)) {
                val group = visible.filter { (it.position.y < 0f) == near }
                assertTrue(group.any { it.heading.x < 0f })
                assertTrue(group.any { it.heading.x > 0f })
                assertTrue(group.all { kotlin.math.abs(it.position.x) < 36f })
            }
        }
    }

    @Test fun caravansTravelInOppositeDirectionsDuringAnEraBreak() {
        val time = CityTimeline()
        time.buildings = listOf(Landmark('K', 0f, 0f, 16f, 14f, 16f, 0f, 0))
        time.seek(0)
        time.advance(5f)
        val before = List(6) { caravanMotion(it, time.walkingSeconds) }
        time.advance(1f)
        assertEquals(5f, time.seconds)
        for (i in before.indices) {
            val step = caravanMotion(i, time.walkingSeconds).position - before[i].position
            assertTrue(if (i < 3) step.x < 0 else step.x > 0)
            assertTrue(kotlin.math.abs(step.x) in 1.4f..1.8f)
        }
    }

    @Test fun caravansStopWithoutMarchingInPlaceAndWrapOutsideTheCamp() {
        for (i in 0..5) {
            var previous = caravanMotion(i, 0f)
            var stopped = 0
            var wraps = 0
            for (frame in 1..3600) {
                val now = caravanMotion(i, frame / 20f)
                assertTrue(kotlin.math.abs(now.position.y) > 16f)
                if (previous.stride == 0f && now.stride == 0f) {
                    assertEquals(previous.position, now.position)
                    assertEquals(previous.phase, now.phase)
                    stopped++
                }
                if ((now.position - previous.position).getDistance() > .15f) {
                    assertTrue(kotlin.math.abs(previous.position.x) >= 48f)
                    assertTrue(kotlin.math.abs(now.position.x) >= 48f)
                    wraps++
                }
                previous = now
            }
            assertTrue(stopped > 20)
            assertTrue(wraps >= 2)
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
        for (second in 0..2400) {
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
        assertTrue(previous.y < -40f)
        assertEquals(13f, nearest, .001f)
        // From the east entrance to the south exit, approach and departure
        // account for three quarters of a turn outside the counted circuits.
        assertEquals(7.75, rotation / (2 * PI), .04)
    }

    @Test fun everyGateLeadsToSevenCompleteCircuitsBetweenLampCrossings() {
        val lamp = tawafLampPosition(-33f)
        assertEquals(-33f, lamp.x)
        assertEquals(-28.875f, lamp.y)
        for (gate in 0..3) {
            var previous = Offset.Unspecified
            var crossings = 0
            var arrived = false
            for (seconds in 0..4000) {
                val p = pilgrimPosition(gate, seconds.toFloat(), 1f, 0f)
                if (!p.isSpecified) {
                    if (arrived && previous.isSpecified) break
                    arrived = true
                    continue
                }
                if (!arrived) continue
                if (previous.isSpecified && p.x < 0f && p.y < 0f) {
                    val before = lamp.x * previous.y - lamp.y * previous.x
                    val after = lamp.x * p.y - lamp.y * p.x
                    if (before < 0f && after >= 0f) crossings++
                }
                previous = p
            }
            assertEquals(8, crossings, "Gate $gate needs one start and seven returns")
        }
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
