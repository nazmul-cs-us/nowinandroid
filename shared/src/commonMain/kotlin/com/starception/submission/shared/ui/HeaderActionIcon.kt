package com.starception.submission.shared.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** The same Android vector contours, sampled with the multiplatform path API. */
@Composable
internal fun HeaderActionIcon(
    settings: Boolean,
    contentDescription: String,
    tint: Color,
    morphProgress: () -> Float = { 1f },
) {
    val onArtwork = tint != Color.Unspecified
    val ink = if (onArtwork) tint else Color(0xFFF2F2F7)
    val paths = remember(settings) {
        (if (settings) SettingsContours else SearchContours).map { PathParser().parsePathString(it).toPath() }
    }
    val contours = remember(paths) {
        paths.map { path ->
            val measure = PathMeasure().apply { setPath(path, false) }
            List(97) { index -> measure.getPosition(measure.length * index / 96f) }
        }
    }
    Canvas(Modifier.size(if (onArtwork) 20.dp else 18.dp).semantics {
        this.contentDescription = contentDescription
    }) {
        val progress = morphProgress()
        val morph = FastOutSlowInEasing.transform(((progress - .12f) / .72f).coerceIn(0f, 1f))
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            if (progress >= 1f) {
                paths.forEach { path -> drawPath(path, ink,
                    style = Stroke(if (settings) 1.7f else 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            } else {
                contours.forEachIndexed { index, points ->
                    val path = Path()
                    points.forEachIndexed { pointIndex, target ->
                        val t = pointIndex.toFloat() / (points.size - 1)
                        val chevron = if (t < .5f) Offset(9f + 12f * t, 6f + 12f * t)
                            else Offset(21f - 12f * t, 6f + 12f * t)
                        val start = if (index == 0) chevron else Offset(12f, 12f)
                        val point = start + (target - start) * morph
                        if (pointIndex == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                    }
                    drawPath(path, ink, alpha = if (index == 0) 1f else morph,
                        style = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

private val SearchContours = listOf(
    "M17,10.5a6.5,6.5 0,1 1,-13 0a6.5,6.5 0,1 1,13 0",
    "M15.2,15.2L21,21"
)

/*
Settings outline adapted from Feather Icons.
    MIT License, Copyright (c) 2013-2023 Cole Bemis.
    Permission is hereby granted, free of charge, to any person obtaining a copy
    of this software and associated documentation files (the "Software"), to deal
    in the Software without restriction, including without limitation the rights
    to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
    copies of the Software, and to permit persons to whom the Software is
    furnished to do so, subject to the following conditions:
    The above copyright notice and this permission notice shall be included in all
    copies or substantial portions of the Software.
    THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
    IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
    FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
    AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
    LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
    OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
*/
private val SettingsContours = listOf(
    "M19.4,15a1.65,1.65 0,0 0,.33 1.82l.06,.06a2,2 0,0 1,0 2.83a2,2 0,0 1,-2.83 0l-.06,-.06a1.65,1.65 0,0 0,-1.82 -.33a1.65,1.65 0,0 0,-1 1.51V21a2,2 0,0 1,-2 2a2,2 0,0 1,-2 -2v-.09A1.65,1.65 0,0 0,9 19.4a1.65,1.65 0,0 0,-1.82 .33l-.06,.06a2,2 0,0 1,-2.83 0a2,2 0,0 1,0 -2.83l.06,-.06a1.65,1.65 0,0 0,.33 -1.82a1.65,1.65 0,0 0,-1.51 -1H3a2,2 0,0 1,-2 -2a2,2 0,0 1,2 -2h.09A1.65,1.65 0,0 0,4.6 9a1.65,1.65 0,0 0,-.33 -1.82l-.06,-.06a2,2 0,0 1,0 -2.83a2,2 0,0 1,2.83 0l.06,.06a1.65,1.65 0,0 0,1.82 .33H9a1.65,1.65 0,0 0,1 -1.51V3a2,2 0,0 1,2 -2a2,2 0,0 1,2 2v.09a1.65,1.65 0,0 0,1 1.51a1.65,1.65 0,0 0,1.82 -.33l.06,-.06a2,2 0,0 1,2.83 0a2,2 0,0 1,0 2.83l-.06,.06a1.65,1.65 0,0 0,-.33 1.82V9a1.65,1.65 0,0 0,1.51 1H21a2,2 0,0 1,2 2a2,2 0,0 1,-2 2h-.09a1.65,1.65 0,0 0,-1.51 1z",
    "M15,12a3,3 0,1 1,-6 0a3,3 0,1 1,6 0"
)
