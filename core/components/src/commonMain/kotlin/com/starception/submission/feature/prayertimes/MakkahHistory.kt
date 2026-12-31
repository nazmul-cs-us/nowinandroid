package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.Crossfade
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import org.jetbrains.compose.resources.decodeToImageBitmap
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.images.resources.Res
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class Landmark(
    val kind: Char, val x: Float, val y: Float, val width: Float, val depth: Float,
    val height: Float, val birth: Float, val shade: Int,
)

internal const val HISTORY_END = 40.5f
private const val ERA_BREAK = 3.0
// Blender times for the four historic scenes and the dated modern expansions.
private val stops = doubleArrayOf(5.0, 10.0, 15.0, 19.5, 25.0, 27.5, 30.5, 33.5)

internal data class CityShot(val turn: Float, val elevation: Float, val scale: Float)

private data class MakkahAssets(
    val layout: List<Landmark>, val track: List<CityShot>, val valley: ImageBitmap,
    val banks: ImageBitmap, val stone: ImageBitmap, val pass: ImageBitmap,
)

internal class CityTimeline {
    var pass: ImageBitmap? = null
    var valley: ImageBitmap? = null
    var banks: ImageBitmap? = null
    var stone: ImageBitmap? = null
    var track: List<CityShot> = emptyList()

    // Interpolate Blender's 24 fps track at the display refresh rate.
    fun shotAt(second: Float): CityShot {
        val frame = (second * 24f).coerceIn(0f, track.lastIndex.toFloat())
        val a = track[frame.toInt()]
        val b = track[minOf(frame.toInt() + 1, track.lastIndex)]
        val blend = frame - frame.toInt()
        return CityShot(a.turn + (b.turn - a.turn) * blend,
            a.elevation + (b.elevation - a.elevation) * blend, a.scale + (b.scale - a.scale) * blend)
    }

    var buildings by mutableStateOf(emptyList<Landmark>())
    var walkingSeconds by mutableFloatStateOf(0f)
        private set
    var seconds by mutableFloatStateOf(0f)
        private set
    private var position = 0.0
    private var remainingBreak = 0.0
    val holding get() = remainingBreak > 0.0
    val modern get() = chapter == 4
    var playing by mutableStateOf(true)
    val chapter by derivedStateOf {
        when {
            seconds < 7.7f -> 0
            seconds < 12.6f -> 1
            seconds < 17.4f -> 2
            seconds < 22.5f -> 3
            else -> 4
        }
    }
    fun advance(delta: Float, walkingDelta: Float = delta) {
        if (buildings.isEmpty()) return
        walkingSeconds += walkingDelta
        if (!playing) return
        var left = delta.toDouble()
        while (left > 0.0) {
            if (holding) {
                val waited = minOf(left, remainingBreak)
                remainingBreak -= waited
                left -= waited
                continue
            }
            val next = stops.firstOrNull { it > position } ?: HISTORY_END.toDouble()
            val travel = next - position
            if (left < travel) {
                position += left
                break
            }
            position = next
            left -= travel
            if (position >= HISTORY_END) {
                playing = false
                break
            }
            remainingBreak = ERA_BREAK
        }
        seconds = position.toFloat()
    }

    fun togglePlayback() {
        if (!playing && position >= HISTORY_END) {
            position = 0.0
            seconds = 0f
            remainingBreak = 0.0
        }
        playing = !playing
    }

    fun seek(index: Int) {
        seconds = when (index) { 0 -> 5f; 1 -> 10f; 2 -> 15f; 3 -> 19.5f; else -> HISTORY_END }
        position = seconds.toDouble()
        remainingBreak = 0.0
        playing = false
    }
}

@Composable
fun rememberMakkahPanorama(): HaramPanorama {
    val camera = remember { HaramPanorama() }
    LaunchedEffect(camera) {
        try {
            val scene = withContext(Dispatchers.Default) {
                val track = Res.readBytes("files/makkah.camera").decodeToString().lineSequence()
                    .filter { it.isNotBlank() }.map {
                        val (turn, elevation, scale) = it.split(',')
                        CityShot(turn.toFloat(), elevation.toFloat(), scale.toFloat())
                    }.toList()
                require(track.size == (HISTORY_END * 24).toInt() + 1)
                val valley = Res.readBytes("files/makkah-valley.png").decodeToImageBitmap()
                val layout = Res.readBytes("files/makkah.city").decodeToString().lineSequence().filter { it.isNotBlank() }.map {
                    val fields = it.split(',')
                    Landmark(fields[0].single(), fields[1].toFloat(), fields[2].toFloat(), fields[3].toFloat(),
                        fields[4].toFloat(), fields[5].toFloat(), fields[6].toFloat(), fields[7].toInt())
                }.toList()
                val banks = Res.readBytes("files/makkah-banks.png").decodeToImageBitmap()
                require(banks.width == valley.width && banks.height == valley.height)
                val stone = Res.readBytes("files/makkah-stone.png").decodeToImageBitmap()
                val pass = Res.readBytes("files/makkah-pass.png").decodeToImageBitmap()
                MakkahAssets(layout, track, valley, banks, stone, pass)
            }
            camera.timeline.track = scene.track
            camera.timeline.valley = scene.valley
            camera.timeline.banks = scene.banks
            camera.timeline.stone = scene.stone
            camera.timeline.pass = scene.pass
            camera.timeline.buildings = scene.layout
        } catch (e: CancellationException) {
            throw e
        } catch (failure: Exception) {
            println("Makkah scene unavailable: ${failure.message}")
            // Keep the existing contemporary panorama if the city asset is unavailable.
        }
    }
    return camera
}

private val years = listOf("~2000 BCE", "630 CE", "~750 CE", "1700 CE", "Now")
private val milestones = listOf(
    "Ibrahim and Ismail raise the foundations · Islamic tradition",
    "The Kaaba is rededicated to the worship of one God",
    "The sanctuary expands around the Kaaba",
    "Ottoman domes and minarets frame the courtyard",
)

@Composable
fun MakkahTimeline(camera: HaramPanorama, modifier: Modifier = Modifier, compact: Boolean = false) {
    val time = camera.timeline
    if (time.buildings.isEmpty()) return
    val chapter = time.chapter
    val playing = time.playing
    DisposableEffect(camera) { onDispose { camera.choosingEra = false } }
    val expanded = camera.choosingEra
    val shadow = with(LocalDensity.current) {
        Shadow(Color.Black, Offset(0f, 1.dp.toPx()), 4.dp.toPx())
    }
    val year by remember(time) {
        derivedStateOf {
            when {
                time.seconds >= 34.5f -> "2026 CE"
                time.seconds >= 32f -> "2022 CE"
                time.seconds >= 28.5f -> "2010 CE"
                time.seconds >= 26f -> "2003 CE"
                time.modern -> "1990 CE"
                else -> years[time.chapter]
            }
        }
    }
    Column(modifier.widthIn(max = 390.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Box(
                Modifier.size(44.dp).clickable {
                    camera.choosingEra = false
                    time.togglePlayback()
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (playing) "Pause history" else if (time.seconds == HISTORY_END) "Replay history" else "Play history",
                    tint = Color.White,
                    modifier = Modifier.size(29.dp).background(Color(0x66101D29), CircleShape).padding(6.dp),
                )
            }
            Row(
                Modifier.heightIn(min = 44.dp).clickable {
                    camera.choosingEra = !expanded
                }.semantics { contentDescription = if (expanded) "Hide eras" else "Choose era" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Crossfade(year, label = "Makkah year") { label ->
                    Text(
                        label, color = Color.White, fontWeight = FontWeight.SemiBold,
                        fontSize = if (compact) 19.sp else 26.sp, letterSpacing = .6.sp,
                        style = TextStyle(shadow = shadow),
                    )
                }
                Icon(
                    if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    null, tint = Color.White, modifier = Modifier.padding(horizontal = 6.dp).size(20.dp),
                )
            }
        }
        if (expanded) {
            Row(Modifier.fillMaxWidth().background(Color(0xE0101D29), CircleShape)) {
                years.forEachIndexed { index, label ->
                    Box(
                        Modifier.weight(if (index == 0) 1.35f else 1f).heightIn(min = 44.dp)
                            .semantics { selected = chapter == index }.clickable {
                                time.seek(index)
                                camera.choosingEra = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = if (index == chapter) Color(0xFFFFDB99) else Color.White,
                            fontSize = 12.sp, lineHeight = 15.sp, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        if (!playing && (!compact || expanded) && !time.modern) {
            Text(
                milestones[chapter], color = Color.White,
                modifier = Modifier.widthIn(max = 295.dp).padding(horizontal = 8.dp),
                fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center, style = TextStyle(shadow = shadow),
            )
        }
    }
}
