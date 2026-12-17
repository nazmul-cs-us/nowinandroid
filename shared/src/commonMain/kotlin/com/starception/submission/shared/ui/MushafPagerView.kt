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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import com.starception.submission.core.designsystem.component.insightReadingEdges
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.shared.quran.AyahNumberChip
import com.starception.submission.shared.quran.QuranArabicFonts
import com.starception.submission.shared.quran.QuranVerse
import com.starception.submission.shared.quran.QURAN_BISMILLAH
import com.starception.submission.shared.quran.SharedTajweedAnnotation
import com.starception.submission.shared.quran.SharedTajweedRules

/**
 * The Mushaf page view — the shared counterpart of Android's MushafPagerView.
 *
 * Ayahs group by their Madinah-mushaf page number and render as one
 * HorizontalPager page per mushaf page: a continuous Arabic flow with inline
 * rosette-style ayah markers between verses.
 */
@Composable
internal fun MushafPagerView(
    verses: List<QuranVerse>,
    arabicFont: String,
    arabicFontSize: Float,
    showTranslation: Boolean,
    textAlignment: String,
    showBismillah: Boolean = false,
    embedded: Boolean = false,
    tajweedAnnotations: Map<Int, List<SharedTajweedAnnotation>>? = null,
    openingContent: (@Composable () -> Unit)? = null,
    requestedPage: Int = 1,
    onPageChanged: (current: Int, total: Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    recitingAyah: Int? = null,
) {
    val pages = remember(verses) {
        verses.groupBy { it.page }
            .toList()
            .sortedBy { it.first }
            .map { (page, pageVerses) -> MushafPage(page = page, verses = pageVerses) }
    }
    if (pages.isEmpty()) return
    val pagerState = rememberPagerState(initialPage = (requestedPage - 1).coerceIn(0, pages.lastIndex), pageCount = { pages.size })
    var restored by remember(verses) { mutableStateOf(false) }

    LaunchedEffect(requestedPage, pages.size) {
        val target = (requestedPage - 1).coerceIn(0, pages.lastIndex)
        if (target != pagerState.currentPage) {
            if (restored) pagerState.animateScrollToPage(target) else pagerState.scrollToPage(target)
        }
        restored = true
    }
    LaunchedEffect(pagerState.currentPage, pages.size, restored) {
        if (restored) onPageChanged(pagerState.currentPage + 1, pages.size)
    }

    Column(modifier = modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
        ) { index ->
            MushafPageView(
                page = pages[index],
                embedded = embedded,
                arabicFont = arabicFont,
                arabicFontSize = arabicFontSize,
                showTranslation = showTranslation,
                textAlignment = textAlignment,
                showBismillah = showBismillah && index == 0,
                tajweedAnnotations = tajweedAnnotations,
                openingContent = openingContent.takeIf { index == 0 },
                recitingAyah = recitingAyah,
            )
        }
    }
}

/** One mushaf page with optional opening information and flowing ayah text. */
@Composable
private fun MushafPageView(
    page: MushafPage,
    embedded: Boolean,
    arabicFont: String,
    arabicFontSize: Float,
    showTranslation: Boolean,
    textAlignment: String,
    showBismillah: Boolean,
    tajweedAnnotations: Map<Int, List<SharedTajweedAnnotation>>?,
    openingContent: (@Composable () -> Unit)?,
    recitingAyah: Int?,
) {
    val scroll = rememberLazyListState()
    LazyColumn(
        state = scroll,
        contentPadding = PaddingValues(bottom = if (embedded) 16.dp else 0.dp),
        modifier = if (embedded) Modifier.fillMaxSize().insightReadingEdges(
            canScrollBackward = { scroll.canScrollBackward },
            canScrollForward = { scroll.canScrollForward },
        ) else Modifier.fillMaxSize(),
    ) {
        if (openingContent != null) {
            item(key = "album_info") { openingContent() }
        }
        if (showBismillah) {
            item(key = "bismillah") {
                Text(
                    text = QURAN_BISMILLAH,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    fontFamily = QuranArabicFonts.fontFamily(arabicFont),
                    fontSize = (arabicFontSize * if (embedded) 0.75f else 1.3f).sp,
                    lineHeight = (arabicFontSize * 1.55f).sp,
                    textAlign = TextAlign.Center,
                    color = if (embedded) Color.White else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        item(key = "flow") {
            MushafPageFlow(
                page = page,
                embedded = embedded,
                arabicFont = arabicFont,
                arabicFontSize = arabicFontSize,
                showTranslation = showTranslation,
                textAlignment = textAlignment,
                tajweedAnnotations = tajweedAnnotations,
                recitingAyah = recitingAyah,
            )
        }
    }
}

/** Continuous Arabic text with inline ayah markers — the mushaf reading flow. */
@Composable
private fun MushafPageFlow(
    page: MushafPage,
    embedded: Boolean,
    arabicFont: String,
    arabicFontSize: Float,
    showTranslation: Boolean,
    textAlignment: String,
    tajweedAnnotations: Map<Int, List<SharedTajweedAnnotation>>?,
    recitingAyah: Int?,
) {
    val fontFamily = QuranArabicFonts.fontFamily(arabicFont)
    val chipIdPrefix = "ayah-marker-${page.page}-"
    val colors = MaterialTheme.colorScheme
    val translationColor = if (embedded) Color.White.copy(alpha = .78f) else colors.onSurfaceVariant
    val textColor = if (embedded) Color.White else colors.onSurface
    val surfaceColor = if (embedded) Color.Black else colors.surface
    val highlightColor = colors.secondary.copy(alpha = .22f)
    val annotated = remember(page, arabicFontSize, showTranslation, translationColor, tajweedAnnotations, surfaceColor, recitingAyah, highlightColor) {
        buildMushafFlowText(page, arabicFontSize, showTranslation, translationColor, tajweedAnnotations, surfaceColor,
            recitingAyah, highlightColor)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Column {
            Text(
                text = annotated,
                modifier = Modifier.fillMaxWidth(),
                color = textColor,
                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Rtl),
                fontFamily = fontFamily,
                fontSize = arabicFontSize.sp,
                lineHeight = (arabicFontSize * 1.55f).sp,
                textAlign = if (textAlignment == "center") TextAlign.Center else TextAlign.Justify,
                inlineContent = page.verses.associate { verse ->
                    "$chipIdPrefix${verse.numberInSurah}" to
                        InlineTextContent(
                            placeholder = androidx.compose.ui.text.Placeholder(
                                width = (arabicFontSize * 0.9f).sp,
                                height = (arabicFontSize * 0.9f).sp,
                                placeholderVerticalAlign = androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter,
                            ),
                            children = {
                                AyahNumberChip(
                                    ayahNumber = verse.numberInSurah,
                                    fontSize = (arabicFontSize * 0.42f).sp,
                                )
                            },
                        )
                },
            )
        }
    }
}

/** One typeset flow: Arabic, its marker, its translation, then the next ayah. */
internal fun buildMushafFlowText(
    page: MushafPage,
    arabicFontSize: Float,
    showTranslation: Boolean,
    translationColor: Color,
    tajweedAnnotations: Map<Int, List<SharedTajweedAnnotation>>? = null,
    surfaceColor: Color? = null,
    recitingAyah: Int? = null,
    highlightColor: Color = Color(0x44FFD54F),
): AnnotatedString {
    val ruleColors = if (tajweedAnnotations.isNullOrEmpty()) emptyMap() else SharedTajweedRules.colors.mapValues { (_, argb) ->
        val color = Color(argb)
        if (surfaceColor == null) color else readableTajweedColor(color, surfaceColor)
    }
    val translationStyle = SpanStyle(
        fontFamily = FontFamily.Serif,
        fontSize = (arabicFontSize * 0.65f).sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
        color = translationColor,
    )
    val translationParagraph = ParagraphStyle(
        textDirection = TextDirection.Content,
        textAlign = TextAlign.Start,
        lineHeight = (arabicFontSize * 0.65f * 1.28f).sp,
    )
    val separatorParagraph = ParagraphStyle(
        textDirection = TextDirection.Content,
        lineHeight = (arabicFontSize * 0.12f).sp,
    )
    val separatorStyle = SpanStyle(fontSize = (arabicFontSize * 0.12f).sp, fontFamily = FontFamily.Default)
    return buildAnnotatedString {
        page.verses.forEachIndexed { index, verse ->
            if (index > 0) append(" ")
            pushStringAnnotation("ayah", verse.numberInSurah.toString())
            val arabicStart = length
            append(verse.arabicText)
            if (verse.numberInSurah == recitingAyah) addStyle(SpanStyle(background = highlightColor), arabicStart, length)
            tajweedAnnotations?.get(verse.numberInSurah).orEmpty().forEach { annotation ->
                val color = ruleColors[annotation.ruleKey]
                val start = (arabicStart + annotation.startIndex).coerceIn(arabicStart, length)
                val end = (arabicStart + annotation.endIndex).coerceIn(start, length)
                if (color != null && start < end) addStyle(SpanStyle(color = color), start, end)
            }
            append('\u2060') // Keep the marker attached to its Arabic ayah.
            appendInlineContent("ayah-marker-${page.page}-${verse.numberInSurah}", "﴿${verse.numberInSurah}﴾")
            pop()
            if (showTranslation && verse.translation.isNotBlank()) {
                pushStringAnnotation("translation", verse.numberInSurah.toString())
                withStyle(separatorParagraph) { withStyle(separatorStyle) { append('\u2028') } }
                withStyle(translationParagraph) {
                    withStyle(translationStyle) {
                        append('\u2068') // Each language chooses its own direction within the RTL flow.
                        append(verse.translation.trim())
                        append('\u2069')
                    }
                }
                withStyle(separatorParagraph) { withStyle(separatorStyle) { append('\u2028') } }
                pop()
            }
        }
    }
}

/** Move low-contrast rule colors only as far toward readable ink as needed. */
private fun readableTajweedColor(color: Color, surface: Color): Color {
    val background = surface.luminance()
    fun contrast(ink: Color): Float {
        val foreground = ink.luminance()
        return (maxOf(foreground, background) + .05f) / (minOf(foreground, background) + .05f)
    }
    if (contrast(color) >= 4.5f) return color
    val readableInk = if (contrast(Color.White) >= contrast(Color.Black)) Color.White else Color.Black
    var low = 0f
    var high = 1f
    repeat(12) {
        val middle = (low + high) / 2f
        if (contrast(lerp(color, readableInk, middle)) >= 4.5f) high = middle else low = middle
    }
    return lerp(color, readableInk, high)
}

/** Ayahs grouped onto one Madinah mushaf page. */
internal data class MushafPage(
    val page: Int,
    val verses: List<QuranVerse>,
)
