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
        val width = 10f
        val height = COURSES.toFloat()
        val seeds = mutableListOf<Offset>()
        repeat(1300) {
            val candidate = Offset(random.nextFloat() * width, random.nextFloat() * height)
            val spacing = .46f + random.nextFloat() * .54f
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
                        val point = center + (a + (b - a) * f - center) * (.87f + random.nextFloat() * .11f)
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
    val lane = i * 7 % 19
    val radius = 13f + lane * (.64f + modern * .46f - (if (i % 5 == 0) 0f else .48f) * ottoman)
    val gate = (i % 4) * PI.toFloat() / 2f
    val approach = 8f + (i % 5)
    val lap = 2f * PI.toFloat() * (13f + lane * .8f) / (3.8f + i % 9 * .14f)
    val duration = 2f * approach + 7f * lap
    val cycle = duration + 6f
    val age = (seconds + cycle * ((i * 613 + 17) % 997 / 997f)) % cycle
    if (age >= duration) return Offset.Unspecified
    val entry = (age / approach).coerceAtMost(1f)
    val exit = ((duration - age) / approach).coerceAtMost(1f)
    val distance = radius + (36f * (1f + modern * .19f) - radius) * progress(1f - min(entry, exit))
    val laps = ((age - approach) / lap).coerceIn(0f, 7f)
    val angle = gate + (entry + 1f - exit) * (PI.toFloat() / 4f) + laps * 2f * PI.toFloat()
    return Offset(cos(angle), sin(angle)) * distance
}

internal fun clockHand(turn: Float, length: Float): Offset {
    val angle = turn * 2f * PI.toFloat()
    return Offset(sin(angle), cos(angle)) * length
}

// Orthographic projection of the Blender layout. Each building grows from its footprint.
// Back-to-front order allows the arcades to occlude people and the nearer streets to hide the far ones.
internal fun Modifier.makkahCity(camera: HaramPanorama, sky: ValleySky, heightPx: Int, orbit: State<Float>, towerMinute: State<Int>) =
    drawWithCache {
        val h = if (heightPx > 0) heightPx.toFloat() else size.height
        val w = size.width
        val unit = min(w / 390f, h / 500f)
        val timeline = camera.timeline
        val feet = Array(371) { Offset.Unspecified }
        val day = sky.daylight
        fun tone(n: Long, d: Long) = lerp(Color(n), Color(d), day)
        val earth = tone(0xFF364053, 0xFFD7B082)
        val sand = tone(0xFF656075, 0xFFF1D4A6)
        val dark = tone(0xFF10172C, 0xFF553727)
        val trim = Color(0xFFF0BC5A)
        val slate = tone(0xFF41516D, 0xFF748084)
        val glow = tone(0xFFFFCC73, 0xFF4D3225)
        val valley = requireNotNull(timeline.valley)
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

        val buildings = timeline.buildings.toMutableList()
        val marble = tone(0xFF9EACBC, 0xFFF7F5EC)
        val glass = tone(0xFF152638, 0xFF40626A)
        onDrawBehind {
            val t = timeline.seconds
            val shot = timeline.shotAt(t)
            val modern = progress((t - 22f) / 3f)
            val dusk = progress((t - 33f) / 5.5f)
            val ottoman = progress((t - 16f) / 2.5f) * (1f - modern)
            val angle = (orbit.value + shot.turn) * PI.toFloat() * 2
            val co = cos(angle)
            val si = sin(angle)
            val elevation = min(1.54f, shot.elevation + camera.tilt * .97f)
            val up = sin(elevation)
            val forward = cos(elevation)
            val scale = unit * shot.scale
            val center = Offset(w * (.5f + dusk * .052f), h * (.666f + .034f * (1f - progress((t - 5f) / 2f))))
            fun project(x: Float,y: Float,z: Float=0f) =
                center + Offset(co*x-si*y, -(si*x+co*y)*up-z*forward) * scale
            // The valley is a Cycles bake. The city above it remains depth sorted and interactive.
            val imageScale = max(w / valley.width, h / valley.height) * (1.04f + .034f * shot.scale)
            val extent = IntSize(ceil(valley.width * imageScale).toInt(), ceil(valley.height * imageScale).toInt())
            val position = IntOffset(((w - extent.width) * (.5f + .24f * si)).toInt(),
                ((h - extent.height) * .58f).toInt())
            val darkness = max(dusk, 1f - day)
            drawImage(valley, dstOffset = position, dstSize = extent, filterQuality = FilterQuality.Medium)
            if (darkness > 0f) drawImage(valley, dstOffset = position, dstSize = extent,
                colorFilter = duskFilter, alpha = darkness * .9f)
            drawRect(ground, alpha = .58f * (1f - darkness))
            if (dusk > 0f) drawRect(Color(0xFF0C1427).copy(alpha = .64f * dusk))
            val lit = lerp(marble, Color(0xFFFFD68A), dusk)
            val windows = lerp(glow, Color(0xFFFFCE76), dusk)
            val court = progress((t - 11.6f) / 1.6f)
            if (court>0) {
                val r = (36f + 7f * modern) * court
                quad(project(-r,-r),project(-r,r),project(r,r),project(r,-r),lerp(sand, lit, modern))
                if (ottoman > 0f) {
                    for (ring in 0..10) {
                        val radius = (10.5f + 1.95f * ring) * scale
                        val extent = Offset(radius, radius * up)
                        drawOval(granite.copy(alpha = .32f * ottoman), center - extent,
                            Size(radius * 2f, radius * up * 2f), style = Stroke(.48f * unit))
                        for (segment in 0 until 48) {
                            val a = angle + (segment + .5f * (ring % 2)) * PI.toFloat() / 24f
                            val ray = Offset(cos(a), sin(a) * up)
                            drawLine(granite.copy(alpha = .24f * ottoman), center + ray * radius,
                                center + ray * (radius + 1.95f * scale), .4f * unit)
                        }
                    }
                }
                if (modern > 0f) {
                    for (i in 1..6) {
                        val radius = (10f + 4f * i) * scale
                        val extent = Offset(radius, radius * up)
                        drawOval(slate.copy(alpha = .33f * modern), center - extent,
                            Size(radius * 2f, radius * up * 2f), style = Stroke(.48f * unit))
                    }
                }
            }
            val early = progress((t - 1f) / 1.5f) * (1f - progress((t - 6f) / 2f))
            if (early > 0f) {
                // The worn circuit, raised apron and loose rock all follow the camera.
                for (i in 0..5) {
                    val radius = (19f + i * .72f) * scale
                    val extent = Offset(radius, radius * up)
                    drawOval(sand.copy(alpha = early * (.16f + (i % 3) * .08f)),
                        center - extent, Size(radius * 2f, radius * up * 2f), style = Stroke(scale * .84f))
                }
                quad(project(-14f, -13f), project(-14f, 13f), project(14f, 13f), project(14f, -13f),
                    granite.copy(alpha = early * .38f))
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
                    drawCircle(stoneColors[1][i % 9].copy(alpha = early), r, foot)
                }
            }
            val settlement = progress((t - 5.7f) / 1.8f) * (1f - progress(t - 11.6f))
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
                for (i in -1..1) {
                    val x = i * 19f
                    val y = 27f - i * 6f
                    val apex = project(x, y, 2.6f * early)
                    val a = project(x - 3f, y - 2f)
                    val b = project(x + 3f, y - 2f)
                    val c = project(x + 3f, y + 2f)
                    val d = project(x - 3f, y + 2f)
                    quad(a,b,c,d,shadow)
                    quad(a,b,apex,apex,granite)
                    quad(b,c,apex,apex,limestone)
                    quad(c,d,apex,apex,dark)
                    quad(d,a,apex,apex,earth)
                }
            }
            val work = progress((t - 10.8f) * 2f) * (1f - progress((t - 12.8f) * 2f))
            val cranes = progress(t - 23f) * (1f - progress((t - 29f) / 2f))
            if (cranes > 0f) {
                for (i in 0..2) {
                    val foot = project(55f - i*42f, 55f - i*9f)
                    val hub = foot - Offset(0f, scale * (28f + i * 6f) * cranes)
                    val tip = hub + Offset(scale * 19f * cos(t + i), 0f)
                    drawLine(granite, foot, hub, 1.4f * unit)
                    drawLine(granite, hub - (tip - hub) * .32f, tip, unit)
                    drawLine(granite, tip, tip + Offset(0f, scale * 8f), .5f * unit)
                }
            }
            val people = (progress((t - 2f) / 3f) * 11 + progress((t - 6) / 3) * 65 + court * 105 + modern * 190).toInt()
            val walking = timeline.walkingSeconds
            for (i in 0 until people) {
                val point = pilgrimPosition(i, walking, modern, ottoman)
                feet[i] = if (point.isSpecified) project(point.x, point.y) else Offset.Unspecified
            }
            fun drawWalkers(inFront: Boolean) {
                for (i in 0 until people) {
                    val foot = feet[i]
                    if (!foot.isSpecified) continue
                    if ((foot.y > center.y) != inFront) continue
                    val height = scale * (1.46f + (i % 5) * .065f)
                    val shoulder = foot - Offset(0f, height * .78f * forward)
                    val halfWidth = Offset(scale * .23f, 0f)
                    val robe = when (i % 4) {
                        0 -> dark
                        1 -> lerp(granite, sand, .46f)
                        else -> lerp(sand, Color.White, .68f)
                    }
                    drawLine(shadow, foot, foot + Offset(height * .68f, height * .32f),
                        scale * .42f, StrokeCap.Round)
                    val stride = sin(walking * 9f + i) * scale * .15f
                    for (leg in -1..1 step 2) {
                        drawLine(recess, foot - Offset(0f, height * .28f * forward),
                            foot + Offset(leg * stride, 0f), scale * .13f, StrokeCap.Round)
                    }
                    val hem = foot - Offset(0f, height * .1f * forward)
                    quad(hem - halfWidth, hem + halfWidth, shoulder + halfWidth * .76f,
                        shoulder - halfWidth * .76f, robe)
                    drawLine(shadow, hem + halfWidth * .48f, shoulder + halfWidth * .4f, scale * .16f)
                    drawCircle(granite, scale * .165f, shoulder - Offset(0f, scale * .14f * forward))
                }
            }
            drawWalkers(inFront = false)
            buildings.sortByDescending { it.x*si + it.y*co }
            for (b in buildings) {
                val tower = b.kind == 'C' || b.kind == 'W'
                val expansion = if (b.kind == 'T') 1f - .13f * ottoman + modern * .19f else if (b.kind == 'A') 1f + modern * .19f else 1f
                val base = project(b.x * expansion, b.y * expansion)
                // Fade distant housing into the hills without cutting through the sanctuary.
                val visibility = when (b.kind) {
                    'W' -> progress((base.y / h - .32f) / .13f)
                    'V' -> 1f - progress((t - 11f) / 1.4f)
                    'H' -> progress((base.y / h - .325f) / .09f)
                    else -> 1f
                }
                val grown = progress((t-b.birth)/1.8f) * visibility
                if (grown<=0) continue
                if (base.x !in -42f*unit..w+42f*unit || base.y > h*.96f) continue
                val kaaba = b.kind=='K'
                val arcade = b.kind=='A'
                val minaret = b.kind=='T'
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
                val rise = Offset(0f, -roof*scale*forward)
                val dx = (project(b.width*expansion*.5f,0f)-center)*if(si>=0) 1f else -1f
                val dy = (project(0f,b.depth*expansion*.5f)-center)*if(co>=0) 1f else -1f
                val near = base-dx-dy
                val sideA = base+dx-dy
                val sideB = base-dx+dy
                val far = base+dx+dy
                val cast = Offset(scale * roof * (.68f + .23f * early), scale * roof * (.32f + .17f * early))
                quad(sideA,near,near+cast,sideA+cast,shadow)
                quad(sideB,near,near+cast,sideB+cast,shadow)
                if (b.kind == 'C') {
                    clockTower(base, angle, elevation, scale, grown * (.24f + .76f * clearance), darkness, towerMinute.value)
                    continue
                }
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
                        path.reset()
                        fun at(x:Float,y:Float) = near+edge*x+rise*y
                        val a=at(.12f,0f);val c=at(.12f,.51f);val e=at(.88f,.51f);val f=at(.88f,0f)
                        val peak=at(.5f,1.12f)
                        path.moveTo(a.x,a.y);path.lineTo(c.x,c.y)
                        path.quadraticTo(peak.x,peak.y,e.x,e.y)
                        path.lineTo(f.x,f.y);path.close()
                        drawPath(path,lerp(dark, recess, ottoman))
                        drawPath(path, limestone.copy(alpha = ottoman), style = Stroke(.8f * unit))
                        drawLine(sand, near + edge * .07f, near + edge * .07f + rise * .6f, 1.15f * unit)
                        if (modern > 0f) {
                            val ledge = near + rise * .46f
                            drawLine(marble.copy(alpha = modern), ledge, ledge + edge, 2f * unit)
                            drawLine(marble.copy(alpha = modern), near, near + rise, unit)
                        }
                        drawLine(sand,near+rise*.88f,end+rise*.88f,unit)
                    } else if (minaret) {
                        val slit = near + edge * .41f + rise * .52f
                        quad(slit, slit + edge * .18f, slit + edge * .18f + rise * .16f, slit + rise * .16f, recess)
                        drawLine(sand, near, near + rise, unit)
                    } else if (abs(edge.x)>unit*5) {
                        for (j in 1..2) {
                            val start = near+edge*(.32f*j)+rise*.44f
                            quad(start,start+edge*.13f,start+edge*.13f+rise*.26f,start+rise*.26f,windows)
                        }
                    }
                }
                quad(near+rise,sideA+rise,far+rise,sideB+rise,if (kaaba) lerp(earth, marble, cloth) else wall)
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
                    for (side in listOf(sideA, sideB)) {
                        val edge = side - near
                        val outer = near + (near - center) * .17f
                        val lift = rise * .92f * work
                        for (j in 0..6) {
                            val post = outer + edge * (j * .19f)
                            drawLine(granite, post, post + lift, .95f * unit)
                            if (j < 6) drawLine(dark, post, post + edge * .19f + lift, .52f * unit)
                        }
                        for (j in 1..4) {
                            val rail = outer + lift * (j * .25f)
                            drawLine(limestone, rail, rail + edge * 1.14f, 1.6f * unit)
                        }
                    }
                    for (i in 0..17) {
                        val plume = center + Offset(sin(i * 2.4f + t) * 17f, cos(i + t * 2f) * 4f) * scale
                        drawCircle(sand.copy(alpha = .082f * work), scale * (2f + i % 4), plume)
                    }
                }
                // Draw the near side of the procession over the Kaaba shadow and behind the front arcade.
                if (kaaba) drawWalkers(inFront = true)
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
