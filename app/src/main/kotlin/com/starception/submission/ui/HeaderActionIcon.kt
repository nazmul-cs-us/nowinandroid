package com.starception.submission.ui

import android.content.Context
import android.graphics.PathMeasure
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.PathParser as ComposePathParser
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.graphics.PathParser
import org.xmlpull.v1.XmlPullParser

/** Interpolate the chevron's stroke into the actual icon contours, then use the crisp vector. */
@Composable
internal fun HeaderActionIcon(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    tint: Color,
    morphProgress: () -> Float = { 1f },
) {
    val onArtwork = tint != Color.Unspecified
    val ink = if (onArtwork) tint else Color(0xFFF2F2F7)
    val modifier = Modifier.size(if (onArtwork) 20.dp else 18.dp)
    val finished by remember(morphProgress) { derivedStateOf { morphProgress() >= 1f } }
    if (finished) {
        Icon(painterResource(iconRes), contentDescription, modifier, tint = ink)
    } else {
        val context = LocalContext.current
        val contours = remember(context, iconRes) { sampleHeaderIcon(context, iconRes) }
        MorphingHeaderGlyph(contours, contentDescription, ink, modifier, morphProgress)
    }
}

/** Use the same contour morph for reader actions, without maintaining duplicate SVG assets. */
@Composable
internal fun HeaderActionIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    tint: Color = Color.White,
    modifier: Modifier = Modifier,
    morphProgress: () -> Float = { 1f },
) {
    val finished by remember(morphProgress) { derivedStateOf { morphProgress() >= 1f } }
    if (finished) {
        Icon(imageVector, contentDescription, modifier.size(18.dp), tint = tint)
    } else {
        val contours = remember(imageVector) { sampleHeaderVector(imageVector) }
        MorphingHeaderGlyph(contours, contentDescription, tint, modifier.size(18.dp), morphProgress)
    }
}

@Composable
private fun MorphingHeaderGlyph(
    contours: List<List<Offset>>,
    description: String?,
    ink: Color,
    modifier: Modifier,
    morphProgress: () -> Float,
) {
    Canvas(modifier.semantics { if (description != null) contentDescription = description }) {
        val morph = FastOutSlowInEasing.transform(((morphProgress() - .12f) / .72f).coerceIn(0f, 1f))
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            contours.forEachIndexed { index, points ->
                val path = Path()
                points.forEachIndexed { pointIndex, target ->
                    val t = pointIndex.toFloat() / (points.size - 1)
                    val chevron = if (t < .5f) {
                        Offset(9f + 12f * t, 6f + 12f * t)
                    } else {
                        Offset(21f - 12f * t, 6f + 12f * t)
                    }
                    val start = if (index == 0) chevron else Offset(12f, 12f)
                    val point = start + (target - start) * morph
                    if (pointIndex == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                }
                drawPath(
                    path = path,
                    color = ink,
                    alpha = if (index == 0) 1f else morph,
                    style = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

private fun sampleHeaderVector(vector: ImageVector): List<List<Offset>> = buildList {
    fun visit(group: VectorGroup, parent: android.graphics.Matrix) {
        val local = android.graphics.Matrix().apply {
            postTranslate(-group.pivotX, -group.pivotY)
            postScale(group.scaleX, group.scaleY)
            postRotate(group.rotation)
            postTranslate(group.pivotX + group.translationX, group.pivotY + group.translationY)
        }
        val matrix = android.graphics.Matrix(parent).apply { preConcat(local) }
        for (node in group) when (node) {
            is VectorGroup -> visit(node, matrix)
            is VectorPath -> {
                val path = android.graphics.Path(ComposePathParser().addPathNodes(node.pathData).toPath().asAndroidPath())
                path.transform(matrix)
                val measure = PathMeasure(path, false)
                do {
                    if (measure.length > 0f) {
                        val point = FloatArray(2)
                        add(List(97) { index ->
                            measure.getPosTan(measure.length * index / 96f, point, null)
                            Offset(point[0] * 24f / vector.viewportWidth, point[1] * 24f / vector.viewportHeight)
                        })
                    }
                } while (measure.nextContour())
            }
        }
    }
    visit(vector.root, android.graphics.Matrix())
}

/** Sample the existing 24×24 vector once; the reveal needs no duplicate icon path data. */
private fun sampleHeaderIcon(context: Context, @DrawableRes iconRes: Int): List<List<Offset>> = buildList {
    context.resources.getXml(iconRes).use { parser ->
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name == "path") {
                val data = parser.getAttributeValue("http://schemas.android.com/apk/res/android", "pathData")
                val path = data?.let(PathParser::createPathFromPathData)
                if (path != null) {
                    val measure = PathMeasure(path, false)
                    do {
                        if (measure.length > 0f) {
                            val coordinates = FloatArray(2)
                            add(List(97) { index ->
                                measure.getPosTan(measure.length * index / 96f, coordinates, null)
                                Offset(coordinates[0], coordinates[1])
                            })
                        }
                    } while (measure.nextContour())
                }
            }
            parser.next()
        }
    }
}
