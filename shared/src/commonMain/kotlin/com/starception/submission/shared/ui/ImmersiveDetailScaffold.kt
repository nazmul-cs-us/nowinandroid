/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.shared.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.starception.submission.core.designsystem.animation.NiaMotion
import io.github.alexzhirkevich.cupertino.adaptive.AdaptiveSurface
import io.github.alexzhirkevich.cupertino.adaptive.ExperimentalAdaptiveApi
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Immersive detail scaffold matching the Android app's album-header pages
 * (SurahDetailScreen / HadithDetailScreen / DuaDetailScreen): full-bleed
 * artwork with a scrim gradient, floating circular back button, content
 * below — no plain text header.
 */
@OptIn(ExperimentalAdaptiveApi::class)
@Composable
internal fun ImmersiveDetailScaffold(
    onBack: () -> Unit,
    maxContentWidth: Dp = 720.dp,
    contentHorizontalPadding: Dp = 16.dp,
    contentTopPadding: Dp = 12.dp,
    collapsibleHeader: Boolean = false,
    headerCollapseOffset: MutableState<Float>? = null,
    pinnedTopBar: (@Composable () -> Unit)? = null,
    header: @Composable () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    var headerHeightPx by remember { mutableFloatStateOf(0f) }
    var headerOffsetPx by remember { mutableFloatStateOf(0f) }
    val headerNestedScrollConnection = remember(collapsibleHeader) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!collapsibleHeader || available.y >= 0f || headerHeightPx <= 0f) return Offset.Zero
                val previous = headerOffsetPx
                headerOffsetPx = (headerOffsetPx + available.y).coerceIn(-headerHeightPx, 0f)
                headerCollapseOffset?.value = headerOffsetPx
                return Offset(x = 0f, y = headerOffsetPx - previous)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!collapsibleHeader || available.y <= 0f || headerHeightPx <= 0f) return Offset.Zero
                val previous = headerOffsetPx
                headerOffsetPx = (headerOffsetPx + available.y).coerceIn(-headerHeightPx, 0f)
                headerCollapseOffset?.value = headerOffsetPx
                return Offset(x = 0f, y = headerOffsetPx - previous)
            }
        }
    }
    AdaptiveSurface(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val desktop = LocalNativeDesktopNavigation.current
            val pageWidth = readerLimit(maxContentWidth)
            if (desktop && !collapsibleHeader && pinnedTopBar == null &&
                hasRoomForReaderPanes(maxWidth.value, LocalDensity.current.fontScale)) {
                Row(
                    Modifier.align(Alignment.TopCenter).widthIn(max = desktopReaderWidth).fillMaxSize()
                        .safeDrawingPadding().padding(horizontal = desktopGutter, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(desktopPaneGap),
                ) {
                    Column(Modifier.fillMaxWidth(.38f).verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(16.dp))) { header() }
                    Column(Modifier.weight(1f).fillMaxSize(), content = content)
                }
                return@BoxWithConstraints
            }
            Column(
                modifier = Modifier
                    .widthIn(max = pageWidth)
                    .fillMaxSize()
                    .align(Alignment.TopCenter)
                    .then(
                        if (collapsibleHeader) Modifier.nestedScroll(headerNestedScrollConnection) else Modifier,
                    ),
            ) {
                // Android's reader artwork is full-bleed, extending under the
                // status bar; the toolbar inside it clears the inset itself.
                // Only the content below keeps the horizontal and bottom safe
                // insets, so text stays clear of notches and the home indicator.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (desktop) Modifier.heightIn(max = this@BoxWithConstraints.maxHeight * .4f) else Modifier)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            headerHeightPx = placeable.height.toFloat()
                            val offset = if (collapsibleHeader) {
                                headerOffsetPx.coerceIn(-headerHeightPx, 0f).toInt()
                            } else {
                                0
                            }
                            headerCollapseOffset?.value = offset.toFloat()
                            layout(
                                width = placeable.width,
                                height = (placeable.height + offset).coerceAtLeast(0),
                            ) {
                                placeable.placeRelative(0, offset)
                            }
                        }
                        .clipToBounds(),
                ) { header() }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                            ),
                        )
                        .padding(horizontal = contentHorizontalPadding)
                        .padding(top = contentTopPadding),
                ) {
                    content()
                }
            }
            // Android's AlbumPlayerTopBar stays on screen after the header
            // collapses; hosts draw it here so the back button and the
            // floating title always have a resting place.
            if (desktop && pinnedTopBar != null) {
                Box(Modifier.align(Alignment.TopCenter).widthIn(max = pageWidth).fillMaxWidth()) {
                    pinnedTopBar()
                }
            } else pinnedTopBar?.invoke()
        }
    }
}

/** Title block Android shows over the scrim: large title + supporting line. */
@Composable
internal fun ImmersiveDetailHeaderScrim(
    title: String,
    supportingText: String? = null,
    arabicTitle: String? = null,
    titleColor: Color = Color.White,
    scrimColor: Color = Color.Black,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    0f to scrimColor.copy(alpha = 0.05f),
                    0.4f to scrimColor.copy(alpha = 0.15f),
                    0.75f to scrimColor.copy(alpha = 0.55f),
                    1f to scrimColor.copy(alpha = 0.75f),
                ),
            ),
    ) {
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = titleColor,
            )
            if (supportingText != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = titleColor.copy(alpha = 0.85f),
                )
            }
        }
        if (arabicTitle != null) {
            Text(
                text = arabicTitle,
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = FontFamily.Default,
                color = MaterialTheme.colorScheme.primary,
                // The toolbar owns the top-right corner and the Latin title
                // owns the bottom edge. The middle-right position keeps this
                // label clear of both.
                modifier = Modifier.align(Alignment.CenterEnd).padding(16.dp),
            )
        }
    }
}

/** Android's reader-tag chip used under detail headers. */
@Composable
internal fun ImmersiveDetailTagRow(vararg tags: String) {
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        tags.filter(String::isNotBlank).forEachIndexed { index, tag ->
            var visible by remember(tag) { mutableStateOf(false) }
            LaunchedEffect(tag) {
                delay(index * 45L)
                visible = true
            }
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(NiaMotion.effectsFast()) + scaleIn(
                    initialScale = 0.76f,
                    animationSpec = NiaMotion.spatialFast(),
                ),
                exit = fadeOut(NiaMotion.effectsFast()) + scaleOut(
                    targetScale = 0.84f,
                    animationSpec = NiaMotion.spatialFast(),
                ),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        tag,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

/**
 * Android's album-header parallax (DuaDetailScreen / HadithDetailScreen):
 * the reader scroll, eased over a 400.dp reference, drives a 1.0→1.08 zoom,
 * a -15.dp drift, and a 0.95→1.0 alpha band on the artwork.
 */
internal fun Modifier.detailAlbumParallax(
    lazyListState: LazyListState,
    referenceHeight: Dp = 400.dp,
): Modifier = graphicsLayer {
    val progress = (lazyListState.firstVisibleItemScrollOffset.toFloat() / referenceHeight.toPx())
        .coerceIn(0f, 1f)
    val easedProgress = 1f - (1f - progress).let { it * it * it }
    val centeredProgress = (easedProgress - 0.5f) * 2f
    val scaleValue = 1f + (1f - abs(centeredProgress)) * 0.08f
    scaleX = scaleValue
    scaleY = scaleValue
    translationY = -easedProgress * 15.dp.toPx()
    alpha = 0.95f + (1f - abs(centeredProgress)) * 0.05f
}

/**
 * Android's SurahDetailScreen album parallax: the 1.2× overscanned artwork
 * lags the scroll by 0.4×, capped at 8.5% of the artwork height.
 */
internal fun Modifier.detailCollapseParallax(
    collapseOffset: State<Float>,
): Modifier = graphicsLayer {
    val scrolled = -collapseOffset.value
    if (scrolled <= 0f) return@graphicsLayer
    scaleX = 1.2f
    scaleY = 1.2f
    translationY = (scrolled * 0.4f).coerceAtMost(size.height * 0.085f)
}
