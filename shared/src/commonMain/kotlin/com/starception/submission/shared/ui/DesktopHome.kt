package com.starception.submission.shared.ui

import androidx.compose.animation.core.tween
import com.starception.submission.feature.prayertimes.rememberPrayerLake
import com.starception.submission.feature.prayertimes.rememberMakkahPanorama
import com.starception.submission.feature.prayertimes.HaramDragArea
import com.starception.submission.feature.prayertimes.haramPinch
import com.starception.submission.feature.prayertimes.prayerLakeGestures
import com.starception.submission.feature.prayertimes.PrayerValley
import com.starception.submission.feature.prayertimes.ValleySky
import com.starception.submission.feature.prayertimes.SkyDiscToggle
import com.starception.submission.feature.prayertimes.PetValleyCat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.starception.submission.feature.prayertimes.HomeCoverEngraving
import com.starception.submission.feature.prayertimes.HomeCoverSkyDetail
import com.starception.submission.feature.prayertimes.HomeCoverSkyInformation
import com.starception.submission.feature.prayertimes.wobble.AlertPhase
import com.starception.submission.feature.prayertimes.wobble.PrayerAlertState
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.filterNotNull

internal interface DesktopGlassRenderer {
    @Composable fun Artwork(useNightArtwork: Boolean, modifier: Modifier)
    @Composable fun Glass(cornerRadius: Dp, modifier: Modifier)
}

internal val LocalDesktopGlassRenderer = staticCompositionLocalOf<DesktopGlassRenderer?> { null }

@Composable
internal fun DesktopHome(
    page: Int,
    prayerClock: @Composable (Modifier) -> Unit,
    onPageChange: (Int) -> Unit,
    skyInformation: HomeCoverSkyInformation,
    currentPrayer: String,
    nextPrayer: String,
    countdown: String,
    prayerAlert: PrayerAlertState,
    salahStatus: @Composable () -> Unit,
    readingSurah: String,
    readingSurahNumber: Int,
    valleySky: ValleySky,
    onToggleSky: () -> Unit,
    profileLabel: String,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenInsight: (Int) -> Unit,
    onOpenQibla: () -> Unit,
    readingCount: Int,
    onLoadMore: suspend () -> Unit,
    schedule: @Composable (Int, Dp) -> Unit,
    reflection: @Composable () -> Unit,
    readings: @Composable (Int, () -> Boolean) -> Unit,
    onScrollingChange: (Boolean) -> Unit,
    location: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(screenCanvasBrush()).testTag("desktop-home")) {
        val layout = dashboardLayout(maxWidth.value, LocalDensity.current.fontScale, maxHeight.value)
        val scrollState = rememberScrollState()
        val pager = rememberPagerState(initialPage = page) { 5 }
        val latestPageChange by rememberUpdatedState(onPageChange)
        val latestScrollingChange by rememberUpdatedState(onScrollingChange)
        val latestLoadMore by rememberUpdatedState(onLoadMore)
        val loadDistance = with(LocalDensity.current) { 240.dp.roundToPx() }
        LaunchedEffect(pager) {
            snapshotFlow { pager.settledPage }.collect { latestPageChange(it) }
        }
        LaunchedEffect(scrollState, pager) {
            snapshotFlow { scrollState.isScrollInProgress || pager.isScrollInProgress }
                .collect { latestScrollingChange(it) }
        }
        DisposableEffect(Unit) { onDispose { latestScrollingChange(false) } }
        // A short first batch may leave no scroll gesture to request another row.
        LaunchedEffect(scrollState, page, readingCount, loadDistance) {
            snapshotFlow {
                scrollState.value.takeIf {
                    readingCount in 1 until 18 && !scrollState.isScrollInProgress && !pager.isScrollInProgress &&
                        scrollState.maxValue - it < loadDistance
                }
            }.filterNotNull().collect { latestLoadMore() }
        }
        val gutter = layout.gutter.dp
        val heroHeight = layout.artworkHeight.dp
        // Reserve the full daily arc so the heading stays still as the disc moves.
        val headingTop = heroHeight * .30f + 12.dp
        val density = LocalDensity.current
        val visible by remember(heroHeight, layout.sideBySide, scrollState, density) {
            val height = with(density) { heroHeight.roundToPx() }
            derivedStateOf { layout.sideBySide || scrollState.value < height }
        }
        val artwork: @Composable () -> Unit = {
            Box(Modifier.fillMaxWidth()) {
                HorizontalPager(
                    pager, modifier = Modifier.fillMaxWidth().heightIn(min = heroHeight).testTag("desktop-home-canvas"),
                ) { index ->
                    val copy = homeCoverCopy(index, currentPrayer, nextPrayer, countdown, readingSurah, readingSurahNumber)
                    val alert = prayerAlert.takeIf { index == 0 && it.isActive && it.phase == AlertPhase.GO_TO_MOSQUE }
                    val lake = if (index == 3) rememberPrayerLake() else null
                    val camera = if (index == 0) rememberMakkahPanorama() else null
                    Box(Modifier.fillMaxWidth().heightIn(min = heroHeight).haramPinch(camera)
                        .prayerLakeGestures(lake, valleySky).clickable { onOpenInsight(index) }) {
                        val cat = if (index == 4) rememberValleyCatState() else null
                        Box(Modifier.matchParentSize()) {
                            PrayerValley(valleySky, visible && pager.currentPage == index, index.toFloat(), cacheScenery = true, catState = cat, lake = lake, panorama = camera)
                        }
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                            0f to Color(0x990B1B2E), .30f to Color.Transparent,
                            .60f to Color.Transparent, 1f to Color(0x99061420),
                        )))
                        if (cat != null) PetValleyCat(cat, Modifier.matchParentSize())
                        SkyDiscToggle(valleySky, Modifier.matchParentSize(), onToggleSky, { onOpenInsight(index) })
                        Column(
                            Modifier.fillMaxWidth().heightIn(min = heroHeight)
                                .padding(start = gutter, end = gutter, top = headingTop, bottom = 88.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            if (index == 0) {
                                if (camera?.choosingEra != true) prayerClock(Modifier.fillMaxWidth())
                                else Spacer(Modifier.fillMaxWidth())
                            } else HomeCoverEngraving(
                                skyInformation.detailFor(index) ?: HomeCoverSkyDetail(copy.eyebrow),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                            )
                            if (index != 0 || alert != null) {
                                Column(Modifier.widthIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    if (index != 0) Text(copy.eyebrow, style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = .83f))
                                    Text(alert?.let { "Go to Mosque for ${it.prayerName}" } ?: copy.title,
                                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Color.White)
                                    if (alert != null) {
                                        Text("${alert.countdownMinutes}m left", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                        LinearProgressIndicator(progress = { alert.fillProgress },
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            color = Color.White, trackColor = Color.White.copy(alpha = .24f))
                                    }
                                    if (index != 0) Text(copy.detail, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                    if (index == 1) salahStatus()
                                }
                            }
                        }
                        if (camera != null) BoxWithConstraints(Modifier.matchParentSize()) { HaramDragArea(camera) }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = gutter, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenProfile) {
                        Icon(Icons.Rounded.AccountCircle, profileLabel, Modifier.size(34.dp), tint = Color.White)
                    }
                    Column(Modifier.weight(1f).padding(start = 6.dp)) {
                        Text(if (profileLabel == "Sign In" || profileLabel.isBlank()) "Salam" else "Salam, $profileLabel",
                            modifier = Modifier.clickable(onClick = onOpenProfile), maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = Color.White,
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        location()
                    }
                    val controls = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color(0x420B1726), contentColor = Color.White,
                    )
                    FilledIconButton(onClick = onOpenQibla, colors = controls) { Icon(Icons.Rounded.Explore, "Open Qibla") }
                    FilledIconButton(onClick = onOpenSearch, colors = controls, modifier = Modifier.testTag("desktopToolbarSearch")) {
                        Icon(Icons.Rounded.Search, "Search")
                    }
                    FilledIconButton(onClick = onOpenSettings, colors = controls, modifier = Modifier.testTag("desktopToolbarSettings")) {
                        Icon(Icons.Rounded.Settings, "Settings")
                    }
                }
                DesktopInsightTabs(pager, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
            }
        }
        val feed: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().padding(gutter), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                schedule(layout.prayerColumns, layout.prayerRowHeight.dp)
                reflection()
                readings(layout.readingColumns) { scrollState.isScrollInProgress || pager.isScrollInProgress }
            }
        }
        if (layout.sideBySide) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(layout.artworkWidth.dp).fillMaxHeight()) { artwork() }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = desktopFeedLimit.dp).fillMaxSize().verticalScroll(scrollState)) {
                        feed()
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(scrollState)) {
                artwork()
                feed()
            }
        }
    }
}

@Composable
private fun DesktopInsightTabs(pager: PagerState, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val labels = listOf("Prayer now", "Salah", "Reading", "Qibla", "Suggested")
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val compact = maxWidth < 476.dp * LocalDensity.current.fontScale
        Row(Modifier.background(Color(0x73081420), CircleShape).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { index, label ->
                val active = index == pager.currentPage
                TextButton(
                    onClick = { scope.launch { pager.animateScrollToPage(index, animationSpec = tween(380)) } },
                    modifier = Modifier.heightIn(min = 40.dp).widthIn(min = if (compact) 40.dp else 82.dp)
                        .semantics { contentDescription = "Show insight ${index + 1} of 5"; selected = active },
                    contentPadding = PaddingValues(horizontal = if (compact) 6.dp else 10.dp),
                    colors = ButtonDefaults.textButtonColors(
                        containerColor = if (active) Color.White else Color.Transparent,
                        contentColor = if (active) Color(0xFF142D33) else Color.White,
                    ),
                ) {
                    if (compact && !active) Box(Modifier.size(6.dp).background(Color.White.copy(alpha = .75f), CircleShape))
                    else Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
