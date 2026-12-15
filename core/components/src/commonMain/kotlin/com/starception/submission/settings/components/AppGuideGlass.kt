package com.starception.submission.settings.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Hosts supply their existing glass implementation; guide behavior stays platform independent. */
interface AppGuideGlassRenderer {
    @Composable fun Panel(modifier: Modifier, shape: Shape, content: @Composable () -> Unit)
}

val LocalAppGuideGlassRenderer = staticCompositionLocalOf<AppGuideGlassRenderer?> { null }

@Composable
internal fun AppGuideGlassPanel(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(16.dp), content: @Composable () -> Unit) {
    val renderer = LocalAppGuideGlassRenderer.current
    if (renderer != null) renderer.Panel(modifier, shape, content)
    else Surface(modifier, shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHigh, content = content)
}
