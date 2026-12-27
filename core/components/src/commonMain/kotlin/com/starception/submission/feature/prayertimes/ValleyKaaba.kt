package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.starception.submission.core.images.resources.Res
import com.starception.submission.core.images.resources.valley_kaaba
import org.jetbrains.compose.resources.imageResource
import kotlin.math.*

@Composable
internal fun ValleyKaaba(sky: ValleySky, coverHeightPx: Int, orbit: State<Float>, pitch: State<Float>) {
    val image = imageResource(Res.drawable.valley_kaaba)
    if (image.width <= 1 || image.height <= 1) return
    Box(Modifier.fillMaxSize().drawWithCache {
        val height = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
        val unit = min(size.width / 400f, height / 500f)
        val cloth = Paint().apply {
            shader = ImageShader(image)
            filterQuality = FilterQuality.Medium
        }
        onDrawBehind {
            translate(size.width * .5f, height * valleyBaseline) {
                scale(unit, unit, Offset.Zero) {
                    CourtyardView(orbit.value, pitch.value).draw(this, sky, cloth, image.width / 627f)
                }
            }
        }
    })
}

// X and Z are coordinates on the marble floor. The camera orbits the footprint from ground level to overhead.
private class CourtyardView(orbit: Float, pitch: Float) {
    private val up = sin(pitch)
    private val forward = cos(pitch).coerceAtLeast(0f)
    private val azimuth = (orbit + doorViewTurns) * 2f * PI.toFloat()
    private val eye = Offset(sin(azimuth), cos(azimuth))
    private val roof = 101f
    private val distance = 310f + 390f * up

    private fun project(point: Offset, elevation: Float = 0f): Offset {
        val depth = point.x * eye.x + point.y * eye.y
        val right = point.x * eye.y - point.y * eye.x
        // Rotate the camera about a point 25 units above the marble.
        val vertical = elevation - 25f
        val perspective = distance / (distance - depth * forward - vertical * up)
        return Offset(right * perspective, (depth * up - vertical * forward) * perspective - 25f - 25f * up)
    }

    fun draw(scope: DrawScope, sky: ValleySky, cloth: Paint, textureScale: Float) {
        // The disc stays in the sky as the courtyard turns. Map its screen
        // bearing back onto the marble using the camera's right and near axes.
        val right = Offset(eye.y, -eye.x)
        val lateral = (.5f - sky.x) / .34f
        val shadow = right * (94f * lateral) + eye * (18f + 16f * lateral * lateral)
        val direction = shadow / shadow.getDistance()
        // Sample across the light disc. The edges stay anchored at the
        // footprint while the penumbra widens away from the wall.
        val across = Offset(-direction.y, direction.x)
        for (i in 0 until 18) {
            val angle = i * 2.4f
            val radius = sqrt(i / 18f)
            val ray = shadow + (across * (16f * cos(angle)) + direction * (21f * sin(angle))) * radius
            scope.drawPath(shadowPath(ray), Color(0xFF0B1929).copy(alpha = if (sky.night) .012f else .021f))
        }
        val stationInFront = (station.x * eye.x + station.y * eye.y) > 0f
        if (!stationInFront) drawStation(scope)
        drawHijr(scope, sky, near = false)
        for (face in 0..3) {
            val normal = normals[face]
            val depth = if (face % 2 == 0) halfSideWall else halfDoorWall
            val width = if (face % 2 == 0) halfDoorWall else halfSideWall
            if ((eye.x * normal.x + eye.y * normal.y) * distance * forward <= depth) continue
            val along = Offset(normal.y, -normal.x)
            val light = -(direction.x * normal.x + direction.y * normal.y)
            // Balance the warm sidelight baked into the left wall.
            val brightness = (.89f + .11f * sky.daylight + .08f * light) *
                if (face == 3) .76f else 1f
            val tint = Color(brightness.coerceAtMost(1f), (brightness * .97f).coerceAtMost(1f),
                (brightness * (1.05f - .12f * sky.daylight)).coerceAtMost(1f))
            val positions = ArrayList<Offset>(rows * (segments + 1))
            val uv = ArrayList<Offset>(rows * (segments + 1))
            for (i in 0..segments) {
                val u = i.toFloat() / segments
                val point = normal * depth + along * ((2f * u - 1f) * width)
                // Inset the two visible faces inside the source silhouette. Keep
                // the gold belt and the marble plinth aligned at the shared edge.
                val front = face == 0
                val f = if (front) u / (.76f + .24f * u) else u / (1.36f - .36f * u)
                // Keep the Black Stone on its actual corner only.
                val plain = if (face == 3) f else f * .85f
                val top = if (front) Offset(246f + 350f * f, 9f + 133f * f)
                    else Offset(31f + 215f * plain, 179f - 170f * plain)
                val bottom = if (front) Offset(244f + 372f * f, 619f - 21f * f)
                    else Offset(11f + 233f * plain, 598f + 21f * plain)
                // The source has perspective baked into it. Follow the actual
                // belt and hem lines and sample the doorway down to its sill.
                fun vertex(height: Float, sourceY: Float, avoidStone: Boolean = false) {
                    positions.add(project(point, height))
                    val v = (sourceY - top.y) / (bottom.y - top.y)
                    val x = top.x + (bottom.x - top.x) * v
                    // Pull clean folds into the two half-frame locations.
                    // The complete silver setting is drawn after both walls.
                    val clothX = when {
                        !avoidStone -> x
                        front && x < 304f -> 270f + (x - 244f) * (34f / 60f)
                        face == 3 && x > 191f -> 191f + (x - 191f) * .53f
                        else -> x
                    }
                    uv.add(Offset(clothX, sourceY) * textureScale)
                }
                val beltTop = if (front) 102f + 109f * f else 239f - 137f * plain
                val beltBottom = if (front) 159f + 92f * f else 274f - 115f * plain
                val hem = if (front) 588f - 12f * f else 579f + 9f * plain
                vertex(roof, top.y)
                vertex(85f, beltTop)
                vertex(76f, beltBottom)
                vertex(52f, (beltBottom + hem) * .5f)
                vertex(23f, hem - 94f, true)
                vertex(5f, hem - 1.5f, true)
                vertex(5f, hem + 3f)
                vertex(0f, bottom.y)
            }
            scope.drawContext.canvas.drawVertices(
                Vertices(VertexMode.Triangles, positions, uv, List(positions.size) { tint }, indices),
                BlendMode.Modulate, cloth,
            )
        }
        drawBlackStone(scope, cloth, textureScale)
        if (25f + distance * up > roof) drawRoof(scope, sky)
        drawHijr(scope, sky, near = true)
        if (stationInFront) drawStation(scope)
    }

    private fun drawBlackStone(scope: DrawScope, cloth: Paint, textureScale: Float) {
        val corner = Offset(-halfDoorWall, halfSideWall)
        // A diagonal mount spans both faces. Shorten the hidden half as
        // either wall turns away, rather than splitting the stone in two.
        val left = ((-eye.x * forward * distance - halfDoorWall) / 65f).coerceIn(0f, 1f)
        val right = ((eye.y * forward * distance - halfSideWall) / 65f).coerceIn(0f, 1f)
        if (left + right == 0f) return
        val a = corner + Offset(0f, -3.6f * left)
        val b = corner + Offset(3.6f * right, 0f)
        val mid = (a + b) * .5f
        val points = listOf(
            project(mid, 18.5f), project(b, 15.2f), project(b, 8.7f),
            project(mid, 5.4f), project(a, 8.7f), project(a, 15.2f),
        )
        scope.drawContext.canvas.drawVertices(
            Vertices(VertexMode.Triangles, points, frameUV.map { it * textureScale },
                List(points.size) { Color.White }, listOf(0, 1, 2, 0, 2, 3, 0, 3, 4, 0, 4, 5)),
            BlendMode.Modulate, cloth,
        )
    }

    private fun drawRoof(scope: DrawScope, sky: ValleySky) {
        fun perimeter(inset: Float) = Path().apply {
            for (i in normals.indices) {
                val sign = normals[i] + normals[(i + 1) % 4]
                val corner = project(Offset(sign.x * (halfDoorWall - inset), sign.y * (halfSideWall - inset)), roof)
                if (i == 0) moveTo(corner.x, corner.y) else lineTo(corner.x, corner.y)
            }
            close()
        }
        val stone = lerp(Color(0xFF91A1B8), Color(0xFFF2E6D0), sky.daylight)
        scope.drawPath(perimeter(0f), Color(0xFF191B21))
        scope.drawPath(perimeter(2f), stone)
        scope.drawPath(perimeter(5f), lerp(stone, Color(0xFF504740), .21f))
        for (i in -3..3) {
            scope.drawLine(stone, project(Offset(-41f, i * 10f), roof), project(Offset(41f, i * 10f), roof), .6f)
        }
        // The gold rainspout projects over the Hijr from the north wall.
        val lip = project(Offset(63f, 0f), roof)
        scope.drawLine(Color(0xFF885521), project(Offset(42f, 0f), roof), lip, 3.2f)
        scope.drawLine(Color(0xFFFFCF68), project(Offset(42f, 0f), roof), lip, 1.8f)
        scope.drawLine(Color(0xFFE8A341), lip, project(Offset(63f, 0f), roof - 3f), 2f)
    }

    // Project the semicircular marble enclosure in the same coordinate system
    // as the Kaaba so it foreshortens and passes behind the building.
    private fun drawHijr(scope: DrawScope, sky: ValleySky, near: Boolean) = with(scope) {
        val stone = lerp(Color(0xFFB5C5DE), Color(0xFFFFF5E6), sky.daylight)
        val trim = lerp(Color(0xFF536483), Color(0xFFA79579), sky.daylight)
        // Split the two sides at the camera plane through the Kaaba, so the
        // building can occlude individual lamps as the viewer turns.
        fun visible(point: Offset) = (point.x * eye.x + point.y * eye.y >= 0f) == near
        val wall = Path()
        for (i in 0 until hijrRim.lastIndex) {
            val a = hijrRim[i]
            val b = hijrRim[i + 1]
            if (!visible((a + b) * .5f)) continue
            val top = project(a, 9f)
            val end = project(b, 9f)
            val base = project(a)
            val foot = project(b)
            wall.rewind()
            wall.moveTo(base.x, base.y)
            wall.lineTo(foot.x, foot.y)
            wall.lineTo(end.x, end.y)
            wall.lineTo(top.x, top.y)
            wall.close()
            drawPath(wall, stone)
            drawLine(trim, base, foot, 1.2f, StrokeCap.Round)
            drawLine(trim, project(a, 5f), project(b, 5f), .6f, StrokeCap.Round)
            if (i % 3 == 1) drawCircle(trim, 1f, project(a, 5f))
            drawLine(trim, top, end, 1.6f + 4f * up, StrokeCap.Round)
            drawLine(stone, top, end, .8f + 3.6f * up, StrokeCap.Round)
        }
        // These three lanterns belong to the Hijr, separate from the tawaf sign.
        for (i in 4..28 step 12) {
            val point = hijrRim[i]
            if (!visible(point)) continue
            val base = project(point, 9f)
            val bottom = project(point, 14f)
            val cap = project(point, 20f)
            val gold = Color(0xFFB48A42)
            val glass = lerp(Color(0xFF49FF94), Color(0xFF00AB58), sky.daylight)
            drawLine(gold, base, cap, 1.2f)
            drawCircle(gold, 1.65f, base)
            drawLine(Color(0xFF69522D), bottom, cap, 4.8f, StrokeCap.Round)
            drawLine(glass, bottom, cap, 3.6f, StrokeCap.Round)
            drawLine(Color(0xFFCEFFD1), bottom, cap, 1f, StrokeCap.Round)
            drawCircle(gold, 1.8f, project(point, 21f))
            drawCircle(Color(0xFFF5D990), .85f, project(point, 22f))
        }
    }

    private fun drawStation(scope: DrawScope) = with(scope) {
        val base = project(station)
        val top = project(station, 13f)
        val factor = distance / (distance - (station.x * eye.x + station.y * eye.y) * forward + 25f * up)
        val height = ((base.y - top.y) / 13f).coerceAtLeast(0f)
        translate(base.x, base.y) {
            scale(factor, height.coerceAtLeast(.01f), Offset.Zero) {
                drawOval(Color(0x43332312), Offset(-7f, -1f), Size(14f, 2.5f))
                drawCircle(Color(0xFFD7A549), 4.6f, Offset(0f, -13f))
                drawRect(Color(0xFF8D612C), Offset(-5f, -13f), Size(10f, 13f))
                for (i in -1..1) {
                    val x = 3f * i
                    drawLine(Color(0xFFFFDB80), Offset(x, -12f), Offset(x, -2f), 1.1f)
                    drawLine(Color(0xFF443936), Offset(x + 1.3f, -10f), Offset(x + 1.3f, -4f), 1f)
                }
                for (y in listOf(-13f, -2f)) drawLine(Color(0xFFF7C76A), Offset(-5.5f, y), Offset(5.5f, y), 1.6f)
            }
        }
        if (up > 0f) {
            drawCircle(Color(0xFF926531), 5.6f * up, top)
            drawCircle(Color(0xFFD7A549), 4.6f * up, top)
            drawCircle(Color(0xFFFFE2A1), 2f * up, top - Offset(up, up))
        }
    }

    private fun shadowPath(delta: Offset): Path {
        val x = if (delta.x < 0f) -halfDoorWall else halfDoorWall
        val z = if (delta.y < 0f) -halfSideWall else halfSideWall
        val corners = listOf(Offset(-x, -z), Offset(x, -z), Offset(x, -z) + delta,
            Offset(x, z) + delta, Offset(-x, z) + delta, Offset(-x, z))
        return Path().apply {
            corners.forEachIndexed { index, corner ->
                val p = project(corner)
                if (index == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
            close()
        }
    }

    private companion object {
        val hijrRim = List(33) { i ->
            val angle = i * PI.toFloat() / 32f
            Offset(58f + 41f * sin(angle), 41f * cos(angle))
        }
        val station = Offset(24f, 94f)
        val normals = listOf(Offset(0f, 1f), Offset(1f, 0f), Offset(0f, -1f), Offset(-1f, 0f))
        val frameUV = listOf(
            Offset(243f, 510f), Offset(264f, 528f), Offset(264f, 566f),
            Offset(243f, 584f), Offset(223f, 566f), Offset(223f, 528f),
        )
        const val segments = 32
        const val rows = 8
        val indices = buildList {
            for (i in 0 until segments) {
                for (r in 0 until rows - 1) {
                    val a = rows * i + r
                    val b = a + rows
                    add(a); add(a + 1); add(b)
                    add(b); add(a + 1); add(b + 1)
                }
            }
        }
    }
}
