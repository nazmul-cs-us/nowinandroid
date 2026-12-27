package com.starception.submission.feature.prayertimes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor

/** Fade out before the next wording fades in: never superimpose two readable sentences. */
fun homeSwipeTextOpacity(offset: Float): Float {
    val visible = (1f - abs(offset) * 2f).coerceIn(0f, 1f)
    // Use the entire half-swipe, with zero velocity and acceleration at each end.
    return (visible * visible * visible * (visible * (visible * 6f - 15f) + 10f)).coerceIn(0f, 1f)
}

/** Follow fast flicks gently rather than turning a large pager step into an opacity flash. */
@Composable
fun rememberHomeTextPosition(pageCount: Int = 5, position: () -> Float): State<Float> {
    val source by rememberUpdatedState(position)
    var target by remember { mutableFloatStateOf(position()) }
    val displayed = animateFloatAsState(target,
        animationSpec = spring(dampingRatio = 1f, stiffness = 300f, visibilityThreshold = .001f),
        label = "Home text swipe progress")
    LaunchedEffect(pageCount) {
        var previous = target
        snapshotFlow { source() }.collect { next ->
            if (next.isFinite()) {
                target = homeTextPositionTarget(previous, next, target, pageCount)
                previous = next
            }
        }
    }
    return displayed
}

/** Keep the follower continuous at 4 → 0 and 0 → 4, including cancelled swipes. */
fun homeTextPositionTarget(previous: Float, next: Float, target: Float, pageCount: Int = 5): Float {
    val delta = ((next - previous + pageCount * 1.5f) % pageCount) - pageCount * .5f
    return target + delta
}

/** Content-driven height: grow before taller copy appears; shrink after taller copy fades. */
fun homeReflectionBodyHeight(position: Float, heights: Map<Int, Int>, pageCount: Int = 5): Float? {
    if (heights.isEmpty() || !position.isFinite() || pageCount <= 0) return null
    val normalized = ((position % pageCount) + pageCount) % pageCount
    val lower = floor(normalized).toInt()
    val fraction = normalized - lower
    val fallback = heights.values.maxOrNull() ?: return null
    val from = (heights[lower] ?: fallback).toFloat()
    val to = (heights[(lower + 1) % pageCount] ?: fallback).toFloat()
    // Each wording owns half the text fade. Give it its complete measured space
    // while it is visible, and let the following content move with the gesture.
    val time = if (to >= from) (fraction * 2f).coerceIn(0f, 1f)
        else ((fraction - .5f) * 2f).coerceIn(0f, 1f)
    val eased = (time * time * time * (time * (time * 6f - 15f) + 10f)).coerceIn(0f, 1f)
    return from + (to - from) * eased
}

// Shift the clock, engravings, captions and dots together. Preserve caption
// measured bounds stable for artwork clearance and the full page tap targets.
val homeCoverTextDrop = 8.dp

data class HomeSwipeCaption(val eyebrow: String, val title: String, val detail: String)

/** Measure each row against every page so a wrapped title cannot move the other baselines. */
@Composable
fun HomeSwipeCaptions(
    captions: List<HomeSwipeCaption>,
    currentPage: Int,
    pageOffset: (Int) -> Float,
    eyebrowStyle: TextStyle,
    titleStyle: TextStyle,
    detailStyle: TextStyle,
    modifier: Modifier = Modifier,
    ink: Color = Color.White,
    secondaryInk: Color = ink.copy(alpha = .8f),
) {
    fun layer(page: Int) = Modifier.graphicsLayer { alpha = homeSwipeTextOpacity(pageOffset(page)) }
        .then(if (page != currentPage) Modifier.clearAndSetSemantics { } else Modifier)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            captions.forEachIndexed { page, caption ->
                Text(caption.eyebrow, modifier = layer(page), color = secondaryInk, style = eyebrowStyle,
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            captions.forEachIndexed { page, caption ->
                Text(caption.title, modifier = layer(page), color = ink, style = titleStyle,
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            captions.forEachIndexed { page, caption ->
                if (caption.detail.isNotBlank()) Text(caption.detail, modifier = layer(page),
                    color = secondaryInk, style = detailStyle, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
