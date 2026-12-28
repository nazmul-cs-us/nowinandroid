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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.PathParser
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

    // Render the inner lining, outer marble and coping separately. At eye
    // level the near wall hides the lining, while a lifted camera sees the rim.
    private fun drawHijr(scope: DrawScope, sky: ValleySky, near: Boolean) = with(scope) {
        val stone = lerp(Color(0xFFB5C5DE), Color(0xFFFFF5E6), sky.daylight)
        val trim = lerp(Color(0xFF354359), Color(0xFF72685B), sky.daylight)
        fun depth(point: Offset) = point.x * eye.x + point.y * eye.y
        fun visible(point: Offset) = (depth(point) >= 0f) == near
        val wall = Path()
        fun panel(a: Offset, b: Offset, c: Offset, d: Offset, color: Color) {
            wall.rewind()
            wall.moveTo(a.x, a.y)
            wall.lineTo(b.x, b.y)
            wall.lineTo(c.x, c.y)
            wall.lineTo(d.x, d.y)
            wall.close()
            drawPath(wall, color)
        }
        for (i in listOf(0, hijrRim.lastIndex)) {
            if (!visible(hijrRim[i])) continue
            val a = innerRim[i]
            val b = outerRim[i]
            if ((if (i == 0) eye.y else -eye.y) * distance * forward > 41f) {
                panel(project(a), project(b), project(b, 9f), project(a, 9f), lerp(stone, trim, .31f))
            }
        }
        val bays = (0 until hijrRim.lastIndex).filter { visible(hijrRim[it] + hijrRim[it + 1]) }
            .sortedBy { depth(hijrRim[it] + hijrRim[it + 1]) }
        for (i in bays) {
            val radial = (hijrRim[i] + hijrRim[i + 1]) * .5f - hijrCenter
            val outside = depth(radial) * distance * forward >
                radial.x * hijrCenter.x + 41f * 41f
            val rim = if (outside) outerRim else innerRim
            val a = rim[i]
            val b = rim[i + 1]
            val light = (radial.x * .6f + radial.y * .8f) / 41f
            val marble = lerp(stone, trim, if (outside) .16f - light * .14f else .53f + light * .16f)
            val top = project(a, 9f)
            val end = project(b, 9f)
            panel(project(a), project(b), end, top, marble)
            drawLine(if (i % 4 == 0) lerp(marble, trim, .32f) else marble, project(a), top, .26f)
            drawLine(trim, project(a, 1f), project(b, 1f), 1.1f, StrokeCap.Round)
            if (outside) {
                drawLine(trim, project(a, 5f), project(b, 5f), .21f, StrokeCap.Round)
                if (i % 4 == 2) {
                    val center = project((a + b) * .5f, 5f)
                    val radius = min(.79f, abs(end.x - top.x) * .38f)
                    if (radius > .2f) {
                        val origin = center - Offset(radius, .79f)
                        val size = Size(2f * radius, 1.58f)
                        drawOval(marble, origin, size)
                        drawOval(trim, origin, size, style = Stroke(.2f))
                    }
                }
            }
            val inner = project(innerRim[i], 9f)
            val outer = project(outerRim[i], 9f)
            val coping = lerp(stone, Color.White, .18f + .12f * light)
            panel(inner, outer, project(outerRim[i + 1], 9f), project(innerRim[i + 1], 9f), coping)
            drawLine(if (i % 4 == 0) lerp(coping, trim, .22f) else coping, inner, outer, .3f)
            drawLine(trim, top, end, .38f, StrokeCap.Round)
        }
        // The three fixed lanterns are independent of the tawaf start sign.
        for (point in lanterns.sortedBy { depth(it) }) {
            if (visible(point)) drawLantern(this, point)
        }
    }

    private fun drawLantern(scope: DrawScope, point: Offset) = with(scope) {
        val base = project(point, 9f)
        val tip = project(point, 27f)
        val width = distance / (distance - (point.x * eye.x + point.y * eye.y) * forward + 16f * up)
        val height = (base.y - tip.y) / 18f
        drawOval(Color(0x53251F17), base - Offset(2.2f, .65f) * width, Size(4.4f * width, 1.3f * width))
        if (height > .03f) {
            val axis = Matrix().apply {
                this[0, 0] = width
                this[1, 0] = (base.x - tip.x) / 18f
                this[1, 1] = height
                this[3, 0] = base.x
                this[3, 1] = base.y
            }
            withTransform({ transform(axis) }) { lanternBody() }
        }
        if (up > .25f) {
            drawOval(brass, project(point, 23f) - Offset(1.8f, 1.8f * up) * width,
                Size(3.6f * width, 3.6f * width * up))
            drawCircle(Color(0xFFFFDC82), .5f * width, project(point, 24f))
        }
    }

    private fun DrawScope.lanternBody() {
        drawPath(lanternFrame, brass)
        drawRect(lanternGlass, Offset(-1.51f, -13.7f), Size(3.02f, 5.4f))
        for (side in listOf(-1f, 1f)) {
            val x = side * .76f
            drawLine(Color(0x983A5423), Offset(x, -13.7f), Offset(x, -8.3f), .18f)
        }
        for (y in listOf(-14.2f, -7.9f, -1.1f)) {
            drawLine(Color(0xFFEFCC78), Offset(-1.5f, y), Offset(1.5f, y), .2f)
        }
        drawCircle(Color(0xFFEBCA7A), .37f, Offset(0f, -15.9f))
    }

    private fun drawStation(scope: DrawScope) = with(scope) {
        val base = project(station)
        val roof = project(station, 16f)
        val factor = distance / (distance - (station.x * eye.x + station.y * eye.y) * forward + 25f * up)
        val shadowHeight = (1.2f + up * 4.8f) * factor
        drawOval(Color(0x45332312), base - Offset(6.6f * factor, shadowHeight),
            Size(13.2f * factor, 2f * shadowHeight))

        // The octagonal panels turn with the courtyard. Project the corners
        // individually so the cap also has a footprint in the overhead view.
        val corners = stationOctagon.map { station + it }
        val eaves = corners.map { project(it, 16f) }
        val foot = corners.map { project(it) }
        val path = Path()
        val order = corners.indices.sortedBy { i ->
            val mid = corners[i] + corners[(i + 1) % 8]
            mid.x * eye.x + mid.y * eye.y
        }
        for (i in order) {
            val j = (i + 1) % 8
            val a = foot[i]
            val b = foot[j]
            val across = (b - a) / 4f
            val vertical = (eaves[i] - a) / 16f
            if (across.x * vertical.y - across.y * vertical.x >= 0f) continue
            val panel = Matrix().apply {
                this[0, 0] = across.x
                this[0, 1] = across.y
                this[1, 0] = vertical.x
                this[1, 1] = vertical.y
                this[3, 0] = a.x
                this[3, 1] = a.y
            }
            withTransform({ transform(panel) }) {
                drawRect(Color(0xFF251C1A), Offset(-.08f, 0f), Size(4.16f, 16f))
                drawRect(Color(0xFF976526), Offset(0f, 0f), Size(4f, 6f))
                drawPath(stationGrille, Color(0xFFE6B55E), style = Stroke(.155f))
                drawPath(stationStuds, Color(0xFFFFE9BC))
                drawPath(stationMesh, Color(0xFF4F351B), style = Stroke(.12f))
                drawLine(Color(0xFFEDBB65), Offset(0f, 0f), Offset(0f, 16f), .36f)
                for (y in stationBands) {
                    drawLine(Color(0xFF5A3514), Offset(0f, y), Offset(4f, y), .65f)
                    drawLine(Color(0xFFFFDA8B), Offset(0f, y), Offset(4f, y), .32f)
                }
                drawCircle(Color(0xFFEDBA5A), .51f, Offset(2f, 10.7f))
                drawCircle(Color(0xFF402E17), .30f, Offset(2f, 10.7f))
                val shadow = ((a.x + b.x) * .5f - base.x) / (6f * factor)
                drawRect(Color.Black.copy(alpha = (.17f + .19f * shadow).coerceIn(0f, .4f)),
                    Offset.Zero, Size(4f, 16f))
            }
        }
        val cap = project(station, 18f)
        for (i in order) {
            val a = eaves[i]
            val b = eaves[(i + 1) % 8]
            path.rewind()
            path.moveTo(a.x, a.y)
            path.lineTo(b.x, b.y)
            path.lineTo(cap.x, cap.y)
            path.close()
            val shade = ((a.x + b.x - 2f * roof.x) / (22f * factor) + .5f).coerceIn(0f, 1f)
            drawPath(path, lerp(Color(0xFFF4CD7E), Color(0xFF754619), shade))
            drawLine(Color(0xFF75521F), a, cap, .18f)
            for (rib in 1..5) {
                val start = a + (b - a) * (rib / 6f)
                drawLine(Color(0x80462C0F), start, cap, .1f)
            }
        }
        translate(cap.x, cap.y) {
            scale(factor, factor, Offset.Zero) {
                if (up > 0f) drawOval(brass, Offset(-1.56f, -1.56f * up), Size(3.12f, 3.12f * up))
                if (forward > .04f) scale(1f, forward, Offset.Zero) {
                    drawPath(stationDome, brass)
                    drawLine(Color(0xFFFFD382), Offset(-1.55f, 0f), Offset(1.55f, 0f), .32f)
                    drawLine(Color(0xFFAB792A), Offset(0f, -3f), Offset(0f, -4.1f), .4f)
                    drawArc(Color(0xFFDEA949), -46f, 272f, false,
                        Offset(-.62f, -5.2f), Size(1.24f, 1.24f), style = Stroke(.32f))
                }
            }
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
        val hijrCenter = Offset(58f, 0f)
        fun rim(radius: Float) = List(49) { i ->
            val angle = i * PI.toFloat() / 48f
            hijrCenter + Offset(radius * sin(angle), radius * cos(angle))
        }
        val hijrRim = rim(41f)
        val innerRim = rim(37.8f)
        val outerRim = rim(44.2f)
        val lanterns = listOf(hijrRim[6], hijrRim[24], hijrRim[42])
        val brass = Brush.horizontalGradient(
            listOf(Color(0xFF352713), Color(0xFFAB803C), Color(0xFFF5D68B), Color(0xFF73501D), Color(0xFF302417)),
            -1.9f, 1.9f,
        )
        val lanternGlass = Brush.horizontalGradient(
            listOf(Color(0xFF008A47), Color(0xFF52F55D), Color(0xFFB1FF7C), Color(0xFF35DE49), Color(0xFF00824C)),
            -1.51f, 1.51f,
        )
        val lanternFrame = PathParser().parsePathString(
            "M-1.9 0 V-.65 L-.64 -1.65 L-.26 -2 V-6.3 L-1.9 -7.8 V-14.4 L-.52 -15.5 " +
                "L0 -18 L.52 -15.5 L1.9 -14.4 V-7.8 L.26 -6.3 V-2 L.64 -1.65 L1.9 -.65 V0Z",
        ).toPath()
        val station = Offset(24f, 94f)
        val stationOctagon = List(8) { i ->
            val angle = (i - .5f) * PI.toFloat() / 4f
            Offset(5.35f * sin(angle), 5.35f * cos(angle))
        }
        val stationBands = floatArrayOf(.45f, 1.4f, 5f, 5.8f, 15.74f)
        val stationDome = PathParser().parsePathString(
            "M-1.4 0 V-1.8 C-1.4 -4 1.4 -4 1.4 -1.8 V0 Z",
        ).toPath()
        val stationGrille = Path().apply {
            for (row in 0..6) for (column in 0..2) {
                val x = .8f + 1.2f * column
                val y = 7.1f + 1.2f * row
                moveTo(x, y - .62f)
                lineTo(x + .51f, y - .3f)
                lineTo(x + .51f, y + .3f)
                lineTo(x, y + .62f)
                lineTo(x - .51f, y + .3f)
                lineTo(x - .51f, y - .3f)
                close()
            }
        }
        val stationStuds = Path().apply {
            for (row in 0..6) for (col in 0..3) {
                val x = .2f + 1.2f * col
                val y = 7.1f + 1.2f * row
                moveTo(x, y - .21f)
                lineTo(x + .14f, y)
                lineTo(x, y + .21f)
                lineTo(x - .14f, y)
                close()
            }
        }
        val stationMesh = Path().apply {
            for (row in 0..3) for (column in 0..4) {
                val x = .4f + .8f * column
                val y = 2f + .8f * row
                moveTo(x, y - .4f)
                lineTo(x + .4f, y)
                lineTo(x, y + .4f)
                lineTo(x - .4f, y)
                close()
            }
        }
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
