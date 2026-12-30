package com.starception.submission.feature.prayertimes

import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*

private fun progress(value: Float): Float {
    val f = value.coerceIn(0f, 1f)
    return f * f * (3 - 2 * f)
}


// Each stone is the cell around a scattered seed. Clip against adjacent seeds once,
// then bevel its corners. The joints stay fixed on the wall throughout the orbit.
private const val COURSES = 14
private data class Stone(val vertices: List<Offset>, val middle: Offset, val tint: Int, val low: Float)
private val masonry by lazy {
    List(4) { side ->
        val random = kotlin.random.Random(147 + side)
        val width = 9f
        val height = COURSES.toFloat()
        val seeds = mutableListOf<Offset>()
        repeat(1300) {
            val candidate = Offset(random.nextFloat() * width, random.nextFloat() * height)
            val spacing = .32f + random.nextFloat() * .76f
            if (seeds.size < 155 && seeds.none { (candidate - it).getDistanceSquared() < spacing * spacing }) {
                seeds += candidate
            }
        }
        seeds.map { seed ->
            var cell = listOf(Offset.Zero, Offset(width, 0f), Offset(width, height), Offset(0f, height))
            for (other in seeds) {
                val normal = other - seed
                if (seed == other || normal.getDistanceSquared() > 12f) continue
                val mid = (other + seed) * .5f
                fun distance(p: Offset) = (p.x - mid.x) * normal.x + (p.y - mid.y) * normal.y
                val clipped = mutableListOf<Offset>()
                var a = cell.last()
                for (b in cell) {
                    val da = distance(a)
                    val db = distance(b)
                    if ((da > 0f) != (db > 0f)) clipped += a + (b - a) * (da / (da - db))
                    if (db <= 0f) clipped += b
                    a = b
                }
                cell = clipped
            }
            val center = cell.fold(Offset.Zero) { sum, point -> sum + point } / cell.size.toFloat()
            val vertices = buildList {
                for (i in cell.indices) {
                    val a = cell[i]
                    val b = cell[(i + 1) % cell.size]
                    for (f in listOf(.04f + random.nextFloat() * .21f, .76f + random.nextFloat() * .2f)) {
                        val point = center + (a + (b - a) * f - center) * (.89f + random.nextFloat() * .105f)
                        add(Offset(point.x / width, point.y))
                    }
                }
            }
            Stone(vertices, Offset(center.x / width, center.y), random.nextInt(9), vertices.minOf { it.y })
        }.sortedBy { it.low }
    }
}

private data class Capstone(val outline: List<Offset>, val heights: List<Float>, val tint: Int)

// Coordinates run along the wall and from the outside edge toward the opening.
// Split some stones across the thickness so the inner edge has its own silhouette.
private val coping = List(4) { side ->
    val rng = kotlin.random.Random(470 + side)
    buildList {
        var x = 0f
        while (x < 1f) {
            val end = (x + .045f + rng.nextFloat() * .07f).let { if (it > .96f) 1f else it }
            val split = if (rng.nextBoolean()) .38f + rng.nextFloat() * .24f else 1f
            fun stone(outer: Float, inner: Float) {
                fun vertex(u: Float, v: Float) = Offset(x + (end - x) * u, outer + (inner - outer) * v)
                val outline = listOf(
                    vertex(.18f, -.09f * rng.nextFloat()), vertex(.84f, .09f * rng.nextFloat()),
                    vertex(.985f, .23f), vertex(.94f, .87f), vertex(.65f, 1f + rng.nextFloat() * .12f),
                    vertex(.11f, .93f), vertex(.02f, .31f),
                )
                val height = .021f + rng.nextFloat() * .047f
                add(Capstone(outline, List(outline.size) { height + rng.nextFloat() * .026f }, rng.nextInt(9)))
            }
            stone(0f, split)
            if (split < 1f) stone(split, 1f)
            x = end
        }
    }
}

// Each visitor joins from an arcade, makes seven counterclockwise circuits,
// then leaves through the next arcade. Keep the timing independent of era changes.
internal fun pilgrimPosition(i: Int, seconds: Float, modern: Float, ottoman: Float): Offset {
    val tau = 2f * PI.toFloat()
    // Independent, stable paths. Changing the courtyard must never reset a visitor's phase.
    val lane = (i * 317 % 653) / 653f
    val pace = .83f + .43f * (i * 193 % 641) / 641f
    val phase = tau * (i * 137 % 647) / 647f
    val gate = (i % 4) * tau / 4f
    val approach = (37f - 11f * lane) / pace
    val lap = tau * (13.6f + 17f * lane) / pace
    val duration = 2f * approach + 7f * lap
    val cycle = duration + 18f
    val age = (seconds + cycle * ((i * 613 + 17) % 997 / 997f)) % cycle
    if (age >= duration) return Offset.Unspecified

    val entry = (age / approach).coerceAtMost(1f)
    val exit = ((duration - age) / approach).coerceAtMost(1f)
    val laps = ((age - approach) / lap).coerceIn(0f, 7f)
    val orbit = laps * tau
    // Both waves return to zero at the last circuit and keep angular speed positive.
    val easing = .085f * (sin(orbit * 2f + phase) - sin(phase)) +
        .019f * (sin(orbit * 7f - phase) + sin(phase))
    val angle = gate + (entry + 1f - exit) * (tau / 8f) + orbit + easing
    val spread = 12f + modern * 7f - (if (i % 5 == 0) 0f else 7f) * ottoman
    val drift = .48f * sin(orbit * 1.4f + phase) + .25f * sin(orbit * 3.7f - phase)
    val radius = (13.4f + lane * spread + drift).coerceAtLeast(13f)
    val distance = radius + (36f * (1f + modern * .19f) - radius) * progress(1f - min(entry, exit))
    return Offset(cos(angle), sin(angle)) * distance
}

internal fun clockHand(turn: Float, length: Float): Offset {
    val angle = turn * 2f * PI.toFloat()
    return Offset(sin(angle), cos(angle)) * length
}

private data class CityView(val time: Float, val angle: Float, val elevation: Float, val minute: Int, val zoom: Float, val offset: Offset)

// Orthographic projection of the Blender layout. Each building grows from its footprint.
// Back-to-front order allows the arcades to occlude people and the nearer streets to hide the far ones.
internal fun Modifier.makkahCity(camera: HaramPanorama, day: Float, heightPx: Int, towerMinute: State<Int>) =
    drawWithCache {
        val h = if (heightPx > 0) heightPx.toFloat() else size.height
        val w = size.width
        val unit = min(w / 390f, h / 500f)
        val timeline = camera.timeline
        val feet = LongArray(650)
        fun tone(n: Long, d: Long) = lerp(Color(n), Color(d), day)
        val earth = tone(0xFF364053, 0xFFD7B082)
        val sand = tone(0xFF656075, 0xFFF1D4A6)
        val dark = tone(0xFF10172C, 0xFF553727)
        val trim = Color(0xFFF0BC5A)
        val slate = tone(0xFF41516D, 0xFF748084)
        val glow = tone(0xFFFFCC73, 0xFF4D3225)
        val valley = requireNotNull(timeline.valley)
        val banks = requireNotNull(timeline.banks)
        val duskFilter = ColorFilter.tint(Color(0xFF182849), BlendMode.Modulate)
        val ground = Brush.verticalGradient(listOf(Color.Transparent, earth.copy(alpha=.47f), dark),
            h * .42f, h * 1.03f)
        val path = Path()
        fun DrawScope.quad(a: Offset,b: Offset,c: Offset,d: Offset,color: Color) {
            path.reset()
            path.moveTo(a.x,a.y); path.lineTo(b.x,b.y); path.lineTo(c.x,c.y); path.lineTo(d.x,d.y)
            path.close()
            drawPath(path,color)
        }
        val brown = List(5) { lerp(earth,sand,it/5f) }
        val shadow = dark.copy(alpha=.38f)
        val granite = tone(0xFF242331, 0xFF4D382D)
        val limestone = tone(0xFF817E8A, 0xFFE1C293)
        val stoneColors = List(2) { face ->
            List(9) { index ->
                lerp(granite, limestone, (.24f + index * .09f) * if (face == 0) .56f else 1f)
            }
        }
        val recess = tone(0xFF050812, 0xFF211712)
        val random = kotlin.random.Random(313)
        val rubble = List(220) {
            val x = random.nextFloat() * 2f - 1f
            val y = 1f + random.nextFloat() * .48f
            val dx = if (it % 2 == 0) x else y
            val dy = if (it % 2 == 0) y else x
            Offset(dx * 8.5f, dy * if (it % 4 < 2) 8f else -8f) *
                (if (it % 8 < 4) 1f else -1f)
        }

        // Broken arcs of compacted sand. Generate only once so they never shimmer during a pan.
        val tracks = List(230) {
            val a = random.nextFloat() * 2f * PI.toFloat()
            val r = 16f + random.nextFloat() * 7f + sin(a * 3f) * .85f
            Offset(cos(a) * r, sin(a) * r)
        }
        val dust = Brush.verticalGradient(
            listOf(Color(0xFFE6D4BD), Color.Transparent), endY = h * .45f,
        )
        val buildings = timeline.buildings.toMutableList()
        val marble = tone(0xFF9EACBC, 0xFFF7F5EC)
        val glass = tone(0xFF152638, 0xFF40626A)
        val lightRobe = lerp(sand, Color.White, .68f)
        val brownRobe = lerp(granite, sand, .46f)
        // Batch the two halves of the procession independently. Each path has one paint.
        val shadows = Path()
        val legs = Path()
        val robes = List(3) { Path() }
        val folds = Path()
        val heads = Path()
        val fabrics = listOf(dark, brownRobe, lightRobe)
        fun Path.segment(a: Offset, b: Offset) {
            moveTo(a.x, a.y)
            lineTo(b.x, b.y)
        }
        val frame = IntSize(size.width.roundToInt(), size.height.roundToInt())
        // Three transparent planes preserve the occlusion order. Limit the cache to 18 MiB.
        val ratio = min(1f, sqrt(1_500_000f / (size.width * size.height)))
        val pixels = IntSize((frame.width * ratio).roundToInt().coerceAtLeast(1),
            (frame.height * ratio).roundToInt().coerceAtLeast(1))
        val planes = arrayOfNulls<ImageBitmap>(3)
        var previous: CityView? = null
        onDrawBehind {
            val t = timeline.seconds
            val shot = timeline.shotAt(t)
            val modern = progress((t - 22f) / 3f)
            val finalApproach = progress((t - 33f) / 5.5f)
            val darkness = 1f - day
            val dusk = modern * darkness
            val ottoman = progress((t - 16f) / 2.5f) * (1f - modern)
            val angle = (camera.turns + shot.turn) * PI.toFloat() * 2
            val co = cos(angle)
            val si = sin(angle)
            val elevation = min(1.54f, shot.elevation + camera.tilt * .97f)
            val up = sin(elevation)
            val forward = cos(elevation)
            // The establishing shot travels along the wadi. Pull back over the streets
            // as the village gives way to the first courtyard.
            val approach = progress((t - .5f) / 5.5f)
            val town = progress((t - 4.5f) / 3.5f)
            val liftAtTown = .045f * approach + .19f * town
            val scale = unit * shot.scale * (.76f + .24f * town)
            val center = Offset(w * (.5f + finalApproach * .052f), h * (.602f + .064f * town))
            fun project(x: Float,y: Float,z: Float=0f) =
                center + Offset(co*x-si*y, -(si*x+co*y)*up-z*forward) * scale
            val lit = lerp(marble, Color(0xFFFFD68A), dusk)
            val windows = lerp(glow, Color(0xFFFFCE76), dusk)
            val court = progress((t - 11.6f) / 1.6f)
            val early = progress((t - 1f) / 1.5f) * (1f - progress((t - 6f) / 2f))
            val work = progress((t - 10.8f) * 2f) * (1f - progress((t - 12.8f) * 2f))
            fun DrawScope.drawGround() {
                // The floor continues beneath both rocky banks. Move the near banks
                // past the edges before the first house rises, even on wide screens.
                val retreat = progress((t - .9f) / 5.2f)
                val width = max(w, h * valley.width / valley.height) * (1.02f + .19f * approach)
                val left = (w - width) * .5f - min(w * .05f, (width - w) * .45f) * si
                val lift = liftAtTown
                val horizon = h * (.55f - lift)
                val seam = (valley.height * .55f).roundToInt()
                val skyDust = day * (.62f - .38f * town)
                drawRect(dust, alpha = skyDust)
                fun terrain(image: ImageBitmap, src: IntOffset, dimensions: IntSize,
                            x: Float, y: Float, span: Float, height: Float) {
                    translate(x, y) {
                        val target = IntSize(ceil(span).toInt(), ceil(height).toInt())
                        drawImage(image, src, dimensions, IntOffset.Zero, target, filterQuality = FilterQuality.Low)
                        if (darkness > 0f) drawImage(image, src, dimensions, IntOffset.Zero, target,
                            colorFilter = duskFilter, alpha = darkness * .9f)
                    }
                }
                // Keep the distant ridgeline high and expose progressively more foreground.
                terrain(valley, IntOffset.Zero, IntSize(valley.width, seam),
                    left, -h * lift * .44f, width, h * (.55f - lift * .56f) + 1f)
                terrain(valley, IntOffset(0, seam), IntSize(valley.width, valley.height - seam),
                    left, horizon, width, h - horizon)
                if (retreat < 1f) {
                    val half = banks.width / 2
                    for (side in 0..1) {
                        val direction = if (side == 0) -1 else 1
                        val shift = direction * retreat * retreat * (w * .56f + 2f)
                        terrain(banks, IntOffset(side * half, 0), IntSize(half, banks.height),
                            left + side * width * .5f + shift, -h * lift, width * .5f, h * (1f + lift))
                    }
                }
                // The channel fills with windblown sand. Keep texture under the town
                // and let the roads emerge before the adjacent houses.
                if (approach > 0f) {
                    val fill = Brush.verticalGradient(listOf(Color.Transparent, sand.copy(alpha = .68f), sand.copy(alpha = .46f)),
                        horizon - .025f * h, h * .80f)
                    drawRect(fill, alpha = approach)
                    for (i in 0..3) {
                        val a = i * PI.toFloat() * .5f
                        val length = min(104f, (center.y - horizon - .02f*h) / (scale * up))
                        val x = cos(a)
                        val y = sin(a)
                        val start = project(16f*x, 16f*y)
                        val end = project(length*x, length*y)
                        val mid = (start+end)*.5f
                        path.rewind()
                        path.moveTo(start.x,start.y)
                        path.quadraticTo(mid.x+scale*3f,mid.y-scale*2f,end.x,end.y)
                        drawPath(path, sand.copy(alpha = approach * .27f), style = Stroke(2f * scale, cap = StrokeCap.Round))
                    }
                }
                drawRect(ground, alpha = .58f * (1f - darkness))
                if (dusk > 0f) drawRect(Color(0xFF0C1427).copy(alpha = .64f * dusk))
                if (court>0) {
                    val r = (36f + 14f * ottoman + 29f * modern) * court
                    val bevel = r * (1f - .36f * modern)
                    path.rewind()
                    path.moveTo(project(-r, -bevel).x, project(-r, -bevel).y)
                    fun line(x: Float, y: Float) {
                        val point = project(x, y)
                        path.lineTo(point.x, point.y)
                    }
                    line(-bevel, -r)
                    line(bevel, -r)
                    line(r, -bevel)
                    line(r, bevel)
                    line(bevel, r)
                    line(-bevel, r)
                    line(-r, bevel)
                    path.close()
                    drawPath(path, lerp(sand, lit, modern))
                    if (modern > 0f) {
                        drawPath(path, marble.copy(alpha = modern), style = Stroke(scale * 1.2f))
                        for (i in 0 until 32) {
                            val a = i * PI.toFloat() / 16f
                            val ray = project(cos(a), sin(a)) - center
                            drawLine(slate.copy(alpha = .22f * modern), center + ray * 34f,
                                center + ray * 63f, .55f * unit)
                        }
                    }
                    // Keep paving locked to the site as the camera moves. Batch joints by material.
                    val paving = court * (1f - ottoman) * (1f - modern)
                    if (paving > 0f || modern > 0f) {
                        val slab = if (modern > 0f) 2f else 3f
                        val edge = min(r, 35f)
                        val count = (edge / slab).toInt()
                        path.rewind()
                        for (row in -count..count) {
                            val y = row * slab
                            path.segment(project(-edge, y), project(edge, y))
                            if (row < count) {
                                for (col in -count until count step 2) {
                                    val x = (col + (row and 1)) * slab
                                    path.segment(project(x, y), project(x, y + slab))
                                }
                            }
                        }
                        drawPath(path, granite.copy(alpha = .24f * paving + .17f * modern),
                            style = Stroke(scale * .055f))
                    }
                    if (ottoman > 0f) {
                        // Stagger radial joints, with longer stones in the outer courses.
                        val tiles = Array(4) { Path() }
                        path.rewind()
                        for (ring in 0..13) {
                            val radius = 10.2f + 1.62f * ring
                            val segments = 24 + 4 * ring
                            fun tilePoint(j: Int, distance: Float): Offset {
                                val a = (j + .5f * (ring % 2)) * 2f * PI.toFloat() / segments
                                return project(cos(a) * distance, sin(a) * distance)
                            }
                            var inner = tilePoint(0, radius)
                            var outer = tilePoint(0, radius + 1.62f)
                            for (j in 1..segments) {
                                val next = tilePoint(j, radius)
                                val far = tilePoint(j, radius + 1.62f)
                                val tile = tiles[(j * 13 + ring * 17 + j * j / 7) % 4]
                                tile.segment(inner, next)
                                tile.lineTo(far.x, far.y)
                                tile.lineTo(outer.x, outer.y)
                                tile.close()
                                path.segment(outer, inner)
                                path.lineTo(next.x, next.y)
                                inner = next
                                outer = far
                            }
                        }
                        tiles.forEachIndexed { i, tile ->
                            drawPath(tile, lerp(limestone, marble, .22f * i).copy(alpha = .8f * ottoman))
                        }
                        drawPath(path, granite.copy(alpha = .46f * ottoman), style = Stroke(scale * .068f))
                    }
                    if (modern > 0f) {
                        for (i in 0..6) {
                            val radius = (10f + 4f * i) * scale
                            val extent = Offset(radius, radius * up)
                            val bounds = Size(radius * 2f, radius * up * 2f)
                            drawOval(slate.copy(alpha = .38f * modern), center - extent,
                                bounds, style = Stroke(scale * if (i == 6) .45f else .14f))
                            drawOval(marble.copy(alpha = modern), center - extent - Offset(0f, .12f * scale),
                                bounds, style = Stroke(.07f * scale))
                        }
                    }
                }
                val worn = progress((t - 1.4f) / 3f) * (1f - court)
                if (worn > 0f) {
                    // Wheel ruts, footprints and scattered gravel on the four approaches.
                    for (side in 0..3) {
                        fun trail(x: Float, y: Float) = when (side) {
                            0 -> project(x, y)
                            1 -> project(-y, x)
                            2 -> project(-x, -y)
                            else -> project(y, -x)
                        }
                        path.rewind()
                        for (i in 0 until 56) {
                            val x = 15f + i * .58f
                            val y = sin(x * .32f + side) * .85f + (i % 2 - .5f) * .42f
                            path.segment(trail(x, y), trail(x + .22f, y + .035f))
                        }
                        drawPath(path, granite.copy(alpha = .37f * worn),
                            style = Stroke(.12f * scale, cap = StrokeCap.Round))
                        for (i in 0..1) {
                            path.rewind()
                            for (j in 0..24) {
                                val x = 16f + j * 1.3f
                                val point = trail(x, sin(x * .19f + side) + (i - .5f) * 1.62f)
                                if (j == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                            }
                            drawPath(path, granite.copy(alpha = .13f * worn), style = Stroke(.23f * scale))
                        }
                    }
                }
                if (worn > 0f) {
                    // The worn circuit, raised apron and loose rock all follow the camera.
                    for ((index, p) in tracks.withIndex()) {
                        val start = project(p.x, p.y)
                        val length = .03f + (index % 11) * .014f
                        val end = project(p.x - p.y * length, p.y + p.x * length)
                        val tint = if (index % 4 == 0) granite else sand
                        drawLine(tint.copy(alpha = worn * .24f), start, end,
                            scale * (.09f + (index % 6) * .075f), StrokeCap.Round)
                    }
                }
                if (early > 0f) {
                    quad(project(-14f, -13f), project(-14f, 13f), project(14f, 13f), project(14f, -13f),
                        granite.copy(alpha = early * .17f))
                    for (i in 0..3) {
                        for (j in -10..10) {
                            val x = j * 1.32f
                            val y = 12.7f + sin(i * 7f + j * 3f) * .43f
                            fun border(u: Float, v: Float) = when (i) {
                                0 -> project(u, v)
                                1 -> project(-u, -v)
                                2 -> project(v + 1f, -u)
                                else -> project(-v - 1f, u)
                            }
                            quad(border(x - .6f, y), border(x + .68f, y + .25f),
                                border(x + .46f, y - 1.1f), border(x - .55f, y - .74f),
                                stoneColors[1][(i + j + 11) % 9].copy(alpha = early))
                        }
                    }
                    for ((i, stone) in rubble.withIndex()) {
                        val foot = project(stone.x, stone.y)
                        val r = scale * (.08f + (i % 7) * .045f)
                        drawCircle(shadow.copy(alpha = early * .52f), r, foot + Offset(r, r * .5f))
                        val left = foot - Offset(r, 0f)
                        val right = foot + Offset(r * 1.25f, r * .17f)
                        val crest = foot - Offset(r * .25f, r * (1f + (i % 3) * .24f))
                        quad(left, crest, right, foot + Offset(0f, r * .4f),
                            stoneColors[0][i % 9].copy(alpha = early))
                        quad(left, crest, foot, foot, stoneColors[1][i % 9].copy(alpha = early))
                    }
                }
                val settlement = progress((t - 6.25f) / 1.8f) * (1f - progress(t - 11.6f))
                if (settlement > 0f) {
                    for (i in 0 until 10) {
                        val a = i * 2.4f
                        val foot = project(28f * cos(a), 28f * sin(a))
                        val crown = foot + Offset(scale * sin(a), -scale * 5f * forward * settlement)
                        drawLine(granite, foot, crown, scale * .34f)
                        for (j in -4..4) {
                            val spread = j * scale * .55f * settlement
                            path.reset()
                            path.moveTo(crown.x, crown.y)
                            path.quadraticTo(crown.x + spread * .65f, crown.y - scale * (1.6f - abs(j)*.12f),
                                crown.x + spread, crown.y + scale * (j % 3) * .53f)
                            drawPath(path, if (j % 2 == 0) Color(0xFF45502C) else Color(0xFF858048),
                                style = Stroke(scale * .31f))
                        }
                    }
                }
                if (early > 0f) {
                    // Low woven shelters with slack between poles, pegged ropes and a dark opening.
                    fun tent(x: Float, y: Float, width: Float, turn: Float) {
                        val u = cos(turn)
                        val v = sin(turn)
                        fun at(a: Float, b: Float, z: Float) =
                            project(x + u*a - v*b, y + v*a + u*b, z * early)
                        val shade = recess.copy(alpha = .52f * early)
                        val wool = granite.copy(alpha = early)
                        val edge = limestone.copy(alpha = early)
                        quad(at(-width,-2f,0f), at(width,-2f,0f), at(width+3f,1f,0f), at(-width,2f,0f), shade)
                        quad(at(-width,0f,0f), at(width,0f,0f), at(width,0f,2f), at(-width,0f,2f), shade)
                        for (i in 0..3) {
                            val a = width * (i * .5f - 1f)
                            val b = a + width * .5f
                            val h1 = if (i % 2 == 0) 2.4f else 2.02f
                            val h2 = 4.42f - h1
                            for (side in 1 downTo -1 step 2) {
                                val flap = side * 2.5f
                                quad(at(a,0f,h1), at(b,0f,h2), at(b,flap,h2-1.28f), at(a,flap,h1-1.28f),
                                    if (side == 1 || i % 2 == 0) wool else dark.copy(alpha = early))
                                drawLine(edge, at(a,0f,h1), at(a,flap,h1-1.28f), .08f * scale)
                            }
                        }
                        for (side in -1..1 step 2) {
                            val a = width * side
                            drawLine(wool, at(a,0f,0f), at(a,0f,2.65f), scale * .13f)
                            drawLine(wool, at(a,0f,2.4f), at(a*1.55f,-2.7f,0f), scale * .06f)
                            drawLine(wool, at(a,-2.5f,1.12f), at(a*.9f,-3.3f,0f), scale * .06f)
                        }
                    }
                    // The distant camp belongs to the baked riverbank. Keep it behind the
                    // sanctuary and on the sand even when the user orbits the stone walls.
                    fun shelter(across: Float, along: Float, width: Float, bearing: Float) {
                        tent(across*co + along*si, along*co - across*si, width, bearing - angle)
                    }
                    shelter(-12.8f, 24f, 3.1f, .22f)
                    shelter(9.5f, 31f, 3.7f, -.26f)
                }
                val cranes = progress(t - 23f) * (1f - progress((t - 29f) / 2f))
                if (cranes > 0f) {
                    for (i in 0..2) {
                        val foot = project(55f - i*42f, 55f - i*9f)
                        val hub = foot - Offset(0f, scale * (28f + i * 6f) * cranes)
                        val tip = hub + Offset(scale * 19f * cos(t + i), 0f)
                        val jib = hub - Offset(0f, scale * 4f * cranes)
                        val rear = hub - (tip - hub) * .32f
                        drawLine(trim, foot, jib, 1.4f * unit)
                        drawLine(granite, rear, jib, .6f * unit)
                        drawLine(granite, jib, tip, .6f * unit)
                        for (j in 0..11) {
                            val node = foot + (hub - foot) * (j / 12f)
                            drawLine(trim, node, node + Offset(1.4f * scale, 0f), .65f * unit)
                        }
                        drawLine(trim, foot + Offset(1.4f * scale, 0f), hub + Offset(1.4f * scale, 0f), unit)
                        drawLine(granite, hub - (tip - hub) * .32f, tip, unit)
                        drawLine(granite, tip, tip + Offset(0f, scale * 8f), .5f * unit)
                    }
                }
            }
            val people = (progress((t - 2f) / 3f) * 11 + progress((t - 6) / 3) * 65 + court * 105
                - modern * 90 + progress((t - 26f) / 3.2f) * 550).toInt()
            val walking = timeline.walkingSeconds
            for (i in 0 until people) {
                val point = pilgrimPosition(i, walking, modern, ottoman)
                feet[i] = if (point.isSpecified) project(point.x, point.y).packedValue else Offset.Unspecified.packedValue
            }
            val zoom = camera.zoom
            val offset = Offset(camera.offsetX * w, camera.offsetY * h)
            fun drawWalkers(inFront: Boolean) {
                if (people == 0) return
                shadows.rewind()
                legs.rewind()
                robes.forEach { it.rewind() }
                folds.rewind()
                heads.rewind()
                val detail = scale * zoom > 2.6f
                for (i in 0 until people) {
                    val foot = Offset(feet[i])
                    if (!foot.isSpecified || (foot.y > center.y) != inFront) continue
                    val height = scale * (1.46f + (i % 5) * .065f + .26f * early)
                    val gait = walking * (4.3f + (i % 13) * .12f) + i * 2.4f
                    val step = sin(gait)
                    val shoulder = foot - Offset(step * scale * .045f,
                        height * .78f * forward + abs(step) * scale * .052f)
                    val halfWidth = Offset(scale * (.23f + .07f * early), 0f)
                    val hem = foot - Offset(0f, height * .1f * forward)
                    shadows.segment(foot, foot + Offset(height * .68f, height * .32f))
                    if (detail) {
                        // A tangent to the projected orbit keeps the stride aligned through camera turns.
                        val tangent = Offset(foot.y - center.y, -(foot.x - center.x) * up * up)
                        val stride = tangent * (step * scale * .21f / tangent.getDistance().coerceAtLeast(.01f))
                        val knee = foot - Offset(0f, height * .28f * forward)
                        legs.segment(knee, foot - stride)
                        legs.segment(knee, foot + stride)
                        folds.segment(hem + halfWidth * .48f, shoulder + halfWidth * .4f)
                    }
                    val robe = robes[min(i % 4, 2)]
                    robe.segment(hem - halfWidth, hem + halfWidth)
                    robe.lineTo(shoulder.x + halfWidth.x * .76f, shoulder.y)
                    robe.lineTo(shoulder.x - halfWidth.x * .76f, shoulder.y)
                    robe.close()
                    val head = shoulder - Offset(0f, scale * (.14f + .04f * early) * forward)
                    heads.segment(head, head + Offset(0f, .02f * scale))
                }
                drawPath(shadows, shadow, style = Stroke(scale * .42f, cap = StrokeCap.Round))
                if (detail) drawPath(legs, recess, style = Stroke(scale * .13f, cap = StrokeCap.Round))
                robes.forEachIndexed { i, robe -> drawPath(robe, fabrics[i]) }
                if (detail) drawPath(folds, shadow, style = Stroke(scale * .16f))
                drawPath(heads, granite, style = Stroke(scale * (.33f + early * .09f), cap = StrokeCap.Round))
            }
            // The four walls share one expanded footprint. Each pass starts at
            // a corner and follows the two adjacent walls to the shared end posts.
            fun DrawScope.scaffold(corner: Offset, a: Offset, b: Offset, rise: Offset, front: Boolean) {
                fun outer(point: Offset) = center + (point - center) * 1.23f
                val start = outer(corner)
                val pole = rise * (1.09f * work)
                val timber = lerp(granite, limestone, .42f)
                val thickness = .26f * scale
                for (side in 0..1) {
                    val end = if (side == 0) a else b
                    val span = outer(end) - start
                    val bay = span / 6f
                    // Erect each course at a fixed elevation as the uprights grow.
                    for (level in 1..4) {
                        val fraction = level * .245f
                        val amount = progress((work - fraction + .07f) / .09f)
                        if (amount <= 0f) break
                        val lift = rise * fraction
                        val rail = start + lift
                        val inner = corner + lift
                        quad(rail, rail + span, end + lift, inner, timber.copy(alpha = amount))
                        drawLine(limestone.copy(alpha = amount), rail, rail + span, thickness)
                        for (j in 0 until 6 step 2) {
                            val foot = rail + bay * j.toFloat() - rise * .245f
                            drawLine(timber.copy(alpha = amount), foot, rail + bay * (j + 1f), thickness * .58f)
                        }
                    }
                    // Shared side posts belong to the front pass, including at grazing angles.
                    val last = if (front) 6 else 5
                    for (j in 1..last) {
                        val foot = start + bay * j.toFloat()
                        drawLine(timber, foot, foot + pole, thickness, StrokeCap.Round)
                    }
                }
                drawLine(timber, start, start + pole, thickness * 1.2f, StrokeCap.Round)
            }

            fun DrawScope.drawBuildings(start: Int, end: Int) {
                for (index in start until end) {
                    val b = buildings[index]
                    val tower = b.kind == 'C' || b.kind == 'W'
                    if (t <= b.birth) continue
                    val gallery = b.kind == 'G'
                    val arcade = b.kind == 'A' || gallery
                    val minaret = b.kind == 'T'
                    val extent = max(abs(b.x), abs(b.y))
                    val corner = if (modern > 0f && (arcade || minaret)) {
                        progress((min(abs(b.x), abs(b.y)) / extent - .5f) * 2f)
                    } else 0f
                    val expansion = when {
                        minaret && extent > 60f -> 1.07f
                        minaret -> 1f - .13f * ottoman + modern * .19f
                        gallery -> 1f + modern * (.30f - .22f * corner)
                        arcade -> 1f + modern * (.19f - .20f * corner)
                        else -> 1f
                    }
                    // Keep the ground contact of the farthest house on the plain.
                    // Project its whole footprint and height together toward the vanishing point.
                    val distant = b.kind == 'D'
                    val house = distant || b.kind == 'H' || b.kind == 'V' || b.kind == 'W'
                    val depth = (b.x * si + b.y * co) * up * scale
                    val limit = (center.y - h * (.60f - liftAtTown)).coerceAtLeast(1f)
                    val perspective = if (house && depth > 0f) {
                        val d = depth / limit
                        1f / sqrt(1f + d*d)
                    } else 1f
                    val base = project(b.x * expansion * perspective, b.y * expansion * perspective)
                    val visibility = when (b.kind) {
                        'V' -> 1f - progress((t - 11f) / 1.4f)
                        'H' -> progress((extent - 40f - 12f * ottoman - 29f * modern) / 6f)
                        else -> 1f
                    }
                    val birth = if (house) max(6.25f + b.shade * .11f, b.birth) else b.birth
                    val grown = progress((t-birth)/1.8f) * visibility
                    if (grown<=0) continue
                    if (base.x !in -42f*unit..w+42f*unit || base.y > h*.96f) continue
                    val kaaba = b.kind=='K'
                    // Lower nearby towers when they cross the sightline to the Kaaba.
                    val clearance = if (tower && base.y > center.y) {
                        progress((abs(base.x - center.x) / scale - 13f) / 12f)
                    } else 1f
                    val roof = b.height * grown * when {
                        b.kind == 'C' -> 93f / b.height * (.24f + .76f * clearance)
                        tower -> .24f + .76f * clearance
                        kaaba -> 1f - .19f * early
                        arcade -> 1f + modern + .27f * ottoman
                        minaret -> 1f + .35f * modern - .12f * ottoman
                        b.kind == 'H' -> 1f + .46f * ottoman + modern * (.32f + .16f * b.shade)
                        else -> 1f
                    }
                    val rise = Offset(0f, -roof*scale*forward*perspective)
                    val dx = (project(b.width*expansion*perspective*.5f,0f)-center)*if(si>=0) 1f else -1f
                    val dy = (project(0f,b.depth*expansion*perspective*.5f)-center)*if(co>=0) 1f else -1f
                    val near = base-dx-dy
                    val sideA = base+dx-dy
                    val sideB = base-dx+dy
                    val far = base+dx+dy
                    val cast = Offset(scale * roof * (.68f + .23f * early), scale * roof * (.32f + .17f * early)) * perspective
                    // Cull off-screen streets after allowing for roofs and long evening shadows.
                    if (!kaaba && !tower && !minaret) {
                        val margin = (abs(dx.x) + abs(dy.x) + 3f * unit) * zoom
                        val x = base.x * zoom + offset.x
                        if (x > w + margin || x + cast.x * zoom < -margin) continue
                    }
                    if (distant) {
                        val clay = lerp(brown[b.shade], Color(0xFF31303B), dusk)
                        quad(near, sideA, sideA + rise, near + rise, lerp(clay, granite, .33f))
                        quad(near, sideB, sideB + rise, near + rise, lerp(clay, dark, .52f))
                        quad(near + rise, sideA + rise, far + rise, sideB + rise, clay)
                        if (grown > .7f) drawCircle(if (dusk > .5f) windows else recess,
                            .55f * scale * perspective, near + dx + rise * .61f)
                        continue
                    }
                    if (kaaba && early > 0f) {
                        // Cast a single silhouette rather than overlapping translucent wall shadows.
                        val reach = cast * (1f - .15f * early)
                        path.rewind()
                        path.moveTo(near.x, near.y)
                        for (corner in listOf(near + reach, sideA + reach, far + reach, far, sideA)) {
                            path.lineTo(corner.x, corner.y)
                        }
                        path.close()
                        drawPath(path, recess.copy(alpha = .36f + .26f * early))
                    } else {
                        quad(sideA,near,near+cast,sideA+cast,shadow)
                        quad(sideB,near,near+cast,sideB+cast,shadow)
                    }
                    if (b.kind == 'C') {
                        val closeUp = progress((base.y - center.y) / (scale * 26f)) * finalApproach
                        clockTower(base, angle, elevation, scale * (1f + .76f * closeUp), grown * (.24f + .76f * clearance), darkness, towerMinute.value)
                        continue
                    }
                    // Draw the two far spans first so the masonry hides their lower levels.
                    if (kaaba && work > 0f) scaffold(far, sideA, sideB, rise, front = false)
                    val cloth = progress((t - 12.8f) / .7f)
                    val wall = when {
                        kaaba -> lerp(dark,Color(0xFF131419),cloth)
                        tower -> lerp(glass, Color(0xFF192033), dusk)
                        arcade || minaret -> lerp(brown[b.shade], lit, modern)
                        else -> lerp(lerp(brown[b.shade], slate, modern * .48f), Color(0xFF33303C), dusk)
                    }
                    for (face in 0..1) {
                        val end = if (face==0) sideA else sideB
                        val shade = if(face==0) .19f else .46f
                        val surface = if (kaaba) lerp(wall,Color.Black,shade) else lerp(wall,dark,shade)
                        quad(near,end,end+rise,near+rise,surface)
                        val edge = end-near
                        if (abs(edge.x)<unit) continue
                        if (kaaba && cloth < 1f) {
                            // The entrance belongs to the south-facing wall of the model.
                            val side = if (face == 0) { if (co >= 0) 0 else 2 } else if (si >= 0) 1 else 3
                            val reverse = if (face == 0) si < 0 else co < 0
                            val origin = if (reverse) end else near
                            val span = if (reverse) -edge else edge
                            val opacity = 1f - cloth
                            val levels = grown * COURSES
                            fun point(x: Float, row: Float) = origin + span * x + rise * (row / levels)
                            for (stone in masonry[side]) {
                                if (stone.low >= levels) break
                                val vertices = stone.vertices
                                path.reset()
                                var highest = 0
                                for (i in vertices.indices) {
                                    val vertex = vertices[i]
                                    val p = point(vertex.x, min(levels, vertex.y))
                                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                                    if (vertex.y > vertices[highest].y) highest = i
                                }
                                path.close()
                                drawPath(path, stoneColors[face][stone.tint].copy(alpha = opacity))
                                // A chipped upper face catches the light. Its slope follows the actual stone.
                                val centerStone = stone.middle
                                val peak = vertices[highest]
                                val before = vertices[(highest + vertices.size - 2) % vertices.size]
                                val after = vertices[(highest + 2) % vertices.size]
                                quad(point(before.x, min(levels, before.y)), point(peak.x, min(levels, peak.y)),
                                    point(after.x, min(levels, after.y)),
                                    point(centerStone.x, min(levels, centerStone.y)),
                                    limestone.copy(alpha = opacity * if (face == 0) .24f else .49f))
                            }
                            if (side == 0) {
                                fun panel(l: Float, r: Float, low: Float, high: Float, color: Color) {
                                    if (levels <= low) return
                                    val top = min(levels, high)
                                    quad(point(l,low), point(r,low), point(r,top), point(l,top), color.copy(alpha = opacity))
                                }
                                for (i in 0..2) {
                                    val y = -7f - i * .69f
                                    val z = (.61f - i * .2f) * grown
                                    val half = 1.43f + i * .16f
                                    quad(project(-half, y, z), project(half, y, z),
                                        project(half, y - .64f, z), project(-half, y - .64f, z),
                                        stoneColors[1][5 - i].copy(alpha = opacity))
                                }
                                panel(.39f, .61f, 0f, 5f, granite)
                                panel(.416f, .584f, 0f, 4.7f, recess)
                                panel(.39f, .416f, 0f, 4.7f, stoneColors[0][6])
                                panel(.365f, .635f, 4.7f, 5.38f, stoneColors[0][7])
                                if (t > 6f) {
                                    val timber = opacity * progress(t - 6f)
                                    for (plank in 0..4) {
                                        val x = .425f + .031f * plank
                                        drawLine(earth.copy(alpha = timber * .54f), point(x, .25f), point(x, 4.6f), .95f * unit)
                                    }
                                    drawCircle(trim.copy(alpha = timber), unit, point(.55f, 2.1f))
                                }
                            }
                        }

                        if (kaaba) {
                            val gold = trim.copy(alpha=cloth)
                            if (ottoman > 0f) {
                                for (panel in 0..5) {
                                    val a = near + edge * (.04f + panel * .16f) + rise * .62f
                                    val bEnd = a + edge * .095f
                                    quad(a, bEnd, bEnd + rise * .067f, a + rise * .067f, trim.copy(alpha = .82f * ottoman))
                                }
                                drawLine(trim.copy(alpha = ottoman), near + rise * .08f, end + rise * .08f, unit)
                            }
                            quad(near+rise*.72f,end+rise*.72f,end+rise*.81f,near+rise*.81f,gold)
                            if (face == 0 && co >= 0) {
                                val door = near + edge * (.41f - .2f * cloth * sign(si)) + rise * (.1f * cloth)
                                quad(door,door+edge*.18f,door+edge*.18f+rise*.39f,door+rise*.39f,gold)
                            }
                        } else if (tower) {
                            for (j in 1..5) {
                                val start = near + edge * (j / 6f)
                                drawLine(lerp(marble, slate, dusk), start, start + rise, .75f * unit)
                            }
                            for (j in 1..7) {
                                val start = near + rise * (j / 8f)
                                drawLine(if (j == 7) lit else slate, start, start + edge, unit)
                            }
                        } else if (arcade) {
                            // Split each Ottoman bay into two open galleries as the upper floor grows.
                            val lower = 1f - .5f * modern
                            for (tier in 0..1) {
                                if (tier == 1 && modern == 0f) break
                                val floor = if (tier == 0) near else near + rise * lower
                                val height = rise * (if (tier == 0) lower else 1f - lower)
                                val left = floor + edge * .12f
                                val right = floor + edge * .88f
                                val spring = height * .51f
                                val peak = floor + edge * .5f + height * 1.12f
                                path.rewind()
                                path.moveTo(left.x, left.y)
                                path.lineTo(left.x, left.y + spring.y)
                                path.quadraticTo(peak.x, peak.y, right.x, right.y + spring.y)
                                path.lineTo(right.x, right.y)
                                path.close()
                                drawPath(path, lerp(recess, Color(0xFFB06929), dusk * .78f))
                                drawPath(path, limestone, style = Stroke(.63f * unit))
                                val rail = floor + height * .9f
                                drawLine(lit, rail, rail + edge, unit)
                                if (dusk > 0f) drawCircle(windows.copy(alpha = dusk), unit,
                                    floor + edge * .5f + height * .56f)
                            }
                        } else if (minaret) {
                            val slit = near + edge * .41f + rise * .52f
                            quad(slit, slit + edge * .18f, slit + edge * .18f + rise * .16f, slit + rise * .16f, recess)
                            drawLine(sand, near, near + rise, unit)
                        } else if (abs(edge.x)>unit*5) {
                            val door = near + edge * .15f
                            quad(door, door+edge*.18f, door+edge*.18f+rise*.34f, door+rise*.34f, granite)
                            for (j in 1..2) {
                                val start = near+edge*(.32f*j)+rise*.44f
                                quad(start,start+edge*.13f,start+edge*.13f+rise*.26f,start+rise*.26f,windows)
                            }
                        }
                    }
                    quad(near+rise,sideA+rise,far+rise,sideB+rise,if (kaaba) lerp(earth, marble, cloth) else wall)
                    if (house && !tower && grown > .5f) {
                        val rim = rise * .09f
                        val ledge = near + rise
                        quad(ledge, sideA+rise, sideA+rise+rim, ledge+rim, wall)
                        quad(ledge, sideB+rise, sideB+rise+rim, ledge+rim, lerp(wall, granite, .35f))
                        drawLine(sand, ledge+rim, sideA+rise+rim, .46f*unit)
                        drawLine(sand, ledge+rim, sideB+rise+rim, .46f*unit)
                    }
                    if (kaaba && t >= 6f && t < 13.5f) {
                        val wood = progress((t - 6f) / 1.1f) * (1f - cloth)
                        val a = near + rise
                        val along = sideA - near
                        val across = sideB - near
                        for (j in 1..13) {
                            val start = a + across * (j / 14f)
                            drawLine(granite.copy(alpha = .56f * wood), start, start + along, unit * .72f)
                        }
                        for (edge in listOf(along, across)) {
                            val shift = if (edge == along) across else along
                            drawLine(granite.copy(alpha = wood), a, a + edge, 2.2f * unit)
                            drawLine(limestone.copy(alpha = wood), a + shift, a + shift + edge, 2f * unit)
                        }
                    }
                    if (b.kind == 'V' || (b.kind == 'H' && modern < 1f)) {
                        val shade = granite.copy(alpha = .48f * (1f - modern))
                        drawLine(shade, near + rise, sideA + rise, unit)
                        drawLine(shade, near + rise, sideB + rise, unit)
                        val hatch = base + rise + dx * .25f
                        quad(hatch, hatch + dx * .44f, hatch + (dx + dy) * .44f, hatch + dy * .44f, shade)
                    }
                    if (kaaba && ottoman > 0f) {
                        val roofCenter = base + rise
                        quad(roofCenter - dx - dy, roofCenter + dx - dy, roofCenter + dx + dy, roofCenter - dx + dy,
                            marble.copy(alpha = ottoman))
                        for (corner in listOf(dx, -dx, dy, -dy)) {
                            val tangent = if (corner == dx || corner == -dx) dy else dx
                            val a = roofCenter + corner - tangent
                            drawLine(granite.copy(alpha = ottoman), a, a + tangent * 2f, 2f * unit)
                        }
                    }
                    if (kaaba && t < 7.1f) {
                        // Project the inner wall and segmented coping from the same footprint as the exterior.
                        val open = 1f - progress((t - 6f) / 1.1f)
                        val top = base + rise
                        val corners = listOf(near, sideA, far, sideB)
                        val rim = corners.map { top + (it - base) * .79f }
                        quad(rim[0], rim[1], rim[2], rim[3], recess.copy(alpha = open))
                        val depth = rise * -.23f
                        for (i in 0..3) {
                            val j = (i + 1) % 4
                            if (i == 1 || i == 2) {
                                // Keep the seam inside the opening, even at a grazing angle.
                                val inset = Offset(0f, min(depth.y, (rim[0].y - rim[2].y) * .17f))
                                quad(rim[i], rim[j], rim[j] + inset, rim[i] + inset, granite.copy(alpha = open * .7f))
                            }
                            val first = corners[i] - base
                            val edge = corners[j] - corners[i]
                            // Unequal capstones with a broken skyline, fixed to each physical wall.
                            val reverse = (if (i % 2 == 0) si < 0 else co < 0) != (i > 1)
                            val start = if (reverse) first + edge else first
                            val span = if (reverse) -edge else edge
                            val side = if (i % 2 == 0) {
                                if ((co >= 0) != (i == 2)) 0 else 2
                            } else if ((si >= 0) != (i == 1)) 1 else 3
                            for (rock in coping[side]) {
                                fun foot(v: Offset) = top + (start + span * v.x) * (1f - .21f * v.y)
                                val middle = foot(rock.outline[0] * .5f + rock.outline[4] * .5f)
                                val crown = middle + rise * ((rock.heights[0] + .012f) * open)
                                for (k in rock.outline.indices) {
                                    val next = (k + 1) % rock.outline.size
                                    val a = foot(rock.outline[k])
                                    val b = foot(rock.outline[next])
                                    val c = b + rise * (rock.heights[next] * open)
                                    val d = a + rise * (rock.heights[k] * open)
                                    val cross = (b.x - a.x) * (middle.y - a.y) - (b.y - a.y) * (middle.x - a.x)
                                    if (cross * (b.x - a.x) < 0f) {
                                        quad(a, b, c, d, stoneColors[0][rock.tint].copy(alpha = open))
                                    }
                                    val light = ((k + rock.tint) % 4) * .105f
                                    quad(d, c, crown, crown,
                                        lerp(stoneColors[1][rock.tint], limestone, light).copy(alpha = open))
                                }
                            }
                        }
                    }

                    if (kaaba && work > 0f) {
                        scaffold(near, sideA, sideB, rise, front = true)
                        for (i in 0..17) {
                            val plume = center + Offset(sin(i * 2.4f + t) * 17f, cos(i + t * 2f) * 4f) * scale
                            drawCircle(sand.copy(alpha = .082f * work), scale * (2f + i % 4), plume)
                        }
                    }
                    if (arcade) {
                        val r = scale * b.width * .415f * progress((t - 16.8f) / 1.8f)
                        if (r > 0f) {
                            val cap = base + rise
                            val height = r * (.82f + .18f * forward)
                            drawOval(shadow, cap - Offset(r, r * up), Size(r * 2.3f, r * up * 2f))
                            drawOval(slate, cap - Offset(r, height), Size(r * 2f, height + r * up))
                            for (rib in -4..4) {
                                val x = rib * .22f
                                val end = cap + Offset(x * r, r * up * sqrt(1f - x * x))
                                path.reset()
                                path.moveTo(cap.x, cap.y - height)
                                path.quadraticTo(cap.x + x * r * 1.36f, cap.y - height * .8f, end.x, end.y)
                                drawPath(path, if (rib < 0) marble.copy(alpha = .54f) else shadow, style = Stroke(.55f * unit))
                            }
                            drawCircle(trim, .72f * unit, cap - Offset(0f,height))
                        }
                    }
                    if (minaret) {
                        val r = scale * b.width * .49f * grown
                        val summit = base + rise
                        for (j in 1..2) {
                            val ledge = base + rise * (if (j == 1) .39f else .82f)
                            drawOval(granite, ledge - Offset(1.6f*r, .29f*r), Size(3.2f*r, 1.1f*r))
                            drawOval(sand, ledge - Offset(1.6f*r, .55f*r), Size(3.2f*r, 1.1f*r))
                            for (k in -3..3) {
                                val rail = ledge + Offset(k*.42f*r, .25f*r)
                                drawLine(limestone, rail, rail - Offset(0f,.62f*r), .85f*unit)
                            }
                        }
                        val apex = summit - Offset(0f, 3.35f * r * forward)
                        val rim = Offset(1.15f * r, 0f)
                        drawOval(granite, summit - Offset(r, r*up), Size(r*2f, r*up*2f))
                        quad(summit - rim, summit, apex, apex, slate)
                        quad(summit, summit + rim, apex, apex, recess)
                        drawLine(trim, apex, apex - Offset(0f, .58f*r), .75f*unit)
                        drawCircle(trim, .14f*r, apex - Offset(0f, .58f*r))
                    }
                }
            }

            // A moving camera draws directly. Only rasterize once the same view
            // has been requested twice, so dragging never builds transient bitmaps.
            val view = CityView(t, angle, elevation, towerMinute.value, zoom, offset)
            val stationary = !timeline.playing && previous == view
            previous = view
            if (!stationary) {
                planes.fill(null)
                buildings.sortWith { a, b -> (b.x * si + b.y * co).compareTo(a.x * si + a.y * co) }
            }
            val split = buildings.indexOfFirst { it.kind == 'K' } + 1
            fun DrawScope.plane(index: Int, render: DrawScope.() -> Unit) {
                if (!stationary) {
                    render()
                    return
                }
                val image = planes[index] ?: ImageBitmap(pixels.width, pixels.height).also { bitmap ->
                    CanvasDrawScope().draw(this, layoutDirection, Canvas(bitmap), size) {
                        scale(ratio, ratio, Offset.Zero) {
                            translate(offset.x, offset.y) {
                                scale(zoom, zoom, Offset.Zero) { render() }
                            }
                        }
                    }
                    planes[index] = bitmap
                }
                // The outer layer already applies the camera. Undo it for viewport-sized images.
                scale(1f / zoom, 1f / zoom, Offset.Zero) {
                    translate(-offset.x, -offset.y) { drawImage(image, dstSize = frame) }
                }
            }
            // Low semicircular wall on the north side, hidden by the Kaaba on the reverse shot.
            fun DrawScope.hijr() {
                if (court <= 0f) return
                path.rewind()
                for (j in 0..28) {
                    val a = .16f + j * (PI.toFloat() - .32f) / 28f
                    val p = project(cos(a) * 5.8f, 8f + sin(a) * 4f)
                    if (j == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                drawPath(path, granite, style = Stroke(scale * court * 1.5f))
                translate(0f, -scale * court * forward) {
                    drawPath(path, marble, style = Stroke(scale * court * 1.3f))
                }
            }
            plane(0) {
                drawGround()
                if (co >= 0f) hijr()
            }
            drawWalkers(inFront = false)
            plane(1) {
                drawBuildings(0, split)
                if (co < 0f) hijr()
            }
            drawWalkers(inFront = true)
            if (t in 2.8f..8.2f) {
                val crossing = (t - 2.8f) / 5.4f
                val visibility = progress(crossing * 6f) * progress((1f - crossing) * 6f)
                for (i in 0..2) {
                    val x = 20f - 48f * crossing + 4.8f * i
                    val foot = center + Offset(x, up * (16f + sin(x * .19f))) * scale
                    translate(foot.x, foot.y) {
                        scale(scale, scale, Offset.Zero) {
                            drawCamel(t * 5f - i * 1.7f, granite, visibility)
                        }
                    }
                }
            }
            // Construction dust starts at ground level and trails the bend of the wadi.
            if (t in 1.25f..3.5f || t in 11.8f..13.6f) {
                val age = if (t < 4f) (t - 1.25f) / 2.25f else (t - 11.8f) / 1.8f
                val plume = Brush.radialGradient(listOf(sand, sand.copy(alpha = 0f)), Offset.Zero, scale * (4f + age * 3f))
                val opacity = sin(age * PI.toFloat()).coerceAtLeast(0f) * .17f
                for (i in 0 until 34) {
                    val a = 2.5f + 3.5f * age + sin(i * 4.3f) * .84f
                    val r = 10f + i % 6 + 8f * age
                    val p = project(cos(a)*r, sin(a)*r, age*(i % 7))
                    translate(p.x, p.y) {
                        drawCircle(plume, scale * 7f, Offset.Zero, alpha = opacity)
                    }
                }
            }
            plane(2) { drawBuildings(split, buildings.size) }
        }
    }

// The two visible elevations share a corner. Project every dial mark in facade
// coordinates so that the clock foreshortens and disappears on edge-on walls.
private fun DrawScope.clockTower(
    base: Offset, angle: Float, pitch: Float, scale: Float, growth: Float, dusk: Float, minute: Int,
) {
    if (growth < .002f) return
    val facing = angle - .72f
    val s = sin(facing)
    val c = cos(facing)
    val x = Offset(c, -s * sin(pitch)) * (scale * if (s >= 0f) 1f else -1f)
    val y = Offset(-s, -c * sin(pitch)) * (scale * if (c >= 0f) 1f else -1f)
    val vertical = Offset(0f, -scale * cos(pitch) * growth)
    val bronze = lerp(Color(0xFF916F45), Color(0xFFECBD67), dusk)
    val stone = lerp(Color(0xFFD4BC94), Color(0xFF72665D), dusk)
    val recess = Color(0xFF101B22)
    val glass = lerp(Color(0xFF456064), Color(0xFF202732), dusk)
    val emerald = lerp(Color(0xFF305853), Color(0xFF157456), dusk)
    val light = lerp(Color(0xFFFFEFD2), Color(0xFFAAF1C2), dusk)
    val path = Path()
    fun panel(a: Offset, b: Offset, c: Offset, d: Offset, color: Color) {
        path.reset()
        path.moveTo(a.x, a.y)
        path.lineTo(b.x, b.y)
        path.lineTo(c.x, c.y)
        path.lineTo(d.x, d.y)
        path.close()
        drawPath(path, color)
    }
    fun stage(bottom: Float, top: Float, half: Float, widthAtTop: Float, color: Color) {
        val low = base + vertical * bottom
        val high = base + vertical * top
        val corner = -x - y
        val edge = x - y
        panel(low + corner * half, low + edge * half, high + edge * widthAtTop,
            high + corner * widthAtTop, color)
        panel(low + corner * half, low - edge * half, high - edge * widthAtTop,
            high + corner * widthAtTop, lerp(color, recess, .36f))
        panel(high + corner * widthAtTop, high + edge * widthAtTop,
            high - corner * widthAtTop, high - edge * widthAtTop, color)
    }
    stage(0f, 35f, 10f, 10f, glass)
    for (axis in listOf(x, y)) {
        val start = base - (x + y) * 10f
        for (i in 0..10) {
            val a = start + axis * (i * 2f)
            drawLine(stone, a, a + vertical * 35f, scale * if (i % 5 == 0) .8f else .32f)
        }
        for (floor in 1..9) {
            val a = start + vertical * (3.5f * floor)
            drawLine(recess, a, a + axis * 20f, scale * .36f)
        }
    }
    stage(35f, 37f, 10.5f, 10.5f, bronze)
    stage(37f, 44f, 10f, 7.6f, stone)
    stage(44f, 49f, 7.6f, 7.6f, glass)
    stage(49f, 51f, 7.6f, 9.5f, bronze)
    stage(51f, 69f, 9.5f, 9.5f, recess)
    for (axis in listOf(x, y)) {
        if (abs(axis.x) < scale * .085f) continue
        val other = if (axis == x) y else x
        val center = base + vertical * 60f - other * 9.5f
        val right = if (axis.x < 0f) -axis else axis
        fun face(u: Float, v: Float) = center + right * u + vertical * v
        panel(face(-8.9f,-8.7f), face(8.9f,-8.7f), face(8.9f,8.7f), face(-8.9f,8.7f), emerald)
        fun disk(radius: Float, color: Color) {
            path.reset()
            for (i in 0 until 48) {
                val a = i * PI.toFloat() / 24f
                val p = face(radius * cos(a), radius * sin(a))
                if (i == 0) path.moveTo(p.x,p.y) else path.lineTo(p.x,p.y)
            }
            path.close()
            drawPath(path, color)
        }
        disk(8.2f, bronze)
        disk(7.6f, recess)
        disk(7f, light)
        for (hour in 0..11) {
            val a = hour * PI.toFloat() / 6f
            val ray = right * cos(a) + vertical * sin(a)
            drawLine(recess, center + ray * 5.6f, center + ray * 6.8f, scale * .6f)
        }
        val short = clockHand(minute / 720f, 4.1f)
        val long = clockHand((minute % 60) / 60f, 5.7f)
        drawLine(recess, center, face(short.x, short.y), scale * .96f, StrokeCap.Round)
        drawLine(recess, center, face(long.x, long.y), scale * .68f, StrokeCap.Round)
    }
    stage(69f, 70f, 9.7f, 9.7f, bronze)
    stage(70f, 75f, 9f, 5.4f, emerald)
    stage(75f, 76f, 5.7f, 5.7f, bronze)
    stage(76f, 85f, 5.2f, 1.5f, emerald)
    stage(85f, 93f, 1.5f, .35f, bronze)
    val radius = scale * 2.4f * growth
    val top = base + vertical * 93f - Offset(0f, radius)
    drawArc(bronze, -42f, 264f, false, top - Offset(radius, radius),
        Size(2f * radius, 2f * radius), style = Stroke(radius * .42f))
}

private fun DrawScope.drawCamel(phase: Float, color: Color, opacity: Float) {
    val hide = color.copy(alpha = opacity)
    drawLine(color.copy(alpha = opacity * .38f), Offset(-.7f, 0f), Offset(2f, 1f), .66f, StrokeCap.Round)
    for (leg in 0..3) {
        val stride = sin(phase + leg * 1.57f)
        val x = if (leg < 2) -.68f else .68f
        val knee = Offset(x + stride * .17f, -.54f)
        val hoof = Offset(x + stride * .42f, -.16f * max(0f, cos(phase + leg * 1.57f)))
        drawLine(hide, Offset(x, -1.35f), knee, .18f)
        drawLine(hide, knee, hoof, .13f)
    }
    val body = Path().apply {
        moveTo(-1.86f, -2.1f)
        cubicTo(-1.12f, -2.6f, -1.42f, -1.37f, -.74f, -1.62f)
        cubicTo(-.25f, -1.65f, -.43f, -2.5f, .27f, -1.87f)
        cubicTo(.61f, -1.53f, 1.03f, -1.88f, .88f, -1.12f)
        quadraticTo(-.7f, -.75f, -1.12f, -1.38f)
        lineTo(-1.48f, -1.96f)
        lineTo(-1.86f, -1.96f)
        close()
    }
    drawPath(body, hide)
    drawLine(hide, Offset(.78f, -1.5f), Offset(1.12f, -.65f), .09f)
    drawLine(Color(0xFFAB572B).copy(alpha = opacity), Offset(-.4f, -1.62f), Offset(.43f, -1.62f), .43f)
}
