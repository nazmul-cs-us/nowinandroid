package com.starception.submission.feature.prayertimes

import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Share the sky's 48-second loop. Whole numbers of oscillations keep each seam continuous.
internal fun Modifier.valleyMotion(
    page: Int,
    phase: State<Float>,
    sky: ValleySky,
    coverHeightPx: Int,
    orbit: State<Float>,
    pitch: State<Float>,
) = drawWithCache {
    val height = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
    val unit = min(size.width / 400f, height / 500f)
    val random = Random(37)
    val glints = List(68) { Offset(random.nextFloat(), random.nextFloat()) }
    val light = if (sky.night) Color(0xFFB8DBFF) else Color(0xFFFFE5AC)
    val lantern = Brush.radialGradient(
        listOf(Color(0xFFFFD88D), Color.Transparent), center = Offset.Zero, radius = 13f,
    )
    val leaves = if (page == 1 || page == 4) FallingLeaves(sky) else null
    val breeze = if (page == 4) OasisBreeze(sky) else null
    val boats = if (page == 2) LakeBoats(sky.night) else null
    onDrawBehind {
        if (unit <= 0f) return@onDrawBehind
        val t = phase.value
        val angle = t * 2f * PI.toFloat()
        val span = size.width / unit
        translate(size.width / 2f, height * valleyBaseline) {
            scale(unit, unit, Offset.Zero) {
                when (page) {
                    1 -> if (leaves != null) with(leaves) {
                        drawCypressFall(-1, leftCypresses, t)
                        drawCypressFall(1, rightCypresses, t)
                    }
                    2 -> {
                        glints.forEachIndexed { i, seed ->
                            val wave = angle * (6 + i % 4) + seed.x * 40f + seed.y * 7f
                            val x = (seed.x - .5f) * span * .81f + 3f * sin(wave)
                            val y = -73f + seed.y * 68f + .9f * cos(wave)
                            val strength = .5f + .3f * sin(wave)
                            drawLine(light.copy(alpha = .22f * strength), Offset(x, y),
                                Offset(x + 3f + 13f * strength, y), .7f + .6f * seed.y, StrokeCap.Round)
                        }
                        // Broken reflections widen toward the near side of the lake.
                        repeat(26) { i ->
                            val depth = i / 26f
                            val wave = angle * 6f - i * .86f + .45f * sin(angle * 3f + i)
                            val half = (4f + depth * 19f) * (.74f + .26f * cos(wave))
                            val x = sin(wave) * (2f + depth * 8f)
                            val y = -82f + depth * 66f + .55f * cos(wave)
                            drawLine(light.copy(alpha = (.72f - depth * .64f) * (.8f + .2f * sin(wave))),
                                Offset(x - half, y), Offset(x + half, y), 1f + depth, StrokeCap.Round)
                        }
                        if (boats != null) with(boats) {
                            drawDhow(t, angle, span)
                            drawLiner(t, angle, span)
                            drawBoat(t, span, angle)
                        }
                    }
                    3 -> {
                        // Light travels along the surrounding arcade and its marble reflections.
                        val count = (span / 24f).toInt() + 2
                        for (i in -count..count) {
                            val x = i * 12f + arcadeShift(orbit.value)
                            val base = arcadeBase(x, span * .5f) - galleryRise(sin(pitch.value))
                            val glow = (.65f + .25f * sin(angle * 3 - x * .03f)) *
                                (if (sky.night) .58f else .3f)
                            translate(x, base - 9f) {
                                drawCircle(lantern, 13f, Offset.Zero, alpha = glow)
                                translate(top = 17f) {
                                    scale(.55f, 1.7f, Offset.Zero) {
                                        drawCircle(lantern, 13f, Offset.Zero, alpha = glow * .55f)
                                    }
                                }
                            }
                        }
                    }
                    4 -> if (breeze != null && leaves != null) with(breeze) { drawWind(t, span, glints, leaves) }
                }
            }
        }
    }
}

private class LakeBoats(private val night: Boolean) {
    private fun path(data: String) = PathParser().parsePathString(data).toPath()
    private val hull = path("M-17 -5 Q-5 -2 15 -4 L11 0 H-10 Q-14 -1 -17 -5Z")
    private val main = path("M1 -29 Q12 -18 13 -7 L1 -6Z")
    private val jib = path("M-1 -25 L-13 -6 Q-8 -8 -1 -7Z")
    private val wood = if (night) Color(0xFF0A192A) else Color(0xFF203E40)
    private val canvas = if (night) Color(0xFF9BB6C7) else Color(0xFFFFEFCA)

    private val dhowHull = path("M-20 -6 L-11 -4 Q7 -3 21 -7 L15 -1 Q3 1 -16 -1Z")
    private val lateen = path("M-8 -29 Q3 -19 5 -7 Q-4 -9 -15 -7 Q-10 -14 -8 -29Z")
    private val foresail = path("M4 -23 Q11 -18 17 -9 L7 -7 Q8 -14 4 -23Z")
    private val sail = if (night) Color(0xFF98AFC6) else Color(0xFFFFF2D4)
    private val trim = if (night) Color(0xFFCE9A58) else Color(0xFFAD6F38)

    private val linerHull = path("M-54 -11 H35 L56 -15 Q49 -8 45 -2 L41 0 H-43 Q-51 -2 -54 -11Z")
    private val decks = path("M-48 -10 V-15 H-40 V-20 H-31 V-25 H26 L30 -21 H34 L38 -11Z")
    private val funnel = path("M-12 -25 L-16 -36 H-4 L0 -25Z")

    private val smoke = if (night) Color(0xFFCADBE6) else Color(0xFF536371)
    private val exhaust = smoke.let { tint ->
        Brush.radialGradient(listOf(tint, tint.copy(alpha = 0f)), Offset.Zero, 1f)
    }

    private fun DrawScope.drawExhaust(phase: Float, angle: Float) {
        // A four-second trail. New wisps start inside the funnel and
        // spread downwind as the liner moves away from them.
        repeat(20) { i ->
            val age = (phase * 12f + i / 20f) % 1f
            val curl = sin(angle * 9f - age * 10f)
            val x = -10f - age * (19f + 38f * age)
            val y = -35f - age * (52f - 27f * age) + 3f * age * curl
            val radius = 3.5f + 10f * age
            translate(x, y) {
                scale(radius * (1f + age), radius, Offset.Zero) {
                    drawCircle(exhaust, 1f, Offset.Zero, alpha = .24f * (1f - age) * (1f - age))
                }
            }
        }
        // The two rings rise through the plume at different ages. Soft edges
        // disperse as each ring widens, leaving the centre open.
        repeat(2) { i ->
            val age = (phase * 5f + .21f + i * .5f) % 1f
            val radius = 2.6f + 10f * age
            val visibility = (age * 8f).coerceAtMost(1f) * (1f - age) * (1f - age)
            val x = -10f - 52f * age * age - 8f * age
            val y = -36f - 43f * age + 2f * age * sin(angle * 4f)
            translate(x, y) {
                rotate(-11f + 10f * sin(angle * 3f + i * PI.toFloat()), Offset.Zero) {
                    scale(1f, .58f + .28f * age, Offset.Zero) {
                        for (band in 1..3) {
                            drawCircle(smoke, radius, Offset.Zero, alpha = .52f * visibility / band,
                                style = Stroke(band * (1.25f + 2.4f * age)))
                        }
                    }
                }
            }
        }
    }

    private val cabinLight = if (night) Color(0xFFFFDA81) else Color(0xFFFFBD58)

    // Different rooms fade independently. Whole cycles keep the clock seam invisible.
    private fun cabinLevel(i: Int, angle: Float): Float {
        val wave = sin(angle * (2 + i % 4) + i * 2.43f)
        val bias = if (night) .36f else -.46f
        return (.5f + (wave + bias) * 1.8f).coerceIn(0f, 1f)
    }

    private fun DrawScope.drawRadar(angle: Float) {
        val hub = Offset(18f, -34f)
        val bearing = angle * 8f
        val arm = Offset(8f * cos(bearing), 1.55f * sin(bearing))
        drawLine(wood, Offset(18f, -25f), Offset(18f, -38f), 1.15f)
        drawLine(wood, hub - arm, hub + arm, 2f, StrokeCap.Round)
        drawCircle(cabinLight, 1.15f, hub + arm)
        drawCircle(trim, 1.5f, hub)
        drawCircle(Color(0xFFFF7352), 1f, Offset(18f, -38f))
    }

    fun DrawScope.drawLiner(phase: Float, angle: Float, span: Float) {
        // Enter broadside behind the bank and turn into the distance.
        val progress = (phase + .51f) % 1f
        val remaining = 1f - progress
        val x = -(span * .5f + 88f) * remaining * remaining * remaining
        val depth = 1f - progress * progress * progress
        if (depth < .005f) return
        val roll = sin(angle * 5f)
        translate(x, -83f + (31f + .4f * roll) * depth) {
            scale(depth * (1.12f - .35f * progress * progress), depth * 1.12f, Offset.Zero) {
                drawLinerDetails(phase, angle, roll)
            }
        }
    }

    private fun DrawScope.drawLinerDetails(phase: Float, angle: Float, roll: Float) {
        repeat(10) { i ->
            val y = 1f + i * 1.55f
            val drift = 3f * sin(angle * 7f + i * 1.4f)
            val half = 46f - 3.6f * i
            drawLine(if (i < 3) wood else sail, Offset(drift - half, y), Offset(drift + half, y),
                1.15f, StrokeCap.Round, alpha = .4f - .034f * i)
        }
        repeat(3) { i ->
            drawLine(canvas, Offset(-42f, .5f), Offset(-86f + i * 12f, 2f + i * 2f + roll),
                1f, StrokeCap.Round, alpha = .55f - i * .13f)
        }
        rotate(.42f * roll, Offset.Zero) {
            drawExhaust(phase, angle)
            drawPath(funnel, trim)
            drawLine(wood, Offset(-16f, -35f), Offset(-4f, -35f), 3f)
            drawRadar(angle)
            drawPath(decks, sail)
            drawLine(wood, Offset(-30f, -22f), Offset(29f, -22f), 2f)
            repeat(15) { i ->
                val left = -38f + i * 5f
                val start = Offset(left, -17f)
                val end = Offset(left + 3f, -17f)
                drawLine(wood, start, end, 2.8f)
                drawLine(cabinLight, start, end, 2.1f, alpha = cabinLevel(i, angle))
            }
            drawPath(linerHull, wood)
            drawLine(trim, Offset(-49f, -4f), Offset(46f, -4f), 1.4f)
            repeat(14) { i ->
                val port = Offset(-41f + i * 6f, -8f)
                drawCircle(canvas, .85f, port, alpha = .35f)
                drawCircle(cabinLight, 1f, port, alpha = cabinLevel(i + 15, angle))
            }
        }
        if (night) repeat(15) { i ->
            val light = cabinLevel(i, angle)
            val x = -36.5f + i * 5f
            repeat(4) { j ->
                val y = 2f + j * 2.8f
                val drift = sin(angle * 7f + i - j) * (1f + .5f * j)
                drawLine(cabinLight, Offset(x + drift - 1f, y), Offset(x + drift + 1f, y),
                    1.1f, StrokeCap.Round, alpha = light * (.58f - .14f * j))
            }
        }
    }

    fun DrawScope.drawDhow(phase: Float, angle: Float, span: Float) {
        // Start beyond the left edge, behind the near bank. Turn gradually
        // toward the vanishing point and fade only at the end of the voyage.
        val progress = (((phase + .16f) % 1f) / .96f).coerceAtMost(1f)
        val remaining = 1f - progress
        val x = -(span * .5f + 32f) * remaining * remaining
        val depth = 1f - progress * progress
        val fade = (remaining / .27f).coerceAtMost(1f)
        if (fade <= 0f) return
        val opacity = fade * fade * (3f - 2f * fade)
        val roll = sin(angle * 6f + .7f)
        translate(x, -83f + (13f + .4f * roll) * depth) {
            scale(1.12f * depth, 1.12f * depth, Offset.Zero) {
                drawDhowDetails(angle, roll, opacity)
            }
        }
    }

    private fun DrawScope.drawDhowDetails(angle: Float, roll: Float, opacity: Float) {
        for (i in 0..2) {
            val y = .6f + i
            drawLine(sail, Offset(-12f, y), Offset(-35f + i * 6f, y + 2f),
                .65f, alpha = (.45f - .1f * i) * opacity)
        }
        repeat(7) { i ->
            val ripple = 1.6f * sin(angle * 8f - i * 1.7f)
            val width = 16f - 1.8f * i
            val y = 1f + i * 1.4f
            val color = if (i < 2) wood else sail
            drawLine(color, Offset(ripple - width, y), Offset(ripple + width, y),
                .95f, StrokeCap.Round, alpha = (.38f - i * .045f) * opacity)
        }
        rotate(.85f * roll, Offset.Zero) {
            drawLine(wood, Offset(-5f, -3f), Offset(-5f, -26f), .9f, alpha = opacity)
            drawLine(wood, Offset(7f, -4f), Offset(7f, -20f), .75f, alpha = opacity)
            drawPath(lateen, sail, alpha = opacity)
            drawPath(foresail, sail, alpha = .83f * opacity)
            drawLine(wood, Offset(-9f, -30f), Offset(4f, -17f), .7f, alpha = opacity)
            drawLine(wood, Offset(3f, -24f), Offset(14f, -14f), .65f, alpha = opacity)
            drawPath(dhowHull, wood, alpha = opacity)
            drawLine(trim, Offset(-17f, -4f), Offset(14f, -4f), .8f, alpha = opacity)
            if (night) drawCircle(Color(0xFFFFD585), 1.1f, Offset(-16f, -6f), alpha = opacity)
        }
    }

    fun DrawScope.drawBoat(phase: Float, span: Float, angle: Float) {
        val progress = (phase + .31f) % 1f
        val remaining = 1f - progress
        val depth = 1f - progress * progress
        if (depth < .005f) return
        val bob = .7f * sin(angle * 10f) + .3f * sin(angle * 7f + .9f)
        val x = (span * .5f + 32f) * remaining * remaining
        translate(x, -83f + (55f + bob * .72f) * depth) {
            scale(depth, depth, Offset.Zero) {
                for (i in 0..2) {
                    val start = 9f + i * 4f + bob
                    drawLine(canvas, Offset(start, i * 1.3f), Offset(29f + i * 6f, i * 2f),
                        .7f, StrokeCap.Round, alpha = .48f - i * .12f)
                }
                for (i in 0..7) {
                    val drift = sin(angle * 9f + i * 1.8f) * 2f
                    val half = 10f - i * 1.1f
                    val y = 1.4f + i * 1.6f
                    val color = if (i < 2) wood else canvas
                    drawLine(color.copy(alpha = .46f - i * .05f), Offset(drift - half, y),
                        Offset(drift + half, y), 1.1f, StrokeCap.Round)
                }
                rotate(1.15f * sin(angle * 10f - .75f) + .35f * sin(angle * 7f), Offset.Zero) {
                    drawPath(hull, wood)
                    drawLine(wood, Offset(0f, -3f), Offset(0f, -30f), .85f)
                    drawPath(main, canvas)
                    drawPath(jib, canvas.copy(alpha = .83f))
                }
            }
        }
    }
}

private class OasisBreeze(sky: ValleySky) {
    private val dust = if (sky.night) Color(0xFFBFADAB) else Color(0xFFFFE2AA)
    private val plume = Brush.radialGradient(listOf(dust, dust.copy(alpha = 0f)), Offset.Zero, 1f)
    private val tips = listOf(Offset(15f, -66f), Offset(29f, -52f), Offset(-32f, -49f))

    fun DrawScope.drawWind(phase: Float, span: Float, grains: List<Offset>, leaves: FallingLeaves) {
        // Narrow glints travel along the shallow pool between the palms.
        repeat(4) { i ->
            val wave = phase * 2f * PI.toFloat() * (5 + i) + i * 2.3f
            val x = span * oasisX - 19f + 16f * i + 3f * sin(wave)
            val y = -5.4f + (i % 2) * 1.7f + .35f * cos(wave)
            val half = 3.8f + 2.1f * cos(wave)
            drawLine(Color.White, Offset(x - half, y), Offset(x + half, y), .7f,
                StrokeCap.Round, alpha = .33f + .19f * sin(wave))
        }
        // Three short gusts per loop, confined to the windward slopes.
        val gust = (phase * 3f + .15f) % 1f
        val force = sin(PI.toFloat() * (gust / .58f).coerceAtMost(1f)).coerceAtLeast(0f)
        if (force > 0f) repeat(6) { i ->
            val x = span * (gust * 2f - .68f + .05f * i)
            val y = -56f - i * 5f + 6f * sin(gust * 13f + i)
            translate(x, y) {
                rotate(-6f, Offset.Zero) {
                    scale(span * .28f, 9f + i, Offset.Zero) {
                        drawCircle(plume, 1f, Offset.Zero, alpha = .16f * force)
                    }
                }
            }
        }
        grains.forEachIndexed { i, seed ->
            val travel = (seed.x + phase * (2 + i % 3) + (gust / .58f).coerceAtMost(1f)) % 1f
            val ridge = if (i % 2 == 0) -38f else 94f
            val x = (ridge + travel * 63f) * span / 400f
            val fade = sin(PI.toFloat() * travel)
            val y = (if (i % 2 == 0) -107f else -82f) -
                fade * (3f + seed.y * (9f + 10f * force)) + 7f * travel
            drawLine(dust, Offset(x, y), Offset(x + 1f + seed.y * (4f + force * 4f), y - .3f),
                .65f, StrokeCap.Round, alpha = fade * fade * (.22f + .18f * force))
        }
        // One leaflet at a time, released from alternating palm crowns.
        val cycle = (phase * 6f + .34f) % 6f
        val tip = tips[cycle.toInt() % tips.size]
        val fall = (cycle % 1f) / .79f
        if (fall >= 1f) return
        val flutter = fall * PI.toFloat() * 3.5f
        val drift = 23f * fall + 5f * sin(flutter) + force * 9f * fall
        with(leaves) {
            drawLeaf(span * oasisX + tip.x + drift, tip.y + (-13f - tip.y) * fall, fall, flutter)
        }
    }
}

private class FallingLeaves(sky: ValleySky) {
    private val leaf = PathParser().parsePathString("M-4 0 Q0 -2.4 4 0 Q0 1.8 -4 0Z").toPath()
    private val tint = sky.season.leafColor

    // Offset the two banks by four seconds. The trees remain cached as separate layers.
    fun DrawScope.drawCypressFall(side: Int, heights: List<Float>, phase: Float) {
        val cycle = (phase * 6f + if (side < 0) .31f else .81f) % 6f
        val turn = cycle.toInt()
        val index = (turn * 3 + if (side < 0) 1 else 2) % heights.size
        val root = cypressRoot(side, index)
        val fall = (cycle % 1f) / (.69f + .05f * (turn % 3))
        if (fall >= 1f) return
        val flutter = fall * PI.toFloat() * (3.2f + .25f * (turn % 3))
        val drift = 3f + 22f * fall + 4.5f * sin(flutter)
        val y = root.y - heights[index] * .8f * (1f - fall)
        drawLeaf(root.x + side * drift, y, fall, flutter, .82f)
    }

    fun DrawScope.drawLeaf(x: Float, y: Float, fall: Float, flutter: Float, size: Float = 1f) {
        val opacity = min(fall * 9f, (1f - fall) * 5f).coerceIn(0f, 1f)
        translate(x, y) {
            rotate(50f * cos(flutter) + 150f * fall, Offset.Zero) {
                scale(size, size * (.7f + .3f * cos(flutter * 2)), Offset.Zero) {
                    drawPath(leaf, tint, alpha = .87f * opacity)
                }
            }
        }
    }
}
