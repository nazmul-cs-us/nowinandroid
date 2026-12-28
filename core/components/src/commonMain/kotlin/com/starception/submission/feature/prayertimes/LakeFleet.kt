package com.starception.submission.feature.prayertimes

import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

/** A small steering simulation in lake coordinates, independent of the sky's animation loop. */
internal class LakeFleet(private val random: Random = Random.Default) {
    val liner = Vessel(.019f, .17f, .12f, 31f, .51f, 1)
    val dhow = Vessel(.024f, .065f, .72f, 14f, .18f, 1)
    val sailboat = Vessel(.028f, .06f, .95f, 55f, .31f, -1)
    private val vessels = arrayOf(liner, dhow, sailboat)
    private var wind = 0f
    private var targetWind = 0f
    private var windTime = 0f

    inner class Vessel(
        private val cruise: Float,
        private val radius: Float,
        private val windage: Float,
        private val lane: Float,
        initialProgress: Float,
        initialDirection: Int,
    ) {
        var progress = initialProgress + random.nextFloat() * .08f - .04f
            private set
        var direction = initialDirection
            private set
        private var destination = (random.nextFloat() - .5f) * .24f
        private var pace = cruise * (.8f + .4f * random.nextFloat())
        private var speed = pace
        private var delay = 0f
        private var bend = (random.nextFloat() - .5f) * 6f
        private var giveWay = 0f
        private var targetOffset = 0f
        private var targetSpeed = pace

        val depth get() = 1f - progress * progress * (if (this === liner) progress else 1f)
        val waterline get() = (lane + bend + giveWay) * depth

        // Travel broadside from behind either bank and turn toward a new point on the horizon.
        private fun course(t: Float): Float {
            val remaining = 1f - min(1f, t)
            val distance = remaining * remaining * (if (this === liner) remaining else 1f)
            return destination - (destination + direction * (.5f + radius)) * distance
        }

        fun x(span: Float): Float = course(progress) * span -
            direction * (if (this === liner) 76f else 24f) * (1f - progress) * (1f - progress)

        // Look ahead three seconds. The larger vessel holds its course. Smaller craft
        // yield smoothly toward their own bank when their projected paths converge.
        fun steer() {
            var risk = 0f
            for (other in vessels) {
                if (other.radius <= radius || other.delay > 0f) continue
                val gap = abs(course(progress + 3f * speed) - other.course(other.progress + 3f * other.speed))
                val clearance = radius * depth + other.radius * other.depth + .05f
                val proximity = (1f - gap / clearance).coerceAtLeast(0f)
                risk = maxOf(risk, proximity * (1f - abs(waterline - other.waterline) / 40f).coerceAtLeast(0f))
            }
            targetOffset = risk * if (lane < 31f) -7f else 10f
            targetSpeed = pace * (1f + direction * windage * wind * .42f) * (1f - .65f * risk)
        }

        fun move(seconds: Float) {
            if (delay > 0f) {
                delay -= seconds
                return
            }
            speed += (targetSpeed - speed) * seconds * .65f
            giveWay += (targetOffset - giveWay) * seconds * .85f
            progress += speed * seconds
            if (progress < 1f) return
            // Restart only when the silhouette has disappeared at the horizon.
            progress = 0f
            delay = 1f + random.nextFloat() * 5f
            direction = if (random.nextBoolean()) 1 else -1
            destination = (random.nextFloat() - .5f) * .24f
            bend = (random.nextFloat() - .5f) * 6f
            giveWay = 0f
            pace = cruise * (.75f + random.nextFloat() * .55f)
            speed = pace
        }
    }

    fun advance(seconds: Float) {
        if (seconds <= 0f) return
        val dt = min(.1f, seconds)
        windTime -= dt
        if (windTime <= 0f) {
            windTime = 4f + random.nextFloat() * 8f
            targetWind = random.nextFloat() * 2f - 1f
        }
        wind += (targetWind - wind) * dt * .45f
        // All decisions see the same snapshot before any vessel moves.
        for (boat in vessels) boat.steer()
        for (boat in vessels) boat.move(dt)
    }
}
