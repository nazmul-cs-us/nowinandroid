package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.toSize
import com.starception.submission.core.designsystem.component.ArtworkBackdropImage
import com.starception.submission.core.images.currentHomeArtwork
import com.starception.submission.core.images.currentHomeArtworkBitmap
import org.jetbrains.compose.resources.painterResource

private const val ArtworkOverscan = 1.12f
private const val PortraitSkyFraction = .25f
private const val EngravingSkySpan = .60f
private const val MaxPortraitZoom = 1.22f

/** Coordinates and silhouettes for the actual artwork underneath the scrolling cover. */
class HomeCoverSkyScene {
    internal var artworkBounds by mutableStateOf<Rect?>(null)
    internal var layers by mutableStateOf<List<SkyLayer>>(emptyList())
}

internal data class SkyLayer(
    val page: Int,
    val skyline: List<Offset>?,
    val imageSize: Size,
    val travel: Float,
    val foreground: Painter?,
)

@Composable
fun HomeCoverArtworkImages(
    lowerPage: Int,
    swipeProgress: Float,
    useNightArtwork: Boolean,
    skyScene: HomeCoverSkyScene? = null,
) {
    val visibleLayers = if (swipeProgress > .001f) 2 else 1
    val layers = (0 until visibleLayers).map { layer ->
        val page = (lowerPage + layer) % 5
        val downloaded = currentHomeArtworkBitmap(page)
        val resource = if (downloaded == null) currentHomeArtwork(page, useNightArtwork) else null
        val painter = if (resource != null) painterResource(resource) else remember(downloaded) {
            BitmapPainter(requireNotNull(downloaded))
        }
        painter to SkyLayer(
            page = page,
            skyline = resource?.let(::skylineFor),
            imageSize = painter.intrinsicSize,
            travel = (layer - swipeProgress) * .06f,
            foreground = resource?.let(::foregroundFor)?.let { painterResource(it) },
        )
    }
    val trackScene = if (skyScene == null) Modifier else Modifier.onGloballyPositioned { coordinates ->
        skyScene.artworkBounds = Rect(coordinates.localToWindow(Offset.Zero), coordinates.size.toSize())
    }
    Box(Modifier.fillMaxSize().then(trackScene)) {
        layers.forEachIndexed { index, (painter, sky) ->
            ArtworkBackdropImage(
                painter = painter,
                overscan = ArtworkOverscan,
                horizontalTravel = sky.travel,
                portraitCrop = if (sky.skyline != null) { size -> sky.artworkRect(Rect(Offset.Zero, size)) } else null,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (index == 0) 1f else swipeProgress },
            )
        }
    }
    if (skyScene != null) SideEffect { skyScene.layers = layers.map { it.second } }
}

/** Composite the source terrain's alpha over the lettering without repainting the shaded photo. */
@Composable
fun Modifier.homeCoverForeground(scene: HomeCoverSkyScene?, page: Int? = null): Modifier {
    if (scene == null) return this
    var origin by remember { mutableStateOf<Offset?>(null) }
    return onGloballyPositioned { origin = it.localToWindow(Offset.Zero) }
        .drawWithCache {
            val position = origin
            val bounds = scene.artworkBounds
            // A caption belongs to its own photograph, not the intersection of
            // both silhouettes while the photographs are crossfading.
            val layer = scene.layers.firstOrNull { page == null || it.page == page }
            val knownSky = position != null && bounds != null &&
                layer != null && layer.foreground != null && layer.imageSize.width > 0f && layer.imageSize.height > 0f
            if (knownSky) {
                val localOrigin = requireNotNull(position)
                val localBounds = requireNotNull(bounds).translate(-localOrigin)
                val terrain = requireNotNull(layer)
                val foreground = requireNotNull(terrain.foreground)
                // Exactly the same crop/parallax transform as the background photograph.
                val crop = terrain.artworkRect(localBounds)
                val isolate = Paint()
                val knockout = Paint().apply { blendMode = BlendMode.DstOut }
                onDrawWithContent {
                    clipRect(localBounds.left, localBounds.top, localBounds.right, localBounds.bottom) {
                        drawIntoCanvas { canvas ->
                            // Isolate only the caption. Terrain alpha covers its pixels,
                            // leaving the original photo and all its lighting unchanged.
                            canvas.saveLayer(Rect(Offset.Zero, size), isolate)
                            try {
                                this@onDrawWithContent.drawContent()
                                canvas.saveLayer(Rect(Offset.Zero, size), knockout)
                                try {
                                    translate(crop.left, crop.top) { with(foreground) { draw(crop.size) } }
                                } finally { canvas.restore() }
                            } finally { canvas.restore() }
                        }
                    }
                }
            } else {
                // Unknown artwork has no foreground cut, so the engraving stays hidden.
                onDrawWithContent { }
            }
        }
}

/** Measure the highest and lowest edges of the foreground across a span of text. */
internal fun HomeCoverSkyScene.foregroundSpan(page: Int, left: Float, right: Float): ClosedFloatingPointRange<Float>? {
    val bounds = artworkBounds ?: return null
    if (bounds.height <= bounds.width) return null
    val layer = layers.firstOrNull { it.page == page } ?: return null
    val skyline = layer.skyline ?: return null
    val crop = layer.artworkRect(bounds)
    if (crop.width <= 0f || !crop.width.isFinite()) return null

    val edge = skyline.heightRange((left - crop.left) / crop.width, (right - crop.left) / crop.width)
    return (crop.top + edge.start * crop.height)..(crop.top + edge.endInclusive * crop.height)
}

private fun List<Offset>.heightRange(left: Float, right: Float): ClosedFloatingPointRange<Float> {
    val start = left.coerceIn(0f, 1f) * lastIndex
    val end = right.coerceIn(0f, 1f) * lastIndex
    fun ridgeAt(index: Float): Float {
        val lower = index.toInt()
        val y = this[lower].y
        return y + (this[(lower + 1).coerceAtMost(lastIndex)].y - y) * (index - lower)
    }
    val leftHeight = ridgeAt(start)
    val rightHeight = ridgeAt(end)
    var highest = minOf(leftHeight, rightHeight)
    var lowest = maxOf(leftHeight, rightHeight)
    for (index in kotlin.math.ceil(start).toInt()..end.toInt()) {
        highest = minOf(highest, this[index].y)
        lowest = maxOf(lowest, this[index].y)
    }
    return highest..lowest
}

private fun SkyLayer.artworkRect(bounds: Rect): Rect {
    val baseScale = maxOf(bounds.width / imageSize.width, bounds.height / imageSize.height) * ArtworkOverscan
    val contour = skyline
    val portrait = contour != null && bounds.height > bounds.width
    var scale = baseScale
    var top = bounds.center.y - imageSize.height * scale / 2f
    if (portrait && contour != null && baseScale.isFinite() && baseScale > 0f) {
        // Measure the crest under the caption, rather than terrain at the cropped edges.
        // Use the centered crop for this reference so it stays fixed during horizontal parallax.
        val halfSpan = bounds.width * EngravingSkySpan / (2f * imageSize.width * baseScale)
        val ridge = contour.heightRange(.5f - halfSpan, .5f + halfSpan).start.coerceIn(.01f, .99f)
        val target = bounds.height * PortraitSkyFraction
        val requiredHeight = maxOf(target / ridge, (bounds.height - target) / (1f - ridge))
        scale = (requiredHeight / imageSize.height).coerceIn(baseScale, baseScale * MaxPortraitZoom)
        val height = imageSize.height * scale
        top = (bounds.top + target - ridge * height).coerceIn(bounds.bottom - height, bounds.top)
    }
    val width = imageSize.width * scale
    val left = bounds.center.x - width / 2f + bounds.width * travel
    return Rect(Offset(left, top), Size(width, imageSize.height * scale))
}
