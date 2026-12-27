package com.starception.submission.feature.prayertimes

import com.starception.submission.core.designsystem.theme.homeFeedPalette
import com.starception.submission.prayer.model.DayPrayerTimes
import com.starception.submission.prayer.model.PrayerTimeOffsets

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.starception.submission.core.images.resources.Res
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow

@Composable
internal fun homeCoverArtwork(page: Int, useNightArtwork: Boolean): DrawableResource =
    com.starception.submission.core.images.currentHomeArtwork(page, useNightArtwork)

internal data class HomeCoverCopy(val eyebrow: String, val title: String, val detail: String)

/** Complementary crossfade weights keep text visible throughout the swipe. */
internal fun homeCoverCopyOpacity(pageOffset: Float): Float {
    val visible = (1f - abs(pageOffset)).coerceIn(0f, 1f)
    return visible * visible * (3f - 2f * visible)
}

/** Signed distance from a page, including the wrap between the last and first covers. */
internal fun homeSwipePageOffset(position: Float, page: Int): Float {
    val distance = ((position - page) % 5f + 5f) % 5f
    return if (distance > 2.5f) distance - 5f else distance
}

internal fun homeGreetingForHour(hour: Int, isDaylight: Boolean? = null): String = when {
    isDaylight == false -> "Salam, evening"
    hour in 5..11 -> "Salam, morning"
    hour in 12..17 -> "Salam, afternoon"
    else -> "Salam, evening"
}

private val homeHeaderScrimHeight = 256.dp

private val headerArtworkShade: Brush = run {
    val shade = Color(0xFF101927)
    // Sample an eased curve so there is no flat tint followed by a steep drop.
    val stops = Array(9) { index ->
        val position = index / 8f
        val t = position.pow(1.3f)
        val fade = t * t * (3f - 2f * t)
        position to shade.copy(alpha = .74f * (1f - fade))
    }
    Brush.verticalGradient(*stops)
}

internal fun homeHeaderArtworkScrim(): Brush = headerArtworkShade

/** The poster previews the destination opened by its tap, not a generic mood. */
internal fun homeCoverCopy(
    page: Int,
    currentPrayerName: String,
    nextPrayerName: String,
    nextPrayerCountdown: String,
    readingSurahName: String,
    readingSurahNumber: Int,
): HomeCoverCopy = when (page) {
    0 -> HomeCoverCopy(
        "PRAYER NOW",
        currentPrayerName.takeIf(String::isNotBlank)?.let { "Make time for $it" } ?: "Your prayer moment",
        if (nextPrayerName.isNotBlank()) {
            "Next · $nextPrayerName" + nextPrayerCountdown.takeIf(String::isNotBlank)?.let { " in $it" }.orEmpty()
        } else "Today's prayer times",
    )
    1 -> HomeCoverCopy(
        "TODAY'S SALAH",
        currentPrayerName.takeIf(String::isNotBlank)?.let { "Hadith for $it" } ?: "Hadith for this prayer",
        "Read a narration for this prayer",
    )
    2 -> HomeCoverCopy(
        "TODAY'S READING",
        readingSurahName.takeIf(String::isNotBlank)?.let { "Read $it" } ?: "Read today's Surah",
        if (readingSurahNumber > 0) "Surah $readingSurahNumber" else "",
    )
    3 -> HomeCoverCopy("QIBLA DIRECTION", "Find the Qibla", "Live compass toward Makkah")
    else -> HomeCoverCopy("AI SUGGESTED", "A verified reading", "Quran, Hadith or dua for this moment")
}

/** White header ink is supported by the short scrim at the top of the artwork. */
@Suppress("UNUSED_PARAMETER")
internal fun homeCoverHeaderUsesLightText(page: Int, useNightArtwork: Boolean): Boolean = true

/** Every portrait cover keeps white copy on the same deep, blurred lower surface. */
internal fun homeCoverCopyUsesLightText(
    page: Int,
    useNightArtwork: Boolean,
    isDarkTheme: Boolean,
): Boolean = true

/** Leave the focal artwork untouched; shade only the lower copy and feed transition. */
internal fun homeCoverScrim(
    prayerVisibility: Float,
    feedBackground: Color,
    isExpanded: Boolean = false,
): Brush = Brush.verticalGradient(
    0f to Color.Transparent,
    (.62f + .03f * prayerVisibility) to Color.Transparent,
    (.80f + .02f * prayerVisibility) to feedBackground.copy(alpha = if (isExpanded) .18f else .65f),
    .94f to feedBackground.copy(alpha = if (isExpanded) .22f else .96f),
    1f to feedBackground.copy(alpha = if (isExpanded) .28f else 1f),
)

/** Recompose only the artwork while dragging, rather than the entire home feed. */
@Composable
internal fun HomeCoverArtworkBackdrop(
    position: State<Float>,
    useNightArtwork: Boolean,
    isDarkTheme: Boolean,
    isExpanded: Boolean,
    scrollOffsetPx: () -> Int = { 0 },
    coverHeightPx: Int = 0,
    valleySky: ValleySky? = null,
    skyScene: HomeCoverSkyScene? = null,
    panorama: HaramPanorama? = null,
) {
    val feedBackground = homeFeedPalette(MaterialTheme.colorScheme).background
    val scrollPosition = position.value
    val lowerPage = scrollPosition.toInt().coerceIn(0, 4)
    val swipeProgress = (scrollPosition - lowerPage).coerceIn(0f, 1f)
    val prayerVisibility = when (lowerPage) {
        0 -> 1f - swipeProgress
        4 -> swipeProgress
        else -> 0f
    }
    val showValley = valleySky != null && !isExpanded
    if (showValley && valleySky != null) {
        val visible by remember(coverHeightPx, scrollOffsetPx) {
            derivedStateOf { coverHeightPx > 0 && scrollOffsetPx() < coverHeightPx }
        }
        PrayerValley(valleySky, visible, scrollPosition, coverHeightPx, panorama = panorama)
    } else {
        HomeCoverArtworkImages(lowerPage, swipeProgress, useNightArtwork, skyScene)
    }
    // Keep bright skies from erasing the greeting, weather and system icons.
    // Shade only the header region; the photograph's focal area remains untouched.
    if (!isExpanded) {
        val shadeHeight = if (showValley) 148.dp else homeHeaderScrimHeight
        Box(Modifier.fillMaxWidth().height(shadeHeight).background(homeHeaderArtworkScrim()))
    }
    Box(Modifier.fillMaxSize().background(
        homeCoverScrim(prayerVisibility, feedBackground, isExpanded)
    ))
    // The cover scene is fixed behind the vertically scrolling feed. Once the
    // cover leaves the viewport, fully cover it so no stale artwork shows
    // through the transparent top of the next section.
    if (!isExpanded && coverHeightPx > 0) {
        Box(Modifier.fillMaxSize().drawBehind {
            val feedOpacity = homeBackdropFeedOpacity(scrollOffsetPx().toFloat(), coverHeightPx.toFloat())
            if (feedOpacity > 0f) drawRect(feedBackground.copy(alpha = feedOpacity))
        })
    }
}

/** A quiet first-screen composition; tapping continues into the corresponding real reader. */
@Composable
internal fun ImmersiveHomeCover(
    selectedPage: Int,
    isDarkTheme: Boolean,
    useNightArtwork: Boolean = isDarkTheme,
    nextPrayerName: String,
    nextPrayerCountdown: String,
    valleyTimes: DayPrayerTimes? = null,
    valleyOffsets: PrayerTimeOffsets? = null,
    currentPrayerName: String = "",
    readingSurahName: String = "",
    readingSurahNumber: Int = 0,
    onSelectionChanged: (Int) -> Unit,
    onScrollPositionChanged: (Float) -> Unit = {},
    skyInformation: HomeCoverSkyInformation = HomeCoverSkyInformation(),
    skyScene: HomeCoverSkyScene? = null,
    panorama: HaramPanorama? = null,
    qiblaCoordinates: Pair<Double, Double>? = null,
    skyDisc: ValleySky? = null,
    skyScrollOffset: () -> Int = { 0 },
    onToggleDayEffect: () -> Unit = {},
    onOpen: (Int) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = 5_000 + selectedPage.coerceIn(0, 4), pageCount = { Int.MAX_VALUE })
    LaunchedEffect(selectedPage) {
        val current = pagerState.settledPage % 5
        if (current != selectedPage) {
            val forward = (selectedPage - current + 5) % 5
            val delta = if (forward <= 2) forward else forward - 5
            pagerState.animateScrollToPage(
                pagerState.settledPage + delta,
                animationSpec = tween(460, easing = FastOutSlowInEasing),
            )
        }
    }
    LaunchedEffect(pagerState.settledPage) { onSelectionChanged(pagerState.settledPage % 5) }
    LaunchedEffect(pagerState) {
        snapshotFlow {
            (pagerState.currentPage + pagerState.currentPageOffsetFraction) % 5f
        }.collect(onScrollPositionChanged)
    }
    val currentCover by remember(pagerState) { derivedStateOf { pagerState.currentPage % 5 } }
    val textPosition by rememberHomeTextPosition { (pagerState.currentPage + pagerState.currentPageOffsetFraction) % 5f }
    var coverVisible by remember { mutableStateOf(false) }
    val liveQiblaHeading = rememberHomeQiblaHeading(
        enabled = coverVisible && currentCover == 3 && qiblaCoordinates != null,
        coordinates = qiblaCoordinates,
    )
    val swipeDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    BoxWithConstraints(Modifier.fillMaxSize()
        .haramPinch(if (currentCover == 3) panorama else null)
        .onVisibilityChanged(minDurationMs = 100, minFractionVisible = .2f) { coverVisible = it }
        .clickable { onOpen(currentCover) }) {
        val indicatorBottom = maxHeight * .005f
        val copyBottom = (maxHeight * .048f).coerceAtLeast(23.dp)
        val info = if (qiblaCoordinates != null) skyInformation.copy(qiblaHeading = liveQiblaHeading) else skyInformation
        if (valleyOffsets != null && currentCover == 0) {
            ValleyClock(valleyTimes, valleyOffsets, coverVisible,
                Modifier.align(Alignment.TopCenter).padding(top = maxHeight * .31f + homeCoverTextDrop)
                    .height(maxHeight * .18f).graphicsLayer {
                        alpha = homeCoverCopyOpacity(homeSwipePageOffset(textPosition, 0) * 2)
                    })
        }
        HomeCoverSkyEngravings(
            panorama = panorama,
            information = if (valleyOffsets == null) info else info.copy(
                prayerTeaching = null, prayerTime = null, nextPrayerTime = null,
                nextPrayerName = null, nextPrayerClock = null, prayerCountdown = null,
            ),
            scene = if (valleyOffsets == null) skyScene else null,
            valleyNight = useNightArtwork.takeIf { valleyOffsets != null },
            coverHeight = maxHeight,
            currentPage = currentCover,
            pageOffset = { page -> homeSwipePageOffset(currentCover + pagerState.currentPageOffsetFraction, page) },
            opacity = ::homeCoverCopyOpacity,
            swipeDirection = swipeDirection,
        )
        val captions = (0..4).map { page ->
            val copy = homeCoverCopy(
                page, currentPrayerName, nextPrayerName, nextPrayerCountdown,
                readingSurahName.ifBlank { skyInformation.readingSurahName.orEmpty() }, readingSurahNumber,
            )
            if (page == 0 && valleyOffsets != null) {
                HomeSwipeCaption(copy.eyebrow, copy.title, if (maxHeight >= 420.dp) info.prayerTeaching.orEmpty() else "")
            } else HomeSwipeCaption(copy.eyebrow, copy.title, copy.detail)
        }
        HomeSwipeCaptions(captions, currentCover,
            pageOffset = { page -> homeSwipePageOffset(textPosition, page) },
            eyebrowStyle = HomeTypography.eyebrow.copy(letterSpacing = 1.5.sp),
            titleStyle = HomeTypography.hero.copy(fontSize = 24.sp, lineHeight = 29.sp),
            detailStyle = HomeTypography.body,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .offset(y = homeCoverTextDrop)
                .padding(start = 32.dp, end = 32.dp, bottom = copyBottom))
        val discX = maxWidth * ((skyDisc?.x ?: .5f) - .5f)
        val discY = skyDisc?.let { maxHeight * it.y }
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                if (discY != null) {
                    // The sky stays fixed behind the scrollable cover. Keep the gesture
                    // inside the pager so drags starting on the disc still change pages.
                    Box(
                        Modifier.align(Alignment.TopCenter)
                            .absoluteOffset {
                                IntOffset(discX.roundToPx(), discY.roundToPx() - 24.dp.roundToPx() + skyScrollOffset())
                            }
                            .size(48.dp)
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = { onOpen(currentCover) },
                                onDoubleClick = onToggleDayEffect,
                            ),
                    )
                }
            }
        }
        if (currentCover == 3 && panorama != null) HaramDragArea(panorama)
        HomeCoverPageMarks(
            pagerState,
            useNightArtwork,
            isDarkTheme,
            Modifier.align(Alignment.BottomCenter).padding(bottom = indicatorBottom),
        )
    }
}

@Composable
private fun HomeCoverPageMarks(
    pagerState: PagerState,
    useNightArtwork: Boolean,
    isDarkTheme: Boolean,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val indicatorPage = pagerState.currentPage % 5
        val indicatorInk = if (homeCoverCopyUsesLightText(indicatorPage, useNightArtwork, isDarkTheme)) {
            Color.White
        } else {
            Color(0xFF211C2B)
        }
        val indicatorPosition = (pagerState.currentPage + pagerState.currentPageOffsetFraction) % 5f
        // Show the current insight and all four swipe destinations. Narrow
        // cells keep the full set as quiet as the reference's page marks.
        repeat(5) { index ->
            val directDistance = abs(indicatorPosition - index)
            val emphasis = (1f - minOf(directDistance, 5f - directDistance)).coerceIn(0f, 1f)
            Box(
                Modifier.size(width = 10.dp, height = 26.dp)
                    .clickable {
                        scope.launch {
                            val current = pagerState.currentPage % 5
                            val forward = (index - current + 5) % 5
                            val delta = if (forward <= 2) forward else forward - 5
                            pagerState.animateScrollToPage(
                                pagerState.currentPage + delta,
                                animationSpec = tween(460, easing = FastOutSlowInEasing),
                            )
                        }
                    }
                    .semantics { contentDescription = "Show insight ${index + 1} of 5" },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.offset(y = homeCoverTextDrop).size(width = (3f + 9f * emphasis).dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(indicatorInk.copy(alpha = .48f + .52f * emphasis)))
            }
        }
    }
}
