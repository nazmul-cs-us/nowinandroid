package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.toSize
import com.starception.submission.core.designsystem.component.ArtworkBackdropImage
import com.starception.submission.core.images.currentHomeArtwork
import com.starception.submission.core.images.currentHomeArtworkBitmap
import com.starception.submission.core.images.resources.Res
import com.starception.submission.core.images.resources.home_cover_prayer_sunrise_lake
import com.starception.submission.core.images.resources.home_cover_qibla_dunes
import com.starception.submission.core.images.resources.home_cover_reading_forest_lake
import com.starception.submission.core.images.resources.home_cover_salah_misty_pines
import com.starception.submission.core.images.resources.home_cover_suggestion_mountain_road
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

private const val ArtworkOverscan = 1.12f

/** Coordinates and silhouettes for the actual artwork underneath the scrolling cover. */
class HomeCoverSkyScene {
    internal var artworkBounds by mutableStateOf<Rect?>(null)
    internal var artworkOrigin by mutableStateOf<Offset?>(null)
    internal var artworkLayer by mutableStateOf<GraphicsLayer?>(null)
    internal var layers by mutableStateOf<List<SkyLayer>>(emptyList())
}

internal data class SkyLayer(val skyline: List<Offset>?, val imageSize: Size, val travel: Float)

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
        painter to SkyLayer(resource?.let(::skylineFor), painter.intrinsicSize, (layer - swipeProgress) * .06f)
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
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (index == 0) 1f else swipeProgress },
            )
        }
    }
    if (skyScene != null) SideEffect { skyScene.layers = layers.map { it.second } }
}

/** Record the artwork and its shading once so the terrain can be drawn in front of the lettering. */
@Composable
fun Modifier.homeCoverArtworkLayer(scene: HomeCoverSkyScene?): Modifier {
    if (scene == null) return this
    val layer = rememberGraphicsLayer()
    DisposableEffect(scene, layer) {
        scene.artworkLayer = layer
        onDispose {
            if (scene.artworkLayer === layer) {
                scene.artworkLayer = null
                scene.artworkOrigin = null
                scene.artworkBounds = null
            }
        }
    }
    return onGloballyPositioned { scene.artworkOrigin = it.localToWindow(Offset.Zero) }
        .drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        }
}

/** The sky remains behind the engraving. The separated foreground is painted over it. */
@Composable
fun Modifier.homeCoverForeground(scene: HomeCoverSkyScene?): Modifier {
    if (scene == null) return this
    var origin by remember { mutableStateOf<Offset?>(null) }
    return onGloballyPositioned { origin = it.localToWindow(Offset.Zero) }
        .drawWithCache {
            val position = origin
            val bounds = scene.artworkBounds
            val sourceOrigin = scene.artworkOrigin
            val artwork = scene.artworkLayer
            val layers = scene.layers
            val knownSky = position != null && bounds != null && sourceOrigin != null && artwork != null &&
                layers.isNotEmpty() && layers.all { it.skyline != null && it.imageSize.width > 0f && it.imageSize.height > 0f }
            if (knownSky) {
                val localOrigin = requireNotNull(position)
                val localBounds = requireNotNull(bounds).translate(-localOrigin)
                val source = requireNotNull(artwork)
                val sourceOffset = requireNotNull(sourceOrigin) - localOrigin
                val firstSky = layers.first().skyPath(localBounds)
                // Either foreground can cover the engraving while the two scenes blend.
                val sky = if (layers.size == 2) {
                    Path.combine(PathOperation.Intersect, firstSky, layers[1].skyPath(localBounds))
                } else firstSky
                onDrawWithContent {
                    clipRect {
                        clipRect(localBounds.left, localBounds.top, localBounds.right, localBounds.bottom) {
                            this@onDrawWithContent.drawContent()
                            clipPath(sky, ClipOp.Difference) {
                                translate(sourceOffset.x, sourceOffset.y) { drawLayer(source) }
                            }
                        }
                    }
                }
            } else {
                // Unknown artwork has no foreground cut, so the engraving stays hidden.
                onDrawWithContent { }
            }
        }
}

private fun SkyLayer.skyPath(bounds: Rect): Path {
    // Match ArtworkBackdropImage's centered crop, overscan and horizontal travel.
    val scale = maxOf(bounds.width / imageSize.width, bounds.height / imageSize.height) * ArtworkOverscan
    val width = imageSize.width * scale
    val height = imageSize.height * scale
    val left = bounds.center.x - width / 2f + bounds.width * travel
    val top = bounds.center.y - height / 2f
    val skyline = requireNotNull(skyline)
    return Path().apply {
        moveTo(left, bounds.top)
        lineTo(left + width, bounds.top)
        skyline.asReversed().forEach { point ->
            lineTo(left + point.x * width, (top + point.y * height - 2f).coerceAtLeast(bounds.top))
        }
        close()
    }
}

/** Traced at 5% width intervals. Heights are pixels in a 460px-wide reference of each photo. */
private fun trace(height: Int, vararg samples: Int): List<Offset> =
    samples.mapIndexed { index, y -> Offset(index.toFloat() / samples.lastIndex, y.toFloat() / height) }

private val prayerSkyline = trace(690, 287, 287, 280, 265, 254, 256, 264, 267, 259, 260, 251,
    238, 256, 267, 267, 278, 286, 288, 294, 289, 285)
private val salahSkyline = trace(690, 249, 248, 244, 239, 230, 224, 217, 213, 209, 210, 204,
    198, 193, 189, 185, 172, 169, 164, 156, 150, 138)
private val readingSkyline = trace(690, 137, 143, 156, 171, 172, 154, 150, 137, 121, 125, 134,
    151, 154, 155, 162, 173, 179, 181, 182, 176, 158)
private val qiblaSkyline = trace(817, 378, 375, 367, 357, 361, 368, 372, 370, 369, 372, 375,
    374, 372, 369, 362, 349, 334, 320, 325, 333, 346)
private val roadSkyline = trace(690, 283, 299, 302, 294, 296, 270, 265, 260, 261, 254, 249,
    240, 238, 239, 232, 227, 219, 215, 220, 225, 230)

private fun skylineFor(resource: DrawableResource): List<Offset>? = when (resource) {
    Res.drawable.home_cover_prayer_sunrise_lake -> prayerSkyline
    Res.drawable.home_cover_salah_misty_pines -> salahSkyline
    Res.drawable.home_cover_reading_forest_lake -> readingSkyline
    Res.drawable.home_cover_qibla_dunes -> qiblaSkyline
    Res.drawable.home_cover_suggestion_mountain_road -> roadSkyline
    else -> null
}
