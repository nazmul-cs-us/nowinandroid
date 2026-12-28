package com.starception.submission.feature.prayertimes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// All landmarks share a 400-unit artboard. The baseline sits just above the captions.
internal fun DrawScope.drawValleyLandmark(page: Int, height: Float, sky: ValleySky, orbit: Float, towerMinute: Int, lift: Float) {
    val unit = min(size.width / 400f, height / 500f)
    if (unit <= 0f) return
    val span = size.width / unit
    translate(size.width / 2f, height * valleyBaseline) {
        scale(unit, unit, Offset.Zero) {
            val palette = ValleyPalette(sky)
            when (page) {
                1 -> mosque(palette, span)
                2 -> lake(palette, span)
                3 -> sanctuary(palette, span, orbit, towerMinute, lift)
                4 -> dunes(palette, span)
            }
        }
    }
}

// Preserve the depth of distant trees and reduce saturation in moonlight.
internal fun ValleySky.foliage(base: Color, strength: Float): Color =
    lerp(base, season.leafColor, strength * (.42f + .58f * daylight))

private class ValleyPalette(val sky: ValleySky) {
    val light = sky.daylight
    fun tone(night: Long, day: Long) = lerp(Color(night), Color(day), light)
    val dark = tone(0xFF0B1730, 0xFF103F45)
    val middle = tone(0xFF293E65, 0xFF28756F)
    val pale = tone(0xFF718FB6, 0xFFAAD3BF)
    val gold = tone(0xFFFFD68C, 0xFFDBA553)
    val stone = tone(0xFF6D80A0, 0xFFE9D8B9)
    val ivory = tone(0xFFACBED8, 0xFFFFF5DF)
    val window = tone(0xFFFFD998, 0xFF284A4B)
}

private fun DrawScope.block(x: Float, y: Float, w: Float, h: Float, color: Color) =
    drawRect(color, Offset(x, y), Size(w, h))

private fun DrawScope.arch(x: Float, bottom: Float, width: Float, height: Float, color: Color) {
    translate(x, bottom) { drawPath(archPath(width, height), color) }
}

private fun archPath(width: Float, height: Float): Path {
    val r = width / 2
    val top = -height
    return Path().apply {
        moveTo(-r, 0f)
        lineTo(-r, top + r * 1.3f)
        quadraticTo(-r, top + r * .55f, 0f, top)
        quadraticTo(r, top + r * .55f, r, top + r * 1.3f)
        lineTo(r, 0f)
        close()
    }
}

private fun DrawScope.rollingHill(width: Float, top: Float, color: Color) {
    val edge = width * .53f
    drawPath(Path().apply {
        moveTo(-edge, top + 19f)
        cubicTo(-edge * .45f, top - 10f, -edge * .24f, top, 0f, top)
        cubicTo(edge * .42f, top, edge * .73f, top + 33f, edge, top + 12f)
        lineTo(edge, 300f)
        lineTo(-edge, 300f)
        close()
    }, color)
}

private fun DrawScope.cypress(p: ValleyPalette, height: Float, seed: Int) {
    val rng = Random(seed)
    val trunk = p.tone(0xFF131B22, 0xFF42392D)
    val needles = p.sky.foliage(p.dark, .43f)
    val light = p.sky.foliage(p.middle, .84f)
    val lean = rng.nextFloat() * 4f - 2f
    drawLine(trunk, Offset(0f, 4f), Offset(lean, -height), height * .043f)
    for (i in 0..22) {
        val t = i / 23f
        val y = -height * (.13f + t * .87f)
        val x = lean * t
        val radius = height * (.045f + .15f * kotlin.math.sin(2.5f * t + .65f)) * (1f - t * .72f)
        for (side in listOf(-1f, 1f)) {
            val tip = x + side * radius * (.65f + rng.nextFloat() * .45f)
            val up = height * (.035f + rng.nextFloat() * .07f)
            val branch = Path().apply {
                moveTo(x - side * .7f, y + 2f)
                quadraticTo(tip, y + 1f, tip, y - up)
                lineTo(x + (tip - x) * .48f, y - up * .55f)
                lineTo(x + (tip - x) * .4f, y - up * 1.25f)
                lineTo(x - side * .7f, y - up)
                close()
            }
            drawPath(branch, lerp(p.dark, if (side < 0) light else needles, .24f + rng.nextFloat() * .68f))
        }
    }
}

internal val leftCypresses = listOf(39f, 62f, 49f, 30f, 43f)
internal val rightCypresses = listOf(47f, 32f, 61f, 48f, 26f)
internal fun cypressRoot(side: Int, index: Int) = Offset(side * (88f + index * 15f), -1f + index * 1.3f)

// Each group is painted once. Rotate its layer about the roots as the wind changes.
internal fun DrawScope.drawValleyCypresses(side: Int, heightPx: Float, sky: ValleySky) {
    val unit = min(size.width / 400f, heightPx / 500f)
    if (unit <= 0f) return
    val p = ValleyPalette(sky)
    translate(size.width / 2f, heightPx * valleyBaseline) {
        scale(unit, unit, Offset.Zero) {
            val trees = if (side < 0) leftCypresses else rightCypresses
            trees.forEachIndexed { index, height ->
                val root = cypressRoot(side, index)
                translate(root.x, root.y) {
                    cypress(p, height, 42 + side * index)
                }
            }
        }
    }
}

// The camera moves each frame. Reuse the fixed courtyard geometry.
private val upperArch = archPath(10f, 12f)
private val upperWindow = archPath(7.5f, 10f)
private val galleryDome = shape("M-5.6 -16 Q-5.5 -19 0 -21.5 Q5.5 -19 5.6 -16Z")
private val lowerArch = archPath(9f, 16f)
private val lowerWindow = archPath(6f, 12f)
private val minaretCrescent = shape(
    "M-2.6 -135 C-7 -132 -4.5 -126 0 -126 C4.5 -126 7 -132 2.6 -135 " +
        "C5.8 -131 2.8 -128 0 -128 C-2.8 -128 -5.8 -131 -2.6 -135Z",
)
private val minaretShaft = shape("M-4.3 -42 L-3 -103 H3 L4.3 -42Z")
private val minaretBalcony = shape("M-7 0 H7 L4 5 H-4Z")
private val minaretNeck = shape("M-3 -97 V-111 Q0 -118 3 -111 V-97Z")
private val minaretCap = shape("M-4 -112 Q-5 -117 0 -122 Q5 -117 4 -112Z")
private val clockRoof = shape("M-18 -149 V-158 L-14 -159 L-12 -162 L0 -166 L12 -162 L14 -159 L18 -158 V-149Z")
private val clockCrown = shape("M-10 -159 L-12 -171 L-9 -177 L-5 -181 H5 L9 -177 L12 -171 L10 -159Z")
private val domeRibs = shape("M-5 -181 L-1 -176 L-6 -170 L-5 -161 M-6 -170 L-10 -175 M-5 -181 L-6 -175 L-12 -168")
private val clockSpire = shape("M-5 -181 L-5 -185 Q-3 -187 -3 -203 L-4.5 -206 H4.5 L3 -203 Q3 -187 5 -185 V-181Z")
private val spireSlot = shape("M-1.1 -185 L-.6 -202 L0 -204 L.6 -202 L1.1 -185Z")
private val clockCrescent = shape("M-5 -226 C-14 -221 -9 -210 0 -210 C9 -210 14 -221 5 -226 C10 -220 5 -215 0 -215 C-5 -215 -10 -220 -5 -226Z")
private val crescentRim = shape("M-5 -226 C-13 -220 -7 -211 0 -211 C4 -211 8 -214 9 -218")
private val gold = Brush.horizontalGradient(
    listOf(Color(0xFF71411D), Color(0xFFC48A41), Color(0xFFFFE7A3), Color(0xFFA66A28), Color(0xFFF2C46A), Color(0xFF653715)),
    -6f, 6f,
)
private val clockMetal = Brush.linearGradient(
    listOf(Color(0xFF805528), Color(0xFFF6DA92), Color(0xFF805025), Color(0xFFDEB56B), Color(0xFF664020)),
    Offset(-18f, -148f), Offset(18f, -113f),
)
private val blueGlass = Brush.horizontalGradient(
    listOf(Color(0xFF0A192A), Color(0xFF436680), Color(0xFF102538), Color(0xFF071423)), -12f, 12f,
)
private val towerStone = Brush.verticalGradient(listOf(Color(0xFFFFF7DF), Color(0xFFC6B8A3)), -164f, -149f)
private val clockCenter = Offset(0f, -131.5f)
private val nightDial = Brush.radialGradient(
    listOf(Color(0xFF179270), Color(0xFF006048), Color(0xFF00352E)), clockCenter, 15f,
)
private val dayDial = Brush.radialGradient(
    listOf(Color.White, Color(0xFFF3EFE3), Color(0xFFC4BAA5)), clockCenter, 15f,
)
private val minuteBlade = shape("M0 -11.8 L.72 -8 L.48 1.9 L0 2.7 L-.48 1.9 L-.72 -8Z")
private val hourBlade = shape("M0 -8.1 L1.22 -5.4 L.68 1.4 L0 2 L-.68 1.4 L-1.22 -5.4Z")
private val towerArch = shape("M-1.9 0 V-5 Q-1.9 -7 0 -7.8 Q1.9 -7 1.9 -5 V0Z")
private val minuteTrack = Path().apply {
    for (i in 0 until 60) {
        val angle = i * PI.toFloat() / 30f
        val axis = Offset(sin(angle), -cos(angle))
        val start = clockCenter + axis * (if (i % 5 == 0) 14.65f else 15.1f)
        val end = clockCenter + axis * 15.65f
        moveTo(start.x, start.y)
        lineTo(end.x, end.y)
    }
}

private fun DrawScope.towerCrown(trim: Color, umber: Color) {
    drawPath(clockCrown, blueGlass)
    for (side in -1..1 step 2) scale(side.toFloat(), 1f, Offset.Zero) {
        drawPath(domeRibs, trim.copy(alpha = .76f), style = Stroke(.38f))
        drawLine(Color.White.copy(alpha = .16f), Offset(-8f, -174f), Offset(-5f, -167f), 1.4f)
    }
    drawPath(clockSpire, gold)
    for (i in -1..1) translate(left = i * 2.35f) { drawPath(spireSlot, umber) }
    block(-5f, -184f, 10f, 1.8f, umber)
    block(-5f, -184f, 10f, .45f, trim)
    block(-4.5f, -206f, 9f, .5f, trim)
    drawRect(gold, Offset(-1.6f, -211f), Size(3.2f, 5f))
    drawCircle(gold, 2.1f, Offset(0f, -208f))
    drawPath(clockCrescent, gold)
    drawPath(crescentRim, trim, style = Stroke(.38f))
}

private val towerReflection = shape("M-22 -82 L-4 -100 H8 L-22 -70Z M-22 -64 L14 -100 H21 L-22 -57Z M-4 -39 L22 -65 V-55 L6 -39Z")
private val wingRoof = shape("M23 -111 L44 -117 L52 -113 V-109 L44 -113 L23 -107Z")
private val wingFront = shape("M23 -111 L44 -117 L52 -113 V-30 H23Z")
private val wingShadow = shape("M44 -116 L52 -112 V-30 H44Z")
// Batch the repeated bays once, including the fixed night occupancy pattern.
private val towerFloors = Path().apply {
    for (row in 1..23) {
        val y = -95f + row * 6f
        addRect(Rect(-23.3f, y, 23.3f, y + .52f))
    }
}
private val litTowerWindows = Path().apply {
    for (bay in -4..4) for (row in 1..23) {
        if ((bay * 19 + row * 7 + bay * row).mod(11) >= 3) continue
        val x = bay * 5.3f - 1.4f
        val y = -97.5f + row * 6f
        addRect(Rect(x, y, x + 2.2f, y + 1.7f))
    }
}
private val hotelFloors = Path().apply {
    for (row in 0..15) {
        val y = -104f + row * 4.4f
        moveTo(23f, y)
        lineTo(44f, y - 4f)
        lineTo(52f, y - 2f)
        moveTo(52f, y + 5f)
        lineTo(78f, y + 5f)
        lineTo(85f, y + 7f)
    }
}

private fun DrawScope.sanctuaryMinaret(p: ValleyPalette) {
    val shade = lerp(p.stone, p.middle, .44f)
    val metal = p.tone(0xFFFFDD99, 0xFFB57B31)
    val shaft = Brush.horizontalGradient(listOf(p.ivory, p.stone, shade), -4f, 4f)
    drawPath(minaretShaft, shaft)
    drawPath(minaretNeck, shaft)
    // Keep the openings above the arcade even at the near end of its curve.
    arch(0f, -84f, 2.5f, 9f, p.window)
    arch(0f, -101f, 2.5f, 9f, p.window)
    for (y in listOf(-81f, -98f)) translate(top = y) {
        drawPath(minaretBalcony, shaft)
        block(-7f, -2f, 14f, 2f, p.ivory)
        block(-7f, 0f, 14f, .8f, metal)
    }
    drawPath(minaretCap, shaft)
    block(-4f, -112f, 8f, 1.6f, metal)
    block(-.42f, -127f, .84f, 6f, metal)
    drawCircle(metal, 1.2f, Offset(0f, -124f))
    drawPath(minaretCrescent, metal)
}

private fun DrawScope.mosque(p: ValleyPalette, width: Float) {
    scale(-1f, 1f, Offset.Zero) { rollingHill(width, -17f, p.middle) }
    val stone = Brush.horizontalGradient(listOf(p.ivory, p.stone), -38f, 42f)
    val roof = Brush.horizontalGradient(listOf(p.middle, p.dark), -26f, 40f)
    for (side in listOf(-1f, 1f)) translate(left = side * 65f) {
        drawPath(shape("M-4.5 0 L-3 -104 H3 L4.5 0Z"), p.stone)
        drawPath(shape("M-7 -89 H7 L3 -84 H-3Z"), p.ivory)
        drawPath(shape("M-4 -104 Q-2 -109 0 -124 Q2 -109 4 -104Z"), p.middle)
        arch(0f, -92f, 2.6f, 9f, p.window)
    }
    // One uninterrupted dome above a low prayer hall.
    block(-65f, -33f, 130f, 36f, p.stone)
    drawRect(stone, Offset(-42f, -54f), Size(84f, 57f))
    drawPath(shape("M-40 -54 C-40 -79 -31 -87 0 -101 C31 -87 40 -79 40 -54Z"), roof)
    block(-.7f, -110f, 1.4f, 10f, p.gold)
    drawPath(shape("M2 -118 C-6 -119 -6 -107 1 -108 Q5 -108 6 -113 C1 -107 -5 -115 2 -118Z"), p.gold)
    arch(0f, 1f, 26f, 42f, p.window)
    for (side in listOf(-1f, 1f)) arch(side * 29f, -15f, 5f, 15f, p.window)
    rollingHill(width, -5f, p.dark)
    scale(-1f, 1f, Offset.Zero) { rollingHill(width, 17f, p.tone(0xFF0A1825, 0xFF122F31)) }
}

private fun shape(data: String): Path = PathParser().parsePathString(data).toPath()

private fun DrawScope.forest(random: Random, length: Float, base: Float, rise: Float, color: Color) {
    // Draw the tree line as one silhouette, tapering into the distant headland.
    val trees = Path()
    var x = 0f
    while (x < length) {
        val depth = 1f - x / length
        val root = base - rise * depth * depth
        val h = (5f + 26f * depth) * (.45f + random.nextFloat() * .9f)
        val w = h * (.13f + random.nextFloat() * .08f)
        for (side in listOf(-1f, 1f)) {
            trees.moveTo(-x, root - h)
            for (tier in 1..5) {
                val r = w * tier / 5f * side
                val y = root - h + h * tier * .19f
                trees.lineTo(-x + r, y)
                trees.lineTo(-x + r * .44f, y - .09f * h)
            }
            trees.lineTo(-x, root)
            trees.close()
        }
        x += 1.3f + w * .85f
    }
    drawPath(trees, color)
}

private fun DrawScope.lake(p: ValleyPalette, width: Float) {
    val edge = width / 2
    val random = Random(74)
    val haze = p.tone(0xFF8196B4, 0xFFFBE3BB)
    val water = p.tone(0xFF354F78, 0xFF508C9D)
    val shore = p.sky.foliage(lerp(p.middle, water, .44f), .50f)
    // Distant slopes and a narrow band of mist frame the open water.
    for (side in listOf(-1f, 1f)) scale(side, 1f, Offset.Zero) {
        translate(left = edge) {
            scale(if (side < 0) 1.24f else 1f, 1f, Offset.Zero) {
                drawPath(shape("M0 -124 Q-39 -99 -82 -101 T-201 -80 H0Z"), lerp(haze, water, .42f))
                drawPath(shape("M0 -111 Q-56 -88 -154 -83 L0 -80Z"), lerp(haze, water, .68f))
            }
        }
    }
    drawRect(Brush.verticalGradient(listOf(haze, water, p.dark), -83f, 24f),
        Offset(-edge, -83f), Size(width, 380f))
    for (side in listOf(-1f, 1f)) scale(side, 1f, Offset.Zero) {
        translate(left = edge) {
            scale(if (side < 0) 1.13f else .83f, 1f, Offset.Zero) {
                forest(random, 118f, -80f, 15f, shore)
                drawPath(shape("M0 -98 C-42 -96 -68 -81 -125 -79 Q-74 -77 0 -76Z"), shore)
                drawPath(shape("M0 -76 Q-74 -77 -125 -79 Q-35 -73 0 -54Z"), shore.copy(alpha = .44f))
            }
        }
    }
}

// The near trees occlude the ship as it enters the lake from the side.
internal fun DrawScope.drawLakeBank(height: Float, sky: ValleySky) {
    val unit = min(size.width / 400f, height / 500f)
    if (unit <= 0f) return
    val p = ValleyPalette(sky)
    val bank = sky.foliage(p.dark, .32f)
    val random = Random(75)
    for (side in listOf(-1f, 1f)) {
        translate(if (side < 0) 0f else size.width, height * valleyBaseline) {
            scale(unit * if (side < 0) -1.13f else .83f, unit, Offset.Zero) {
                forest(random, 63f, -68f, 12f, bank)
                drawPath(shape("M0 -84 Q-29 -72 -72 -67 L0 -64Z"), bank)
                drawPath(shape("M0 -64 L-72 -67 Q-13 -59 0 -39Z"), bank.copy(alpha = .35f))
            }
        }
    }
}

// One revolution spans four repeated sections of 24 arches each.
internal fun arcadeDepth(x: Float, edge: Float) = (x / edge).coerceIn(-1f, 1f).let { it * it }
internal fun arcadeBase(x: Float, edge: Float) = -32f + 29f * arcadeDepth(x, edge)
internal fun arcadeShift(orbit: Float) = (orbit * 96f % 1f) * 12f

private fun DrawScope.makkahSkyline(p: ValleyPalette, edge: Float, orbit: Float, towerMinute: Int) {
    val facade = p.tone(0xFF586881, 0xFFC5B7AB)
    val glass = p.tone(0xFF253853, 0xFF779595)
    // One clock tower per revolution, set behind the gate and its minarets.
    val towerX = ((orbit + .605f).mod(1f) - .5f) * 1152f
    if (kotlin.math.abs(towerX) > edge + 110f) return
    val bronze = p.tone(0xFFAC9467, 0xFFB58B61)
    val trim = p.tone(0xFFFADD99, 0xFFE2CA8C)
    val enamel = p.tone(0xFF172B42, 0xFF45596B)
    val recess = lerp(glass, p.dark, .42f)
    translate(left = towerX, top = -18f) {
        for (side in -1..1 step 2) scale(side.toFloat(), 1f, Offset.Zero) {
            // Recessed hotels behind the nearer, pitched wings.
            block(47f, -101f, 38f, 72f, glass)
            block(78f, -101f, 7f, 72f, recess)
            block(47f, -106f, 39f, 6f, facade)
            block(47f, -103f, 39f, 1.3f, enamel)
            for (i in 0..3) block(14f, -99f + 11f * i, 10f, 1.4f, recess)
            drawPath(wingFront, glass)
            drawPath(wingShadow, recess)
            drawPath(hotelFloors, enamel.copy(alpha = .68f), style = Stroke(.55f))
            for (i in 0..6) {
                val x = 23f + i * 3.5f
                block(x, -109f - i, 1.1f, 78f + i, facade)
                block(52f + i * 4.3f, -100f, 1.25f, 70f, facade)
            }
            if (p.sky.night) {
                // Stable window pattern as the viewer orbits the courtyard.
                for (row in 0..12) {
                    val bay = (row * 5 + side + row * row).mod(6)
                    val y = -103f + row * 4.4f
                    block(24.2f + bay * 3.5f, y - bay * .67f, 2f, 1.9f, trim.copy(alpha = .78f))
                    block(53.5f + (5 - bay) * 4.3f, y + 5f, 2.5f, 2f, trim.copy(alpha = .54f))
                }
            }
            drawPath(wingRoof, enamel)
            drawLine(facade, Offset(23f, -108f), Offset(44f, -114f), 1.4f)
            drawLine(bronze, Offset(44f, -114f), Offset(52f, -110f), 1.4f)
            for (i in 0..3) {
                val x = 23f + 7f * i
                drawLine(facade, Offset(x, -111f - 2f * i), Offset(x, -113f - 2f * i), .8f)
            }
        }
        // Keep the crescent at the same altitude in the cached gallery strip.
        scale(.72f, .72f, Offset(0f, -234f)) {
            clockTower(p, towerX, towerMinute, glass, recess, enamel, trim, bronze)
        }
        // A continuous gallery podium ties the separate towers to the gate.
        block(-47f, -59f, 94f, 31f, facade)
        block(-47f, -57f, 94f, 1.3f, bronze)
        for (i in -11..11) block(i * 4f - 1.25f, -54f, 2.5f, 22f, recess)
        for (i in 0..3) block(-47f, -49f + i * 5f, 94f, 1.3f, facade)
    }
}

private fun DrawScope.clockTower(
    p: ValleyPalette, towerX: Float, towerMinute: Int, glass: Color, recess: Color,
    enamel: Color, trim: Color, bronze: Color,
) {
    val umber = p.tone(0xFF382F38, 0xFF60463B)
    translate(top = -8f) { towerCrown(trim, umber) }
    drawOval(gold, Offset(-19f, -174f), Size(38f, 29f))

    fun DrawScope.shaft() {
        block(-25f, -104f, 50f, 150f, enamel)
        for (i in -4..4) translate(i * 5.3f, -95f) {
            block(-2.1f, 2f, 4.2f, 138f, glass)
            block(-1.8f, 2f, .7f, 138f, p.ivory.copy(alpha = .32f))
            block(1.2f, 2f, .9f, 138f, recess)
        }
        drawPath(towerFloors, enamel)
        if (p.sky.night) drawPath(litTowerWindows, trim.copy(alpha = .74f))
        drawPath(towerReflection, p.ivory.copy(alpha = .09f))
        block(-25f, -104f, 50f, 12f, umber)
        for (i in -4..4) translate(i * 5.3f, -95f) {
            drawPath(towerArch, Color(0xFF181A23))
            block(-2.5f, -8f, .65f, 10f, bronze)
            block(-2.8f, -8f, 1.3f, 1f, trim)
        }
        for (y in listOf(-94f, -79f, -37f, 5f)) {
            block(-25f, y, 50f, 2.1f, umber)
            block(-25f, y, 50f, .55f, bronze)
        }
    }

    fun DrawScope.clockWall() {
        block(-25f, -154f, 50f, 51f, umber)
        block(-25f, -114f, 50f, 2f, Color(0xFF231C20))
        block(-25f, -106f, 50f, 2f, Color(0xFF231C20))
        drawRect(clockMetal, Offset(-18f, -149f), Size(36f, 35.5f))
        for (y in listOf(-113f, -105f)) block(-25f, y, 50f, .55f, trim)
        for (side in -1..1 step 2) scale(side.toFloat(), 1f, Offset.Zero) {
            for (rib in 0..3) block(19f + 1.15f * rib, -146f, .42f, 29f, bronze)
            for (y in listOf(-145.4f, -117.6f)) rotate(45f, Offset(14.4f, y)) {
                block(12.6f, y - 1.8f, 3.6f, 3.6f, umber)
                block(13.4f, y - 1f, 2f, 2f, trim)
            }
        }
        drawPath(clockRoof, towerStone)
        drawPath(clockRoof, bronze, style = Stroke(.85f))
        scale(.01f, .01f, Offset.Zero) {
            drawPath(clockName, Color(0xFF261E1D))
            drawPath(clockBand, Color(0xFFFFF2CC))
        }
        val center = clockCenter
        val ink = p.tone(0xFFFFF7DF, 0xFF19252A)
        drawCircle(umber, 17.1f, center)
        drawCircle(clockMetal, 16.6f, center)
        drawPath(minuteTrack, umber, style = Stroke(.38f))
        drawCircle(umber, 14.8f, center)
        drawCircle(if (p.sky.night) nightDial else dayDial, 14.35f, center)
        drawCircle(bronze, 9.1f, center, style = Stroke(.24f))
        for (i in 0 until 12) {
            val angle = i * PI.toFloat() / 6f
            val axis = Offset(sin(angle), -cos(angle))
            val tangent = Offset(-axis.y, axis.x) * .63f
            for (side in -1..1 step 2) {
                val origin = center + tangent * side.toFloat()
                drawLine(ink, origin + axis * 10.6f, origin + axis * 14f, .82f)
            }
        }
        // Clockwise from twelve. Include elapsed minutes in the short hand.
        translate(center.x, center.y) {
            rotate(towerMinute * .5f, Offset.Zero) { drawPath(hourBlade, ink) }
            rotate(towerMinute % 60 * 6f, Offset.Zero) { drawPath(minuteBlade, ink) }
            drawCircle(umber, 1.3f, Offset.Zero)
            drawCircle(trim, .85f, Offset.Zero)
        }
    }

    // Two adjacent sides of a square prism. Each wall's local x runs
    // from -25 to +25. The near corner is shared at +25 and -25.
    val yaw = .53f - (towerX / 240f).coerceIn(-1f, 1f) * .32f
    val c = cos(yaw)
    val s = sin(yaw)
    val horizon = -15f
    val distance = 430f
    val radius = 23f
    val nearX = radius * (c - s)
    val nearZ = radius * (c + s)

    // Perspective divide by w = 1 - z / distance. Moving the eye
    // below the dials makes their upper edges converge toward the skyline.
    fun DrawScope.wall(left: Boolean) {
        val dx = radius / 25f * if (left) c else s
        val dz = radius / 25f * if (left) s else -c
        val shared = if (left) 25f else -25f
        val dw = -dz / distance
        val w = 1f - nearZ / distance - shared * dw
        val projection = Matrix().apply {
            this[0, 0] = dx
            this[0, 1] = horizon * dw
            this[0, 3] = dw
            this[3, 0] = nearX - shared * dx
            this[3, 1] = horizon * (w - 1f)
            this[3, 3] = w
        }
        withTransform({ transform(projection) }) {
            shaft()
            clockWall()
            val incidence = if (left) c else s
            val shade = Color(0xFF071125).copy(
                alpha = (1f - incidence) * .19f + if (left) .01f else .32f,
            )
            drawPath(clockRoof, shade)
            block(-25f, -149f, 50f, 195f, shade)
            block(-25f, -104f, 50f, 2.4f, Color(0x770A0810))
            block(-25f, -104f, 50f, .5f, bronze)
        }
    }
    // Back the shared edge so antialiasing between independently drawn
    // walls cannot reveal a sliver of sky at high magnification.
    val nearScale = distance / (distance - nearZ)
    block(nearX * nearScale - .7f, -154f, 1.4f, 200f, umber)
    wall(true)
    wall(false)

    fun DrawScope.turret(x: Float, z: Float, width: Float) {
        val magnification = distance / (distance - z)
        translate(x * magnification, horizon * (1f - magnification)) {
            scale(magnification, magnification, Offset.Zero) {
                block(-width, -155f, width * 2f, 42f, umber)
                drawCircle(umber, width, Offset(0f, -155f))
                block(-.23f, -163f, .46f, 6f, bronze)
                drawCircle(trim, width * .78f, Offset(0f, -157.5f))
                block(-width, -155f, .4f, 42f, bronze)
                block(0f, -155f, width, 42f, Color(0x61081121))
                for (y in listOf(-151f, -116f)) rotate(45f, Offset(0f, y)) {
                    block(-.8f, y - .8f, 1.6f, 1.6f, trim)
                }
            }
        }
    }
    turret(-nearZ, nearX, 1.35f)
    turret(nearZ, -nearX, 1.35f)
    turret(nearX, nearZ, 2.2f)
}

internal fun galleryRise(lift: Float) = 156f * lift

private fun DrawScope.sanctuary(p: ValleyPalette, width: Float, orbit: Float, towerMinute: Int, lift: Float) {
    sanctuaryFloor(p, width, lift)
    translate(top = -galleryRise(lift)) { galleries(p, width / 2, orbit, towerMinute) }
}

private fun DrawScope.sanctuaryFloor(p: ValleyPalette, width: Float, lift: Float) {
    val stone = p.tone(0xFF64718B, 0xFFE4DCCB)
    val marble = p.tone(0xFF9DAAC1, 0xFFFFF9EB)
    val edge = width / 2
    drawRect(Brush.verticalGradient(listOf(marble, stone, p.dark), -27f - galleryRise(lift), 78f + 64f * lift),
        Offset(-edge, -36f - galleryRise(lift)), Size(width, 336f + galleryRise(lift)))
    // Foreshortened concentric seams wrap the open mataf.
    clipRect(-edge, -32f - galleryRise(lift), edge, 300f) {
        for (ring in 1..9) {
            val radius = 48f + ring * 22f
            val rise = radius * (.149f + .851f * lift)
            drawOval(p.middle.copy(alpha = .20f), Offset(-radius, -rise - 50f * lift),
                Size(radius * 2, rise * 2), style = Stroke(.68f))
        }
    }

}

internal fun DrawScope.drawStationaryMataf(sky: ValleySky, unit: Float) {
    val span = size.width / unit
    translate(size.width / 2f, size.height * valleyBaseline) {
        scale(unit, unit, Offset.Zero) { sanctuaryFloor(ValleyPalette(sky), span, 0f) }
    }
}

internal fun DrawScope.drawGalleryStrip(sky: ValleySky, unit: Float, towerMinute: Int) {
    val edge = size.width / (2f * unit)
    translate(size.width / 2f, 258f * unit) {
        scale(unit, unit, Offset.Zero) { galleries(ValleyPalette(sky), edge, 0f, towerMinute) }
    }
}

private fun DrawScope.galleries(p: ValleyPalette, edge: Float, orbit: Float, towerMinute: Int) {
    val stone = p.tone(0xFF64718B, 0xFFE4DCCB)
    val marble = p.tone(0xFF9DAAC1, 0xFFFFF9EB)
    val count = (edge / 12).toInt() + 2
    // Distant blocks move with the skyline and repeat only after a full turn.
    for (i in 0 until 48) {
        val x = ((orbit + i / 48f + .5f).mod(1f) - .5f) * 1152f
        if (kotlin.math.abs(x) > edge + 20f) continue
        val top = -76f - (i * 31 % 23)
        // Quiet two-tone silhouettes behind the detailed sanctuary.
        val wall = lerp(stone, p.middle, .16f + (i % 4) * .085f)
        block(x - 12.2f, top, 24.4f, -40f - top, wall)
        block(x + 4f, top, 8.2f, -40f - top, lerp(wall, p.dark, .16f))
        block(x - 9f, top - 4f, 11f, 4f, wall)
    }
    makkahSkyline(p, edge, orbit, towerMinute)
    val sections = (edge / 288f).toInt() + 2
    for (section in -sections..sections) {
        val offset = (section + (orbit * 4f % 1f)) * 288f
        for (tower in listOf(92f, 150f)) {
            if (kotlin.math.abs(offset + tower) > edge + 8f) continue
            translate(left = offset + tower) {
                scale(1.18f, 1.11f, Offset.Zero) { sanctuaryMinaret(p) }
            }
        }
    }
    // A broken reflection beneath each opening fades into the marble.
    val reflectedLight = Brush.verticalGradient(
        listOf(p.window.copy(alpha = .24f), p.window.copy(alpha = 0f)), 0f, 25f,
    )
    // Taller bays at the sides turn the galleries toward the viewer.
    val sandstone = p.tone(0xFF846E58, 0xFFC39E65)
    val inset = p.tone(0xFF202839, 0xFF6C6762)
    val reveal = Brush.horizontalGradient(
        listOf(lerp(inset, Color.Black, .36f), inset, lerp(inset, marble, .52f)), -5f, 5f,
    )
    val recess = Brush.verticalGradient(
        listOf(lerp(p.window, Color.Black, .55f), p.window, lerp(p.window, marble, .21f)), -11f, 0f,
    )
    val column = Brush.horizontalGradient(
        listOf(stone, p.ivory, marble, lerp(stone, inset, .55f)), -6.7f, -5.3f,
    )
    val dome = Brush.horizontalGradient(
        listOf(sandstone, marble, lerp(sandstone, inset, .32f)), -6f, 6f,
    )
    for (i in -count..count) {
        val x = i * 12f + arcadeShift(orbit)
        val base = arcadeBase(x, edge)
        val height = 1f + .93f * arcadeDepth(x, edge)
        translate(x, base) {
            scale(1f, height, Offset.Zero) {
                block(-6.15f, -44f, 12.3f, 44.5f, stone)
                block(-6.15f, -45f, 12.3f, 1.8f, marble)
                block(-4.7f, -44.7f, 9.4f, 1f, p.tone(0xFFFFEFBA, 0xFFFFF9EC))
                for (row in listOf(-31f, -18f)) {
                    translate(top = row) {
                        drawPath(upperArch, reveal)
                        drawPath(upperWindow, recess)
                        drawPath(upperArch, marble, style = Stroke(.28f))
                        block(-6f, -12f, 12f, .52f, inset.copy(alpha = .38f))
                        block(-6.1f, 0f, 12.2f, 1.5f, marble)
                        block(-5.7f, -12f, 1f, 12f, p.ivory)
                    }
                }
                drawPath(galleryDome, dome)
                block(-.35f, -22.5f, .7f, 1.5f, p.gold)
                block(-6.1f, -16.5f, 12.2f, 17f, sandstone)
                block(-6.1f, -16.6f, 12.2f, .7f, marble)
                drawPath(lowerArch, reveal)
                drawPath(lowerWindow, recess)
                drawPath(lowerArch, marble, style = Stroke(.32f))
                drawCircle(p.gold, .95f, Offset(0f, -17f))
                drawRect(column, Offset(-6.7f, -11f), Size(1.4f, 10f))
                block(-7.2f, -12f, 2.4f, 1.4f, p.ivory)
                block(-7.2f, -2.6f, 2.4f, 2.6f, inset)
            }
            drawRect(reflectedLight, Offset(-3f, 1f), Size(6f, 25f))
        }
    }
    val lampX = ((orbit - tawafViewTurns + .5f).mod(1f) - .5f) * 1152f
    tawafLamp(p, lampX, edge)
}

// A single reference point on the gallery, marked by two separate green tubes.
private fun DrawScope.tawafLamp(p: ValleyPalette, x: Float, edge: Float) {
    if (kotlin.math.abs(x) > edge + 14f) return
    val green = p.tone(0xFF46FFAE, 0xFF19EB88)
    val frame = p.tone(0xFF12382E, 0xFF21513F)
    val glass = Brush.horizontalGradient(
        listOf(Color(0xFF139F63), green, Color(0xFF29CC80), green, Color(0xFF139F63)),
        -1.65f, 1.65f,
    )
    val reflection = Brush.verticalGradient(listOf(green.copy(alpha = .31f), green.copy(alpha = 0f)), 0f, 18f)
    translate(x, arcadeBase(x, edge)) {
        scale(1f, 1f + .93f * arcadeDepth(x, edge), Offset.Zero) {
            translate(top = -33f) {
                scale(1f, 1.6f, Offset.Zero) {
                    drawCircle(Brush.radialGradient(
                        listOf(green.copy(alpha = .42f - .24f * p.light), green.copy(alpha = 0f)),
                        Offset.Zero, 14f,
                    ), 14f, Offset.Zero)
                }
                block(-.8f, -13f, 1.6f, 26f, Color(0xFF10271F))
                for (side in -1..1 step 2) translate(left = side * 2.6f) {
                    block(-1.95f, -13.5f, 3.9f, 27f, frame)
                    drawRect(glass, Offset(-1.65f, -12.4f), Size(3.3f, 24.8f))
                    block(-1.1f, -12f, .55f, 24f, Color(0x8866FFB9))
                    block(-.45f, 13.5f, .9f, 2.5f, frame)
                }
            }
        }
        for (side in -1..1 step 2) {
            drawRect(reflection, Offset(side * 2.6f - 1.5f, 0f), Size(3f, 18f))
        }
    }
}

internal const val oasisX = -.215f

internal val ValleySeason.leafColor: Color
    get() = when (this) {
        ValleySeason.Spring -> Color(0xFF97BC5C)
        ValleySeason.Summer -> Color(0xFF428867)
        ValleySeason.Autumn -> Color(0xFFE28B35)
        ValleySeason.Winter -> Color(0xFF91AFA1)
    }

private const val farDune = "M-202 -83 Q-152 -98 -102 -91 T0 -90 Q70 -114 113 -92 T202 -74"
private const val highDune = "M-202 -62 C-110 -65 -94 -116 -38 -107 C13 -99 41 -50 202 -65"

// Sample both painted ridges once in artboard coordinates. At each x the
// higher of the two forms the silhouette against the sky.
private val duneSkyline by lazy {
    val heights = FloatArray(405) { Float.POSITIVE_INFINITY }
    val measure = PathMeasure()
    for (ridge in listOf(farDune, highDune)) {
        measure.setPath(shape(ridge), false)
        var low = 0f
        for (i in heights.indices) {
            var high = measure.length
            repeat(12) {
                val mid = (low + high) * .5f
                if (measure.getPosition(mid).x < i - 202f) low = mid else high = mid
            }
            heights[i] = min(heights[i], measure.getPosition(low).y)
        }
    }
    heights
}

internal fun duneCrest(x: Float): Float {
    val position = (x + 202f).coerceIn(0f, 404f)
    val i = position.toInt().coerceAtMost(403)
    return duneSkyline[i] + (duneSkyline[i + 1] - duneSkyline[i]) * (position - i)
}

private fun DrawScope.dunes(p: ValleyPalette, width: Float) {
    val sunlit = p.tone(0xFF8397BB, 0xFFFFDBA1)
    val sand = p.tone(0xFF526A95, 0xFFE9AA70)
    val clay = p.tone(0xFF324875, 0xFFB86E50)
    val shade = p.tone(0xFF192C51, 0xFF753E38)
    val ink = p.tone(0xFF101930, 0xFF422D32)
    scale(width / 400f, 1f, Offset.Zero) {
        // Each dune has a long windward slope and a steeper, shaded slip face.
        drawPath(shape("$farDune V300 H-202Z"),
            Brush.verticalGradient(listOf(sunlit, sand), -100f, -39f))
        drawPath(shape("$highDune V300 H-202Z"),
            Brush.verticalGradient(listOf(sunlit, sand, clay), -110f, -25f))
        drawPath(shape("M-38 -107 C13 -99 41 -50 202 -65 L202 -21 L-125 -33 C-117 -66 -16 -72 -38 -107Z"),
            Brush.horizontalGradient(listOf(clay, sand, sunlit), -65f, 150f))
        drawPath(shape("M-202 -18 C-86 -23 -24 -36 71 -77 C102 -90 127 -79 202 -48 V300 H-202Z"),
            Brush.verticalGradient(listOf(sunlit, sand, clay), -77f, 25f))
        drawPath(shape("M94 -82 C124 -83 137 -73 202 -48 V31 H16 C53 -31 146 -58 94 -82Z"),
            Brush.verticalGradient(listOf(clay, shade), -80f, 9f))
        for (i in 0..9) translate(top = i * 2.5f) {
            drawPath(shape("M-12 -42 Q19 -50 61 -68"), sunlit.copy(alpha = .32f), style = Stroke(.65f))
        }
        drawPath(shape("M-202 -46 C-110 -68 -98 7 26 -11 S156 -40 202 -18 V300 H-202Z"),
            Brush.verticalGradient(listOf(clay, shade, ink), -46f, 57f))
        drawPath(shape("M-202 -46 C-110 -68 -98 7 26 -11 S156 -40 202 -18"),
            sand.copy(alpha = .85f), style = Stroke(1.1f))
        drawPath(shape("M-202 21 Q-143 -8 -86 -8 C14 -8 10 56 202 -4 V300 H-202Z"), shade)
    }
    // A low oasis gives the sweeping ridges a sense of scale.
    val fronds = p.sky.foliage(ink, .50f)
    translate(left = width * oasisX, top = -17f) {
        for ((x, factor) in listOf(-23f to -.62f, 0f to 1f, 18f to .73f)) {
            translate(left = x) {
                scale(factor, kotlin.math.abs(factor), Offset.Zero) {
                    drawPath(shape("M-4 0 Q2 -27 -9 -53 Q4 -34 2 0Z"), ink)
                    translate(-9f, -52f) {
                        for (side in listOf(1f, -1f)) scale(side, if (side < 0) .78f else 1f, Offset.Zero) {
                            drawPath(shape("M0 0 Q12 -22 27 -10 Q15 -13 0 2 M0 0 Q21 -10 30 7 Q16 -2 0 2 M0 0 Q20 1 15 19 Q10 7 0 2 M0 0 Q-1 -13 7 -17 Q4 -7 0 2"), fronds)
                        }
                    }
                }
            }
        }
        drawPath(shape("M-67 6 Q-16 -12 54 6 Q4 13 -67 6Z"), ink)
        drawPath(shape("M-51 7 Q-11 16 68 8 Q34 29 -51 7Z"), p.pale)
    }
}
