package com.starception.submission.core.designsystem.animation

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp

/** A small, single entrance for page chrome; content updates do not restart it. */
@Composable
fun Modifier.gentleEntrance(): Modifier {
    var played by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (played) 1f else 0f) }
    LaunchedEffect(Unit) {
        played = true
        progress.animateTo(1f, NiaMotion.gentleTween(NiaMotion.Duration.EXTRA_LONG_1))
    }
    return graphicsLayer {
        alpha = .2f + .8f * progress.value
        translationY = (1f - progress.value) * 6.dp.toPx()
        scaleX = .985f + .015f * progress.value
        scaleY = scaleX
        transformOrigin = TransformOrigin(.5f, 0f)
    }
}
