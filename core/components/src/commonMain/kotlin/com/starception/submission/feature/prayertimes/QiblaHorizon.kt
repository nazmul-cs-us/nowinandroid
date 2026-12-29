package com.starception.submission.feature.prayertimes

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Keep the resting composition quiet. A closer look reveals the full moving courtyard.
internal fun HaramPanorama.galleryReveal(): Float {
    val t = maxOf((zoom - 1f) / .85f, tilt * 3f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal fun Modifier.qiblaHorizon(sky: ValleySky, coverHeightPx: Int, camera: HaramPanorama?) =
    graphicsLayer { alpha = 1f - (camera?.galleryReveal() ?: 0f) }.drawWithCache {
        val height = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
        val unit = min(size.width / 400f, height / 500f)
        if (unit <= 0f) return@drawWithCache onDrawBehind { }
        val span = size.width / unit
        val left = -span / 2
        fun tone(dark: Long, light: Long) = lerp(Color(dark), Color(light), sky.daylight)
        val horizon = tone(0xFF566584, 0xFFEBD6AE)
        val air = tone(0xFF243654, 0xFF9DBCC4)
        val ink = tone(0xFF091326, 0xFF12383E)
        val gold = tone(0xFFFFDA93, 0xFFFFE5A1)
        val mist = Brush.verticalGradient(
            0f to air.copy(alpha = 0f), .46f to air.copy(alpha = .42f), .79f to horizon, 1f to ink,
            startY = -228f, endY = -36f,
        )
        val center = Offset(0f, -48f)
        val glow = Brush.radialGradient(
            0f to gold.copy(alpha = .85f), .46f to gold.copy(alpha = .38f),
            1f to gold.copy(alpha = 0f), center = center, radius = 156f,
        )
        val ranges = List(3) { layer ->
            Path().apply {
                moveTo(left, -36f)
                for (i in 0..80) {
                    val x = left + i * span / 80
                    val y = -76f + layer * 14f + 12f * cos(x / 52f) +
                        4f * sin(x / 18f + layer * 2f) + 2f * sin(x / 7f + layer)
                    lineTo(x, y)
                }
                lineTo(-left, -36f)
                close()
            }
        }
        val floor = Brush.verticalGradient(
            0f to ink.copy(alpha = 0f), .45f to ink, .7f to ink.copy(alpha = .4f),
            1f to ink.copy(alpha = 0f), startY = -72f, endY = 8f,
        )
        val marks = Path().apply {
            for (i in -24..24) {
                val angle = (PI * i / 48).toFloat()
                val ray = Offset(sin(angle), -cos(angle))
                val length = if (i % 6 == 0) 6f else 2f
                val from = center + ray * 96f
                val to = center + ray * (96f + length)
                moveTo(from.x, from.y)
                lineTo(to.x, to.y)
            }
        }
        onDrawBehind {
            translate(size.width / 2, height * valleyBaseline) {
                scale(unit, unit, Offset.Zero) {
                    drawRect(mist, Offset(left, -228f), Size(span, 192f))
                    ranges.forEachIndexed { i, path -> drawPath(path, ink.copy(alpha = .28f + i * .22f)) }
                    drawCircle(glow, 156f, center)
                    for (radius in listOf(92f, 105f)) {
                        drawArc(gold.copy(alpha = .85f), 180f, 180f, false,
                            center - Offset(radius, radius), Size(radius * 2, radius * 2), style = Stroke(.9f))
                    }
                    drawPath(marks, gold, style = Stroke(1f))
                    drawRect(floor, Offset(left, -72f), Size(span, 80f))
                }
            }
        }
    }
