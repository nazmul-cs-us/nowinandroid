package com.starception.submission.feature.prayertimes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// These short accents share the scene clock. No extra gesture targets, timers or audio.
internal fun DrawScope.drawDiscovery(page: Int, t: Float, sky: ValleySky, height: Float) {
    val w = size.width
    val unit = min(w / 400f, height / 500f)
    if (unit <= 0f || t <= 0f || t >= 1f) return
    val fade = min(1f, min(t, 1f - t) * 5f)
    val light = if (sky.night) Color(0xFFFFDC9C) else Color(0xFFFFF4CD)
    fun glow(point: Offset, strength: Float, radius: Float) {
        drawCircle(light, radius * unit * 4f, point, alpha = .08f * strength)
        drawCircle(light, radius * unit * 2f, point, alpha = .2f * strength)
        drawCircle(light, radius * unit, point, alpha = strength)
    }
    when (page) {
        0 -> {
            // A meteor and its tapering trail stay above the countdown.
            for (i in 0..22) {
                val u = t * 1.3f - i * .009f
                if (u <= 0f || u >= 1f) continue
                val point = Offset(w * (.94f - .84f * u), height * (.17f + .15f * u))
                val intensity = (1f - i / 23f) * sin(u * PI.toFloat()) * fade
                if (i == 0) glow(point, intensity, 1.9f)
                else drawLine(light, point, point + Offset(w * .008f, -height * .0014f),
                    unit * (1.6f - i * .05f), StrokeCap.Round, alpha = intensity)
            }
        }
        1 -> {
            // Fireflies drift up from the cypress grove on either side of the mosque.
            repeat(20) { i ->
                val a = i * 7.1f + t * 5f
                val side = if (i % 2 == 0) -1f else 1f
                val x = w * .5f + side * (86f + (i * 29 % 94) + 9f * sin(a)) * unit
                val y = height * .71f - ((i * 17 % 58) + 64f * t + 6f * cos(a)) * unit
                glow(Offset(x, y), fade * (.6f + .4f * sin(a * 2f)), 1.25f)
            }
        }
        2 -> {
            // A skipping stone leaves three widening rings across the near water.
            repeat(3) { i ->
                val age = (t - i * .16f) / .66f
                if (age <= 0f || age >= 1f) return@repeat
                val point = Offset(w * (.31f + i * .16f), height * valleyBaseline - i * 5f * unit)
                val radius = (3f + age * 33f) * unit
                drawOval(light, point - Offset(radius, radius * .19f), Size(radius * 2, radius * .38f),
                    alpha = (1f - age) * fade, style = Stroke(1.25f * unit))
                glow(point - Offset(0f, 12f * unit * sin(min(1f, age * 3f) * PI.toFloat())),
                    fade * (1f - age), 1.25f)
            }
        }
        3 -> {
            // An eight-point geometric halo traces itself around the sun or moon.
            val center = Offset(w * sky.x, height * sky.y)
            val radius = unit * (22f + 8f * t)
            val step = PI.toFloat() / 4f
            repeat(8) { i ->
                val a = i * step + t * step
                val point = center + Offset(cos(a), sin(a)) * radius
                val end = center + Offset(-sin(a), cos(a)) * radius
                drawLine(light, point, point + (end - point) * min(1f, t * 2.5f),
                    .85f * unit, StrokeCap.Round, alpha = fade * .75f)
                glow(point, fade, 1.1f)
            }
        }
        4 -> {
            // A breeze lifts a small spiral of sunlit sand above the oasis.
            repeat(32) { i ->
                val a = i * 2.4f + t * 11f
                val rise = (i / 32f + t) % 1f
                val x = w * (.5f + oasisX + .38f * t) + (4f + rise * 23f) * unit * sin(a)
                val y = height * valleyBaseline - (24f + 85f * rise) * unit
                glow(Offset(x, y), fade * sin(rise * PI.toFloat()), .95f)
            }
        }
    }
}
