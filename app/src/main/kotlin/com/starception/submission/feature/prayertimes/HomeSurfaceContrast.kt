package com.starception.submission.feature.prayertimes

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.clipRect

// Keep the lower landscape clear until the caption area.
private const val ReflectionFadeStart = .125f
private const val ReflectionOpaqueStart = .35f
private const val ReflectionOpaqueEnd = .68f

/** Use the actual overlap: a viewport that already ends above the pill needs no reservation. */
internal fun homeNavigationOverlapPx(viewportBottom: Float, navigationTop: Float?): Float? {
    if (!viewportBottom.isFinite() || navigationTop == null || !navigationTop.isFinite()) return null
    return (viewportBottom - navigationTop).coerceAtLeast(0f)
}

/** PullToSyncContainer's tertiary strip is fully opaque at a .15 reveal. */
internal fun homeBannerUsesLightIcons(reveal: Float, bannerBackground: Color): Boolean? =
    if (reveal >= .15f) bannerBackground.luminance() < .179f else null

/** Shared with the painted home backdrop so status icons follow its fade to the feed. */
internal fun homeBackdropFeedOpacity(scrollOffset: Float, coverHeight: Float): Float =
    if (coverHeight <= 0f) 0f else
        ((scrollOffset - coverHeight * .35f) / (coverHeight * .50f)).coerceIn(0f, 1f)

/** Keep full-bleed artwork/readers, but protect system bars once the feed scrolls beneath them. */
internal fun homeSystemBarProtectionAlpha(scrollOffset: Float, coverHeight: Float, readerExpanded: Boolean): Float =
    if (readerExpanded || !scrollOffset.isFinite() || !coverHeight.isFinite() || scrollOffset <= 0f) 0f
    else homeBackdropFeedOpacity(scrollOffset, coverHeight)

internal data class HomeSystemBarBands(
    val statusTop: Float = 0f,
    val statusHeight: Float = 0f,
    val navigationTop: Float = 0f,
    val navigationHeight: Float = 0f,
)

/** Intersect window-space bars with this surface; a displaced/inset sheet does not own them. */
internal fun homeSystemBarBands(
    surfaceTopInWindow: Float,
    surfaceHeight: Float,
    windowHeight: Float,
    statusBarHeight: Float,
    navigationBarHeight: Float,
): HomeSystemBarBands {
    if (listOf(surfaceTopInWindow, surfaceHeight, windowHeight, statusBarHeight, navigationBarHeight).any { !it.isFinite() } ||
        surfaceHeight <= 0f || windowHeight <= 0f || statusBarHeight < 0f || navigationBarHeight < 0f) return HomeSystemBarBands()
    val surfaceBottom = surfaceTopInWindow + surfaceHeight
    if (!surfaceBottom.isFinite()) return HomeSystemBarBands()
    fun overlap(start: Float, end: Float): Pair<Float, Float> {
        val top = maxOf(surfaceTopInWindow, start, 0f)
        val bottom = minOf(surfaceBottom, end, windowHeight)
        return if (bottom > top) (top - surfaceTopInWindow) to (bottom - top) else 0f to 0f
    }
    val status = overlap(0f, statusBarHeight.coerceAtMost(windowHeight))
    val navigation = overlap((windowHeight - navigationBarHeight).coerceAtLeast(0f), windowHeight)
    return HomeSystemBarBands(status.first, status.second, navigation.first, navigation.second)
}

/** Protect only the actual status/gesture regions, never a second strip inside the feed. */
internal fun Modifier.homeSystemBarProtection(
    surfaceTopInWindow: () -> Float,
    windowHeight: () -> Float,
    statusBarHeight: Float,
    navigationBarHeight: Float,
    color: Color,
    alpha: () -> Float,
): Modifier = drawWithContent {
    drawContent()
    val opacity = alpha().takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    if (opacity > 0f) {
        val bands = homeSystemBarBands(surfaceTopInWindow(), size.height, windowHeight(), statusBarHeight, navigationBarHeight)
        val paint = color.copy(alpha = color.alpha * opacity)
        if (bands.statusHeight > 0f) drawRect(paint, Offset(0f, bands.statusTop), Size(size.width, bands.statusHeight))
        if (bands.navigationHeight > 0f) drawRect(paint, Offset(0f, bands.navigationTop), Size(size.width, bands.navigationHeight))
    }
}

/** Normal Home stays full-bleed; only an expanded reader owns an opaque gesture canvas. */
internal fun homeReaderGestureProtectionAlpha(landscape: Boolean, readerExpanded: Boolean): Float =
    if (!landscape && readerExpanded) 1f else 0f

internal val HomeDockGap = 8.dp

/** Keep foreground text out of window bars without painting over the continuous backdrop. */
internal fun Modifier.homeSystemBarContentClip(
    surfaceTopInWindow: () -> Float,
    windowHeight: () -> Float,
    statusBarHeight: Float,
    navigationBarHeight: Float,
    dockClearancePx: Int,
    remainingScrollPx: () -> Int,
    feedOpacity: () -> Float,
    background: Color,
    enabled: () -> Boolean,
): Modifier = drawWithContent {
    if (enabled()) {
        val bands = homeSystemBarBands(surfaceTopInWindow(), size.height, windowHeight(), statusBarHeight, navigationBarHeight)
        val top = if (bands.statusHeight > 0f) bands.statusTop + bands.statusHeight else 0f
        val systemBottom = if (bands.navigationHeight > 0f) bands.navigationTop else size.height
        val bottom = minOf(systemBottom, size.height - dockClearancePx).coerceAtLeast(top)
        clipRect(top = top, bottom = bottom) { this@drawWithContent.drawContent() }
        val clear = background.copy(alpha = 0f)
        val maxFade = (bottom - top) / 2f
        // Match the feed only once it covers the artwork. Leave the status icons untouched.
        val topFade = minOf(20.dp.toPx(), maxFade)
        val opacity = ((feedOpacity() - .95f) / .05f).coerceIn(0f, 1f)
        if (top > 0f && topFade > 0f && opacity > 0f) {
            drawRect(
                Brush.verticalGradient(listOf(background.copy(alpha = opacity), clear), top, top + topFade),
                topLeft = Offset(0f, top), size = Size(size.width, topFade),
            )
        }
        // The last card should be fully visible at rest, even with a compact bottom gap.
        val fade = minOf(32.dp.toPx(), HomeDockGap.toPx() + remainingScrollPx(), maxFade)
        if (dockClearancePx > 0 && fade > 0f) {
            drawRect(
                Brush.verticalGradient(listOf(clear, background), bottom - fade, bottom),
                topLeft = Offset(0f, bottom - fade), size = Size(size.width, fade),
            )
        }
    } else {
        drawContent()
    }
}

internal fun homeReflectionScrim(startY: Float, endY: Float, feedBackground: Color): Brush =
    Brush.verticalGradient(
        0f to Color.Transparent,
        ReflectionFadeStart to Color.Transparent,
        ReflectionOpaqueStart to feedBackground.copy(alpha = .94f),
        ReflectionOpaqueEnd to feedBackground,
        1f to feedBackground,
        startY = startY,
        endY = endY,
    )

/**
 * The home photograph is independent of the app's light/dark preference. Use
 * the cover's known ink contrast, then composite the same feed/reflection
 * scrims that pass beneath the status bar. Dimensions here are in dp.
 */
internal fun homeStatusBarUsesLightIcons(
    coverUsesLightText: Boolean,
    scrollOffset: Float,
    coverHeight: Float,
    feedBackground: Color,
    readerExpanded: Boolean,
): Boolean {
    if (readerExpanded) return true
    if (coverHeight <= 0f) return coverUsesLightText
    val artworkTone = if (coverUsesLightText) Color(0xFF102033) else Color(0xFFDDE4E8)
    var background = lerp(
        artworkTone,
        feedBackground,
        homeBackdropFeedOpacity(scrollOffset, coverHeight),
    )
    val reflectionStart = (coverHeight + 8f - 150f).coerceAtLeast(0f)
    val p = ((scrollOffset - reflectionStart) / 450f).coerceIn(0f, 1f)
    val overlay = when {
        p <= ReflectionFadeStart -> Color.Transparent
        p < ReflectionOpaqueStart -> lerp(Color.Transparent, feedBackground.copy(alpha = .94f),
            (p - ReflectionFadeStart) / (ReflectionOpaqueStart - ReflectionFadeStart))
        p < ReflectionOpaqueEnd -> lerp(feedBackground.copy(alpha = .94f), feedBackground,
            (p - ReflectionOpaqueStart) / (ReflectionOpaqueEnd - ReflectionOpaqueStart))
        else -> feedBackground
    }
    background = overlay.compositeOver(background)
    return background.luminance() < .179f
}
