package com.starception.submission.feature.dua

import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

internal data class DuaPageTarget(
    val title: String,
    val duaNumber: Int,
    val newsResourceId: String = "",
    val quranReference: String? = null,
)

/** Source references and real news IDs are identities; a list position is not. */
internal fun resolveDuaPageIndex(duas: List<DuaItem>, target: DuaPageTarget): Int? {
    if (duas.isEmpty()) return null
    val reference = target.quranReference?.trim()?.takeIf { it.isNotEmpty() }
    val exactTitle = duas.indexOfFirst { it.title == target.title }.takeIf { it >= 0 }
    val fortressTitle = target.title.contains(": Dua ")
    if (fortressTitle && exactTitle != null) return exactTitle

    if (target.newsResourceId.isNotBlank()) {
        val byId = duas.indexOfFirst {
            it.id == target.newsResourceId &&
                (reference == null || it.quranReference?.trim() == reference)
        }
        if (byId >= 0) return byId
    }

    if (exactTitle != null) return exactTitle
    // A missing Fortress invocation must not become a Quranic dua with the same number.
    if (fortressTitle) return null

    if (reference != null) {
        return duas.indices.singleOrNull {
            duas[it].duaNumber == target.duaNumber && duas[it].quranReference?.trim() == reference
        }
    }

    val numbered = duas.indices.filter { duas[it].duaNumber == target.duaNumber }
    if (target.title.startsWith("Quranic Dua ", ignoreCase = true)) {
        return numbered.singleOrNull { duas[it].title.startsWith("Quranic Dua ", ignoreCase = true) }
    }
    // Legacy callers without a source may only fall back when the number is unambiguous.
    return numbered.singleOrNull()
}

internal data class DuaPagerSelection(
    val pagerState: PagerState,
    val requestedIndex: Int?,
    val isResolved: Boolean,
    val onPlaybackRequested: () -> Unit,
)

@Composable
internal fun rememberDuaPagerSelection(
    duas: List<DuaItem>,
    target: DuaPageTarget,
    playbackTitle: String?,
): DuaPagerSelection {
    val requestedIndex = remember(duas, target) { resolveDuaPageIndex(duas, target) }
    val requestedId = requestedIndex?.let { duas[it].id }
    val pagerState = rememberPagerState(
        initialPage = requestedIndex ?: 0,
        pageCount = { duas.size.coerceAtLeast(1) },
    )
    var appliedId by remember(target) { mutableStateOf<String?>(null) }
    val resolved = requestedId != null && appliedId == requestedId

    LaunchedEffect(target, requestedId, requestedIndex) {
        if (requestedId != null && requestedIndex != null && appliedId != requestedId) {
            pagerState.scrollToPage(requestedIndex)
            appliedId = requestedId
        }
    }

    // The process-wide player retains its last title, even after pausing. It must
    // not override an explicit search tap, or do so again when translations load.
    // Only the requested dua's playback, or playback started here, owns this reader.
    val playbackTitleOnEntry = remember(target) { playbackTitle }
    val requestedTitle = requestedIndex?.let { duas[it].title }
    var followsPlayback by remember(target) { mutableStateOf(false) }
    var observedPlaybackTitle by remember(target) { mutableStateOf(playbackTitle) }
    LaunchedEffect(playbackTitle, resolved) {
        val changed = playbackTitle != observedPlaybackTitle
        observedPlaybackTitle = playbackTitle
        if (resolved && playbackTitleOnEntry != null && playbackTitleOnEntry == requestedTitle) {
            followsPlayback = true
        }
        if (changed && resolved && followsPlayback && playbackTitle != null) {
            val playingIndex = duas.indexOfFirst { it.title == playbackTitle }
            if (playingIndex >= 0 && pagerState.currentPage != playingIndex) {
                pagerState.animateScrollToPage(playingIndex)
            }
        }
    }

    return DuaPagerSelection(pagerState, requestedIndex, resolved,
        onPlaybackRequested = { followsPlayback = true })
}
