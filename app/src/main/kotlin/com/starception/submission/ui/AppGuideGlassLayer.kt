package com.starception.submission.ui

import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.starception.submission.settings.components.AppGuideGlassRenderer
import com.starception.submission.settings.components.LocalAppGuideGlassRenderer

/** Capture only the page, never the guide/scrim, to avoid backdrop feedback. */
@Composable
internal fun AppGuideGlassLayer(
    modifier: Modifier = Modifier,
    guide: @Composable BoxScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    val renderer = remember(backdrop) { AndroidAppGuideGlass(backdrop) }
    CompositionLocalProvider(LocalAppGuideGlassRenderer provides renderer) {
        Box(modifier) {
            Box(Modifier.layerBackdrop(backdrop)) { content() }
            guide()
        }
    }
}

private class AndroidAppGuideGlass(private val backdrop: Backdrop) : AppGuideGlassRenderer {
    @Composable
    override fun Panel(modifier: Modifier, shape: Shape, content: @Composable () -> Unit) {
        val parent = MaterialTheme.colorScheme
        val appearance = rememberNavigationGlassAppearance(backdrop, parent.surface.luminance() < .5f)
        val dark = appearance.dark
        val ink = if (dark) Color.White else Color(0xFF15191F)
        // Keep the page visible through the plate. Reading contrast comes from
        // a separate translucent text wash, not an opaque card over the lens.
        val tint = if (dark) Color(0xFF111820).copy(alpha = .38f) else Color.White.copy(alpha = .20f)
        val readingWash = if (dark) Color.Black.copy(alpha = .26f) else Color.White.copy(alpha = .50f)
        val colors = parent.copy(primary = ink, onSurface = ink, onSurfaceVariant = ink.copy(alpha = .92f),
            primaryContainer = ink.copy(alpha = .12f), onPrimaryContainer = ink,
            surfaceContainerHigh = if (Build.VERSION.SDK_INT >= 31) readingWash else parent.surfaceContainerHigh)
        val glass = if (Build.VERSION.SDK_INT >= 31) Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = { vibrancy(); blur(3.dp.toPx()); lens(20.dp.toPx(), 32.dp.toPx(), depthEffect = true) },
            onDrawSurface = { drawRect(tint) },
        ) else Modifier
        if (Build.VERSION.SDK_INT >= 31) {
            MaterialTheme(colorScheme = colors) {
                Surface(modifier.then(appearance.samplingModifier).then(glass)
                    .border(.75.dp, ink.copy(alpha = .12f), shape), shape = shape,
                    color = Color.Transparent, contentColor = ink, content = content)
            }
        } else Surface(modifier, shape = shape, color = parent.surfaceContainerHigh, content = content)
    }
}
