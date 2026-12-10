package com.starception.submission.feature.surah

import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import com.starception.submission.core.qurandatabase.QuranVerseWords
import com.starception.submission.core.qurandatabase.QuranWordByWordRepository
import kotlinx.coroutines.CancellationException
import java.text.Normalizer

internal const val QURAN_WORD_TAG = "quranWordMeaning"
internal data class ReaderWord(val text: String, val range: IntRange)
internal data class ReaderWordSelection(val ayah: Int, val index: Int, val anchor: Rect = Rect.Zero)

// Ignore vocalisation, direction controls and standalone Quran pause signs, not words.
private fun wordIdentity(text: String): String = buildString {
    Normalizer.normalize(text, Normalizer.Form.NFKC).forEach { char ->
        when (char) {
            '\u0622', '\u0623', '\u0625', '\u0671' -> append('\u0627')
            in '\u0621'..'\u063A', in '\u0641'..'\u064A' -> append(char)
        }
    }
}.replace("ءا", "ا") // Uthmani ءَامَنُوا and IndoPak اٰمَنُوۡا encode the same initial long alif.

internal fun readerWords(text: String): List<ReaderWord> = Regex("\\S+").findAll(text)
    .filter { wordIdentity(it.value).isNotEmpty() }
    .map { ReaderWord(it.value, it.range) }.toList()

internal fun wordOffsetAt(layout: TextLayoutResult?, position: Offset): Int? {
    layout ?: return null
    val offset = layout.getOffsetForPosition(position)
    // getOffsetForPosition snaps empty space to the closest glyph. Do not turn
    // a long press in a margin, translation gap or below the text into a word.
    if (offset < layout.layoutInput.text.length && layout.getBoundingBox(offset).contains(position)) return offset
    // Some Quran fonts place a ligature's caret at the next character even
    // when the finger is inside the preceding glyph. Check that visual line's
    // real character boxes rather than rejecting a valid press or snapping to a margin.
    val line = layout.getLineForVerticalPosition(position.y)
    return (layout.getLineStart(line) until layout.getLineEnd(line, visibleEnd = true))
        .sortedBy { kotlin.math.abs(it - offset) }
        .firstOrNull { layout.getBoundingBox(it).contains(position) }
}

internal fun selectedWordMeaning(verse: QuranVerseWords, arabic: String, index: Int): String? {
    val displayed = readerWords(arabic)
    if (index !in displayed.indices) return null
    val identities = displayed.map { wordIdentity(it.text) }
    val sourceIdentities = verse.words.map { wordIdentity(it.arabic) }
    // IndoPak may separate a conjunction that Uthmani joins to the next word.
    // Align the entire verse's letters, then require EXACT source-word boundaries
    // for the selected token. Never give a joined word's meaning to just its prefix.
    if (identities.joinToString("") != sourceIdentities.joinToString("")) return null
    val start = identities.take(index).sumOf { it.length }
    val end = start + identities[index].length
    var sourceStart = 0
    sourceIdentities.forEachIndexed { sourceIndex, identity ->
        val sourceEnd = sourceStart + identity.length
        if (start == sourceStart && end == sourceEnd) return verse.words[sourceIndex].meaning
        sourceStart = sourceEnd
    }
    return null
}

/** Positions in window coordinates; stays visible near edges and above a bottom-line word. */
internal class WordMeaningPositionProvider(private val word: Rect, private val gap: Int, private val margin: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection,
        popupContentSize: IntSize): IntOffset {
        val x = (word.center.x.toInt() - popupContentSize.width / 2)
            .coerceIn(margin, (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin))
        val above = word.top.toInt() - gap - popupContentSize.height
        val y = if (above >= margin) above else word.bottom.toInt() + gap
        return IntOffset(x, y.coerceIn(margin, (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)))
    }
}

@Composable
internal fun WordMeaningOverlay(
    surah: Int, ayah: Int, arabic: String, wordIndex: Int, language: String,
    anchor: Rect, onDismiss: () -> Unit, source: QuranWordByWordRepository? = null,
    arabicStyle: TextStyle = TextStyle.Default,
) {
    val context = LocalContext.current
    val selectedFont = com.starception.submission.core.designsystem.theme.rememberArabicFontSelection(context).value
    val wordStyle = arabicStyle.copy(fontFamily = arabicStyle.fontFamily
        ?: com.starception.submission.core.designsystem.theme.QuranFonts.familyFor(selectedFont))
    val repository = source ?: remember(context) { QuranWordByWordRepository.getInstance(context) }
    val word = remember(arabic, wordIndex) { readerWords(arabic).getOrNull(wordIndex)?.text }.orEmpty()
    val meaningLanguage = language.takeUnless { it == "ar" } ?: "en"
    var retry by remember(surah, ayah, wordIndex, language) { mutableIntStateOf(0) }
    var meaning by remember(surah, ayah, wordIndex, language) { mutableStateOf<String?>(null) }
    var actualLanguage by remember(surah, ayah, wordIndex, language) { mutableStateOf<String?>(null) }
    var error by remember(surah, ayah, wordIndex, language) { mutableStateOf<String?>(null) }
    var retryable by remember(surah, ayah, wordIndex, language) { mutableStateOf(false) }
    LaunchedEffect(surah, ayah, arabic, wordIndex, meaningLanguage, retry) {
        meaning = null
        actualLanguage = null
        error = null
        retryable = false
        try {
            val verse = repository.words(surah, ayah, meaningLanguage, refresh = retry > 0)
            actualLanguage = verse.languageName
            meaning = selectedWordMeaning(verse, arabic, wordIndex)
            if (meaning == null) error = "A separate meaning isn't available for this word in the current script."
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {
            retryable = true
            error = "Couldn't load this word's meaning. Downloaded meanings work offline."
        }
    }
    val density = LocalDensity.current
    val position = remember(anchor, density) {
        with(density) { WordMeaningPositionProvider(anchor, 8.dp.roundToPx(), 12.dp.roundToPx()) }
    }
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = false, dismissOnClickOutside = true),
    ) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 4.dp, shadowElevation = 6.dp,
            modifier = Modifier.widthIn(max = 240.dp).testTag("word-meaning-overlay")) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(word, modifier = Modifier.weight(1f), style = wordStyle.copy(fontSize = 24.sp, lineHeight = 38.sp))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close word meaning",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                when {
                    meaning != null -> Text(meaning!!, style = MaterialTheme.typography.bodyLarge)
                    error != null -> {
                        Text(error!!)
                        if (retryable) OutlinedButton(onClick = { retry++ }) { Text("Retry") }
                    }
                    else -> CircularProgressIndicator(Modifier.size(24.dp))
                }
                Text("$surah:$ayah · ${actualLanguage ?: meaningLanguage} · Quran.com",
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
