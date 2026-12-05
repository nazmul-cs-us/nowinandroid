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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.toSize
import com.starception.submission.core.designsystem.component.ArtworkBackdropImage
import com.starception.submission.core.images.currentHomeArtwork
import com.starception.submission.core.images.currentHomeArtworkBitmap
import org.jetbrains.compose.resources.painterResource

private const val ArtworkOverscan = 1.12f

/** Coordinates and silhouettes for the actual artwork underneath the scrolling cover. */
class HomeCoverSkyScene {
    internal var artworkBounds by mutableStateOf<Rect?>(null)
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

/** Apply the foreground matte to the lettering. The underlying photograph is painted once. */
@Composable
fun Modifier.homeCoverForeground(scene: HomeCoverSkyScene?): Modifier {
    if (scene == null) return this
    var origin by remember { mutableStateOf<Offset?>(null) }
    return onGloballyPositioned { origin = it.localToWindow(Offset.Zero) }
        .drawWithCache {
            val position = origin
            val bounds = scene.artworkBounds
            val layers = scene.layers
            val knownSky = position != null && bounds != null &&
                layers.isNotEmpty() && layers.all { it.skyline != null && it.imageSize.width > 0f && it.imageSize.height > 0f }
            if (knownSky) {
                val localOrigin = requireNotNull(position)
                val localBounds = requireNotNull(bounds).translate(-localOrigin)
                val firstSky = layers.first().skyPath(localBounds)
                // Either foreground can cover the engraving while the two scenes blend.
                val sky = if (layers.size == 2) {
                    Path.combine(PathOperation.Intersect, firstSky, layers[1].skyPath(localBounds))
                } else firstSky
                onDrawWithContent {
                    clipRect {
                        clipRect(localBounds.left, localBounds.top, localBounds.right, localBounds.bottom) {
                            clipPath(sky) { this@onDrawWithContent.drawContent() }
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
            lineTo(left + point.x * width, (top + point.y * height - .5f).coerceAtLeast(bounds.top))
        }
        close()
    }
}
