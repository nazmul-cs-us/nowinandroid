package com.starception.submission.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

private const val SplashDurationMillis = 3_200

@Composable
fun DeenlySplashPlayback(
    onFinished: () -> Unit,
    content: @Composable (progress: () -> Float, finish: () -> Unit, onHoldChanged: (Boolean) -> Unit) -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val held = remember { mutableStateOf(false) }
    val completed = remember { mutableStateOf(false) }
    val finished = rememberUpdatedState(onFinished)
    val finish: () -> Unit = {
        if (!completed.value) {
            completed.value = true
            finished.value()
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snapshotFlow { !held.value && !completed.value }.collectLatest { playing ->
                if (playing) {
                    val remaining = (SplashDurationMillis * (1f - progress.value)).roundToInt()
                    progress.animateTo(1f, tween(remaining, easing = LinearEasing))
                    if (!held.value) finish()
                }
            }
        }
    }

    content({ progress.value }, finish) { held.value = it }
}
