package com.starception.submission.feature.surah

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import org.junit.Assert.*
import org.junit.Test

class MushafPaginationMemoryTest {
    private val key = MushafPaginationKey(AnnotatedString("Arabic and selected translation"), emptyList(),
        listOf(1 to (0..5)), emptyList(), TextStyle(fontSize = 28.sp), 360, 500f, 464f,
        1f, 1f, LayoutDirection.Ltr, true, true, null, 6)
    private val pages = listOf(MushafPaginatedPage(key.text, 1, true, key.ayahRanges, lineHeightSp = 43.4f))

    @Test fun equalInputsReuseTheExactPreparedPages() {
        val memory = MushafPaginationMemory()
        memory.put(key, pages)
        assertSame(pages, memory.get(key.copy()))
        assertEquals(1, memory.buildCount)
    }

    @Test fun contentTypographyViewportAndAnnotationChangesCannotReturnStalePages() {
        val memory = MushafPaginationMemory()
        memory.put(key, pages)
        val changed = listOf(
            key.copy(text = AnnotatedString("Another selected translation")),
            key.copy(style = key.style.copy(fontFamily = FontFamily.Serif)),
            key.copy(style = key.style.copy(fontSize = 32.sp)),
            key.copy(style = key.style.copy(textAlign = TextAlign.Justify)),
            key.copy(widthPx = 361), key.copy(heightPx = 501f), key.copy(firstHeightPx = 465f),
            key.copy(density = 2f), key.copy(fontScale = 1.7f), key.copy(layoutDirection = LayoutDirection.Rtl),
            key.copy(showBismillah = false), key.copy(embedded = false), key.copy(inlineAyah = 1), key.copy(surah = 7),
            key.copy(ayahRanges = listOf(2 to (0..5))),
            key.copy(tajweed = listOf(TajweedSpan(0, 1, Color.Red))),
            key.copy(placeholders = listOf(AnnotatedString.Range(Placeholder(10.sp, 10.sp, PlaceholderVerticalAlign.Center), 0, 1))),
        )
        changed.forEach { assertNull("Changed layout input was not invalidated: $it", memory.get(it)) }
    }

    @Test fun memoryIsBoundedAndRetainsOnlyTheTwoMostRecentlyUsedLayouts() {
        val memory = MushafPaginationMemory()
        val second = key.copy(heightPx = 550f)
        val third = key.copy(heightPx = 600f)
        memory.put(key, pages)
        memory.put(second, pages)
        assertSame(pages, memory.get(key))
        memory.put(third, pages)
        assertEquals(2, memory.size)
        assertNull(memory.get(second))
        assertSame(pages, memory.get(key))
        assertSame(pages, memory.get(third))
    }
}
