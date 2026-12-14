package com.starception.submission.feature.surah

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class MushafPaginatedPage(
    val text: AnnotatedString,
    val pageNumber: Int,
    val showBismillah: Boolean,
    val ayahRanges: List<Pair<Int, IntRange>>,
    val tajweed: List<TajweedSpan> = emptyList(),
    val lineHeightSp: Float,
)

/** Every input affecting page breaks or page-relative annotations belongs to the key. */
internal data class MushafPaginationKey(
    val text: AnnotatedString,
    val placeholders: List<AnnotatedString.Range<Placeholder>>,
    val ayahRanges: List<Pair<Int, IntRange>>,
    val tajweed: List<TajweedSpan>,
    val style: TextStyle,
    val widthPx: Int,
    val heightPx: Float,
    val firstHeightPx: Float,
    val density: Float,
    val fontScale: Float,
    val layoutDirection: LayoutDirection,
    val showBismillah: Boolean,
    val embedded: Boolean,
    val inlineAyah: Int?,
    val surah: Int,
)

/** Home owns this memory, not a pager page. Retain no native TextLayout/bitmap objects. */
internal class MushafPaginationMemory {
    private val entries = object : LinkedHashMap<MushafPaginationKey, List<MushafPaginatedPage>>(2, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<MushafPaginationKey, List<MushafPaginatedPage>>): Boolean = size > 2
    }
    internal var buildCount = 0
        private set

    fun get(key: MushafPaginationKey): List<MushafPaginatedPage>? = entries[key]

    fun put(key: MushafPaginationKey, pages: List<MushafPaginatedPage>) {
        entries[key] = pages
        buildCount++
    }

    internal val size: Int get() = entries.size
}

@Composable
internal fun rememberMushafPages(
    memory: MushafPaginationMemory?,
    paginationKey: MushafPaginationKey,
    synchronousMeasurer: TextMeasurer,
    build: (TextMeasurer, () -> Unit) -> List<MushafPaginatedPage>,
): List<MushafPaginatedPage> {
    // The full Surah reader keeps its existing synchronous behavior. Home opts in
    // to background preparation because it mounts during a different pager's drag.
    if (memory == null) return remember(paginationKey) { build(synchronousMeasurer) {} }
    val fontResolver = LocalFontFamilyResolver.current
    return key(paginationKey) {
        val pages by produceState(memory.get(paginationKey).orEmpty(), memory) {
            val cached = memory.get(paginationKey)
            if (cached != null) {
                value = cached
            } else {
                // Coalesce the changing bounds while a tile opens/resizes. Warm
                // returns use the initial cached value without this delay or flash.
                delay(90)
                val prepared = withContext(Dispatchers.Default) {
                    val jobContext = currentCoroutineContext()
                    jobContext.ensureActive()
                    val measurer = TextMeasurer(
                        defaultFontFamilyResolver = fontResolver,
                        defaultDensity = Density(paginationKey.density, paginationKey.fontScale),
                        defaultLayoutDirection = paginationKey.layoutDirection,
                        cacheSize = 0,
                    )
                    build(measurer) { jobContext.ensureActive() }
                }
                currentCoroutineContext().ensureActive()
                memory.put(paginationKey, prepared)
                value = prepared
            }
        }
        pages
    }
}
