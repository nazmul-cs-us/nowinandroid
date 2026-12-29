package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
    val prayerCountdown: String? = null,
    val salahTeaching: String? = null,
    val salahTopic: String? = null,
    val readingSurahName: String? = null,
    val readingResumeAyah: Int? = null,
    val readingFurthestAyah: Int? = null,
    val readingTotalAyahs: Int? = null,
    val qiblaHeading: Double? = null,
    val suggestionTeaching: String? = null,
    val readingInsight: HomeCoverSkyDetail? = null,
    val nextPrayerName: String? = null,
    val nextPrayerClock: String? = null,
    val prayerTeaching: String? = null,
    val qiblaTeaching: String? = null,
) {
    fun detailFor(page: Int): HomeCoverSkyDetail? = when (page) {
        0 -> prayerTeaching?.takeIf(String::isNotBlank)?.let {
            HomeCoverSkyDetail(it, nextPrayerTime, headlineMaxLines = 2)
        } ?: if (!nextPrayerName.isNullOrBlank() && !nextPrayerClock.isNullOrBlank()) {
            HomeCoverSkyDetail("$nextPrayerName · $nextPrayerClock", "Next prayer")
        } else (nextPrayerTime ?: prayerCountdown ?: prayerTime)?.let { HomeCoverSkyDetail(it) }
        1 -> salahTeaching?.takeIf(String::isNotBlank)?.let { HomeCoverSkyDetail(it) }
            ?: salahTopic?.takeIf(String::isNotBlank)?.let { HomeCoverSkyDetail(it) }
        2 -> readingSurahName?.takeIf(String::isNotBlank)?.let { name ->
            val total = readingTotalAyahs?.takeIf { it > 0 }
            val resume = readingResumeAyah?.takeIf { it > 0 && (total == null || it <= total) }
            val reached = readingFurthestAyah?.takeIf { it > 0 && total != null && it <= total }
            if (resume != null) HomeCoverSkyDetail(
                "Resume at ayah $resume",
                if (reached != null) "$reached of $total ayahs reached" else name,
            ) else readingInsight ?: surahArabicName?.takeIf(String::isNotBlank)?.let { arabic ->
                HomeCoverSkyDetail(arabic, revelationType?.takeIf(String::isNotBlank))
            }
        }
        3 -> (qiblaBearing?.takeIf(Double::isFinite)?.let { bearing ->
            val heading = qiblaHeading?.takeIf(Double::isFinite)
            if (heading != null) {
                val turn = ((bearing - heading).mod(360.0) + 180.0).mod(360.0) - 180.0
                HomeCoverSkyDetail(
                    if (abs(turn) <= 5.0) "You're aligned" else "Turn ${abs(turn).roundToInt()}° ${if (turn > 0) "right" else "left"}",
                    "Keep your phone flat",
                )
            } else {
                val directions = listOf("north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest")
                val direction = directions[((bearing.mod(360.0) + 22.5) / 45.0).toInt() % directions.size]
                HomeCoverSkyDetail("Face $direction", "Open compass to align")
            }
        } ?: HomeCoverSkyDetail("Enable location", "Find your Qibla direction")).let { direction ->
            if (qiblaTeaching.isNullOrBlank()) direction
            else HomeCoverSkyDetail(qiblaTeaching, direction.headline, headlineMaxLines = 2)
        }
        4 -> {
            suggestionTeaching?.takeIf(String::isNotBlank)?.let { HomeCoverSkyDetail(it) }
                ?: suggestionTopic?.takeIf(String::isNotBlank)?.let { HomeCoverSkyDetail(it) }
        }
        else -> null
    }
}

data class HomeCoverSkyDetail(val headline: String, val supporting: String? = null, val headlineMaxLines: Int? = null)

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
    valleyNight: Boolean? = null,
    panorama: HaramPanorama? = null,
) {
    val informationTop = homeCoverTextDrop + if (valleyNight != null) coverHeight * .31f
        else (coverHeight * .24f).coerceIn(68.dp, 152.dp)
    val maxBottomFromTextTop = coverHeight * .64f - informationTop
    Box(Modifier.fillMaxSize()) {
        repeat(5) { page ->
            information.detailFor(page)?.let { detail ->
                Box(Modifier.fillMaxSize().homeCoverForeground(scene, page).padding(top = informationTop)) {
                    if (valleyNight != null) {
                        Box(
                            Modifier.align(Alignment.TopCenter).widthIn(max = 420.dp).fillMaxWidth()
                                .height(coverHeight * .18f).padding(horizontal = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            HomeCoverEngraving(
                                detail = detail,
                                modifier = Modifier.fillMaxWidth()
                                    .graphicsLayer {
                                        translationX = -pageOffset(page) * 16.dp.toPx() * swipeDirection
                                        if (page == 3 && panorama != null) {
                                            // Keep the heading above the marker, then fade it out
                                            // before the overhead view brings the skyline into it.
                                            val tilt = panorama.tilt
                                            translationY = -coverHeight.toPx() * .22f * tilt.coerceAtMost(.46f)
                                            alpha = if (panorama.showingCity) 0f else ((.65f - tilt) / .19f).coerceIn(0f, 1f) *
                                                ((1.4f - panorama.zoom) / .4f).coerceIn(0f, 1f)
                                        }
                                    }
                                    .then(if (page != currentPage) Modifier.clearAndSetSemantics { } else Modifier),
                                drawOpacity = { opacity(pageOffset(page) * 2f) },
                            )
                        }
                    } else HomeForegroundEngraving(
                        detail = detail,
                        scene = scene,
                        page = page,
                        pageOffset = { pageOffset(page) },
                        // Terrain handles portrait visibility; retain fading for layouts without a ridge.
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
    var headlineWidth by remember(detail.headline) { mutableFloatStateOf(0f) }
    var supportingWidth by remember(detail.supporting) { mutableFloatStateOf(0f) }
    var lastLineWidth by remember(detail.supporting?.takeUnless(String::isBlank) ?: detail.headline) {
        mutableFloatStateOf(0f)
    }
    // Anchor the visible bottom line to the ridge directly beneath its letters.
    fun foregroundEdge(): ClosedFloatingPointRange<Float>? {
        val text = bounds ?: return null
        val halfWidth = lastLineWidth / 2f
        return if (halfWidth > 0f) {
            scene?.foregroundSpan(page, text.center.x - halfWidth, text.center.x + halfWidth)
        } else null
    }
    Box(modifier.onGloballyPositioned { bounds = Rect(it.localToWindow(Offset.Zero), it.size.toSize()) }) {
        HomeCoverEngraving(
            detail = detail,
            modifier = Modifier.fillMaxWidth().graphicsLayer {
                val offset = pageOffset()
                // Each caption owns half the swipe. Keep it behind the terrain until
                // its own reveal starts, rather than moving it upward while invisible.
                val distance = (abs(offset) * 2f).coerceIn(0f, 1f)
                val text = bounds
                val edge = foregroundEdge()
                if (edge != null && text != null) {
                    // Let the lower rim settle just inside the foreground.
                    val restingInset = if (detail.supporting.isNullOrBlank()) 10.dp.toPx() else 7.dp.toPx()
                    // Keep clear of the hero below, but do not force the caption
                    // down into the mountain on shorter covers or steep skylines.
                    val latestTop = (text.top + maxBottomFromTextTop.toPx() - text.height)
                    val settledTop = (edge.start + restingInset - text.height).coerceAtMost(latestTop)
                    // Start the whole engraving behind the lowest part of the ridge it crosses.
                    // The foreground mask then reveals each letter as it clears that edge.
                    val halfWidth = maxOf(lastLineWidth, headlineWidth, supportingWidth) / 2f
                    val hiddenEdge = scene?.foregroundSpan(page, text.center.x - halfWidth, text.center.x + halfWidth)
                        ?.endInclusive ?: edge.endInclusive
                    val hiddenTop = maxOf(hiddenEdge + 4.dp.toPx(), settledTop)
                    translationX = 0f
                    // Ease both ends of the reveal; the terrain, not a fade,
                    // exposes the glyphs as they clear their own ridge.
                    val concealed = distance * distance * (3f - 2f * distance)
                    // Keep cached relief pixels sharp while the ridge reveals them.
                    translationY = (settledTop - text.top + (hiddenTop - settledTop) * concealed)
                        .roundToInt().toFloat()
                } else {
                    translationX = -offset * 16.dp.toPx() * swipeDirection
                    translationY = abs(offset) * 8.dp.toPx()
                }
            },
            onHeadlineWidth = { headlineWidth = it },
            onSupportingWidth = { supportingWidth = it },
            onLastLineWidth = { lastLineWidth = it },
            drawOpacity = { if (foregroundEdge() != null) 1f else opacity(pageOffset()) },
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
    prominent: Boolean = false,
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
            TextStyle(fontFamily = fontFamily, fontSize = if (prominent) 44.sp else 23.sp, lineHeight = if (prominent) 50.sp else 27.sp,
                fontWeight = FontWeight.Bold, textAlign = textAlign, letterSpacing = (-.3).sp,
                lineBreak = androidx.compose.ui.text.style.LineBreak.Heading),
            maxLines = detail.headlineMaxLines?.coerceIn(1, 2) ?: if (supporting == null) 2 else 1,
            minFontSize = 16.sp,
            prominent = prominent,
            drawOpacity = drawOpacity,
            onLastLineWidth = onLastLineWidth.takeIf { supporting == null },
            onWidestLine = onHeadlineWidth,
        )
        if (supporting != null) {
            EngravedLine(
                supporting,
                TextStyle(fontFamily = fontFamily, fontSize = if (prominent) 18.sp else 14.sp, lineHeight = if (prominent) 24.sp else 18.sp,
                    fontWeight = FontWeight.Medium, textAlign = textAlign, letterSpacing = .35.sp),
                maxLines = 1,
                minFontSize = 13.sp,
                prominent = prominent,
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
    prominent: Boolean,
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
        modifier = Modifier.drawWithCache {
            val glyphs = layout
            if (glyphs == null || size.width <= 0f || size.height <= 0f) {
                onDrawWithContent { }
            } else {
                val relief = ImageBitmap(size.width.roundToInt(), size.height.roundToInt())
                val bevel = (glyphs.layoutInput.style.fontSize.toPx() * .07f)
                    .coerceIn(1.dp.toPx(), 2.4.dp.toPx())
                val light = Offset(bevel * .55f, bevel * .84f)
                CanvasDrawScope().draw(this, layoutDirection, Canvas(relief), size) {
                    // Let the actual sky show through the recess. The upper shadow
                    // defines it on bright skies and the lower lip catches light on dark skies.
                    val depth = if (prominent) .52f else .34f
                    drawText(glyphs, color = Color.Black, alpha = depth)
                    drawInnerRim(glyphs, light, Color.Black, .08f)
                    drawInnerRim(glyphs, light * .75f, Color.Black, .12f)
                    drawInnerRim(glyphs, light * .5f, Color.Black, .18f)
                    drawInnerRim(glyphs, light * .25f, Color.Black, .24f)
                    drawInnerRim(glyphs, light * -.85f, Color.White, .18f)
                    drawInnerRim(glyphs, light * -.5f, Color.White, .46f)
                }
                // Rasterize the relief once per layout; during a swipe only its opacity changes.
                onDrawWithContent {
                    val opacity = drawOpacity().coerceIn(0f, 1f)
                    if (opacity > 0f) drawImage(relief, alpha = opacity)
                }
            }
        },
    )
}

private fun DrawScope.drawInnerRim(
    glyphs: TextLayoutResult,
    shift: Offset,
    color: Color,
    strength: Float,
) {
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = strength })
        try {
            drawText(glyphs, color = color)
            drawText(glyphs, color = Color.Black, topLeft = shift, blendMode = BlendMode.DstOut)
        } finally {
            canvas.restore()
        }
    }
}
