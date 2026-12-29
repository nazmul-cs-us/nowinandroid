package com.starception.submission.feature.prayertimes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.starception.submission.core.images.resources.Res
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

private const val WATER = .65f

@Stable
class PrayerLakeState {
    internal var mesh by mutableStateOf<ByteArray?>(null)
    internal var light by mutableStateOf<Float?>(null)
    internal var camera by mutableFloatStateOf(0f)
    internal var zoom by mutableFloatStateOf(1f)
    internal var splash by mutableStateOf(Offset.Zero)
    internal var taps by mutableIntStateOf(0)

    internal fun move(dx: Float, factor: Float) {
        camera = (camera - dx * 7f).coerceIn(-1.4f, 1.4f)
        zoom = (zoom * factor).coerceIn(1f, 1.55f)
    }
}

@Composable
fun rememberPrayerLake(): PrayerLakeState {
    val state = remember { PrayerLakeState() }
    LaunchedEffect(state) {
        state.mesh = try {
            withContext(Dispatchers.Default) {
                Res.readBytes("files/alpine.terrain").takeIf(::validTerrain)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null // The original valley stays visible when the optional mesh is unavailable.
        }
    }
    return state
}

// ALP1: three XYZ positions in signed centimetres, RGB and signed normal X.
private fun ByteArray.coordinate(i: Int) = ((this[i].toInt() and 255) or (this[i+1].toInt() shl 8)) / 100f

internal fun validTerrain(bytes: ByteArray): Boolean =
    bytes.size in 26..440004 && (bytes.size - 4) % 22 == 0 &&
        bytes.decodeToString(0, 4) == "ALP1" && (4 until bytes.size step 22).all { i ->
            (0..2).all { bytes.coordinate(i + it * 6 + 2) > 2f }
        }

/** The pager owns ordinary swipes. Only two fingers or a deliberate drag of the disc move the scene. */
fun Modifier.prayerLakeGestures(
    lake: PrayerLakeState?, sky: ValleySky?, scrollOffset: () -> Int = { 0 },
): Modifier {
    if (lake == null || sky == null) return this
    return pointerInput(lake, sky) {
        try {
            awaitEachGesture {
                val down = awaitFirstDown(false, PointerEventPass.Initial)
                if (lake.mesh == null) return@awaitEachGesture
                val w = size.width.toFloat().coerceAtLeast(1f)
                val h = size.height.toFloat().coerceAtLeast(1f)
                val y = down.position.y - scrollOffset()
                val disc = (Offset(down.position.x, y) - Offset(w * sky.x, h * sky.y)).getDistance() < 24.dp.toPx()
                var transformed = false
                var moved = false
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val point = event.changes.first()
                    val delta = point.position - down.position
                    if (delta.getDistance() > viewConfiguration.touchSlop) moved = true
                    if (event.changes.count { it.pressed } >= 2) transformed = true
                    when {
                        transformed -> {
                            if (event.changes.count { it.pressed && it.previousPressed } >= 2) {
                                lake.move(event.calculatePan().x / w, event.calculateZoom())
                            }
                            event.changes.forEach { it.consume() }
                        }
                        disc && moved && abs(delta.x) > abs(delta.y) -> {
                            lake.light = ((point.position.x / w - .16f) / .68f).coerceIn(0f, 1f)
                            point.consume()
                        }
                        !point.pressed && !moved && !point.isConsumed && y / h in .71f.. .80f -> {
                            lake.splash = Offset(point.position.x / w, y / h)
                            lake.taps++
                            point.consume()
                        }
                    }
                } while (event.changes.any { it.pressed })
                lake.light = null
            }
        } finally {
            lake.light = null
        }
    }
}

private fun ByteArray.project(w: Float, h: Float, camera: Float, zoom: Float, sky: ValleySky): Vertices {
    val count = (size - 4) / 22 * 3
    val points = ArrayList<Offset>(count)
    val colors = ArrayList<Color>(count)
    val light = (sky.progress - .5f) * .85f
    for (i in 4 until size step 22) {
        val diff = this[i+21] / 127f * light
        val rock = Color(this[i+18].toInt() and 255, this[i+19].toInt() and 255, this[i+20].toInt() and 255)
        val base = if (rock.green > rock.red * 1.3f) sky.foliage(rock, .32f) else rock
        val shade = lerp(base, if (diff > 0) Color(0xFFFFE6B3) else Color(0xFF132F52), abs(diff))
        val sunset = lerp(shade, Color(0xFFF3A068), sky.warmth * shade.red * .65f)
        val color = lerp(lerp(Color(0xFF081630), shade, .34f), sunset, sky.daylight)
        for (j in 0..2) {
            val a = i + j * 6
            val depth = coordinate(a + 2)
            val x = (coordinate(a) - camera) * zoom / depth
            val y = (coordinate(a + 4) - 1.35f) * min(zoom, 1.15f) / depth
            points.add(Offset(w * (.5f + x), h * (WATER - .79f * y)))
            colors.add(color)
        }
    }
    return Vertices(VertexMode.Triangles, points, points, colors, List(count) { it })
}

@Composable
internal fun PrayerLake(
    state: PrayerLakeState, sky: ValleySky, phase: State<Float>, heightPx: Int, top: Float, offset: Float,
) {
    val data = state.mesh ?: return
    val wave = remember { Animatable(1f) }
    LaunchedEffect(state.taps) {
        if (state.taps > 0) {
            wave.snapTo(0f)
            wave.animateTo(1f, tween(1600, easing = LinearEasing))
        }
    }
    val distance = abs(offset)
    Box(Modifier.fillMaxSize().graphicsLayer {
        alpha = 1f - distance * distance * (3f - 2f * distance)
        translationY = top
    }) {
        // Project once per camera or lighting change. The animated water has a separate display list.
        Box(Modifier.fillMaxSize().graphicsLayer().drawWithCache {
            val w = size.width
            val h = if (heightPx > 0) heightPx.toFloat() else size.height
            val line = h * WATER
            val terrain = data.project(w, h, state.camera + offset * .85f, state.zoom, sky)
            val paint = Paint().apply { color = Color.White }
            val deep = lerp(Color(0xFF08132C), Color(0xFF0B4656), sky.daylight)
            val surface = lerp(Color(0xFF526789), Color(0xFF97CED0), sky.daylight)
            val lake = Brush.verticalGradient(listOf(surface, deep), line, h * .91f)
            val veil = Brush.verticalGradient(listOf(surface.copy(alpha=.24f), deep), line, h * .82f)
            onDrawBehind {
                drawRect(lake, Offset(0f,line), Size(w,h-line))
                clipRect(0f,line,w,h) {
                    scale(1f, -.89f, Offset(0f,line)) {
                        drawContext.canvas.drawVertices(terrain, BlendMode.Modulate, paint)
                    }
                    drawRect(veil, Offset(0f,line), Size(w,h-line))
                }
                drawContext.canvas.drawVertices(terrain, BlendMode.Modulate, paint)
            }
        })
        Box(Modifier.fillMaxSize().graphicsLayer().drawWithCache {
            val w = size.width
            val h = if (heightPx > 0) heightPx.toFloat() else size.height
            val sun = if (sky.night) Color(0xFFC8DCFF) else Color(0xFFFFECC4)
            onDrawBehind {
                val time = 2f * PI.toFloat() * phase.value
                repeat(74) { i ->
                    val x = (i * .618034f % 1f) * w
                    val y = (.711f + .14f * (i * .371f % 1f)) * h
                    val glint = (1f - abs(x / w - sky.x) * 7).coerceAtLeast(0f)
                    val pulse = .5f + .5f * sin(time * 12f + i * 1.45f)
                    val length = w * (.006f + .033f * pulse)
                    drawLine(sun.copy(alpha = (.08f + .44f * glint) * pulse),
                        Offset(x,y), Offset(x+length,y), .75.dp.toPx())
                }
                val t = wave.value
                if (t < 1f) {
                    val center = Offset(w * state.splash.x, h * state.splash.y)
                    repeat(3) { i ->
                        val radius = (t - i * .12f) * min(w,h) * .29f
                        if (radius > 0) drawOval(sun.copy(alpha = .79f * (1-t)),
                            center - Offset(radius, radius * .19f), Size(radius * 2, radius * .38f),
                            style = Stroke(1.dp.toPx()))
                    }
                }
            }
        })
    }
}
