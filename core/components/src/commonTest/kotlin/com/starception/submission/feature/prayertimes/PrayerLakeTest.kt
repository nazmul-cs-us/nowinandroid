package com.starception.submission.feature.prayertimes

import kotlin.test.*

class PrayerLakeTest {
    @Test fun rejectsTruncationAndInvalidDepth() {
        val bytes = "ALP1".encodeToByteArray() + ByteArray(22)
        assertFalse(validTerrain(bytes))
        for (i in 0..2) bytes[7 + i * 6] = 4
        assertTrue(validTerrain(bytes))
        assertFalse(validTerrain(bytes.copyOf(25)))
        bytes[3] = 0
        assertFalse(validTerrain(bytes))
    }

    @Test fun cameraStaysWithinTheBanks() {
        val state = PrayerLakeState()
        state.move(3f, 9f)
        assertEquals(-1.4f, state.camera)
        assertEquals(1.55f, state.zoom)
        state.move(-4f, .2f)
        assertEquals(1.4f, state.camera)
        assertEquals(1f, state.zoom)
    }

    @Test fun cityPausesAtSelectedEraAndStopsAtTheFinalEra() {
        val camera = HaramPanorama()
        val timeline = camera.timeline
        timeline.advance(10f)
        assertEquals(0f, timeline.seconds)
        timeline.buildings = listOf(Landmark('K', 0f, 0f, 1f, 1f, 1f, 0f, 0))
        timeline.advance(13f)
        assertEquals(1, timeline.chapter)
        timeline.seek(2)
        timeline.advance(10f)
        assertEquals(2, timeline.chapter)
        assertFalse(timeline.playing)
        timeline.playing = true
        timeline.advance(45f)
        assertEquals(HISTORY_END, timeline.seconds)
        assertTrue(timeline.modern)
        assertTrue(camera.showingCity)
        assertFalse(timeline.playing)
        timeline.seek(3)
        assertFalse(timeline.modern)
        timeline.seek(4)
        assertTrue(timeline.modern)
        assertTrue(camera.showingCity)
        timeline.seek(0)
        assertFalse(timeline.modern)
        assertEquals(0, timeline.chapter)
    }

    @Test fun shotInterpolatesBetweenSamplesAndHoldsTheLastFrame() {
        val timeline = CityTimeline()
        val first = CityShot(0f, .25f, 1f)
        val last = CityShot(.5f, .75f, 3f)
        timeline.track = listOf(first, last)
        assertEquals(first, timeline.shotAt(0f))
        assertEquals(CityShot(.25f, .5f, 2f), timeline.shotAt(1f / 48f))
        assertEquals(last, timeline.shotAt(HISTORY_END))
    }
}
