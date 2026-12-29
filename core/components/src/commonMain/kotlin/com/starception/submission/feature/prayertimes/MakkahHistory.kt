package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

internal class CityTimeline {
    var buildings by mutableStateOf(emptyList<Landmark>())
    var seconds by mutableFloatStateOf(0f)
    var modern by mutableStateOf(false)
    var playing by mutableStateOf(true)
    val chapter by derivedStateOf {
        when {
            seconds < 4f -> 0
            seconds < 9f -> 1
            seconds < 14f -> 2
            else -> 3
        }
    }
    fun advance(delta: Float) {
        if (!playing || buildings.isEmpty()) return
        seconds = (seconds + delta).coerceAtMost(20f)
        if (seconds >= 20f) playing = false
    }
    fun seek(index: Int) {
        modern = index == 4
        seconds = when (index) { 0 -> 2f; 1 -> 7f; 2 -> 12f; else -> 20f }
        playing = false
    }
}

@Composable
fun rememberMakkahPanorama(): HaramPanorama {
    val camera = remember { HaramPanorama() }
    LaunchedEffect(camera) {
        try {
            camera.timeline.buildings = withContext(Dispatchers.Default) {
                Res.readBytes("files/makkah.city").decodeToString().lineSequence().filter { it.isNotBlank() }.map {
                    val fields = it.split(',')
                    Landmark(fields[0].single(), fields[1].toFloat(), fields[2].toFloat(), fields[3].toFloat(),
                        fields[4].toFloat(), fields[5].toFloat(), fields[6].toFloat(), fields[7].toInt())
                }.toList()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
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
    val chapter = if (time.modern) 4 else time.chapter
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.widthIn(max = 390.dp).fillMaxWidth().background(Color(0xDC101D29), CircleShape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val playing = time.playing
            Box(Modifier.size(44.dp).clickable {
                time.modern = false
                if (time.seconds >= 20f) time.seconds = 0f
                time.playing = !playing
            }, contentAlignment = Alignment.Center) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (playing) "Pause history" else "Play history", tint = Color(0xFFFFDB99), modifier = Modifier.size(19.dp))
            }
            years.forEachIndexed { index, year ->
                Box(Modifier.weight(if (index == 0) 1.3f else 1f).heightIn(min = 44.dp)
                    .semantics { selected = chapter == index }.clickable { time.seek(index) },
                    contentAlignment = Alignment.Center) {
                    Text(year, color = if (index == chapter) Color(0xFFFFDB99) else Color.White,
                        fontSize = 11.sp, lineHeight = 14.sp)
                }
            }
        }
        if (!compact && !time.modern) Text(milestones[chapter], color = Color.White,
            modifier = Modifier.padding(top = 4.dp).background(Color(0x990E1925), CircleShape).padding(horizontal = 14.dp, vertical = 5.dp),
            fontSize = 12.sp, lineHeight = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
