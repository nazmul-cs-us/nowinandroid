package com.starception.submission.feature.prayertimes

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

val readingCardEnter = expandVertically(tween(360, easing = FastOutSlowInEasing), expandFrom = Alignment.Top) +
    fadeIn(tween(260))

val readingPlaceholderExit = shrinkVertically(tween(360, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top) +
    fadeOut(tween(160))

@Composable
fun ReadingLoadingPlaceholder(
    label: String,
    labelStyle: TextStyle,
    modifier: Modifier = Modifier,
    isScrolling: () -> Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val sweep = if (isScrolling()) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "reading placeholder")
        transition.animateFloat(
            initialValue = -.4f,
            targetValue = 1.4f,
            animationSpec = infiniteRepeatable(tween(1900, easing = LinearEasing)),
            label = "reading highlight",
        )
    }
    Column(
        modifier = modifier
            .background(colors.surface, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().height(22.dp).drawWithCache {
                val lineHeight = 5.dp.toPx()
                val radius = CornerRadius(lineHeight / 2f)
                val faint = colors.onSurface.copy(alpha = .12f)
                val light = colors.onSurface.copy(alpha = .29f)
                val band = size.width * .3f
                onDrawBehind {
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    val brush = sweep?.value?.let { progress ->
                        val center = size.width * if (rtl) 1f - progress else progress
                        Brush.horizontalGradient(listOf(faint, light, faint), center - band, center + band)
                    } ?: SolidColor(faint)
                    drawRoundRect(
                        brush,
                        topLeft = Offset(if (rtl) size.width * .08f else 0f, 0f),
                        size = Size(size.width * .92f, lineHeight),
                        cornerRadius = radius,
                    )
                    drawRoundRect(
                        brush,
                        topLeft = Offset(if (rtl) size.width * .38f else 0f, 13.dp.toPx()),
                        size = Size(size.width * .62f, lineHeight),
                        cornerRadius = radius,
                    )
                }
            },
        )
        Text(
            label,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = labelStyle,
            color = colors.onSurfaceVariant,
        )
    }
}
