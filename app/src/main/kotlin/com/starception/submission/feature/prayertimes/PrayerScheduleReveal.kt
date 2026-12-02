package com.starception.submission.feature.prayertimes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/** Unfold the existing schedule from the arrow without adding a panel or reflowing its cards. */
@Composable
internal fun PrayerScheduleReveal(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val travel = with(LocalDensity.current) { 20.dp.roundToPx() }
    Box(modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                expandFrom = Alignment.Top,
            ) + slideInVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            ) { -travel } + fadeIn(spring(stiffness = Spring.StiffnessMediumLow)),
            exit = shrinkVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                shrinkTowards = Alignment.Top,
            ) + slideOutVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            ) { -travel } + fadeOut(spring(stiffness = Spring.StiffnessMediumLow)),
        ) {
            val progress by transition.animateFloat(
                transitionSpec = { spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow) },
                label = "prayerScheduleMorph",
            ) { if (it == EnterExitState.Visible) 1f else 0f }
            Box(
                Modifier.fillMaxWidth()
                    .drawWithContent {
                        // The mask widens from the arrow, then becomes the unchanged full-width layout.
                        val widthPhase = (progress / .65f).coerceIn(0f, 1f)
                        val initialWidth = minOf(40.dp.toPx(), size.width)
                        val width = initialWidth + (size.width - initialWidth) * widthPhase
                        val left = (size.width - width) / 2f
                        val radius = 20.dp.toPx() * (1f - widthPhase)
                        val outline = Path().apply {
                            addRoundRect(RoundRect(Rect(left, 0f, left + width, size.height), CornerRadius(radius)))
                        }
                        clipPath(outline) { this@drawWithContent.drawContent() }
                    }
                    .then(if (expanded && progress >= .999f) Modifier else Modifier.clearAndSetSemantics { }),
            ) { content() }
        }
    }
}
