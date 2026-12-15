package com.starception.submission.settings.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.starception.submission.core.designsystem.animation.NiaMotion
import kotlin.math.roundToInt

/** Spotlight in the app's own layer, with a genuine touch-through opening over the control. */
@Composable
internal fun AppGuideOverlay(
    section: GuideSection,
    targetInWindow: Rect,
    step: Int,
    stepCount: Int,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val target by animateRectAsState(
        targetInWindow.translate(-origin), NiaMotion.gentleTween(480), label = "guideSpotlight",
    )
    val colors = MaterialTheme.colorScheme
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entrance.animateTo(1f, NiaMotion.gentleTween(500)) }
    val safeInsets = WindowInsets.safeDrawing.union(WindowInsets.ime)
    val safeTop = safeInsets.getTop(density)
    val safeBottom = safeInsets.getBottom(density)
    val gap = with(density) { 16.dp.roundToPx() }
    val edge = with(density) { 16.dp.roundToPx() }
    Layout(
        modifier = modifier.onGloballyPositioned { origin = it.positionInWindow() }
            .testTag("appGuideOverlay")
            .drawWithCache {
                val window = Rect(Offset.Zero, size)
                val hole = target.inflate(6.dp.toPx()).intersect(window)
                val radius = 20.dp.toPx()
                val cutout = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(window)
                    addRoundRect(RoundRect(hole, CornerRadius(radius)))
                }
                onDrawBehind {
                    drawPath(cutout, Color.Black.copy(alpha = .64f * entrance.value))
                    if (!hole.isEmpty) {
                        drawRoundRect(colors.primary.copy(alpha = .16f * entrance.value), hole.topLeft,
                            hole.size, CornerRadius(radius), style = Stroke(6.dp.toPx()))
                        drawRoundRect(colors.primary.copy(alpha = .92f * entrance.value), hole.topLeft,
                            hole.size, CornerRadius(radius), style = Stroke(1.5.dp.toPx()))
                    }
                }
            },
        content = {
            // Four touch barriers leave the spotlight opening free. A full-screen
            // clickable scrim would prevent the very action the guide describes.
            repeat(4) {
                Box(Modifier.pointerInput(Unit) { detectTapGestures { } }.clearAndSetSemantics { })
            }
            AppGuideGlassPanel(
                modifier = Modifier.fillMaxWidth().testTag("appGuideTip")
                    .graphicsLayer {
                        alpha = entrance.value
                        translationY = (1f - entrance.value) * 6.dp.toPx()
                    }
                    .semantics {
                        isTraversalGroup = true
                        traversalIndex = -1f
                        paneTitle = "User guide"
                        liveRegion = LiveRegionMode.Polite
                    },
                shape = RoundedCornerShape(24.dp),
            ) {
                val colors = MaterialTheme.colorScheme
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Surface(shape = RoundedCornerShape(50), color = colors.onSurface.copy(alpha = .08f)) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(section.icon, null, Modifier.size(18.dp), tint = colors.onSurface)
                                Text("${step + 1} of $stepCount", style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurface)
                            }
                        }
                        TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = 48.dp).testTag("appGuideTipDismiss"),
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)) {
                            Text(if (step == stepCount - 1) "Close" else "Skip")
                        }
                    }
                    if (stepCount > 1) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(stepCount) { index ->
                                Box(Modifier.weight(1f).height(2.dp).background(
                                    colors.onSurface.copy(alpha = if (index <= step) .65f else .14f),
                                    RoundedCornerShape(50),
                                ))
                            }
                        }
                    }
                    Column(Modifier.weight(1f, fill = false).background(colors.surfaceContainerHigh, RoundedCornerShape(16.dp))
                        .verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(section.guideTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium,
                            modifier = Modifier.semantics { heading() })
                        Text(section.tip, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        if (step > 0) TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp).testTag("appGuideBack")) {
                            Text("Back")
                        } else Spacer(Modifier.width(64.dp))
                        Button(onClick = onNext, modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 96.dp).testTag("appGuideNext"),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.onSurface.copy(alpha = .12f), contentColor = colors.onSurface)) {
                            Text(if (step == stepCount - 1) "Done" else "Next")
                        }
                    }
                }
            }
        },
    ) { children, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val window = Rect(0f, 0f, width.toFloat(), height.toFloat())
        val hole = target.inflate(with(density) { 6.dp.toPx() }).intersect(window)
        val barriers = listOf(
            Rect(0f, 0f, width.toFloat(), hole.top),
            Rect(0f, hole.bottom, width.toFloat(), height.toFloat()),
            Rect(0f, hole.top, hole.left, hole.bottom),
            Rect(hole.right, hole.top, width.toFloat(), hole.bottom),
        )
        val shields = barriers.mapIndexed { index, rect ->
            children[index].measure(Constraints.fixed(rect.width.roundToInt().coerceAtLeast(0), rect.height.roundToInt().coerceAtLeast(0)))
        }
        val above = (hole.top.roundToInt() - gap - safeTop - edge).coerceAtLeast(0)
        val below = (height - safeBottom - edge - hole.bottom.roundToInt() - gap).coerceAtLeast(0)
        val left = (hole.left.roundToInt() - edge - gap).coerceAtLeast(0)
        val right = (width - hole.right.roundToInt() - edge - gap).coerceAtLeast(0)
        val beside = maxOf(above, below) < with(density) { 240.dp.roundToPx() } &&
            maxOf(left, right) >= with(density) { 280.dp.roundToPx() }
        val availableWidth = if (beside) maxOf(left, right) else (width - edge * 2).coerceAtLeast(0)
        val cardWidth = minOf(with(density) { 360.dp.roundToPx() }, availableWidth)
        val availableHeight = (height - safeTop - safeBottom - edge * 2).coerceAtLeast(0)
        val cardHeight = minOf(with(density) { 380.dp.roundToPx() },
            if (beside) availableHeight else maxOf(above, below).coerceAtLeast(minOf(with(density) { 180.dp.roundToPx() }, availableHeight)))
        val card = children[4].measure(Constraints(maxWidth = cardWidth, maxHeight = cardHeight))
        val rawX = if (beside) {
            if (right >= left) hole.right.roundToInt() + gap else hole.left.roundToInt() - gap - card.width
        } else (target.center.x - card.width / 2).roundToInt()
        val minX = minOf(edge, (width - card.width).coerceAtLeast(0))
        val maxX = (width - edge - card.width).coerceAtLeast(minX)
        val x = rawX.coerceIn(minX, maxX)
        val rawY = if (beside) (hole.center.y - card.height / 2).roundToInt()
            else if (below >= card.height || below >= above) hole.bottom.roundToInt() + gap
            else hole.top.roundToInt() - gap - card.height
        val maxY = (height - safeBottom - edge - card.height).coerceAtLeast(safeTop)
        val y = rawY.coerceIn(safeTop, maxY)
        layout(width, height) {
            shields.forEachIndexed { index, placeable ->
                placeable.place(barriers[index].left.roundToInt(), barriers[index].top.roundToInt())
            }
            card.place(x, y)
        }
    }
}
