package com.starception.submission.shared.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.starception.submission.feature.prayertimes.HomeCoverArtworkImages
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
    onPageChange: (Int) -> Unit,
    skyInformation: HomeCoverSkyInformation,
    currentPrayer: String,
    nextPrayer: String,
    countdown: String,
    prayerAlert: PrayerAlertState,
    salahStatus: @Composable () -> Unit,
    readingSurah: String,
    readingSurahNumber: Int,
    useNightArtwork: Boolean,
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
    readings: @Composable (Boolean, () -> Boolean) -> Unit,
    onScrollingChange: (Boolean) -> Unit,
    location: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(screenCanvasBrush()).testTag("desktop-home")) {
        val layout = dashboardLayout(maxWidth.value, LocalDensity.current.fontScale)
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
        Column(Modifier.fillMaxSize().padding(horizontal = layout.gutter.dp).padding(top = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onOpenProfile) {
                    Icon(Icons.Rounded.AccountCircle, profileLabel, Modifier.size(32.dp))
                }
                Text("Home", Modifier.weight(1f).padding(start = 12.dp),
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                val toolbarColors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.onSurface,
                    contentColor = MaterialTheme.colorScheme.surface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledIconButton(
                        colors = toolbarColors,
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("desktopToolbarSearch"),
                    ) { Icon(Icons.Rounded.Search, "Search") }
                    FilledIconButton(
                        colors = toolbarColors,
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("desktopToolbarSettings"),
                    ) { Icon(Icons.Rounded.Settings, "Settings") }
                }
            }
            val insights: @Composable () -> Unit = {
                Column {
                    DesktopHomeInsights(
                        pager, skyInformation, currentPrayer, nextPrayer, countdown, prayerAlert, salahStatus,
                        readingSurah, readingSurahNumber, useNightArtwork, layout.artworkHeight.dp, onOpenInsight, onOpenQibla,
                    )
                    Spacer(Modifier.height(16.dp))
                    location()
                }
            }
            Column(
                Modifier.fillMaxWidth().verticalScroll(scrollState).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (layout.sideBySide) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.weight(1f)) { insights() }
                        Column(Modifier.weight(1f)) { schedule(layout.prayerColumns, layout.prayerRowHeight.dp) }
                    }
                } else {
                    insights()
                    schedule(layout.prayerColumns, layout.prayerRowHeight.dp)
                }
                reflection()
                readings(layout.sideBySide) { scrollState.isScrollInProgress || pager.isScrollInProgress }
            }
        }
    }
}

@Composable
private fun DesktopHomeInsights(
    pager: PagerState,
    skyInformation: HomeCoverSkyInformation,
    currentPrayer: String,
    nextPrayer: String,
    countdown: String,
    prayerAlert: PrayerAlertState,
    salahStatus: @Composable () -> Unit,
    readingSurah: String,
    readingSurahNumber: Int,
    useNightArtwork: Boolean,
    heroHeight: Dp,
    onOpenInsight: (Int) -> Unit,
    onOpenQibla: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Insights", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Row {
            repeat(pager.pageCount) { index ->
                val active = index == pager.currentPage
                IconButton(
                    onClick = { scope.launch { pager.animateScrollToPage(index, animationSpec = tween(380)) } },
                    modifier = Modifier.size(44.dp).semantics {
                        contentDescription = "Show insight ${index + 1} of 5"
                        selected = active
                    },
                ) {
                    Box(Modifier.size(if (active) 20.dp else 8.dp, 8.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (active) 1f else .3f), CircleShape))
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    HorizontalPager(pager, modifier = Modifier.fillMaxWidth().heightIn(min = heroHeight).testTag("desktop-home-canvas")) { index ->
        val copy = homeCoverCopy(index, currentPrayer, nextPrayer, countdown, readingSurah, readingSurahNumber)
        val alert = prayerAlert.takeIf { index == 0 && it.isActive && it.phase == AlertPhase.GO_TO_MOSQUE }
        Surface(onClick = { onOpenInsight(index) }, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().heightIn(min = heroHeight)) {
            Box(Modifier.fillMaxWidth().heightIn(min = heroHeight)) {
                Box(Modifier.matchParentSize()) {
                    HomeCoverArtworkImages(lowerPage = index, swipeProgress = 0f, useNightArtwork = useNightArtwork)
                }
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    0f to Color.Transparent, .38f to Color.Black.copy(alpha = .08f), 1f to Color.Black.copy(alpha = .87f),
                )))
                Column(
                    Modifier.fillMaxWidth().heightIn(min = heroHeight).padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // The landscape crop can have no exposed sky above the ridge.
                    val detail = if (index == 0) null else skyInformation.detailFor(index)
                    Box(Modifier.fillMaxWidth().padding(end = 56.dp, bottom = 16.dp)) {
                        Surface(shape = RoundedCornerShape(20.dp), color = Color.Black.copy(alpha = .56f)) {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                detail?.supporting?.let {
                                    Text(it, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = .85f))
                                }
                                Text(
                                    detail?.headline ?: copy.eyebrow,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (detail != null) Text(copy.eyebrow, style = MaterialTheme.typography.labelLarge, color = Color.White)
                        Text(alert?.let { "Go to Mosque for ${it.prayerName}" } ?: copy.title,
                            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
                        if (alert != null) {
                            Text("${alert.countdownMinutes}m left", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            LinearProgressIndicator(
                                progress = { alert.fillProgress },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = .24f),
                            )
                        }
                        val nextTime = skyInformation.nextPrayerClock
                        val nextName = skyInformation.nextPrayerName
                        val subtitle = if (index == 0 && !nextTime.isNullOrBlank() && !nextName.isNullOrBlank()) {
                            "Next · $nextName at $nextTime" + if (countdown.isBlank()) "" else " · in $countdown"
                        } else copy.detail
                        Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = .9f))
                        if (index == 1) salahStatus()
                    }
                }
                FilledIconButton(
                    onClick = onOpenQibla,
                    modifier = Modifier.align(Alignment.TopEnd).padding(14.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = .78f), contentColor = Color.White),
                ) { Icon(Icons.Rounded.Explore, "Open Qibla") }
            }
        }
    }
}
