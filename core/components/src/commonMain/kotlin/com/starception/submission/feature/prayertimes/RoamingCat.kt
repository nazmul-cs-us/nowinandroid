package com.starception.submission.feature.prayertimes

import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Pick a resting place and timing once per trip, independent of redraws.
internal class CatTrip {
    val restPosition = (if (kotlin.random.Random.nextBoolean()) .34f else .69f) +
        kotlin.random.Random.nextFloat() * .09f
    val turnInset = kotlin.random.Random.nextFloat() * 32f
    val restSeconds = 4f + kotlin.random.Random.nextFloat() * 4f
    val drinkSeconds = 4f + kotlin.random.Random.nextFloat() * 2f
}

internal fun Modifier.roamingCat(phase: State<Float>, trip: State<CatTrip>, coverHeightPx: Int, night: Boolean) = drawWithCache {
    val height = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
    val unit = min(size.width / 400f, height / 500f)
    val cat = RoamingCat(night)
    onDrawBehind {
        if (unit <= 0f) return@onDrawBehind
        val span = size.width / unit
        val plan = trip.value
        val route = span - 72f // Leave room for the tail even on a slope.
        val time = phase.value * 48f
        // Return from the water along the open slope. Crossing the oasis
        // to the left would take the cat through the palm crowns.
        val pond = time < 20f
        val right = route * .5f
        val left = if (pond) span * oasisX + 58f else -right + plan.turnInset
        val duration = if (pond) plan.drinkSeconds else plan.restSeconds
        val walking = (if (pond) 20f else 28f) - duration
        val local = if (pond) time else time - 20f
        val stop = if (pond) .5f else .5f + plan.restPosition * .5f
        val pause = local - walking * stop
        // Ramp speed down at each stop and both turnarounds.
        fun progress(t: Float, length: Float): Float {
            val ramp = min(1.05f, length * .4f)
            val x = t.coerceIn(0f, length)
            val remaining = length - x
            return when {
                x < ramp -> x * x / (2f * ramp)
                remaining < ramp -> length - ramp - remaining * remaining / (2f * ramp)
                else -> x - .5f * ramp
            } / (length - ramp)
        }
        val turn = walking * .5f
        val returning = local > turn + if (pond) duration else 0f
        // Turn through a front view at each endpoint, including the loop seam.
        // At the pond, finish lifting the head before starting the turn.
        val pivot = if (pond) turn + duration + .54f else turn
        val end = if (pond) 20f else 28f
        val fromTurn = min(min(local, end - local), kotlin.math.abs(local - pivot))
        val facing = ease(fromTurn / .54f)
        val direction = if (local > pivot) 1f else -1f
        val travel = when {
            !returning -> progress(local, turn)
            pond -> progress(pause - duration - .54f, turn - .54f)
            else -> plan.restPosition * progress(local - turn, turn * plan.restPosition) +
                (1f - plan.restPosition) * progress(pause - duration, walking * (1f - stop))
        }
        val distance = (right - left) * travel
        val x = if (returning) left + distance else right - distance
        val rest = ease(min(pause, duration - pause) / .8f)
        val drink = if (pond) rest else 0f
        val sit = if (pond) 0f else rest
        val play = if (pond) 0f else (pause / duration).coerceIn(0f, 1f)
        val reach = sit * ease((play - .35f) / .10f) * (1f - ease((play - .49f) / .16f))
        fun floor(at: Float): Float {
            val crest = duneCrest(at * 400f / span)
            if (!pond) return crest
            val climb = ease((at - left - 12f) / (right - left - 18f))
            return -4f + (crest + 4f) * climb
        }
        // Average across the paws so small changes in the crest don't jerk the body.
        val slope = (floor(x + 6f) - floor(x - 6f)) / 12f
        translate(size.width * .5f + x * unit, height * valleyBaseline + floor(x) * unit) {
            rotate(atan(slope) * 180f / PI.toFloat(), Offset.Zero) {
                scale(unit * direction, unit, Offset.Zero) {
                    with(cat) { walk(distance, drink, pause, sit, facing, reach, time) }
                }
            }
        }
        if (!pond && pause in -1.4f..(duration + 1.4f)) {
            // Anchor the flight to the resting spot while the cat approaches and leaves.
            val perch = left + (right - left) * plan.restPosition
            val approach = ease(-pause / 1.4f)
            val departure = ease((pause - duration) / 1.4f)
            val flutterX = 21f + 4f * sin(pause * 3f) - 5f * reach + 43f * approach - 73f * departure
            val flutterY = -30f + 4f * cos(pause * 4f) + 9f * reach - 31f * approach - 39f * departure
            translate(size.width * .5f + (perch + flutterX) * unit,
                height * valleyBaseline + (floor(perch) + flutterY) * unit) {
                scale(unit, unit, Offset.Zero) {
                    with(cat) { butterfly(pause, 1f - approach - departure) }
                }
            }
        }
    }
}

private fun ease(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private class RoamingCat(night: Boolean) {
    private val coat = if (night) Color(0xFFC6D2DF) else Color(0xFFFFF3DB)
    private val ginger = if (night) Color(0xFF997860) else Color(0xFFD68B46)
    private val shade = if (night) Color(0xFF8492A8) else Color(0xFFCBB79F)
    private val dark = Color(0xFF332F36)
    private val body = PathParser().parsePathString(
        "M-9 -7 Q-10 -14 -3 -12 Q2 -11 7 -12 L8 -11 L9 -8 Q8 -4 4 -5 Q0 -6 -5 -5 Q-9 -4 -9 -7Z",
    ).toPath()
    private val head = PathParser().parsePathString(
        "M7 -12 L6 -17 L9 -15 L12 -17 L12 -14 L14 -12 Q13 -9 9 -10Z",
    ).toPath()

    private val tailTip = if (night) Color(0xFFE3CEAA) else Color(0xFF884A2D)
    private val wing = PathParser().parsePathString(
        "M0 0 Q1 -5 5 -4 Q6 -1 2 0 Q5 1 3 3 Q1 3 0 0Z",
    ).toPath()
    private val wingColor = if (night) Color(0xFFFFCE77) else Color(0xFF147E89)

    fun DrawScope.butterfly(time: Float, opacity: Float) {
        val spread = .64f + .36f * sin(time * 26f)
        rotate(20f * sin(time * 5f), Offset.Zero) {
            for (side in -1..1 step 2) {
                scale(side * spread, 1f, Offset.Zero) {
                    drawPath(wing, wingColor, alpha = opacity)
                    drawCircle(Color(0xFFFFECAB), .75f, Offset(3.5f, -2.5f), alpha = opacity)
                }
            }
            drawLine(dark, Offset(0f, -2f), Offset(0f, 2f), .8f, StrokeCap.Round, alpha = opacity)
        }
    }

    // Fixed-length links carry the bend from the hips to a lighter, trailing tip.
    // Whole cycles over the 48-second trip keep the motion continuous at the seam.
    private fun DrawScope.swishTail(time: Float, facing: Float, drink: Float, sit: Float, reach: Float) {
        val phase = time * (2f * PI.toFloat() / 48f)
        val sweep = phase * 19f + .45f * sin(phase * 5f)
        val flick = phase * 37f + .7f * sin(phase * 8f)
        var joint = Offset((-7.5f + 2f * sit) * facing, -9f + 4.5f * sit)
        repeat(12) { i ->
            val t = (i + .5f) / 12f
            val wave = sin(sweep - 2.2f * t)
            val tip = t * t * sin(flick - 3f * t)
            val raised = .23f + 1.55f * sin(t * 2.35f) - drink * .94f +
                (.17f + .68f * t) * wave + .54f * tip
            val resting = -.35f + t * (.95f + .78f * wave + .55f * reach) + .46f * tip
            val angle = raised + (resting - raised) * sit
            val next = joint - Offset(cos(angle) * facing, sin(angle)) * 1.24f
            drawLine(if (i >= 9) tailTip else ginger, joint, next, 2.45f - 1.35f * t, StrokeCap.Round)
            joint = next
        }
    }

    fun DrawScope.walk(distance: Float, drink: Float, pause: Float, sit: Float, facing: Float, reach: Float, time: Float) {
        val step = distance / 13f
        val sip = (pause * 1.5f).mod(1f)
        val nod = drink * (.5f - .5f * cos(2f * PI.toFloat() * sip))
        val strideWeight = (1f - drink - sit) * facing
        val bob = .35f * cos(step * 4f * PI.toFloat()) * strideWeight
        val halfShadow = 6f + 5f * facing
        drawOval(Color(0x480B1121), Offset(-halfShadow, -1.4f), Size(halfShadow * 2f, 3f))
        if (drink > 0f) {
            val radius = 1f + 5f * sip
            drawOval(Color.White, Offset(12f - radius, -1.5f - radius * .23f),
                Size(radius * 2f, radius * .46f), alpha = .72f * drink * (1f - sip), style = Stroke(.65f))
        }
        // Hindquarters and paws move inward while the tail swings behind the body.
        val hip = 2.2f + 3.8f * facing
        leg(-hip, step + .5f, shade, bob, drink, sit, strideWeight)
        leg(hip, step + .75f, shade, bob, drink, sit, strideWeight)
        translate(top = bob) {
            swishTail(time, facing, drink, sit, reach)
            rotate(14f * drink - 53f * sit, Offset(0f, -9f)) {
                scale(.52f + .48f * facing, 1f, Offset.Zero) { drawPath(body, coat) }
                drawCircle(ginger, 3.6f, Offset(-5.6f * facing, -9f))
                drawCircle(dark, 2.1f, Offset(.4f * facing, -10f))
                rotate(35f * drink + 8f * nod + (37f + 4f * cos(pause * 4f)) * sit + 12f * reach, Offset(6f, -9f)) {
                    translate(left = -9f * (1f - facing)) {
                        drawPath(head, coat, alpha = facing)
                        drawCircle(coat, 4f, Offset(9f, -12.5f), alpha = 1f - facing)
                        for (side in -1..1 step 2) {
                            drawCircle(ginger, 1.45f, Offset(9f + side * 2.5f, -15.6f), alpha = 1f - facing)
                        }
                        drawCircle(ginger, 2f, Offset(8.5f, -13.6f), alpha = facing)
                        drawCircle(dark, .65f, Offset(10.6f + .7f * facing, -13f))
                        drawCircle(dark, .65f, Offset(7.4f, -13f), alpha = 1f - facing)
                        drawCircle(dark, .48f, Offset(9f + 4.7f * facing, -11.6f - .4f * facing))
                    }
                }
            }
        }
        leg(-hip, step, coat, bob, drink, sit, strideWeight)
        // Lift just the near paw while the far foreleg supports the cat.
        rotate(-116f * reach, Offset(hip, -7f + bob - hip * .85f * sit)) {
            leg(hip, step + .25f, coat, bob, drink, sit, strideWeight)
        }
    }

    // During stance the paw moves back at walking speed, keeping it planted.
    private fun DrawScope.leg(hip: Float, cycle: Float, color: Color, bob: Float, drink: Float, sit: Float, moving: Float) {
        val t = cycle % 1f
        val swing = ((t - .55f) / .45f).coerceAtLeast(0f)
        val stride = if (t < .55f) 13f * (.275f - t) else -3.575f * cos(PI.toFloat() * swing)
        val foot = Offset(hip + stride * moving + (if (hip < 0f) 4f else -1f) * sit,
            -.6f - 1.6f * sin(PI.toFloat() * swing) * moving)
        if (hip < 0f && sit > 0f) drawCircle(color, 4.2f * sit, Offset(-5f, -4.4f))
        val bend = if (hip > 0f) 2.6f * drink else 0f
        val joint = Offset(hip + stride * .55f * moving + if (hip < 0) 1f else -.6f, -3.8f + bob)
        drawLine(color, Offset(hip, -7f + bob + bend - hip * .85f * sit), joint, 2.5f, StrokeCap.Round)
        drawLine(color, joint, foot, 1.5f, StrokeCap.Round)
        drawLine(color, foot, foot + Offset(1f, 0f), 1.45f, StrokeCap.Round)
    }
}
