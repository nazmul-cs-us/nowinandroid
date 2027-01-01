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


// Each fieldstone has a chipped perimeter and a sloping, projecting front.
// Local coordinates run along the wall, up it, and out from the mortar bed.
private const val COURSES = 14
private data class RockPoint(val x: Float, val row: Float, val depth: Float)
private data class Fieldstone(val ring: List<RockPoint>, val tint: Int, val bottom: Float)

private val masonry = List(4) { side ->
    val rng = kotlin.random.Random(147 + side)
    val rows = 21
    val pitch = COURSES.toFloat() / rows
    buildList {
        for (row in 0 until rows) {
            var start = 0f
            while (start < 1f) {
                val next = start + .035f + rng.nextFloat() * .062f
                val end = if (next > .962f) 1f else next
                val depth = .14f + rng.nextFloat() * .47f
                val slope = rng.nextFloat() * .22f - .11f
                val tilt = rng.nextFloat() * .24f - .12f
                // Adjacent courses share an undulating joint instead of a level seam.
                fun bed(level: Int, x: Float): Float {
                    if (level == 0 || level == rows) return level * pitch
                    return (level + .17f * sin(28f * x + level * 2.1f + side) +
                        .09f * sin(57f * x - level)) * pitch
                }
                fun point(u: Float, v: Float): RockPoint {
                    val x = start + (end - start) * u
                    val low = bed(row, x)
                    val high = bed(row + 1, x)
                    val projection = depth + slope * (u - .5f) + tilt * (v - .5f) + rng.nextFloat() * .08f
                    return RockPoint(x, low + (high - low) * v, projection.coerceAtLeast(.055f))
                }
                fun chip() = .055f + rng.nextFloat() * .19f
                val ring = listOf(
                    point(chip(), .02f), point(1f - chip(), .035f),
                    point(.99f, chip()), point(.98f, 1f - chip()),
                    point(1f - chip(), .97f), point(chip(), .99f),
                    point(.02f, 1f - chip()), point(.01f, chip()),
                )
                add(Fieldstone(ring, rng.nextInt(9), ring.minOf { it.row }))
                start = end
            }
        }
    }.sortedBy { it.bottom }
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

private const val TRACK_LIFETIME = 8f
private fun gaitRate(id: Int) = 4.3f + (id % 13) * .12f
private fun camelSize(id: Int) = 1.16f - .07f * (id % 3)

internal data class SandPrint(
    val point: Offset, val direction: Offset, val camel: Boolean, val time: Float, val weight: Float,
)

// History belongs to the walking clock, independent of the camera and cached scenery.
internal class SandTracks {
    val prints = ArrayDeque<SandPrint>()
    private var last = Float.NaN
    private var previous = Float.NaN

    fun begin(seconds: Float, sand: Boolean): Boolean {
        previous = last
        last = if (sand) seconds else Float.NaN
        if (!sand || seconds < previous) {
            prints.clear()
            return false
        }
        while (prints.isNotEmpty() && seconds - prints.first().time >= TRACK_LIFETIME) prints.removeFirst()
        return seconds > previous && seconds - previous < .5f
    }

    private fun stamp(point: Offset, direction: Offset, camel: Boolean, weight: Float) {
        if (prints.size >= 1600) prints.removeFirst()
        prints.addLast(SandPrint(point, direction, camel, last, weight))
    }

    fun walker(
        id: Int, weight: Float, rate: Float = gaitRate(id), phaseOffset: Float = id * 2.4f,
        position: (Float) -> Offset,
    ) {
        val phase = last * rate + phaseOffset - PI.toFloat() * .5f
        val since = phase.mod(PI.toFloat()) / rate
        if (since >= last - previous || weight <= 0f) return
        val contact = position(last - since)
        val before = position(last - since - .08f)
        if (!contact.isSpecified || !before.isSpecified) return
        val motion = contact - before
        val length = motion.getDistance()
        if (length < .012f || length > .24f) return
        val heading = motion / length
        val side = if (floor(phase / PI.toFloat()).toInt() % 2 == 0) 1f else -1f
        stamp(contact + heading * .21f + Offset(-heading.y, heading.x) * (.105f * side), heading, false, weight)
    }

    fun caravan(visitor: Int, era: Float) {
        val camel = caravanMotion(visitor, last)
        val visibility = caravanVisibility(visitor, era, camel.position.x)
        if (camel.stride <= 0f || visibility <= 0f) return
        val prior = caravanMotion(visitor, previous)
        val advance = camel.phase - prior.phase
        if (advance <= 0f) return
        val size = camelSize(visitor)
        for (side in -1..1 step 2) for (leg in 0..1) {
            val front = leg == 1
            // Only stamp at touchdown. The planted pad stays at this coordinate.
            if (camel.padPhase(front, side).mod(2f * PI.toFloat()) >= advance) continue
            val pad = camel.pad(front, side, size)
            val point = camel.trailPoint(visitor, pad.x, side * .22f * size)
            stamp(point, camel.heading / camel.heading.getDistance(), true, visibility * camel.stride)
        }
    }
}

// Batch indentations by age, with a thin sunlit edge on the displaced sand.
private class PrintPaths {
    val hollows = Path()
    val rims = Path()

    fun add(center: Offset, along: Offset, across: Offset, camel: Boolean) {
        fun oval(at: Offset, u: Offset, v: Offset) {
            val a = at - u
            val b = at + u
            val k = v * 1.33f
            hollows.moveTo(a.x, a.y)
            hollows.cubicTo(a.x + k.x, a.y + k.y, b.x + k.x, b.y + k.y, b.x, b.y)
            hollows.cubicTo(b.x - k.x, b.y - k.y, a.x - k.x, a.y - k.y, a.x, a.y)
            hollows.close()
        }
        if (camel) {
            oval(center - along * .22f, along * .78f, across * .94f)
            for (side in -1..1 step 2) {
                oval(center + along * .38f + across * (.48f * side), along * .62f, across * .45f)
            }
        } else {
            oval(center - along * .56f, along * .44f, across * .74f)
            oval(center + along * .38f, along * .62f, across)
        }
        val edge = if (across.y > 0f) across else -across
        val start = center - along * .68f + edge * .78f
        val end = center + along * .65f + edge * .83f
        val control = center + edge * 1.35f
        rims.moveTo(start.x, start.y)
        rims.quadraticTo(control.x, control.y, end.x, end.y)
    }
}

private data class Tent(
    val x: Float, val y: Float, val width: Float, val bearing: Float,
    val depth: Float, val height: Float, val spans: Int,
) {
    val door = Offset(x + sin(bearing) * depth, y - cos(bearing) * depth)
}

// Pitch tents in small groups along the trail, with a different start for
// each shelter. Derive the order from the timeline so seeks match playback.
internal fun tentGrowth(index: Int, time: Float): Float {
    val start = 2.05f + (index * 5 % 13) * .155f
    return progress((time - start) / .95f) * (1f - progress((time - 6f) / 2f))
}

// Camp and street coordinates are in metres relative to the Kaaba.
private val camp = listOf(
    Tent(-12.6f, 42f, 3.1f, -.24f, 2.6f, 2.2f, 1),
    Tent(36.8f, 18f, 5.6f, .26f, 3.1f, 2.9f, 3),
    Tent(-5.3f, 39f, 2.7f, .18f, 2.2f, 1.95f, 1),
    Tent(7.4f, 40f, 4.35f, -.36f, 2.9f, 2.55f, 2),
    Tent(-24f, 30f, 3.65f, .12f, 2.1f, 2.28f, 2),
    Tent(-15.1f, 25f, 5.6f, .41f, 3.3f, 3.1f, 3),
    Tent(23.5f, 23f, 3.1f, -.22f, 2.7f, 2.4f, 1),
    Tent(-29f, 7f, 4.25f, -.49f, 2.3f, 2.45f, 2),
    Tent(30f, -3f, 5.2f, .45f, 3.2f, 2.75f, 3),
    Tent(-27f, -13f, 2.8f, .1f, 2f, 2.2f, 1),
    Tent(22f, -29f, 3.8f, -.52f, 2.45f, 2.4f, 2),
    Tent(-17f, -32f, 5.45f, .18f, 3.1f, 2.8f, 2),
    Tent(4f, -36f, 3.1f, -.3f, 2.3f, 2.15f, 1),
)

// A dry wash bends around the camp before the radial streets are laid out.
// Sample both banks in metres once, including the stone scatter, so their
// width foreshortens and every bend stays fixed during camera motion.
private data class TalusStone(val x: Float, val y: Float, val size: Float)

private val talus = buildList {
    val random = kotlin.random.Random(123)
    for ((x, y) in listOf(-32 to -17, -24 to 31, -7 to 42, 39 to 27,
        42 to -10, 27 to -24, 18 to -42, -10 to -36, -34 to -57, 5 to -58)) {
        repeat(17) {
            val spread = 1f + it * .34f
            val a = random.nextFloat() * 2f * PI.toFloat()
            val size = (.32f + random.nextFloat()) / sqrt(spread)
            add(TalusStone(x + cos(a)*spread, y + sin(a)*spread, size))
        }
    }
}

private data class WadiSection(val center: Offset, val across: Offset, val gravel: Offset)

private val campTrails = listOf(
    footpath(1f,
        -52f to -145f, -42f to -110f, -51f to -70f,
        -36f to -40f, -13f to -22f, 9f to -19f,
        16f to -10f, 14f to 3f, 5f to 14f,
        1f to 23f, 12f to 33f, 36f to 52f,
        49f to 65f, 48f to 87f, 73f to 122f, 80f to 155f,
    ),
    footpath(.78f,
        -36f to -40f, -13f to -22f, -16f to -12f, -17f to 2f,
        -11f to 14f, 1f to 23f, 12f to 33f,
    ),
    footpath(.48f,
        -13f to -22f, -16f to -12f, -22f to -2f, -20f to 9f,
        -11f to 14f, 1f to 23f,
    ),
    footpath(.57f,
        1f to 23f, 12f to 33f, 18f to 47f, 30f to 56f,
        49f to 65f, 48f to 87f,
    ),
    footpath(.80f,
        -52f to -145f, -42f to -110f, -14f to -74f, 6f to -54f,
        13f to -39f, 9f to -19f, 16f to -10f,
    ),
)

private fun footpath(weight: Float, vararg controls: Pair<Float, Float>): List<WadiSection> = buildList {
    val bends = controls.map { Offset(it.first, it.second) }
    val random = kotlin.random.Random(972)
    for (i in 1 until bends.size - 2) {
        val a = bends[i]
        val b = bends[i + 1]
        val m = (b - bends[i - 1]) * .5f
        val n = (bends[i + 2] - a) * .5f
        val steps = (b - a).getDistance().roundToInt()
        for (j in 0 until steps) {
            val t = j.toFloat() / steps
            val u = 1f - t
            val spine = a + (b - a) * (t*t*(3f - 2f*t)) + (m*u - n*t) * (u*t)
            val tangent = (b - a) * (6f*t*u) + m * (u*(1f - 3f*t)) + n * (t*(3f*t - 2f))
            val normal = Offset(-tangent.y, tangent.x) / tangent.getDistance()
            val center = spine + normal * (.25f*sin(size*.47f) + .32f*(random.nextFloat() - .5f))
            val width = weight * (1.85f + .51f*sin(size*.16f) + random.nextFloat()*.56f)
            val across = normal * width
            val bank = if (random.nextBoolean()) 1f else -1f
            add(WadiSection(center, across, center + across * (bank * (.68f + random.nextFloat()*.74f))))
        }
    }
}

// The four radial streets are clear in the Blender layout. Pick homes along
// those streets, on the outside of the expanded modern enclosure.
private fun homesAlongStreets(layout: List<Landmark>, extent: Float): List<Offset> =
    (0..3).map { gate ->
        val home = layout.filter { b ->
            b.kind == 'H' && when (gate) {
                0 -> b.x >= extent && abs(b.y) < 12f
                1 -> b.y >= extent && abs(b.x) < 12f
                2 -> -b.x >= extent && abs(b.y) < 12f
                else -> -b.y >= extent && abs(b.x) < 12f
            }
        }.minByOrNull { abs(it.x) + abs(it.y) }
        if (home == null) {
            val angle = gate * PI.toFloat() / 2f
            Offset(cos(angle), sin(angle)) * extent
        } else if (gate % 2 == 0) {
            Offset(home.x, home.y - sign(home.y) * home.depth * .5f)
        } else {
            Offset(home.x - sign(home.x) * home.width * .5f, home.y)
        }
    }

// Keep the resident identities separate from the procession as each era fills.
internal fun walkerId(slot: Int, regular: Int) =
    if (slot < regular) slot else 1000 + (slot - regular)

internal fun walkerOpacity(index: Int, count: Float, capacity: Int): Float {
    // Stagger arrivals over a band of the population. At capacity even the
    // last visitor is fully visible. Reversing the timeline retraces the fade.
    val band = minOf(capacity * .25f, maxOf(1f, count * .16f))
    return progress((count - index * (capacity - band) / capacity) / band)
}

private class WalkerPaths {
    val shadows = Path()
    val legs = Path()
    val robes = List(3) { Path() }
    val folds = Path()
    val heads = Path()

    fun clear() {
        shadows.rewind()
        legs.rewind()
        robes.forEach { it.rewind() }
        folds.rewind()
        heads.rewind()
    }
}

// The corner, the green lamp and the beginning of each circuit share one ray.
internal val blackStoneCorner = Offset(-8f, -7f)
private val tawafStart = atan2(blackStoneCorner.y, blackStoneCorner.x) + 2f * PI.toFloat()

internal fun tawafLampPosition(innerWallX: Float): Offset =
    blackStoneCorner * (innerWallX / blackStoneCorner.x)

// Approach from any gate, complete seven circuits from the Black Stone, then
// peel away to the first gate beyond it. Timing stays independent of era.
internal fun pilgrimPosition(
    i: Int, seconds: Float, modern: Float, ottoman: Float, home: Offset = Offset.Unspecified,
    tentDistance: Float = 0f, campWeight: Float = 0f,
): Offset {
    val tau = 2f * PI.toFloat()
    // Independent, stable paths. Changing the courtyard must never reset a visitor's phase.
    val lane = (i * 317 % 653) / 653f
    val pace = .83f + .43f * (i * 193 % 641) / 641f
    val phase = tau * (i * 137 % 647) / 647f
    val gate = (i % 4) * tau / 4f
    val approachArc = (tawafStart - gate).mod(tau)
    val exitArc = .75f * tau - tawafStart
    val approach = (25f + approachArc * (26f + 9f * lane)) / pace
    val departure = (25f + exitArc * (26f + 9f * lane)) / pace
    val lap = tau * (13.6f + 17f * lane) / pace
    val duration = approach + 7f * lap + departure
    val street = if (home.isSpecified) 36f else 0f
    val cycle = duration + 18f + street
    // Stagger departures so some residents are already approaching when Home opens.
    val age = if (home.isSpecified) {
        val stagger = when (i % 5) {
            0 -> (i * 17 % 41) - 10f
            1 -> (i * 19 % 43) + 24f
            else -> street + approach + lap * ((i * 37 % 97) / 97f) * 6f
        }
        (seconds + stagger).mod(cycle) - street
    } else (seconds + cycle * ((i * 613 + 17) % 997 / 997f)) % cycle
    val cityRadius = 36f * (1f + modern * .19f)
    val entranceRadius = cityRadius + (min(25f, tentDistance) - cityRadius) * campWeight
    if (age < 0f) {
        val direction = Offset(cos(gate), sin(gate))
        val entrance = direction * cityRadius
        val fraction = 1f + age / street
        val bend = entrance * .67f + home * .33f
        val road = if (i % 2 == 0) Offset(bend.x, 0f) else Offset(0f, bend.y)
        val streetPoint = if (fraction < .35f) home + (road - home) * (fraction / .35f)
            else road + (entrance - road) * ((fraction - .35f) / .65f)
        val campPoint = direction * (tentDistance + (min(25f, tentDistance) - tentDistance) * fraction)
        return streetPoint + (campPoint - streetPoint) * campWeight
    }
    if (age >= duration) return Offset.Unspecified

    val entry = (age / approach).coerceAtMost(1f)
    val exit = ((duration - age) / departure).coerceAtMost(1f)
    val laps = ((age - approach) / lap).coerceIn(0f, 7f)
    val orbit = laps * tau
    // Both waves return to zero at the last circuit and keep angular speed positive.
    val easing = .085f * (sin(orbit * 2f + phase) - sin(phase)) +
        .019f * (sin(orbit * 7f - phase) + sin(phase))
    val angle = gate + entry * approachArc + orbit + easing + (1f - exit) * exitArc
    val spread = 12f + modern * 7f - (if (i % 5 == 0) 0f else 7f) * ottoman
    val drift = .48f * sin(orbit * 1.4f + phase) + .25f * sin(orbit * 3.7f - phase)
    val radius = (13.4f + lane * spread + drift).coerceAtLeast(13f)
    val distance = radius + (entranceRadius - radius) * progress(1f - min(entry, exit))
    return Offset(cos(angle), sin(angle)) * distance
}

internal fun clockHand(turn: Float, length: Float): Offset {
    val angle = turn * 2f * PI.toFloat()
    return Offset(sin(angle), cos(angle)) * length
}

// WAD1 stores the inward slopes from tools/makkah/pass.py in crest-to-floor
// columns. Keep the ring in world coordinates, with a moving camera inside it.
internal class PassTerrain(bytes: ByteArray, val material: ImageBitmap, campTurn: Float) {
    private val columns = 512
    private val rows = 53
    private val width = columns + 1
    private val positions: FloatArray
    private val texture: List<Offset>
    private val indices: List<Int>

    init {
        fun u16(i: Int) = (bytes[i].toInt() and 255) or ((bytes[i + 1].toInt() and 255) shl 8)
        require(bytes.size == 8 + columns * rows * 10 && bytes.decodeToString(0, 4) == "WAD1")
        require(u16(4) == columns && u16(6) == rows)
        // Align the pass with the first camp bearing once, at load time.
        // From here on the ground and the landmarks use city coordinates.
        val alignment = PassAlignment(campTurn)
        positions = FloatArray(columns * rows * 3)
        for (vertex in 0 until columns * rows) {
            val index = 8 + vertex * 10
            val xy = alignment.toCity(u16(index).toShort() * .1f, u16(index + 2).toShort() * .1f)
            positions[vertex * 3] = xy.x
            positions[vertex * 3 + 1] = xy.y
            positions[vertex * 3 + 2] = u16(index + 4).toShort() * .1f
        }
        // Repeat the first column at u=1 to close the texture seam.
        texture = List(width * rows) { i ->
            val vertex = i % (columns * rows)
            val u = if (vertex == i) u16(14 + vertex * 10) / 65535f else 1f
            Offset(u * material.width, u16(16 + vertex * 10) / 65535f * material.height)
        }
        // Paint from the far ridge toward the viewer. Adjacent cells share
        // their vertices, including across the north seam.
        indices = buildList {
            for (row in 0 until rows - 1) for (column in 0 until width - 1) {
                val i = column * rows + row
                add(i); add(i + rows); add(i + 1)
                if (row < rows - 2) { add(i + 1); add(i + rows); add(i + rows + 1) }
            }
        }
    }

    fun project(camera: CityProjection, tint: Color): Vertices {
        val points = List(texture.size) { vertex ->
            val i = (vertex % (columns * rows)) * 3
            camera.terrain(positions[i], positions[i + 1], positions[i + 2])
        }
        return Vertices(VertexMode.Triangles, points, texture, List(points.size) { tint }, indices)
    }
}

internal class PassAlignment(turn: Float) {
    private val angle = turn * 2f * PI.toFloat()
    private val co = cos(angle)
    private val si = sin(angle)
    fun toCity(x: Float, y: Float) = Offset(co * x + si * y, co * y - si * x)
}

internal class CityProjection(
    private val origin: Offset, angle: Float, private val scale: Float, private val up: Float,
    private val forward: Float, horizonDistance: Float,
    private val focalLength: Float = 2.5f * horizonDistance,
) {
    private val co = cos(angle)
    private val si = sin(angle)
    private val transition = horizonDistance * .22f
    private val near = horizonDistance - transition

    private fun distance(depth: Float): Float {
        if (depth <= near) return depth
        val excess = (depth - near) / transition
        return near + (depth - near) / sqrt(1f + excess * excess)
    }

    // Use the same lateral and depth transform for every structure,
    // footpath and mesh vertex. Only distant slopes beyond the streets
    // narrow towards the vanishing point.
    private fun position(across: Float, along: Float, z: Float): Offset {
        val beyond = max(0f, along - 125f)
        val perspective = scale / (1f + beyond * scale / focalLength)
        return origin + Offset(across * perspective,
            -distance(along * scale * up) - z * forward * scale)
    }

    fun project(x: Float, y: Float, z: Float = 0f): Offset =
        position(co * x - si * y, si * x + co * y, z)

    fun terrain(x: Float, y: Float, z: Float): Offset {
        val along = si * x + co * y
        // Cut away relief behind the viewer so the near ridges cannot
        // obscure the camp. The level floor always has its original height.
        val relief = z * progress(along / 90f) / (1f + max(0f, along - 64f) * scale / focalLength)
        return position(co * x - si * y, along, relief)
    }
}

private const val TOWER_LEDGE = 10.5f
internal const val CLOCK_ERA = 28.5f

// The opening is illustrative. Routine visits stop before the sanctuary expands.
internal fun entryAccess(time: Float) =
    progress((time - 3.4f) / .9f) * (1f - progress((time - 10.2f) / .6f))

// A single approach, pause inside and return. The stair rises toward y = -7.
internal fun doorwayVisitor(seconds: Float, step: Float): Offset {
    val age = seconds.mod(21f)
    val travel = min(age, 18f - age)
    if (travel < 0f || travel >= 7f) return Offset.Unspecified
    val y = -14f + travel
    return Offset(y, step * ((y + 9.8f) / .56f).coerceIn(0f, 5f))
}


// Fit the entire orbit once per shot. Basing the limit on the current yaw
// would make the city zoom in and out under the user's finger.
internal fun towerSafeScale(width: Float, requested: Float, seconds: Float, tower: Landmark?): Float {
    if (tower == null || seconds <= tower.birth - 3f) return requested
    val radius = hypot(tower.x, tower.y)
    val halfWidth = sqrt(2f) * TOWER_LEDGE
    val limit = width * .47f / (radius + halfWidth)
    val blend = progress((seconds - tower.birth + 3f) / 3f)
    return requested + (min(requested, limit) - requested) * blend
}

private data class CityView(val time: Float, val angle: Float, val elevation: Float, val minute: Int, val zoom: Float, val offset: Offset)

private fun CityTimeline.viewTurn(shot: CityShot, t: Float): Float =
    shot.turn + (shotAt(5f).turn - shot.turn) * .84f * (1f - progress(t / 4f))

private fun valleyDust(height: Float) = Brush.verticalGradient(
    listOf(Color(0xFFE6D4BD), Color.Transparent), endY = height * .45f,
)

internal fun Modifier.openingPass(camera: HaramPanorama, terrain: PassTerrain, heightPx: Int, day: Float) =
    drawWithCache {
        val h = if (heightPx > 0) heightPx.toFloat() else size.height
        val timeline = camera.timeline
        val shot = timeline.shotAt(0f)
        val turn = timeline.viewTurn(shot, 0f)
        val scale = min(size.width / 390f, h / 500f) * shot.scale * .76f
        val paint = Paint().apply { shader = ImageShader(terrain.material, TileMode.Repeated, TileMode.Clamp) }
        val dust = valleyDust(h)
        val tint = lerp(Color.White, Color(0xFF53698A), 1f - day)
        onDrawBehind {
            drawRect(dust, alpha = day * .62f)
            val elevation = min(1.54f, shot.elevation + camera.tilt * .97f)
            val center = Offset(size.width * .5f, h * .602f)
            val horizon = h * (.32f - .55f * (elevation - shot.elevation))
            val view = CityProjection(center, (camera.turns + turn) * 2f * PI.toFloat(), scale,
                sin(elevation), cos(elevation), (center.y - horizon).coerceAtLeast(1f),
                max(h, size.width * .77f) * .82f)
            drawContext.canvas.drawVertices(terrain.project(view, tint), BlendMode.Modulate, paint)
        }
    }

// Orthographic projection of the Blender layout. Each building grows from its footprint.
// Back-to-front order allows the arcades to occlude people and the nearer streets to hide the far ones.
internal fun Modifier.makkahCity(camera: HaramPanorama, day: Float, heightPx: Int, towerMinute: State<Int>, sky: State<ValleySky>) =
    drawWithCache {
        val h = if (heightPx > 0) heightPx.toFloat() else size.height
        val w = size.width
        val unit = min(w / 390f, h / 500f)
        val timeline = camera.timeline
        val feet = LongArray(641 + 192)
        val worldFeet = LongArray(feet.size)
        val oldHomes = homesAlongStreets(timeline.buildings, 57f)
        val newHomes = homesAlongStreets(timeline.buildings, 78f)
        fun tone(n: Long, d: Long) = lerp(Color(n), Color(d), day)
        val earth = tone(0xFF4D5870, 0xFFD7B082)
        val sand = tone(0xFF888498, 0xFFF1D4A6)
        val dark = tone(0xFF18243D, 0xFF553727)
        val trim = Color(0xFFF0BC5A)
        val slate = tone(0xFF59708F, 0xFF748084)
        val glow = tone(0xFFFFCC73, 0xFF4D3225)
        val terrain = requireNotNull(timeline.pass)
        val rockPaint = Paint().apply { shader = ImageShader(terrain.material, TileMode.Repeated, TileMode.Clamp) }
        val masonryMap = requireNotNull(timeline.stone)
        val wallTransform = Matrix()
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
        val granite = tone(0xFF353649, 0xFF4D382D)
        val limestone = tone(0xFFAAA6AE, 0xFFE1C293)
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

        val printPaths = Array(8) { PrintPaths() }
        val dust = valleyDust(h)
        val buildings = timeline.buildings.toMutableList()
        val clockLandmark = buildings.firstOrNull { it.kind == 'C' }
        val marble = tone(0xFF9EACBC, 0xFFE6D9C4)
        val glass = tone(0xFF29435A, 0xFF61818B)
        val lightRobe = lerp(sand, Color.White, .68f)
        val brownRobe = lerp(granite, sand, .46f)
        // Batch the two halves of the procession independently. Each path has one paint.
        val batches = Array(12) { WalkerPaths() }
        val opacity = IntArray(feet.size)
        val fabrics = listOf(dark, brownRobe, lightRobe)
        fun Path.segment(a: Offset, b: Offset) {
            moveTo(a.x, a.y)
            lineTo(b.x, b.y)
        }
        val frame = IntSize(size.width.roundToInt(), size.height.roundToInt())
        // The camp needs one extra plane above the moving tracks. Keep the
        // same total pixel budget in every era.
        val planes = arrayOfNulls<ImageBitmap>(4)
        var previous: CityView? = null
        onDrawBehind {
            val t = timeline.seconds
            val shot = timeline.shotAt(t)
            val modern = progress((t - 22f) / 3f)
            val darkness = 1f - day
            val dusk = modern * darkness
            val ottoman = progress((t - 16f) / 2.5f) * (1f - modern)
            // Begin looking along the valley. Apply the same easing to the
            // camp and terrain so they share one azimuth at every frame.
            val turns = camera.turns + timeline.viewTurn(shot, t)
            val angle = turns * PI.toFloat() * 2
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
            val scale = towerSafeScale(w, unit * shot.scale * (.76f + .24f * town), t, clockLandmark)
            val center = Offset(w * .5f, h * (.602f + .064f * town))
            // Include the full diagonal of the outer tents at every camera angle.
            val farCamp = center.y - 70f * scale * up
            val campLift = (.56f - farCamp / h).coerceIn(0f, .46f)
            val lift = liftAtTown + max(0f, campLift - liftAtTown) *
                progress((t - 1f) / 1.5f) * (1f - progress((t - 6f) / 2f))
            val valleyHorizon = .32f - .055f * approach + .05f * town
            val horizon = h * (min(.55f - lift, valleyHorizon) - .55f * (elevation - shot.elevation))
            val projection = CityProjection(center, angle, scale, up, forward,
                (center.y - horizon).coerceAtLeast(1f), max(h, w * .77f) * (.82f - .28f * town))
            fun project(x: Float, y: Float, z: Float = 0f) = projection.project(x, y, z)
            val lit = lerp(marble, Color(0xFFFFD68A), dusk)
            val windows = lerp(glow, Color(0xFFFFCE76), dusk)
            val court = progress((t - 11.6f) / 1.6f)
            val early = progress((t - 1f) / 1.5f) * (1f - progress((t - 6f) / 2f))
            val dressed = progress((t - 7.2f) / .95f)
            val afternoon = dressed * (1f - progress((t - 11f) / 2f))
            val work = progress((t - 10.8f) * 2f) * (1f - progress((t - 12.8f) * 2f))
            fun DrawScope.drawGround() {
                val settled = progress((t - .7f) / 3.15f)
                drawRect(dust, alpha = day * (.62f - .38f * town))
                val tint = lerp(Color.White, Color(0xFF53698A), darkness)
                drawContext.canvas.drawVertices(terrain.project(projection, tint), BlendMode.Modulate, rockPaint)
                // Increasing distance and sunlit dust soften the far
                // ridges as the camera pulls back over the modern city.
                if (town > 0f && day > 0f) {
                    drawRect(dust, alpha = town * day * .30f)
                }
                // The channel fills with windblown sand. Keep texture under the town
                // and let the roads emerge before the adjacent houses.
                if (approach > 0f) {
                    // Dust accumulates only as the town replaces the camp.
                    if (town > 0f) {
                        val fill = Brush.verticalGradient(listOf(Color.Transparent, sand.copy(alpha = .68f),
                            sand.copy(alpha = .46f)), horizon - .025f * h, h * .80f)
                        drawRect(fill, alpha = town)
                    }
                    // The first path blends into the wash at the foot of
                    // the ridge. It must not run up the distant rock face.
                    val foothill = (.38f - .55f * (elevation - shot.elevation)) * h
                    val roadStart = max(horizon + .015f * h, foothill)
                    val fadeEnd = roadStart + (center.y - roadStart) * .32f
                    fun roadBrush(color: Color) = Brush.verticalGradient(
                        listOf(color.copy(alpha = 0f), color), roadStart, fadeEnd)
                    val shoulder = roadBrush(granite)
                    val track = roadBrush(sand)
                    val village = progress((t - 6f) / 2f)
                    val wash = settled * (1f - village) * (1f - .52f * darkness)
                    if (wash > 0f) for (trail in campTrails) {
                        fun band(width: Float, drift: Float, brush: Brush, opacity: Float) {
                            path.rewind()
                            for (side in 0..1) {
                                for (j in trail.indices) {
                                    val i = if (side == 0) j else trail.lastIndex - j
                                    val section = trail[i]
                                    val edge = width * (1f + .17f * sin(i * 1.73f + side * 4f))
                                    val shift = drift * sin(i * .11f) + if (side == 0) edge else -edge
                                    val p = section.center + section.across * shift
                                    val q = project(p.x, p.y)
                                    if (side == 0 && j == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y)
                                }
                            }
                            path.close()
                            drawPath(path, brush, alpha = wash * opacity)
                        }
                        band(1.5f, 0f, shoulder, .07f)
                        band(1f, 0f, shoulder, .10f)
                        band(.91f, .09f, track, .28f)
                        band(.57f, .24f, track, .23f)
                        band(.22f, .4f, track, .16f)
                        for ((i, section) in trail.withIndex()) {
                            val p = project(section.gravel.x, section.gravel.y)
                            if (p.y <= horizon || p.y > h || p.x !in 0f..w) continue
                            val opacity = wash * progress((p.y - roadStart) / (fadeEnd - roadStart))
                            if (i % 3 == 0) continue
                            val r = scale * (.06f + .029f * (i % 8))
                            val slope = (i % 5 - 2) * .13f
                            val a = p - Offset(r, slope * r)
                            val b = p + Offset(.84f * r, .18f * r)
                            val crest = p - Offset(slope * r, .59f * r)
                            quad(a, crest, b, p + Offset(.27f * r, .38f * r),
                                granite.copy(alpha = opacity * .54f))
                            quad(a, p - Offset(.53f * r, .66f * r), crest, p,
                                limestone.copy(alpha = opacity * .68f))
                        }
                    }
                    if (wash > 0f) for ((i, stone) in talus.withIndex()) {
                        val p = project(stone.x, stone.y)
                        val r = stone.size * scale
                        if (p.x < -2*r || p.x > w + 2*r || p.y < horizon || p.y > h + r) continue
                        val opacity = wash * progress((p.y - roadStart) / (fadeEnd - roadStart))
                        drawOval(granite, p - Offset(.6f*r, .3f*r), Size(2.2f*r, .85f*r), alpha = opacity*.42f)
                        val a = p - Offset(.8f*r, .24f*r)
                        val b = p + Offset(.13f*r, -.48f*r)
                        val c = p + Offset(.72f*r, -.26f*r)
                        quad(a, c, p + Offset(.55f*r, .36f*r), p + Offset(-.52f*r, .24f*r),
                            stoneColors[0][i%9].copy(alpha = opacity))
                        quad(a, p - Offset(.35f*r, .84f*r), b, c, stoneColors[1][(i+3)%9].copy(alpha = opacity))
                    }
                    if (village > 0f) for (i in 0..3) {
                        val a = i * PI.toFloat() * .5f
                        val x = cos(a)
                        val y = sin(a)
                        // Fixed bends in metres. Project each sample before drawing
                        // so a distant bend stays beside its house through a turn.
                        path.rewind()
                        for (j in 0..56) {
                            val distance = 16f + j * 2f
                            val bend = (sin(distance * .18f + i) + .6f * sin(distance * .34f)) *
                                (.65f + 2.4f * progress((distance - 42f) / 48f))
                            val p = project(distance * x - bend * y, distance * y + bend * x)
                            if (j == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                        }
                        drawPath(path, shoulder, alpha = village * .21f,
                            style = Stroke(2.5f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(path, track, alpha = village * .56f,
                            style = Stroke(1.85f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
                drawRect(ground, alpha = (.12f + .15f * settled + .31f * town) * (1f - darkness))
                if (dusk > 0f) drawRect(Color(0xFF0C1427).copy(alpha = .12f * dusk))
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
                    // Loose grit softens the edge of the packed earth around the first houses.
                    if (t > 6f) {
                        val grit = worn * progress((t - 6f) / 1.4f)
                        for ((i, p) in rubble.withIndex()) {
                            val point = project(p.x * 1.21f, p.y * 1.24f)
                            val radius = scale * (.035f + .024f * (i % 7))
                            drawOval(granite.copy(alpha = grit * .45f), point, Size(2f * radius, radius))
                            if (i % 3 == 0) drawCircle(limestone.copy(alpha = grit), radius * .7f, point)
                        }
                    }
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
            fun DrawScope.drawCamp() {
                if (early > 0f) {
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
                        val left = foot - Offset(r, 0f)
                        val right = foot + Offset(r * 1.25f, r * .17f)
                        val crest = foot - Offset(r * .25f, r * (.55f + (i % 3) * .24f))
                        val shoulder = crest + Offset(.82f * r, r * .18f)
                        val base = foot + Offset(0f, r * .4f)
                        quad(left, right, right + Offset(r, r * .36f), base + Offset(.6f * r, r * .22f),
                            shadow.copy(alpha = early * .38f))
                        quad(left, shoulder, right, base, stoneColors[0][i % 9].copy(alpha = early))
                        quad(left, crest, shoulder, foot, stoneColors[1][i % 9].copy(alpha = early))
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
                    fun shelter(index: Int, tent: Tent) {
                        val pitched = tentGrowth(index, t)
                        if (pitched <= 0f) return
                        val width = tent.width * (.3f + .7f * pitched)
                        val u = cos(tent.bearing)
                        val v = sin(tent.bearing)
                        val depth = tent.depth
                        fun at(x: Float, y: Float, z: Float): Offset {
                            val a = x * width
                            val b = y * depth
                            return project(tent.x + u * a - v * b, tent.y + v * a + u * b, z * pitched)
                        }
                        val rope = granite.copy(alpha = pitched * .85f)
                        val inside = recess.copy(alpha = pitched)
                        val wool = lerp(granite, recess, .51f)
                        val light = lerp(granite, limestone, .32f)
                        val shade = recess.copy(alpha = pitched * .56f)
                        // Fabric hangs between supports. The front edge is held high
                        // for an open entrance, while the rear cloth falls almost to the sand.
                        fun roof(x: Float, y: Float): Offset {
                            val span = ((x + 1f) * .5f * tent.spans) % 1f
                            val slack = 4f * span * (1f - span)
                            val ridge = 2.71f - .17f * abs(x) - .42f * slack + x * tent.bearing * .36f
                            val drop = if (y < 0f) .74f else 1.95f
                            val z = ridge - drop * abs(y) - .21f * abs(y) * (1f - abs(y))
                            return at(x, y * (1f - .08f * slack), z * tent.height / 2.71f)
                        }
                        val left = at(-1f, -1f, 0f)
                        val cast = (project(1.46f, -1.36f) - center) * pitched
                        path.rewind()
                        path.segment(left, left + cast * .72f)
                        for (i in -7..8) {
                            val x = i / 8f
                            val p = at(x, -1f, 0f) + cast * (.84f + .12f * cos(x * 6f))
                            path.lineTo(p.x, p.y)
                        }
                        val tip = at(1f, 0f, 0f) + cast * 1.25f
                        path.lineTo(tip.x, tip.y)
                        val rearRight = at(1f, 1f, 0f)
                        val rearLeft = at(-1f, 1f, 0f)
                        path.lineTo(rearRight.x, rearRight.y)
                        path.lineTo(rearLeft.x, rearLeft.y)
                        path.close()
                        drawPath(path, shade)
                        // The back curtain follows the ridge so it cannot poke through a low span.
                        for (i in -8 until 8) {
                            val a = i / 8f
                            val b = (i + 1) / 8f
                            quad(at(a, .14f, 0f), at(b, .14f, 0f), roof(b, 0f), roof(a, 0f), inside)
                        }
                        for (side in listOf(-1f, 1f)) {
                            val bottom = at(side, 0f, 0f)
                            quad(bottom, at(side, 1f, 0f), roof(side, 1f), roof(side, 0f), inside)
                            quad(bottom, at(side, -.84f, 0f), roof(side, -1f), roof(side, 0f),
                                wool.copy(alpha = pitched))
                            val peg = at(side * 1.34f, -.31f, 0f)
                            drawLine(rope, roof(side, 0f), peg, scale * .048f)
                            drawLine(rope, peg, peg - Offset(0f, .21f * scale), scale * .1f)
                        }
                        // Shade broad bands across the roof, following the drape of the cloth.
                        for (row in 8 downTo -7) {
                            val y = row * .125f
                            val color = lerp(wool, light, if (row > 0) .18f else .93f + .103f * row)
                            path.rewind()
                            val start = roof(-1f, y)
                            path.moveTo(start.x, start.y)
                            for (i in -7..8) {
                                val point = roof(i / 8f, y)
                                path.lineTo(point.x, point.y)
                            }
                            for (i in 8 downTo -8) {
                                val point = roof(i / 8f, y - .125f)
                                path.lineTo(point.x, point.y)
                            }
                            path.close()
                            drawPath(path, color.copy(alpha = pitched))
                            drawPath(path, color.copy(alpha = pitched), style = Stroke(scale * .065f))
                        }
                        for (i in -8 until 8) {
                            val a = roof(i / 8f, -1f)
                            val b = roof((i + 1) / 8f, -1f)
                            val hem = Offset(0f, .2f * scale * pitched)
                            quad(a, b, b + hem, a + hem, wool.copy(alpha = pitched))
                        }
                        for (pole in 0..tent.spans) {
                            val x = 2f * pole / tent.spans - 1f
                            val top = roof(x, -1f)
                            drawLine(inside, at(x, -1f, 0f), top, scale * .12f)
                            if (pole != 0 && pole != tent.spans) continue
                            val peg = at(x * 1.22f, -1.53f, 0f)
                            drawLine(rope, top, peg, scale * .05f)
                            drawLine(rope, peg, peg - Offset(0f, .22f * scale), scale * .1f)
                        }
                    }
                    camp.forEachIndexed { index, tent -> shelter(index, tent) }
                }
            }
            val regularCount = (progress((t - 2f) / 3f) * 11 + progress((t - 6) / 3) * 65 + court * 105
                - modern * 90 + progress((t - 26f) / 3.2f) * 550)
            val walking = timeline.walkingSeconds
            val access = entryAccess(t)
            val extraCount = (sky.value.prayerActivity * progress((t - 2f) / 2f) *
                (28f + 44f * town + 40f * court + 80f * modern))
            val regular = ceil(regularCount * 1.2f).toInt().coerceAtMost(641)
            val extra = ceil(extraCount * 1.2f).toInt().coerceAtMost(192)
            val people = regular + extra
            val traces = timeline.tracks
            val sandCover = progress((t - 1.4f) / 2f) * (1f - court)
            val record = traces.begin(walking, sandCover > 0f)
            fun location(id: Int, seconds: Float): Offset {
                if (id < 1000) return pilgrimPosition(id, seconds, modern, ottoman)
                val door = camp[(id - 1000) % camp.size].door
                val gate = id % 4
                val house = oldHomes[gate] + (newHomes[gate] - oldHomes[gate]) * modern
                val campWeight = 1f - progress((t - 6.25f) / 1.75f)
                val point = pilgrimPosition(id, seconds, modern, ottoman, house, door.getDistance(), campWeight)
                if (!point.isSpecified || campWeight == 0f) return point
                val turn = (atan2(door.y, door.x) - gate * PI.toFloat() * .5f) * campWeight
                return Offset(point.x * cos(turn) - point.y * sin(turn), point.x * sin(turn) + point.y * cos(turn))
            }
            for (slot in 0 until people) {
                val id = walkerId(slot, regular)
                val alpha = if (slot < regular) walkerOpacity(slot, regularCount, 641)
                    else walkerOpacity(slot - regular, extraCount, 192)
                opacity[slot] = (alpha * batches.size).roundToInt()
                val p = location(id, walking)
                worldFeet[slot] = p.packedValue
                feet[slot] = if (p.isSpecified) project(p.x, p.y).packedValue else Offset.Unspecified.packedValue
                if (record && opacity[slot] > 0) traces.walker(id, alpha) { location(id, it) }
            }
            if (record && t < 8.2f) for (visitor in 0 until 6) traces.caravan(visitor, t)
            if (record && access > 0f) {
                // Only the sandy approach takes impressions, never the stone steps.
                traces.walker(0, access, rate = 5f, phaseOffset = 6f) { seconds ->
                    val visitor = doorwayVisitor(seconds + 1.2f, .21f + .24f * dressed)
                    if (visitor.isSpecified && visitor.x < -10.2f) Offset(0f, visitor.x) else Offset.Unspecified
                }
            }
            val zoom = camera.zoom
            val offset = Offset(camera.offsetX * w, camera.offsetY * h)
            fun drawWalkers(inFront: Boolean) {
                if (people == 0) return
                val detail = scale * zoom > 2.6f
                for (slot in 0 until people) {
                    if (opacity[slot] == 0) continue
                    val foot = Offset(feet[slot])
                    if (!foot.isSpecified || (foot.y > center.y) != inFront) continue
                    val i = walkerId(slot, regular)
                    val batch = batches[opacity[slot] - 1]
                    val height = scale * (1.46f + (i % 5) * .065f + .26f * early)
                    val gait = walking * gaitRate(i) + i * 2.4f
                    val step = sin(gait)
                    val shoulder = foot - Offset(step * scale * .045f,
                        height * .78f * forward + abs(step) * scale * .052f)
                    val halfWidth = Offset(scale * (.23f + .07f * early), 0f)
                    val hem = foot - Offset(0f, height * .1f * forward)
                    batch.shadows.segment(foot, foot + Offset(height * (.68f - 1.48f * afternoon), height * (.32f - .18f * afternoon)))
                    if (detail) {
                        // The approach to the circuit also needs the actual trail direction.
                        val stride = if (sandCover > 0f) {
                            val p = Offset(worldFeet[slot])
                            val prior = location(i, walking - .08f)
                            val delta = if (prior.isSpecified) p - prior else Offset.Zero
                            val heading = delta / delta.getDistance().coerceAtLeast(.012f)
                            val ahead = p + heading * (step * .21f) + Offset(-heading.y, heading.x) * .105f
                            project(ahead.x, ahead.y) - foot
                        } else {
                            val tangent = Offset(foot.y - center.y, -(foot.x - center.x) * up * up)
                            tangent * (step * scale * .21f / tangent.getDistance().coerceAtLeast(.01f))
                        }
                        val knee = foot - Offset(0f, height * .28f * forward)
                        batch.legs.segment(knee, foot - stride)
                        batch.legs.segment(knee, foot + stride)
                        batch.folds.segment(hem + halfWidth * .48f, shoulder + halfWidth * .4f)
                    }
                    val robe = batch.robes[min(i % 4, 2)]
                    robe.segment(hem - halfWidth, hem + halfWidth)
                    robe.lineTo(shoulder.x + halfWidth.x * .76f, shoulder.y)
                    robe.lineTo(shoulder.x - halfWidth.x * .76f, shoulder.y)
                    robe.close()
                    val head = shoulder - Offset(0f, scale * (.14f + .04f * early) * forward)
                    batch.heads.segment(head, head + Offset(0f, .02f * scale))
                }
                batches.forEachIndexed { level, batch ->
                    if (batch.heads.isEmpty) return@forEachIndexed
                    val alpha = (level + 1f) / batches.size
                    drawPath(batch.shadows, shadow, alpha, style = Stroke(scale * .42f, cap = StrokeCap.Round))
                    if (detail) drawPath(batch.legs, recess, alpha, style = Stroke(scale * .13f, cap = StrokeCap.Round))
                    batch.robes.forEachIndexed { i, robe -> drawPath(robe, fabrics[i], alpha) }
                    if (detail) drawPath(batch.folds, shadow, alpha, style = Stroke(scale * .16f))
                    drawPath(batch.heads, granite, alpha, style = Stroke(scale * (.33f + early * .09f), cap = StrokeCap.Round))
                    batch.clear()
                }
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
                // Adjacent bays overlap at shallow camera angles. Mount the light
                // on the completed inner facade, before drawing the Kaaba.
                var lampCenter = Offset.Unspecified
                for (index in start until end) {
                    val b = buildings[index]
                    val tower = b.kind == 'C' || b.kind == 'W'
                    if (b.kind == 'K' && lampCenter.isSpecified) {
                        drawTawafLamp(lampCenter, scale, forward, modern * progress(-si * 4f), darkness)
                    }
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
                    val distant = b.kind == 'D'
                    val house = distant || b.kind == 'H' || b.kind == 'V' || b.kind == 'W'
                    val base = project(b.x * expansion, b.y * expansion)
                    // Foreshorten only the dimensions of distant buildings.
                    val depth = (b.x * si + b.y * co) * up * scale
                    val perspective = if (house && depth > 0f) {
                        val d = depth / (center.y - horizon).coerceAtLeast(1f)
                        1f / sqrt(1f + d*d)
                    } else 1f
                    val visibility = when (b.kind) {
                        'V' -> 1f - progress((t - 11f) / 1.4f)
                        'H' -> progress((extent - 40f - 12f * ottoman - 29f * modern) / 6f)
                        else -> 1f
                    }
                    val birth = when {
                        b.kind == 'C' -> max(CLOCK_ERA, b.birth)
                        house -> max(6.25f + b.shade * .11f, b.birth)
                        else -> b.birth
                    }
                    val kaaba = b.kind == 'K'
                    val grown = if (kaaba) {
                        // Lay a low first course before raising the walls.
                        .045f * progress((t - birth) / .48f) + .955f * progress((t - birth - .48f) / 1.94f)
                    } else progress((t - birth) / 1.8f) * visibility
                    if (grown<=0) continue
                    if (base.x !in -42f*unit..w+42f*unit) continue
                    val roof = b.height * grown * when {
                        kaaba -> 1f - .19f * early
                        arcade -> 1f + modern + .27f * ottoman
                        minaret -> 1f + .35f * modern - .12f * ottoman
                        b.kind == 'H' -> 1f + .46f * ottoman + modern * (.32f + .16f * b.shade)
                        else -> 1f
                    }
                    if (b.kind == 'A' && modern > 0f && si < 0f && b.x == -extent) {
                        val lamp = tawafLampPosition((b.x + b.width * .5f) * expansion)
                        val localY = lamp.y / expansion - b.y
                        if (localY >= -b.depth * .5f && localY < b.depth * .5f) {
                            lampCenter = project(lamp.x, lamp.y, roof * .51f)
                        }
                    }
                    val rise = Offset(0f, -roof*scale*forward*perspective)
                    if (base.y + rise.y - (b.width + b.depth) * scale > h) continue
                    val dx = (project(b.width*expansion*perspective*.5f,0f)-center)*if(si>=0) 1f else -1f
                    val dy = (project(0f,b.depth*expansion*perspective*.5f)-center)*if(co>=0) 1f else -1f
                    val near = base-dx-dy
                    val sideA = base+dx-dy
                    val sideB = base-dx+dy
                    val far = base+dx+dy
                    val cast = (project(.68f + .23f * early - 1.5f * afternoon,
                        -.64f - .34f * early + .36f * afternoon) - center) * (roof * perspective)
                    // Cull off-screen streets after allowing for roofs and long evening shadows.
                    if (!kaaba && !tower && !minaret) {
                        val margin = (abs(dx.x) + abs(dy.x) + 3f * unit) * zoom
                        val x = base.x * zoom + offset.x
                        if (x + min(0f, cast.x) * zoom > w + margin || x + max(0f, cast.x) * zoom < -margin) continue
                    }
                    if (distant) {
                        val clay = lerp(brown[b.shade], Color(0xFF525167), dusk)
                        quad(near, sideA, sideA + rise, near + rise, lerp(clay, granite, .33f))
                        quad(near, sideB, sideB + rise, near + rise, lerp(clay, dark, .52f))
                        quad(near + rise, sideA + rise, far + rise, sideB + rise, clay)
                        if (grown > .7f) drawCircle(if (dusk > .5f) windows else recess,
                            .55f * scale * perspective, near + dx + rise * .61f)
                        continue
                    }
                    // Extrude the footprint along the light ray. The two tangent corners
                    // change with camera rotation, while the contact shadow stays at the foot.
                    val reach = cast * (1f - .15f * early) * (1f - .65f * darkness)
                    fun cross(a: Offset, b: Offset) = a.x * b.y - a.y * b.x
                    val u = if (cross(reach, dx) >= 0f) dx else -dx
                    val v = if (cross(reach, dy) >= 0f) dy else -dy
                    val tangent = u + v
                    val tip = if (cross(tangent, u - v) <= 0f) u - v else v - u
                    path.rewind()
                    path.segment(base + tangent, base + tangent + reach)
                    fun vertex(pt: Offset) = path.lineTo(pt.x, pt.y)
                    vertex(base + tip + reach)
                    vertex(base - tangent + reach)
                    vertex(base - tangent)
                    vertex(base - tip)
                    path.close()
                    val shadeAlpha = (.34f + .14f * early) * grown * (1f - .67f * darkness)
                    drawPath(path, recess.copy(alpha = shadeAlpha))
                    val contact = scale * perspective * grown
                    if (kaaba || contact * zoom > 1.2f) {
                        path.rewind()
                        path.segment(near, sideA)
                        vertex(far)
                        vertex(sideB)
                        path.close()
                        val width = contact * if (kaaba) 1.26f else 1.12f
                        val layers = if (kaaba) 7 else 3
                        for (layer in layers downTo 1) {
                            val f = layer.toFloat() / layers
                            drawPath(path, recess.copy(alpha = grown * (.84f - .76f * f) / layers),
                                style = Stroke(width * 2f * f * f, join = StrokeJoin.Round))
                        }
                    }
                    if (b.kind == 'C') {
                        clockTower(base, angle, elevation, scale, grown, darkness, towerMinute.value)
                        continue
                    }
                    // Draw the two far spans first so the masonry hides their lower levels.
                    if (kaaba && work > 0f) scaffold(far, sideA, sideB, rise, front = false)
                    val cloth = progress((t - 12.8f) / .7f)
                    val built = dressed * (1f - cloth)
                    val wall = when {
                        kaaba -> lerp(dark,Color(0xFF131419),cloth)
                        tower -> lerp(lerp(glass, limestone, .07f * b.shade), Color(0xFF314865), dusk)
                        arcade || minaret -> lerp(brown[b.shade], lit, modern)
                        else -> lerp(lerp(brown[b.shade], slate, modern * .48f), Color(0xFF605969), dusk)
                    }
                    for (face in 0..1) {
                        val end = if (face==0) sideA else sideB
                        val shade = if(face==0) .19f else .46f
                        val surface = if (kaaba) lerp(wall,Color.Black,shade) else lerp(wall,dark,shade)
                        quad(near,end,end+rise,near+rise,surface)
                        val edge = end-near
                        if (abs(edge.x) < unit && !(kaaba && dressed < 1f)) continue
                        if (kaaba && cloth < 1f) {
                            // The entrance belongs to the south-facing wall of the model.
                            val side = if (face == 0) { if (co >= 0) 0 else 2 } else if (si >= 0) 1 else 3
                            val reverse = if (face == 0) si < 0 else co < 0
                            val origin = if (reverse) end else near
                            val span = if (reverse) -edge else edge
                            val opacity = 1f - cloth
                            val levels = grown * COURSES
                            fun point(x: Float, row: Float) = origin + span * x + rise * (row / levels)
                            if (dressed < 1f) {
                                val normal = if (face == 0) -dy / (b.depth * .5f) else -dx / (b.width * .5f)
                                val relief = normal * (1f - dressed)
                                val palette = stoneColors[if (end.x > near.x) 1 else 0]
                                val detailed = scale * zoom > 2.5f
                                for (rock in masonry[side]) {
                                    if (rock.bottom >= levels) break
                                    fun anchor(vertex: Int): Offset {
                                        val v = rock.ring[vertex]
                                        return point(v.x, min(levels, v.row))
                                    }
                                    fun front(vertex: Int): Offset {
                                        val v = rock.ring[vertex]
                                        return anchor(vertex) + relief * v.depth
                                    }
                                    // The lower lip casts into the joint. The exposed end
                                    // follows the camera, including at grazing angles.
                                    val a = front(0)
                                    val bFace = front(1)
                                    val c = front(2)
                                    val d = front(3)
                                    val e = front(4)
                                    val f = front(5)
                                    val g = front(6)
                                    val hFace = front(7)
                                    val right = reverse
                                    val first = if (right) 2 else 6
                                    val last = if (right) 3 else 7
                                    quad(anchor(first), anchor(last), front(last), front(first), granite)
                                    if (detailed) {
                                        val drop = Offset(0f, scale * .14f * (1f - dressed))
                                        quad(a, bFace, bFace + drop, a + drop, shadow)
                                    }
                                    quad(anchor(4), anchor(5), f, e, stoneColors[1][rock.tint])
                                    path.rewind()
                                    path.segment(a, bFace)
                                    vertex(c)
                                    vertex(d)
                                    vertex(e)
                                    vertex(f)
                                    vertex(g)
                                    vertex(hFace)
                                    path.close()
                                    drawPath(path, palette[rock.tint])
                                    if (detailed) {
                                        val chip = f + (a - f) * (.15f + .035f * rock.tint)
                                        quad(g, f, e, chip, limestone.copy(alpha = .29f))
                                        quad(a, bFace, c, a + (f - a) * .18f, shadow)
                                    }
                                }
                            }
                            if (built > 0f) {
                                // Map the baked relief into the projected wall, with the top
                                // edge following the roof instead of stretching a screen overlay.
                                val top = origin + rise
                                wallTransform[0, 0] = span.x / masonryMap.width
                                wallTransform[0, 1] = span.y / masonryMap.width
                                wallTransform[1, 1] = -rise.y / masonryMap.height
                                wallTransform[3, 0] = top.x
                                wallTransform[3, 1] = top.y
                                withTransform({ transform(wallTransform) }) {
                                    val dimensions = IntSize(masonryMap.width, masonryMap.height)
                                    drawImage(masonryMap, IntOffset.Zero, dimensions, IntOffset.Zero,
                                        dimensions, alpha = built, filterQuality = FilterQuality.Medium)
                                }
                                val light = (if (end.x > near.x) .05f else .53f) + darkness * .18f
                                quad(near, end, end + rise, near + rise,
                                    recess.copy(alpha = light * built))
                                val spout = origin + span * .51f + rise * .925f
                                val outward = if (face == 0) -dy else -dx
                                val tip = spout + outward * .24f
                                drawLine(recess.copy(alpha = built * .53f), spout,
                                    spout - span * .065f - rise * .094f, scale * .29f)
                                drawLine(granite.copy(alpha = built), spout, tip, scale * .39f)
                                val lip = Offset(0f, scale * .13f)
                                drawLine(earth.copy(alpha = built), spout - lip, tip - lip, scale * .12f)
                            }
                            if (side == 0) {
                                fun panel(l: Float, r: Float, low: Float, high: Float, color: Color) {
                                    if (levels <= low) return
                                    val top = min(levels, high)
                                    quad(point(l,low), point(r,low), point(r,top), point(l,top), color.copy(alpha = opacity))
                                }
                                val sill = dressed * 1.9f
                                val lintel = 5f + dressed * 1.1f
                                panel(.39f, .61f, sill, lintel, granite)
                                panel(.416f, .584f, sill, lintel - .2f, recess)
                                panel(.39f, .416f, sill, lintel, stoneColors[1][6])
                                panel(.365f, .635f, lintel, lintel + .5f, stoneColors[1][7])
                                if (built > 0f) {
                                    fun wood(l: Float, r: Float, bottom: Float, top: Float, c: Color) {
                                        quad(point(l, bottom), point(r, bottom), point(r, top), point(l, top),
                                            c.copy(alpha = built * (1f - access)))
                                    }
                                    for (plank in 0..5) {
                                        val x = .425f + .025f * plank
                                        wood(x, x + .023f, sill, lintel - .32f,
                                            lerp(granite, earth, if (plank < 3) .55f else .26f))
                                    }
                                    wood(.42f, .58f, lintel - .53f, lintel - .32f, recess)
                                    wood(.49f, .5f, sill, lintel - .32f, granite)
                                    wood(.425f, .575f, sill + 2.6f, sill + 2.72f, granite)
                                    drawCircle(trim.copy(alpha = built * (1f - access)), .1f * scale, point(.52f, sill + 1.6f))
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
                            val bays = 3 + b.shade % 4
                            for (j in 1 until bays) {
                                val start = near + edge * (j.toFloat() / bays)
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
                            val door = near + edge * (.08f + .04f * b.shade)
                            quad(door, door+edge*.18f, door+edge*.18f+rise*.34f, door+rise*.34f, granite)
                            val windowsPerWall = 1 + b.shade % 3
                            for (j in 1..windowsPerWall) {
                                val start = near + edge * (j.toFloat() / (windowsPerWall + 1)) + rise * .48f
                                quad(start,start+edge*.13f,start+edge*.13f+rise*.26f,start+rise*.26f,windows)
                            }
                        }
                    }
                    // Reflected ground light fades into the lower wall.
                    if (kaaba || (house && !tower && contact * zoom > 1.5f)) {
                        val footHeight = rise * (if (kaaba) .24f else .23f)
                        val bands = if (kaaba) 5 else 1
                        for (band in 1..bands) {
                            val shift = footHeight * (band.toFloat() / bands)
                            path.rewind()
                            path.segment(sideA, near)
                            vertex(sideB)
                            vertex(sideB + shift)
                            vertex(near + shift)
                            vertex(sideA + shift)
                            path.close()
                            drawPath(path, recess.copy(alpha = .26f * grown / bands))
                        }
                        drawLine(recess.copy(alpha = .55f * grown), near, sideA, .15f * contact)
                        drawLine(recess.copy(alpha = .55f * grown), near, sideB, .15f * contact)
                    }
                    // Sunlight still reaches the floor while the walls are low.
                    val enclosure = if (kaaba) progress((roof - .6f) / 6f) else 1f
                    val roofColor = if (kaaba) lerp(earth, marble, cloth).copy(alpha = enclosure) else wall
                    quad(near + rise, sideA + rise, far + rise, sideB + rise, roofColor)
                    if (house && !tower && grown > .5f) {
                        val rim = rise * (.045f + .015f * b.shade)
                        val ledge = near + rise
                        quad(ledge, sideA+rise, sideA+rise+rim, ledge+rim, wall)
                        quad(ledge, sideB+rise, sideB+rise+rim, ledge+rim, lerp(wall, granite, .35f))
                        drawLine(sand, ledge+rim, sideA+rise+rim, .46f*unit)
                        drawLine(sand, ledge+rim, sideB+rise+rim, .46f*unit)
                    }
                    if (kaaba && t >= 6f && t < 13.5f) {
                        val wood = progress((t - 6f) / 1.1f) * (1f - cloth)
                        // A projecting timber roof precedes the dressed stone courses.
                        val overhang = .085f * (1f - dressed) * wood
                        val a = near + rise - (dx + dy) * overhang
                        val along = (sideA - near) * (1f + overhang)
                        val across = (sideB - near) * (1f + overhang)
                        if (overhang > 0f) {
                            val lip = Offset(0f, scale * overhang * 7f)
                            for (end in listOf(a + along, a + across)) {
                                quad(a, end, end + lip, a + lip, granite.copy(alpha = wood))
                                quad(a + lip, end + lip, end + lip * 2f, a + lip * 2f, shadow.copy(alpha = wood * .57f))
                            }
                            quad(a, a + along, a + along + across, a + across, earth.copy(alpha = wood))
                        }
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
                        quad(rim[0], rim[1], rim[2], rim[3], recess.copy(alpha = open * enclosure))
                        val depth = rise * -.23f
                        for (i in 0..3) {
                            val j = (i + 1) % 4
                            if (i == 1 || i == 2) {
                                // Keep the seam inside the opening, even at a grazing angle.
                                val inset = Offset(0f, min(depth.y, (rim[0].y - rim[2].y) * .17f))
                                quad(rim[i], rim[j], rim[j] + inset, rim[i] + inset, granite.copy(alpha = open * enclosure * .7f))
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
                                val delay = .09f * side + .15f * rock.outline.first().x
                                val placed = open * progress((t - birth - delay) / .22f)
                                if (placed <= 0f) continue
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
                                        quad(a, b, c, d, stoneColors[0][rock.tint].copy(alpha = placed))
                                    }
                                    val light = ((k + rock.tint) % 4) * .105f
                                    quad(d, c, crown, crown,
                                        lerp(stoneColors[1][rock.tint], limestone, light).copy(alpha = placed))
                                }
                            }
                        }
                    }

                    if (kaaba) {
                        if (built > 0f) {
                            // The timber courses and parapet run around all four sides.
                            for (end in listOf(sideA, sideB)) {
                                val edge = end - near
                                for (level in listOf(.72f, .82f)) {
                                    val rail = near + rise * level
                                    drawLine(granite.copy(alpha = built), rail, rail + edge, scale * .43f)
                                    val lip = Offset(0f, -.12f * scale)
                                    drawLine(earth.copy(alpha = built), rail + lip, rail + edge + lip, scale * .19f)
                                }
                            }
                            val top = base + rise
                            for (axis in listOf(dx, -dx, dy, -dy)) {
                                val span = if (axis == dx || axis == -dx) dy else dx
                                val a = top + axis - span
                                val bEnd = top + axis + span
                                val lift = Offset(0f, -.65f * scale * forward * built)
                                quad(a, bEnd, bEnd + lift, a + lift, granite.copy(alpha = built))
                                for (j in 0..11) {
                                    val start = a + lift + span * (j / 6f)
                                    val finish = start + span * .163f
                                    val inset = axis * -.09f
                                    quad(start, finish, finish + inset, start + inset,
                                        stoneColors[1][(j * 5) % 9].copy(alpha = built))
                                }
                            }
                        }
                        if (co > 0f && cloth < 1f) {
                            val opacity = (1f - cloth) * progress(grown * 2f)
                            val step = .21f + .24f * built
                            val count = 5
                            val left = project(-1.84f, -9.8f)
                            val right = project(1.84f, -9.8f)
                            val shade = recess.copy(alpha = opacity * .36f)
                            val throwOffset = reach * (step * count * grown / roof)
                            quad(left, right, right + throwOffset * .3f, left + throwOffset * .3f, shade)
                            val farEdge = project(if (cast.x < 0f) -1.84f else 1.84f, -7f)
                            val toe = if (cast.x < 0f) left else right
                            quad(toe, farEdge, farEdge + throwOffset, toe + throwOffset * .3f, shade)
                            drawLine(shade, left, right, .38f * scale, StrokeCap.Round)
                            for (i in 0 until count) {
                                val y = -7f - i * .56f
                                val z = (count - i) * step * grown
                                val half = 1.52f + i * .075f
                                val a = project(-half, y, z)
                                val bEnd = project(half, y, z)
                                val c = project(half, y - .56f, z)
                                val d = project(-half, y - .56f, z)
                                val drop = Offset(0f, step * grown * scale * forward)
                                val side = if (si > 0f) d else c
                                val rear = if (si > 0f) a else bEnd
                                quad(side, rear, rear + drop * (count - i).toFloat(),
                                    side + drop * (count - i).toFloat(), granite.copy(alpha = opacity))
                                quad(d, c, c + drop, d + drop, stoneColors[0][4].copy(alpha = opacity))
                                quad(a, bEnd, c, d, stoneColors[1][7 - i % 3].copy(alpha = opacity))
                            }
                        }
                        if (built > 0f) {
                            // Project the footing from the same world corner as the stone.
                            val foot = project(-8.42f, -7.42f)
                            val lift = Offset(0f, -.84f * scale * forward)
                            for (side in 0..1) {
                                if ((if (side == 0) co else si) <= 0f) continue
                                val end = if (side == 0) project(-6.22f, -7.42f) else project(-8.42f, -5.22f)
                                val inset = if (side == 0) project(-6.22f, -7f) else project(-8f, -5.22f)
                                val color = if (side == 0) limestone else stoneColors[0][6]
                                quad(foot, end, end + lift, foot + lift, color.copy(alpha = built))
                                quad(foot + lift, end + lift, inset + lift, project(-8f, -7f) + lift,
                                    marble.copy(alpha = built))
                            }
                        }
                        // Carved figures around the old sanctuary clear before the 630 CE stop.
                        val figures = built * (1f - progress((t - 9f) / .9f))
                        if (figures > 0f) {
                            for (j in 0 until 46) {
                                val a = (j + .12f * sin(j * 3.5f)) * PI.toFloat() / 23f
                                if (sin(a) < -.94f) continue
                                val radius = 13.4f + .24f * sin(4f * a)
                                val foot = project(radius * cos(a), radius * sin(a))
                                if (foot.y <= center.y) continue
                                val height = scale * (.69f + .13f * sin(j * 3.3f)) * figures
                                drawCarving(foot, height, forward, stoneColors[1][j % 9], granite, j % 3)
                            }
                            for (side in 0..1) {
                                val facing = if (side == 0) co else si
                                val sign = if (facing > 0f) -1f else 1f
                                for (j in -7..7) {
                                    if (side == 0 && co > 0f && abs(j) <= 2) continue
                                    if (j < -5 && sign < 0f) continue
                                    val r = 1.21f + .34f * sin(j * 3.73f + side)
                                    val foot = if (side == 0) project(j * .99f, sign * (7f + r))
                                        else project(sign * (8f + r), j * .91f)
                                    val size = scale * (.91f + .18f * sin(j * 2.37f + side)) * figures
                                    drawCarving(foot, size, forward, stoneColors[1 - side][(j + 7) % 9], granite, (j + 7 + side) % 3)
                                }
                            }
                        }
                        // The Black Stone is fixed at the junction of the door wall and
                        // its neighbour, never at whichever corner is closest on screen.
                        if (si > 0f || co > 0f) {
                            val reveal = progress((max(si, co)) * 5f) * progress((roof - 1.1f) / 1.6f)
                            val corner = project(blackStoneCorner.x, blackStoneCorner.y, 1.46f + .22f * built)
                            drawBlackStone(corner, scale, si, co, up, forward, reveal, cloth, darkness)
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
            val stationary = (!timeline.playing || timeline.holding) && previous == view
            previous = view
            if (!stationary) {
                planes.fill(null)
                buildings.sortWith { a, b -> (b.x * si + b.y * co).compareTo(a.x * si + a.y * co) }
            }
            val split = buildings.indexOfFirst { it.kind == 'K' } + 1
            val campVisible = early > 0f || (t > 6.25f && t < 12.6f)
            val pixelBudget = if (campVisible) 1_125_000f else 1_500_000f
            val ratio = min(1f, sqrt(pixelBudget / (size.width * size.height)))
            val pixels = IntSize((frame.width * ratio).roundToInt().coerceAtLeast(1),
                (frame.height * ratio).roundToInt().coerceAtLeast(1))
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
            if (sandCover > 0f && scale * zoom > 1.8f) {
                for (print in traces.prints) {
                    val p = print.point
                    val at = project(p.x, p.y)
                    val screen = at * zoom + offset
                    val margin = .3f * scale * zoom
                    if (screen.x < -margin || screen.x > w + margin || screen.y < -margin || screen.y > h + margin) continue
                    val fade = 1f - progress((walking - print.time) / TRACK_LIFETIME)
                    val level = (fade * print.weight * printPaths.size).roundToInt()
                    if (level <= 0) continue
                    val dir = print.direction
                    val along = (project(p.x + dir.x, p.y + dir.y) - at) * if (print.camel) .205f else .156f
                    val across = (project(p.x - dir.y, p.y + dir.x) - at) * if (print.camel) .156f else .072f
                    printPaths[level - 1].add(at, along, across, print.camel)
                }
                printPaths.forEachIndexed { i, batch ->
                    if (!batch.hollows.isEmpty) {
                        val strength = sandCover * (i + 1f) / printPaths.size
                        drawPath(batch.hollows, recess, alpha = strength * .42f)
                        if (scale * zoom > 9f) drawPath(batch.rims, lightRobe, alpha = strength * .55f, style = Stroke(scale * .032f))
                        batch.hollows.rewind()
                        batch.rims.rewind()
                    }
                }
            }
            if (campVisible) plane(3) { drawCamp() }
            fun DrawScope.caravan(inFront: Boolean) {
                if (t !in 0f..8.2f) return
                for (visitor in 0 until 6) {
                    val i = visitor % 3
                    val camel = caravanMotion(visitor, walking)
                    val p = camel.position
                    val opacity = caravanVisibility(visitor, t, p.x)
                    if (opacity <= 0f) continue
                    val foot = project(p.x, p.y)
                    if ((foot.y > center.y) != inFront) continue
                    if (abs(foot.x * zoom + offset.x - w * .5f) > w * .5f + 3f * scale * zoom) continue
                    translate(foot.x, foot.y) {
                        val size = scale * camelSize(visitor)
                        val canvas = drawContext.canvas
                        if (opacity < 1f) canvas.saveLayer(
                            androidx.compose.ui.geometry.Rect(-3f*size, -4f*size, 3f*size, 2f*size),
                            Paint().apply { alpha = opacity },
                        )
                        scale(size, size, Offset.Zero) {
                            drawCamel(camel, size / scale, walking + visitor * 1.9f, forward, granite,
                                lerp(granite, limestone, .67f - .12f * i)) { travel, lateral ->
                                val point = camel.trailPoint(visitor, travel, lateral)
                                (project(point.x, point.y) - foot) / size
                            }
                        }
                        if (opacity < 1f) canvas.restore()
                    }
                }
            }
            caravan(inFront = false)
            drawWalkers(inFront = false)
            plane(1) {
                drawBuildings(0, split)
                if (co < 0f) hijr()
            }
            // Draw moving visitors outside the cached architecture layer.
            if (access > 0f && co > 0f) {
                val age = (walking + 1.2f).mod(21f)
                val visitor = doorwayVisitor(age, .21f + .24f * dressed)
                if (visitor.isSpecified) {
                    val alpha = access * progress(co * 7f) * progress((visitor.x + 14f) * 1.5f) *
                        progress((-7f - visitor.x) * 2f)
                    val foot = project(0f, visitor.x, visitor.y)
                    val stride = sin(age * 5f)
                    val head = foot - Offset(0f, scale * forward * (1.7f + .05f * abs(stride)))
                    val knee = foot - Offset(0f, .42f * scale * forward)
                    val step = (project(0f, visitor.x + stride * .22f, visitor.y) - foot)
                    for (side in -1..1 step 2) {
                        drawLine(recess, knee, foot + step * side.toFloat(), scale * .12f, alpha = alpha)
                    }
                    drawLine(lightRobe, knee, head + Offset(0f, .41f * scale * forward),
                        scale * .51f, StrokeCap.Round, alpha = alpha)
                    drawCircle(granite, .19f * scale, head, alpha = alpha)
                }
            }
            drawWalkers(inFront = true)
            caravan(inFront = true)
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
    val stone = lerp(Color(0xFFD4BC94), Color(0xFF968679), dusk)
    val recess = Color(0xFF101B22)
    val glass = lerp(Color(0xFF456064), Color(0xFF334257), dusk)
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
    stage(35f, 37f, TOWER_LEDGE, TOWER_LEDGE, bronze)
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

internal data class CamelMotion(val position: Offset, val heading: Offset, val phase: Float, val stride: Float)

// A repeatable schedule keeps both drawing passes in sync. Each crossing has
// its own layover, with a longer or shorter wait outside the camp to compensate.
internal fun caravanMotion(visitor: Int, walkingSeconds: Float): CamelMotion {
    val eastbound = visitor >= 3
    val rank = visitor % 3
    val direction = if (eastbound) 1f else -1f
    val period = if (eastbound) 83f else 78f
    val elapsed = walkingSeconds + (if (eastbound) 22f else 26f)
    val pass = floor(elapsed / period).toInt()
    val local = elapsed.mod(period)
    val variation = (pass * 37 + if (eastbound) 11 else 23).mod(53) / 53f
    val speed = (if (eastbound) 1.48f else 1.58f) + .16f * variation
    val pauseAt = (if (eastbound) 68f else 66f) / speed
    val pause = 1.8f + 2.6f * variation
    // Integrate a linear brake and acceleration so the hooves settle
    // gradually and the train keeps its spacing while waiting at the tents.
    val brake = (local - pauseAt).coerceIn(0f, 1f)
    val restart = (local - pauseAt - 1f - pause).coerceIn(0f, 1f)
    val moving = min(local, pauseAt) + brake - brake * brake * .5f +
        restart * restart * .5f + max(0f, local - pauseAt - pause - 2f)
    val distance = moving * speed
    val along = distance - 48f - rank * 5.8f
    val x = direction * along
    val bend = laneBend(visitor, x)
    val y = caravanLane(visitor, x)
    val heading = Offset(direction, direction * .135f * 1.35f * cos(bend))
    return CamelMotion(Offset(x, y), heading, distance * (2f * PI.toFloat() / CAMEL_STEP) - visitor * 1.7f,
        1f - brake + restart)
}

// Direction and side of the sanctuary are independent. Each trail has
// a returning camel on a parallel line clear of the approaching pair.
private fun laneBend(visitor: Int, x: Float) =
    x * .135f + if (visitor == 2 || visitor >= 4) .35f else 1.2f

private fun caravanLane(visitor: Int, x: Float): Float {
    val offset = when (visitor) {
        0 -> -19.6f
        1 -> -20.1f
        2 -> 21.1f
        3 -> -23.6f
        4 -> 17.8f
        else -> 18.1f
    }
    return offset + 1.35f * sin(laneBend(visitor, x))
}

// Fade through dust at the ends of a crossing. Never accelerate a camel
// toward the edge of the screen independently of its stride.
internal fun caravanVisibility(visitor: Int, time: Float, x: Float): Float {
    val delay = (visitor % 3) * .24f
    val arrival = progress((time - delay) / 3.8f)
    val departure = progress((8.2f - time - (.48f - delay)) / 2.7f)
    return progress((48f - abs(x)) / 12f) * arrival * departure
}

internal const val CAMEL_STEP = 2.55f

// Horizontal distance from the body along the trail and vertical pad lift.
// During stance the pad travels back exactly as far as the body advances.
internal fun camelStep(phase: Float): Offset {
    val t = (phase / (2f * PI.toFloat())).mod(1f)
    val planted = .62f
    val swing = ((t - planted) / (1f - planted)).coerceAtLeast(0f)
    val travel = CAMEL_STEP * (planted * .5f - t + progress(swing))
    val lift = sin(PI.toFloat() * swing)
    return Offset(travel, .19f * lift * lift)
}

// Evaluate the normal at the pad itself so it stays fixed even on a bend.
internal fun CamelMotion.trailPoint(visitor: Int, travel: Float, lateral: Float): Offset {
    val x = position.x + heading.x * travel
    val slope = .135f * 1.35f * cos(laneBend(visitor, x))
    val across = heading.x * lateral / sqrt(1f + slope * slope)
    return Offset(x - slope * across, caravanLane(visitor, x) + across)
}

private fun CamelMotion.padPhase(front: Boolean, side: Int) =
    phase + (if (side > 0) 0f else PI.toFloat()) - (if (front) .66f else 0f)

internal fun CamelMotion.pad(front: Boolean, side: Int, size: Float): Offset {
    val step = camelStep(padPhase(front, side))
    val stance = (if (front) .78f else -.73f) * size
    return Offset(stance + step.x * stride, step.y * stride)
}

private fun DrawScope.drawCamel(
    camel: CamelMotion, size: Float, time: Float, vertical: Float, dark: Color, hide: Color,
    trail: (Float, Float) -> Offset,
) {
    val phase = camel.phase
    val stride = camel.stride
    val rest = 1f - stride
    val roll = sin(phase - .65f) * stride
    val bob = .033f * cos(phase * 2f - .8f) * stride + .018f * rest * sin(time * 2f)
    val nod = .065f * sin(phase * 2f - 1.1f) * stride + .09f * rest * sin(time * 1.4f)
    val mid = lerp(dark, hide, .58f)
    val shadow = dark.copy(alpha = .26f)
    // Keep a physical left and right throughout the turn. Only depth sorting
    // changes when the camera passes the nose or the tail.
    val near = if (trail(0f, size).y > 0f) 1 else -1
    val toward = trail(size, 0f).y > 0f
    fun point(x: Float, height: Float, side: Float = 0f) =
        trail(x * size, (side + .075f * roll) * size) - Offset(0f, (height + bob) * vertical)
    val cast = Offset(.24f, .13f)
    drawLine(shadow, trail(-.7f * size, 0f) + cast, trail(.7f * size, 0f) + cast, .58f, StrokeCap.Round)
    fun legs(side: Int) {
        val color = if (side == near) mid else dark
        for (leg in 0..1) {
            val front = (leg == 1) == toward
            val step = camel.pad(front, side, size)
            val ground = trail(step.x, side * .22f * size)
            val pad = ground - Offset(0f, .04f + step.y * vertical)
            val root = point(if (front) .78f else -.73f, 1.43f + side * roll * .045f, side * .20f)
            val reach = pad - root
            val upper = root + reach * .30f + trail((if (front) -.08f else .15f) * size, 0f)
            val bend = if (front) .08f + .85f * step.y else -.19f - .51f * step.y
            val joint = root + reach * .59f + trail(bend * size, 0f) - Offset(0f, .38f * step.y)
            val ankle = pad + trail(-.05f * size, 0f) - Offset(0f, .16f * vertical)
            drawLine(shadow, ground, ground + cast, .08f, StrokeCap.Round)
            drawOval(shadow.copy(alpha = .32f * (1f - step.y / .19f)), ground - Offset(.13f, .05f), Size(.26f, .10f))
            drawLine(color, root, upper, if (front) .22f else .28f, StrokeCap.Round)
            drawLine(color, upper, joint, .145f, StrokeCap.Round)
            drawCircle(color, .086f, joint)
            drawLine(color, joint, ankle, .09f, StrokeCap.Round)
            drawLine(color, ankle, pad, .104f, StrokeCap.Round)
            drawOval(dark, pad - Offset(.11f, .06f), Size(.22f, .10f))
        }
    }
    fun tail() {
        val tip = point(-1.1f, .76f, .14f * sin(time * 2.3f))
        val base = point(-.79f, 1.61f)
        val control = point(-1.17f, 1.45f)
        drawPath(Path().apply {
            moveTo(base.x, base.y)
            quadraticTo(control.x, control.y, tip.x, tip.y)
        }, dark, style = Stroke(.07f))
        drawCircle(dark, .085f, tip)
    }
    fun neck() {
        val base = point(.76f, 1.44f)
        val throat = point(1.28f, 1.45f)
        val poll = point(1.6f, 2.42f + nod)
        val head = point(1.75f, 2.37f + nod)
        drawPath(Path().apply {
            moveTo(base.x, base.y)
            cubicTo(throat.x, throat.y, poll.x, poll.y, head.x, head.y)
        }, mid, style = Stroke(.25f, cap = StrokeCap.Round))
        for (side in listOf(-1, 1)) {
            drawLine(mid, head, point(1.57f, 2.6f + nod, side * .13f), .085f, StrokeCap.Round)
        }
        drawCircle(mid, .18f, head)
        drawLine(mid, head, point(2.04f, 2.28f + nod), .21f, StrokeCap.Round)
        drawCircle(dark, .041f, point(1.83f, 2.43f + nod, near * .13f))
    }
    legs(-near)
    if (toward) tail() else neck()
    // Rounded volumes retain their width when viewed end-on.
    val coat = Brush.verticalGradient(listOf(hide, mid, dark), -2.3f * vertical, -.93f * vertical)
    drawLine(coat, point(-.61f, 1.43f), point(.62f, 1.43f), .8f, StrokeCap.Round)
    drawCircle(coat, .48f, point(0f, 1.8f))
    legs(near)
    if (toward) neck() else tail()
}

// A shaded housing with a luminous vertical strip mounted on the gallery.
private fun DrawScope.drawTawafLamp(
    center: Offset, scale: Float, forward: Float, opacity: Float, darkness: Float,
) {
    val half = Offset(0f, 2.7f * scale * forward)
    val green = Color(0xFF00FF72)
    val halo = Brush.radialGradient(
        listOf(green.copy(alpha = .55f + .28f * darkness), Color(0x0000F879)),
        center, scale * 6.2f,
    )
    drawLine(Color(0xFF0D3829), center - half, center + half, scale * 2.1f, alpha = opacity)
    drawCircle(halo, scale * 6.2f, center, alpha = opacity)
    drawLine(green, center - half * .92f, center + half * .92f, scale * 1.42f, alpha = opacity)
    drawLine(Color(0xFFACFFD9), center - half * .86f, center + half * .86f, scale * .46f, alpha = opacity)
}

// The mount wraps a rounded chamfer at the junction of the two walls.
// Sample one continuous contour so the crest and base have no centre seam.
private val rimSamples = List(48) { i ->
    val angle = i * (2f * PI.toFloat() / 48f)
    Offset(cos(angle), sin(angle))
}

private fun DrawScope.drawBlackStone(
    corner: Offset, scale: Float, si: Float, co: Float, up: Float, forward: Float,
    opacity: Float, cloth: Float, darkness: Float,
) {
    if (opacity <= 0f) return
    // The tangent runs diagonally across the corner. The inward axis follows
    // the bisector. Taper the hidden side as it disappears behind the masonry.
    val diagonal = scale * .7071068f
    val tangent = Offset(co + si, (co - si) * up) * diagonal
    val inward = Offset(co - si, -(co + si) * up) * diagonal
    val vertical = Offset(0f, -scale * forward)
    val wrap = progress((min(si, co) + .42f) / .55f)
    val wall = if (si < co) Offset(co, -si * up) * scale else Offset(si, co * up) * scale
    val path = Path()
    fun contour(radius: Float, depth: Float, roughness: Float = 0f): Path {
        path.rewind()
        for (i in rimSamples.indices) {
            val unit = rimSamples[i]
            val r = radius * (1f + roughness * (sin(i * 1.18f) + .5f * sin(i * 2.36f)))
            val x = unit.x * .57f * r * (1f + .09f * unit.y)
            val z = unit.y * .76f * r
            val bend = .81f * (sqrt(x * x + .0324f) - .18f)
            val curved = tangent * x + inward * (bend + depth)
            val visible = if (si < co) max(x, 0f) else min(x, 0f)
            val p = corner + curved * wrap + wall * (visible * 1.4f * (1f - wrap)) + vertical * z
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        path.close()
        return path
    }

    val shadow = Color(0xFF231915)
    val metal = lerp(Color(0xFFA68B70), Color(0xFFB9B8B3), cloth)
    val light = lerp(Color(0xFFF3DDB5), Color(0xFFFFFCED), cloth)
    val shade = lerp(shadow, metal, .38f)
    val strength = opacity * (1f - .28f * darkness)
    val center = corner - inward * .08f
    // Rolled lip, then the concave inner bevel. Reflections on the inner
    // surface reverse the light direction at the edge of the recess.
    drawPath(contour(1.08f, .015f), shadow, alpha = opacity * .64f)
    drawPath(contour(1f, -.035f), Brush.sweepGradient(
        listOf(metal, light, shade, metal, shade, light, metal, light, metal), center,
    ), alpha = strength)
    drawPath(contour(.89f, -.085f), Brush.linearGradient(
        listOf(light, metal, shade, metal), center + vertical * .7f, center - vertical * .7f,
    ), alpha = strength)
    drawPath(contour(.73f, -.09f), Brush.linearGradient(
        listOf(shadow, shade, metal, light, metal),
        center + vertical * .5f - tangent * .12f, center - vertical * .54f + tangent * .12f,
    ), alpha = strength)
    drawPath(contour(.45f, -.045f, .025f), shadow, alpha = opacity)
    drawPath(contour(.37f, -.025f, .057f), Brush.radialGradient(
        listOf(Color(0xFF493B36), Color(0xFF1D1716), Color(0xFF09080A)),
        corner - tangent * .08f + vertical * .12f, .24f * scale,
    ), alpha = opacity)
}

private fun DrawScope.drawCarving(
    foot: Offset, size: Float, forward: Float, stone: Color, dark: Color, shape: Int,
) {
    if (size <= .001f) return
    val height = (1.9f + .22f * shape) * size * forward
    val head = foot - Offset(0f, height)
    val shoulder = foot - Offset(0f, height * .71f)
    val base = foot - Offset(0f, height * .14f)
    val rim = Offset(.12f * size, 0f)
    val shade = lerp(stone, dark, .62f)
    val width = (.67f + .07f * shape) * size
    drawLine(dark.copy(alpha = .46f), foot, foot + Offset(-size, .24f * size), size * .62f)
    drawLine(shade, foot, base, width)
    drawLine(dark, base, shoulder, width * .86f, StrokeCap.Round)
    drawLine(stone, base + rim, shoulder + rim, width * .54f, StrokeCap.Round)
    drawLine(shade, shoulder - rim, base - rim * 1.7f, size * .22f, StrokeCap.Round)
    drawLine(shade, shoulder, head, size * .33f)
    drawCircle(shade, size * .32f, head)
    drawCircle(stone, size * .23f, head + rim - Offset(0f, size * .065f))
}
