package com.starception.submission.shared.ui

import androidx.compose.animation.core.tween
import com.starception.submission.feature.prayertimes.PrayerValley
import com.starception.submission.feature.prayertimes.ValleySky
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
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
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
                        pager, prayerClock, scrollState.value < loadDistance + with(LocalDensity.current) { layout.artworkHeight.dp.roundToPx() },
                        skyInformation, currentPrayer, nextPrayer, countdown, prayerAlert, salahStatus,
                        readingSurah, readingSurahNumber, valleySky, layout.artworkHeight.dp, onOpenInsight, onOpenQibla,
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
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            schedule(layout.prayerColumns, layout.prayerRowHeight.dp)
                            if (layout.prayerColumns == 3) {
                                Box(Modifier.heightIn(min = 148.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)),
                                    propagateMinConstraints = true) { reflection() }
                            }
                        }
                    }
                } else {
                    insights()
                    schedule(layout.prayerColumns, layout.prayerRowHeight.dp)
                }
                if (layout.prayerColumns != 3) reflection()
                readings(layout.readingColumns) { scrollState.isScrollInProgress || pager.isScrollInProgress }
            }
        }
    }
}

@Composable
private fun DesktopHomeInsights(
    pager: PagerState,
    prayerClock: @Composable (Modifier) -> Unit,
    visible: Boolean,
    skyInformation: HomeCoverSkyInformation,
    currentPrayer: String,
    nextPrayer: String,
    countdown: String,
    prayerAlert: PrayerAlertState,
    salahStatus: @Composable () -> Unit,
    readingSurah: String,
    readingSurahNumber: Int,
    valleySky: ValleySky,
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
                    modifier = Modifier.size(32.dp).semantics {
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
        Surface(onClick = { onOpenInsight(index) }, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().heightIn(min = heroHeight)) {
            Box(Modifier.fillMaxWidth().heightIn(min = heroHeight)) {
                Box(Modifier.matchParentSize()) {
                    PrayerValley(valleySky, visible && pager.currentPage == index, index.toFloat())
                }
                Column(
                    Modifier.fillMaxWidth().heightIn(min = heroHeight).padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    val detail = if (index == 0) null else skyInformation.detailFor(index)
                    if (index == 0) {
                        prayerClock(Modifier.fillMaxWidth().padding(top = heroHeight * .31f - 20.dp).height(heroHeight * .18f))
                    } else {
                        HomeCoverEngraving(
                            detail ?: HomeCoverSkyDetail(copy.eyebrow),
                            modifier = Modifier.fillMaxWidth().padding(top = heroHeight * .31f - 20.dp).padding(horizontal = 32.dp),
                        )
                    }
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (detail != null) Text(copy.eyebrow, style = MaterialTheme.typography.labelLarge, color = Color.White)
                        if (index != 0 || alert != null) {
                            Text(alert?.let { "Go to Mosque for ${it.prayerName}" } ?: copy.title,
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                        if (alert != null) {
                            Text("${alert.countdownMinutes}m left", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            LinearProgressIndicator(
                                progress = { alert.fillProgress },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = .24f),
                            )
                        }
                        if (index != 0) Text(copy.detail, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = .9f))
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
