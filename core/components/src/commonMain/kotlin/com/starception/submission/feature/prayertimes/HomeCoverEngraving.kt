package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import kotlin.math.abs
import kotlin.math.roundToInt

data class HomeCoverSkyInformation(
    val prayerTime: String? = null,
    val nextPrayerTime: String? = null,
    val completedPrayers: Int = 0,
    val nextUnmarkedPrayer: String? = null,
    val revelationType: String? = null,
    val surahArabicName: String? = null,
    val qiblaBearing: Double? = null,
    val qiblaDistanceKm: Double? = null,
    val suggestionSource: String? = null,
    val suggestionTopic: String? = null,
    val readingTime: String? = null,
) {
    fun detailFor(page: Int): HomeCoverSkyDetail? = when (page) {
        0 -> (prayerTime ?: nextPrayerTime)?.let { headline ->
            HomeCoverSkyDetail(headline, nextPrayerTime.takeUnless { it == headline })
        }
        1 -> HomeCoverSkyDetail(
            "${completedPrayers.coerceIn(0, 5)} of 5 completed",
            nextUnmarkedPrayer?.let { "Next to log · $it" },
        )
        2 -> revelationType?.let { HomeCoverSkyDetail("$it revelation", surahArabicName) }
        3 -> qiblaBearing?.takeIf(Double::isFinite)?.let { bearing ->
            HomeCoverSkyDetail(
                "${bearing.roundToInt().mod(360)}° from true north",
                qiblaDistanceKm?.takeIf(Double::isFinite)?.let { "${it.roundToInt()} km to the Kaaba" },
            )
        }
        4 -> {
            val time = readingTime?.let { "${it.replaceFirstChar(Char::uppercaseChar)} guidance" }
            suggestionSource?.takeIf(String::isNotBlank)
                ?.let { HomeCoverSkyDetail(it, suggestionTopic ?: time) }
                ?: time?.let { HomeCoverSkyDetail(it) }
        }
        else -> null
    }
}

data class HomeCoverSkyDetail(val headline: String, val supporting: String? = null)

/** Lay out the engravings independently of the pager so both tiles can draw during a swipe. */
@Composable
fun HomeCoverSkyEngravings(
    information: HomeCoverSkyInformation,
    scene: HomeCoverSkyScene?,
    coverHeight: Dp,
    currentPage: Int,
    pageOffset: (Int) -> Float,
    opacity: (Float) -> Float,
    swipeDirection: Float,
) {
    val informationTop = (coverHeight * .24f).coerceIn(68.dp, 152.dp)
    val maxBottomFromTextTop = coverHeight * .56f - informationTop
    Box(Modifier.fillMaxSize().homeCoverForeground(scene).padding(top = informationTop)) {
        repeat(5) { page ->
            information.detailFor(page)?.let { detail ->
                HomeForegroundEngraving(
                    detail = detail,
                    scene = scene,
                    page = page,
                    pageOffset = { pageOffset(page) },
                    // Hand off at the midpoint so the two engravings never share the same space.
                    opacity = { offset -> opacity(offset * 2f) },
                    swipeDirection = swipeDirection,
                    maxBottomFromTextTop = maxBottomFromTextTop,
                    modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 420.dp).fillMaxWidth()
                        .padding(horizontal = 32.dp)
                        .then(if (page != currentPage) Modifier.clearAndSetSemantics { } else Modifier),
                )
            }
        }
    }
}

/** Let the text rise into view and settle just above the tile's foreground edge. */
@Composable
fun HomeForegroundEngraving(
    detail: HomeCoverSkyDetail,
    scene: HomeCoverSkyScene?,
    page: Int,
    pageOffset: () -> Float,
    opacity: (Float) -> Float,
    swipeDirection: Float,
    maxBottomFromTextTop: Dp,
    modifier: Modifier = Modifier,
) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    var headlineWidth by remember(detail) { mutableFloatStateOf(0f) }
    var supportingWidth by remember(detail) { mutableFloatStateOf(0f) }
    var lastLineWidth by remember(detail) { mutableFloatStateOf(0f) }
    Box(modifier.onGloballyPositioned { bounds = Rect(it.localToWindow(Offset.Zero), it.size.toSize()) }) {
        HomeCoverEngraving(
            detail = detail,
            modifier = Modifier.fillMaxWidth().graphicsLayer {
                val offset = pageOffset()
                val distance = abs(offset).coerceIn(0f, 1f)
                val text = bounds
                val halfLine = lastLineWidth / 2f
                val edge = if (text != null && halfLine > 0f) {
                    scene?.foregroundSpan(page, text.center.x - halfLine, text.center.x + halfLine)
                } else null
                if (edge != null && text != null) {
                    val gap = 4.dp.toPx()
                    // On tight layouts, leave room for the greeting above and hero title below.
                    val earliestTop = text.top - 32.dp.toPx()
                    val latestTop = (text.top + maxBottomFromTextTop.toPx() - text.height)
                        .coerceAtLeast(earliestTop)
                    val settledTop = (edge.start - gap - text.height).coerceIn(earliestTop, latestTop)
                    // Start the whole engraving behind the lowest part of the ridge it crosses.
                    // The foreground mask then reveals each letter as it clears that edge.
                    val halfWidth = maxOf(halfLine, headlineWidth / 2f, supportingWidth / 2f)
                    val hiddenEdge = scene?.foregroundSpan(page, text.center.x - halfWidth, text.center.x + halfWidth)
                        ?.endInclusive ?: edge.endInclusive
                    val hiddenTop = maxOf(hiddenEdge + gap, settledTop)
                    translationX = 0f
                    translationY = settledTop - text.top + (hiddenTop - settledTop) * distance * distance
                } else {
                    translationX = -offset * 16.dp.toPx() * swipeDirection
                    translationY = abs(offset) * 8.dp.toPx()
                }
            },
            onHeadlineWidth = { headlineWidth = it },
            onSupportingWidth = { supportingWidth = it },
            onLastLineWidth = { lastLineWidth = it },
            drawOpacity = { opacity(pageOffset()) },
        )
    }
}

@Composable
fun HomeCoverEngraving(
    detail: HomeCoverSkyDetail,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center,
    onLastLineWidth: ((Float) -> Unit)? = null,
    onHeadlineWidth: ((Float) -> Unit)? = null,
    onSupportingWidth: ((Float) -> Unit)? = null,
    drawOpacity: () -> Float = { 1f },
) {
    val fontFamily = HomeHeaderTypography.detail.fontFamily
    val supporting = detail.supporting?.takeUnless(String::isBlank)
    Column(
        modifier,
        horizontalAlignment = if (textAlign == TextAlign.Start) Alignment.Start else Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        EngravedLine(
            detail.headline,
            TextStyle(fontFamily = fontFamily, fontSize = 32.sp, lineHeight = 37.sp,
                fontWeight = FontWeight.Bold, textAlign = textAlign, letterSpacing = (-.3).sp),
            maxLines = if (supporting == null) 2 else 1,
            minFontSize = 18.sp,
            depth = .44f,
            drawOpacity = drawOpacity,
            onLastLineWidth = onLastLineWidth.takeIf { supporting == null },
            onWidestLine = onHeadlineWidth,
        )
        if (supporting != null) {
            EngravedLine(
                supporting,
                TextStyle(fontFamily = fontFamily, fontSize = 17.sp, lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium, textAlign = textAlign, letterSpacing = .35.sp),
                maxLines = 1,
                minFontSize = 15.sp,
                depth = .38f,
                drawOpacity = drawOpacity,
                onLastLineWidth = onLastLineWidth,
                onWidestLine = onSupportingWidth,
            )
        }
    }
}

@Composable
private fun EngravedLine(
    text: String,
    style: TextStyle,
    maxLines: Int,
    minFontSize: TextUnit,
    depth: Float,
    drawOpacity: () -> Float,
    onLastLineWidth: ((Float) -> Unit)?,
    onWidestLine: ((Float) -> Unit)?,
) {
    var layout by remember(text, style) { mutableStateOf<TextLayoutResult?>(null) }
    val autoSize = remember(minFontSize, style.fontSize) {
        TextAutoSize.StepBased(minFontSize = minFontSize, maxFontSize = style.fontSize, stepSize = .5.sp)
    }
    BasicText(
        text = text,
        style = style,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        autoSize = autoSize,
        onTextLayout = {
            layout = it
            if (it.lineCount > 0) {
                val lastLine = it.lineCount - 1
                onLastLineWidth?.invoke(it.getLineRight(lastLine) - it.getLineLeft(lastLine))
                onWidestLine?.invoke((0..lastLine).maxOf { line ->
                    it.getLineRight(line) - it.getLineLeft(line)
                })
            }
        },
        modifier = Modifier.drawWithContent {
            val glyphs = layout ?: return@drawWithContent
            // Apply the fade to each blend pass so it works with the artwork on Skia.
            val opacity = drawOpacity()
            if (opacity <= 0f) return@drawWithContent
            // Shade the photo under each glyph so its color and detail show through the recess.
            drawText(
                glyphs,
                color = Color.White,
                topLeft = Offset(0f, .65.dp.toPx()),
                alpha = .24f * opacity,
                blendMode = BlendMode.Screen,
            )
            drawText(glyphs, color = Color.Black, alpha = depth * opacity, blendMode = BlendMode.Multiply)
        },
    )
}
