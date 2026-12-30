package com.starception.submission.feature.prayertimes

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics

// Approximate opposing walls by their mean lengths, at 7.8 units per metre.
internal const val halfDoorWall = 46.25f
internal const val halfSideWall = 39.16f
internal const val tawafViewTurns = 46f / 96f
// The Black Stone is the (-x, +z) corner. Center its opposite gallery
// on bay 46, accounting for the rectangular footprint.
internal val doorViewTurns = .5f - tawafViewTurns -
    kotlin.math.atan2(halfDoorWall, halfSideWall) / (2f * kotlin.math.PI.toFloat())

@Stable
class HaramPanorama {
    var choosingEra by mutableStateOf(false)
        internal set
    internal val timeline = CityTimeline()
    internal val showingCity get() = timeline.buildings.isNotEmpty()
    private val rotation = mutableFloatStateOf(0f)
    val turns: Float get() = rotation.floatValue

    private val elevation = mutableFloatStateOf(0f)
    val tilt: Float get() = elevation.floatValue

    private val magnification = mutableFloatStateOf(1f)
    val zoom: Float get() = magnification.floatValue
    internal var offsetX by mutableFloatStateOf(0f)
        private set
    internal var offsetY by mutableFloatStateOf(0f)
        private set

    // Coordinates are fractions of the cover so resizing preserves the focal point.
    internal fun zoomBy(factor: Float, from: Offset, to: Offset = from) {
        transition?.cancel()
        val next = (zoom * factor).coerceIn(1f, if (showingCity) 10f else 3f)
        val ratio = next / zoom
        offsetX = (to.x - (from.x - offsetX) * ratio).coerceIn(1f - next, 0f)
        // The city panorama includes peaks above the legacy artwork's upper limit.
        val top = if (showingCity) 0f else (1f - next) * .25f
        offsetY = (to.y - (from.y - offsetY) * ratio).coerceIn((1f - next) * .8f, top)
        magnification.floatValue = next
    }

    internal fun resetZoom() = zoomBy(0f, Offset.Zero)

    private var transition: Job? = null

    internal fun focus(scope: CoroutineScope, marker: Boolean) {
        resetZoom()
        val start = turns
        val startTilt = tilt
        val target = if (marker) tawafViewTurns else 0f
        val distance = (target - start + .5f).mod(1f) - .5f
        // Raise the camera so the Kaaba itself doesn't hide the lamp.
        val targetTilt = if (marker) .46f else 0f
        transition = scope.launch {
            animate(0f, 1f, animationSpec = tween(850)) { fraction, _ ->
                rotation.floatValue = (start + distance * fraction).mod(1f)
                elevation.floatValue = startTilt + (targetTilt - startTilt) * fraction
            }
        }
    }

    fun lift(delta: Float) {
        transition?.cancel()
        elevation.floatValue = (tilt + delta).coerceIn(0f, 1f)
    }

    fun pan(delta: Float) {
        transition?.cancel()
        rotation.floatValue = (turns + delta).mod(1f)
    }
}

// Observe the entire cover before the pager and the courtyard drags. Leave
// single touches alone, but keep a pinch claimed until the last finger lifts.
fun Modifier.haramPinch(panorama: HaramPanorama?): Modifier {
    if (panorama == null) return this
    return pointerInput(panorama) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var pinching = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.count { it.pressed } >= 2) pinching = true
                if (pinching) {
                    if (event.changes.count { it.pressed && it.previousPressed } >= 2) {
                        val previous = event.calculateCentroid(useCurrent = false)
                        val current = event.calculateCentroid()
                        panorama.zoomBy(
                            event.calculateZoom(),
                            Offset(previous.x / size.width, previous.y / size.height),
                            Offset(current.x / size.width, current.y / size.height),
                        )
                    }
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}

// Above the pager only over the courtyard. Sky and captions keep their page gestures.
@Composable
fun BoxWithConstraintsScope.HaramDragArea(panorama: HaramPanorama) {
    val scope = rememberCoroutineScope()
    val compact = maxHeight < 420.dp
    MakkahTimeline(
        panorama,
        Modifier.align(Alignment.TopCenter)
            .offset(y = maxHeight * if (compact) .02f else .19f)
            .padding(horizontal = 12.dp),
        compact = true,
    )
    val width = with(LocalDensity.current) { maxWidth.toPx().coerceAtLeast(1f) }
    val drag = rememberDraggableState { dx -> panorama.pan(dx / (3f * width * panorama.zoom)) }
    val travel = with(LocalDensity.current) { (maxHeight * .26f).toPx().coerceAtLeast(1f) }
    val vertical = rememberDraggableState { dy -> panorama.lift(-dy / (travel * panorama.zoom)) }
    Box(
        Modifier.offset(y = maxHeight * .49f)
            .fillMaxWidth().height(maxHeight * .32f)
            .draggable(drag, Orientation.Horizontal)
            .draggable(vertical, Orientation.Vertical)
            .pointerInput(panorama) {
                detectTapGestures(onDoubleTap = {
                    val showingMarker = kotlin.math.abs(panorama.turns - tawafViewTurns) < .04f && panorama.tilt > .3f
                    if (panorama.showingCity) {
                        panorama.resetZoom()
                        panorama.lift(-1f)
                        panorama.pan(-panorama.turns)
                    } else if (panorama.zoom > 1f) panorama.resetZoom()
                    else panorama.focus(scope, marker = !showingMarker)
                })
            }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Zoom in") { panorama.zoomBy(1.5f, Offset(.5f, .6f)); true },
                    CustomAccessibilityAction("Zoom out") { panorama.zoomBy(1f / 1.5f, Offset(.5f, .6f)); true },
                    CustomAccessibilityAction("Turn courtyard left") { panorama.pan(-.125f); true },
                    CustomAccessibilityAction("Turn courtyard right") { panorama.pan(.125f); true },
                    CustomAccessibilityAction("View from above") { panorama.lift(1f); true },
                    CustomAccessibilityAction("Show tawaf start light") { panorama.focus(scope, true); true },
                    CustomAccessibilityAction("Return to Kaaba door") { panorama.focus(scope, false); true },
                )
            },
    )
}
