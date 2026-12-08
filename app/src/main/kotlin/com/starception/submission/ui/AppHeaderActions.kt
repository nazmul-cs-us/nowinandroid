package com.starception.submission.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.starception.submission.R
import com.starception.submission.settings.components.GuideSection
import com.starception.submission.settings.components.recordAppGuideAction
import com.starception.submission.settings.components.appGuideAnchor
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
internal fun AppHeaderActions(
    onDarkArtwork: Boolean,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    compact: Boolean = false,
    guideHomeActions: Boolean = false,
    artworkInk: Color = Color.Unspecified,
    entranceProgress: () -> Float = { 1f },
    entranceOrigin: () -> Offset? = { null },
    modifier: Modifier = Modifier,
) {
    val containerColor = if (artworkInk == Color.Unspecified) Color(0xFF0B0A12) else Color.Transparent
    Box(modifier, contentAlignment = Alignment.Center) {
        val pairAlpha = { FastOutSlowInEasing.transform(((entranceProgress() - .76f) / .24f).coerceIn(0f, 1f)) }
        AppActionSurround(
            onDarkArtwork = onDarkArtwork,
            modifier = Modifier.matchParentSize().graphicsLayer { alpha = pairAlpha() },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(if (compact) (-4).dp else 0.dp)) {
            HeaderEntranceAction(
                progress = entranceProgress,
                origin = entranceOrigin,
                settings = false,
                onDarkArtwork = onDarkArtwork,
                surroundAlpha = { 1f - pairAlpha() },
            ) { enabled ->
                AppActionButton(
                    onClick = { recordAppGuideAction(GuideSection.HOME); onSearchClick() },
                    modifier = Modifier.appGuideAnchor(GuideSection.HOME.takeIf { guideHomeActions && enabled }),
                    showSurround = false,
                    containerColor = containerColor,
                    enabled = enabled,
                ) {
                    HeaderActionIcon(
                        iconRes = R.drawable.ic_home_search_fine,
                        contentDescription = stringResource(R.string.app_top_bar_search_hint),
                        tint = artworkInk,
                        morphProgress = { homeHeaderActionPhase(entranceProgress(), settings = false) },
                    )
                }
            }
            HeaderEntranceAction(
                progress = entranceProgress,
                origin = entranceOrigin,
                settings = true,
                onDarkArtwork = onDarkArtwork,
                surroundAlpha = { 1f - pairAlpha() },
            ) { enabled ->
                AppActionButton(
                    onClick = { recordAppGuideAction(GuideSection.SETTINGS); onSettingsClick() },
                    modifier = Modifier.appGuideAnchor(GuideSection.SETTINGS.takeIf { guideHomeActions && enabled }),
                    showSurround = false,
                    containerColor = containerColor,
                    enabled = enabled,
                ) {
                    HeaderActionIcon(
                        iconRes = R.drawable.ic_home_settings_fine,
                        contentDescription = stringResource(R.string.app_top_bar_settings_icon_description),
                        tint = artworkInk,
                        morphProgress = { homeHeaderActionPhase(entranceProgress(), settings = true) },
                    )
                }
            }
        }
    }
}

/** Measure a stationary slot so animated drawing never feeds back into its destination. */
@Composable
private fun HeaderEntranceAction(
    progress: () -> Float,
    origin: () -> Offset?,
    settings: Boolean,
    onDarkArtwork: Boolean,
    surroundAlpha: () -> Float,
    content: @Composable (enabled: Boolean) -> Unit,
) {
    var destination by remember { mutableStateOf<Offset?>(null) }
    val settled by remember(progress) { derivedStateOf { progress() >= 1f } }
    Box(
        Modifier.size(48.dp).onGloballyPositioned { destination = it.boundsInRoot().center },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    val phase = homeHeaderActionPhase(progress(), settings)
                    val travel = FastOutSlowInEasing.transform(phase)
                    val start = origin()
                    val end = destination
                    alpha = if (start == null || end == null) {
                        if (settled) 1f else 0f
                    } else FastOutSlowInEasing.transform((phase / .26f).coerceIn(0f, 1f))
                    if (start != null && end != null) {
                        translationX = (start.x - end.x) * (1f - travel)
                        translationY = (start.y - end.y) * (1f - travel) -
                            sin(PI.toFloat() * travel) * (if (settings) 3.dp else 2.dp).toPx()
                    }
                    scaleX = .65f + .35f * travel
                    scaleY = scaleX
                    rotationZ = (if (settings) -8f else 0f) * (1f - travel)
                }
                // Moving icons must not expose overlapping focus or tap targets.
                .then(if (settled) Modifier else Modifier.clearAndSetSemantics {}),
            contentAlignment = Alignment.Center,
        ) {
            AppActionSurround(
                onDarkArtwork = onDarkArtwork,
                paired = false,
                modifier = Modifier.size(44.dp).graphicsLayer { alpha = surroundAlpha() },
            )
            content(settled)
        }
    }
}

internal fun homeHeaderActionPhase(progress: Float, settings: Boolean): Float {
    // Send the farther icon first so the two paths never overtake each other.
    val start = if (settings) .08f else .22f
    val end = if (settings) 1f else .84f
    return ((progress - start) / (end - start)).coerceIn(0f, 1f)
}

@Composable
internal fun AppActionSurround(
    onDarkArtwork: Boolean,
    modifier: Modifier = Modifier,
    paired: Boolean = true,
    separationFraction: Float = 1f,
    separationFractionProvider: (() -> Float)? = null,
) {
    // Engrave the surround into the underlying surface using inset light/shadow.
    // Share the buttons' bounds so the circular lobes stay concentric with them.
    Box(
        modifier.drawWithCache {
            val path = if (paired) pairedActionPath(size.width, size.height,
                separationFractionProvider?.invoke() ?: separationFraction) else Path().apply {
                addOval(Rect(0f, 0f, size.width, size.height))
            }
            val surface = Brush.linearGradient(
                colors = listOf(
                    Color.Black.copy(alpha = if (onDarkArtwork) .12f else .09f),
                    Color.Black.copy(alpha = .035f),
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
            // Shift the area outside the contour into the clipped recess. This
            // casts a shadow INSIDE its upper-left edge, rather than a raised
            // button's drop shadow outside the lower-right edge. Layered offsets
            // feather the lip without requiring Android 12 RenderEffect blur.
            val reach = 8.dp.toPx()
            val outside = Path.combine(
                PathOperation.Difference,
                Path().apply { addRect(Rect(-reach, -reach, size.width + reach, size.height + reach)) },
                path,
            )
            val offsets = (1..12).map { it / 12f * 2.5.dp.toPx() }
            val innerShade = Color.Black.copy(alpha = if (onDarkArtwork) .028f else .020f)
            val innerLight = Color.White.copy(alpha = if (onDarkArtwork) .025f else .035f)
            onDrawBehind {
                drawPath(path, surface)
                clipPath(path) {
                    offsets.forEach { offset ->
                        translate(left = offset, top = offset) {
                            drawPath(outside, innerShade)
                        }
                        translate(left = -offset, top = -offset) {
                            drawPath(outside, innerLight)
                        }
                    }
                }
            }
        },
    )
}

/** One continuous contour: no overlapping oval outlines or seam between the actions. */
private fun pairedActionPath(width: Float, height: Float, separationFraction: Float): Path {
    if (width <= 0f || height <= 0f) return Path()
    val progress = separationFraction.coerceIn(0f, 1f)
    // Start at the single action's 44dp recess. A small volume swell gives the
    // joining surface some elasticity; both resting states keep their old size.
    val swell = sin(PI.toFloat() * progress) * 1.25f
    val radius = height * ((22f + progress + swell) / 48f)
    val left = height / 2f
    val distance = (width - height) * progress
    val right = left + distance
    val middle = (left + right) / 2f
    val y = height / 2f
    // Let the join widen from a circle into the engraved pair. Keeping the
    // shoulders inside the gap prevents crossed curves while the lobes overlap.
    val shoulderX = minOf(radius * .5f, distance * .24f)
    val shoulderY = sqrt(radius * radius - shoulderX * shoulderX)
    val shoulderAngle = acos(shoulderX / radius) * (180f / PI.toFloat())
    val handle = (distance - 2f * shoulderX) / 2f
    val neckControlY = shoulderY - handle * shoulderX / shoulderY
    return Path().apply {
        moveTo(left + shoulderX, y + shoulderY)
        arcTo(
            Rect(left - radius, y - radius, left + radius, y + radius),
            shoulderAngle, 360f - 2f * shoulderAngle, false,
        )
        cubicTo(
            middle, y - neckControlY,
            middle, y - neckControlY,
            right - shoulderX, y - shoulderY,
        )
        arcTo(
            Rect(right - radius, y - radius, right + radius, y + radius),
            180f + shoulderAngle, 360f - 2f * shoulderAngle, false,
        )
        cubicTo(
            middle, y + neckControlY,
            middle, y + neckControlY,
            left + shoulderX, y + shoulderY,
        )
        close()
    }
}


@Composable
internal fun AppActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showSurround: Boolean = true,
    onDarkArtwork: Boolean = true,
    containerColor: Color = Color(0xFF0B0A12),
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val depth by animateFloatAsState(if (pressed) 1f else 0f, tween(120), label = "headerActionPress")
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        if (showSurround) {
            AppActionSurround(onDarkArtwork, Modifier.size(44.dp), paired = false)
        }
        IconButton(onClick = onClick, enabled = enabled, interactionSource = interaction, modifier = Modifier.size(48.dp)) {
            Box(
                Modifier.size(36.dp)
                    .graphicsLayer {
                        scaleX = 1f - depth * .035f
                        scaleY = scaleX
                        translationY = depth * .7.dp.toPx()
                    }
                    .background(containerColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.graphicsLayer { alpha = 1f - depth * .16f },
                    contentAlignment = Alignment.Center,
                ) { content() }
            }
        }
    }
}
