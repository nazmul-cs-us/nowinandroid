package com.starception.submission.shared.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.lerp
import kotlinx.datetime.LocalDate
import kotlin.math.abs

internal interface DesktopGlassRenderer {
    @Composable fun Artwork(useNightArtwork: Boolean, modifier: Modifier)
    @Composable fun Glass(cornerRadius: Dp, modifier: Modifier)
}

internal val LocalDesktopGlassRenderer = staticCompositionLocalOf<DesktopGlassRenderer?> { null }

@Composable
internal fun DesktopHome(
    today: LocalDate,
    greeting: String,
    nextPrayer: String,
    countdown: String,
    readingSurah: String,
    completedPrayers: Int,
    reflectionTitle: String,
    reflectionText: String,
    reflectionReference: String,
    useNightArtwork: Boolean,
    sidebarExpanded: Boolean,
    onSidebarExpandedChange: (Boolean) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReflection: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenInsight: (Int) -> Unit,
    schedule: @Composable () -> Unit,
    readings: @Composable () -> Unit,
    location: @Composable () -> Unit,
) {
    var scheduleExpanded by rememberSaveable { mutableStateOf(false) }
    var draggedExpansion by remember { mutableStateOf<Float?>(null) }
    val sidebarScroll = rememberScrollState()
    val colors = MaterialTheme.colorScheme
    val glass = LocalDesktopGlassRenderer.current
    val detailInk = if (glass == null) colors.onSurfaceVariant else colors.onSurface
    val cornerRadius = 24.dp
    val shape = RoundedCornerShape(cornerRadius)
    BoxWithConstraints(Modifier.fillMaxSize().testTag("desktop-home")) {
        val wide = maxWidth >= 760.dp
        val margin = 12.dp
        // Space for the SwiftUI navigation rail and its outer margins.
        val railClearance = 72.dp
        val availableWidth = (maxWidth - margin - railClearance).coerceAtLeast(0.dp)
        val sidebarWidth = if (wide) (maxWidth * .28f).coerceIn(308.dp, 372.dp) else availableWidth
        val expandedHeight = (maxHeight - margin * 2).coerceAtLeast(0.dp)
        val collapsedHeight = minOf(80.dp, expandedHeight)
        val pinLocation = maxHeight >= 380.dp
        val density = LocalDensity.current
        val travelPx = with(density) { (expandedHeight - collapsedHeight).toPx() }
        val flingThresholdPx = with(density) { 420.dp.toPx() }
        val settledExpansion = if (sidebarExpanded) 1f else 0f
        val animatedExpansion by animateFloatAsState(
            targetValue = draggedExpansion ?: settledExpansion,
            animationSpec = if (draggedExpansion != null) snap() else tween(520, easing = FastOutSlowInEasing),
            label = "desktopSidebarExpansion",
        )
        val expansion = draggedExpansion ?: animatedExpansion
        val dragState = rememberDraggableState { delta ->
            if (travelPx > 0f) {
                draggedExpansion = ((draggedExpansion ?: expansion) - delta / travelPx).coerceIn(0f, 1f)
            }
        }

        Box(Modifier.matchParentSize().testTag("desktop-home-canvas")) {
            if (glass != null) glass.Artwork(useNightArtwork, Modifier.matchParentSize())
            else HomeCoverArtworkImages(lowerPage = 0, swipeProgress = 0f, useNightArtwork = useNightArtwork)
        }

        Box(
            Modifier.align(Alignment.BottomStart)
                .padding(start = margin, bottom = margin)
                .width(sidebarWidth)
                .height(lerp(collapsedHeight, expandedHeight, expansion))
                .testTag("desktop-home-sidebar"),
        ) {
            glass?.Glass(cornerRadius, Modifier.matchParentSize())
            Surface(
                modifier = Modifier.matchParentSize(),
                shape = shape,
                color = if (glass == null) colors.surface.copy(alpha = .95f) else Color.Transparent,
                contentColor = colors.onSurface,
                border = if (glass == null) BorderStroke(1.dp, colors.outlineVariant.copy(alpha = .8f)) else null,
                shadowElevation = if (glass == null) 10.dp else 0.dp,
            ) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(24.dp)
                            .draggable(
                                state = dragState,
                                orientation = Orientation.Vertical,
                                enabled = travelPx > 0f,
                                onDragStarted = { draggedExpansion = animatedExpansion },
                                onDragStopped = { velocity ->
                                    val expand = if (abs(velocity) >= flingThresholdPx) {
                                        velocity < 0f
                                    } else {
                                        (draggedExpansion ?: animatedExpansion) >= .5f
                                    }
                                    onSidebarExpandedChange(expand)
                                    draggedExpansion = null
                                },
                            )
                            .clickable(
                                enabled = travelPx > 0f,
                                role = Role.Button,
                                onClickLabel = if (sidebarExpanded) "Collapse sidebar" else "Expand sidebar",
                            ) { onSidebarExpandedChange(!sidebarExpanded) }
                            .semantics {
                                contentDescription = "Sidebar handle"
                                stateDescription = if (sidebarExpanded) "Expanded" else "Collapsed"
                            }
                            .testTag("desktop-sidebar-handle"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(width = 32.dp, height = 4.dp)
                                .background(colors.onSurfaceVariant.copy(alpha = .46f), CircleShape),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = onOpenSearch,
                            modifier = Modifier.weight(1f).height(44.dp).testTag("desktopToolbarSearch"),
                            shape = CircleShape,
                            color = colors.surfaceContainerHigh,
                            contentColor = colors.onSurfaceVariant,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Search, null, Modifier.size(19.dp))
                                Text("Search Deenly", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        FilledTonalIconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.size(44.dp).testTag("desktopToolbarSettings"),
                        ) {
                            Icon(Icons.Rounded.Settings, "Settings", Modifier.size(20.dp))
                        }
                    }

                    // Keep the search row mounted while the panel resizes.
                    if (expansion > 0f) Column(
                        Modifier.weight(1f).clipToBounds().graphicsLayer { alpha = (expansion * 3f).coerceIn(0f, 1f) },
                    ) {
                        Column(
                            Modifier.weight(1f).verticalScroll(sidebarScroll).padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${today.dayOfMonth} ${today.month.name.lowercase().replaceFirstChar { it.uppercase() }}",
                                        style = MaterialTheme.typography.headlineSmall,
                                    )
                                    Text(
                                        today.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = onOpenProfile, modifier = Modifier.widthIn(max = 132.dp)) {
                                    Text(greeting, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Column {
                                DesktopHomeAction(Icons.Rounded.Schedule, "Prayer now", listOf(nextPrayer, countdown)
                                    .filter(String::isNotBlank).joinToString(" · ")) { onOpenInsight(0) }
                                DesktopHomeAction(Icons.Rounded.CheckCircleOutline, "Today's salah",
                                    "$completedPrayers ${if (completedPrayers == 1) "prayer" else "prayers"} completed") { onOpenInsight(1) }
                                DesktopHomeAction(Icons.Rounded.MenuBook, "Today's reading", "Surah $readingSurah") { onOpenInsight(2) }
                                DesktopHomeAction(Icons.Rounded.Explore, "Qibla", "Direction to Makkah") { onOpenInsight(3) }
                                DesktopHomeAction(Icons.Rounded.AutoAwesome, "Suggested for you", "Quran, hadith and duas") { onOpenInsight(4) }
                            }
                            Column {
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                        .clickable(role = Role.Button) { scheduleExpanded = !scheduleExpanded }
                                        .testTag("desktop-prayer-toggle"),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Prayer times", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                    Icon(
                                        if (scheduleExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        if (scheduleExpanded) "Hide prayer times" else "Show prayer times",
                                    )
                                }
                                AnimatedVisibility(scheduleExpanded, enter = expandVertically(), exit = shrinkVertically()) {
                                    schedule()
                                }
                            }
                            HorizontalDivider(color = colors.outlineVariant)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Daily reflection", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                                Text(reflectionTitle, style = MaterialTheme.typography.titleMedium)
                                Text(reflectionText, style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 5, overflow = TextOverflow.Ellipsis, color = detailInk)
                                TextButton(onClick = onOpenReflection) {
                                    Text(reflectionReference.ifBlank { "Read source" }, Modifier.weight(1f, fill = false))
                                    Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp))
                                }
                            }
                            readings()
                            if (!pinLocation) location()
                        }
                        if (pinLocation) location()
                    }
                }
            }
        }

        if (wide && nextPrayer.isNotBlank()) {
            Box(
                Modifier.align(Alignment.BottomStart)
                    .padding(start = sidebarWidth + margin + 28.dp, bottom = 26.dp)
                    .widthIn(max = (maxWidth - sidebarWidth - 136.dp).coerceAtLeast(180.dp))
                    .testTag("desktop-home-next-prayer"),
            ) {
                glass?.Glass(cornerRadius, Modifier.matchParentSize())
                Surface(
                    onClick = { onOpenInsight(0) },
                    shape = shape,
                    color = if (glass == null) colors.surface.copy(alpha = .93f) else Color.Transparent,
                    contentColor = colors.onSurface,
                    border = if (glass == null) BorderStroke(1.dp, Color.White.copy(alpha = .32f)) else null,
                ) {
                    Row(
                        Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f, fill = false)) {
                            Text("Next prayer", style = MaterialTheme.typography.labelLarge, color = detailInk)
                            Text(nextPrayer, style = MaterialTheme.typography.headlineMedium)
                            if (countdown.isNotBlank()) {
                                Text(countdown, style = MaterialTheme.typography.bodyMedium, color = detailInk)
                            }
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = detailInk)
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopHomeAction(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp).testTag("desktop-action-$title"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(shape = CircleShape, color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) {
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(19.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (detail.isNotBlank()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
    }
}
