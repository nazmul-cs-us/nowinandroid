package com.starception.submission.feature.prayertimes

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LakeFleetTest {
    @Test fun voyagesStayOnTheLakeAndResetOffscreen() {
        val fleet = LakeFleet(Random(42))
        val ships = listOf(fleet.liner, fleet.dhow, fleet.sailboat)
        val directions = ships.map { mutableSetOf<Int>() }
        repeat(9000) {
            val positions = ships.map { it.x(400f) }
            fleet.advance(.05f)
            ships.forEachIndexed { i, ship ->
                directions[i].add(ship.direction)
                assertTrue(ship.waterline in 0f..70f)
                assertTrue(ship.depth in 0f..1f)
                if (abs(ship.x(400f)) < 200f) assertTrue(abs(positions[i] - ship.x(400f)) < 5f)
            }
        }
        directions.forEach { assertEquals(setOf(-1, 1), it) }
    }

    @Test fun fleetCanPauseAndDoesNotRepeatWithSky() {
        val fleet = LakeFleet(Random(7))
        val start = fleet.liner.x(400f)
        fleet.advance(0f)
        assertEquals(start, fleet.liner.x(400f))
        repeat(960) { fleet.advance(.05f) }
        assertNotEquals(start, fleet.liner.x(400f))
        assertNotEquals(fleet.dhow.progress, LakeFleet(Random(9)).dhow.progress)
    }
}
