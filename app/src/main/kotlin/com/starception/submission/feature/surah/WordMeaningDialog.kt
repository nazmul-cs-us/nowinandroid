package com.starception.submission.feature.surah

import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.qurandatabase.QuranVerseWords
import com.starception.submission.core.qurandatabase.QuranWordByWordRepository
import kotlinx.coroutines.CancellationException
import java.text.Normalizer

internal const val QURAN_WORD_TAG = "quranWordMeaning"
internal data class ReaderWord(val text: String, val range: IntRange)
internal data class ReaderWordSelection(val ayah: Int, val index: Int)

// Ignore vocalisation, direction controls and standalone Quran pause signs, not words.
private fun wordIdentity(text: String): String = buildString {
    Normalizer.normalize(text, Normalizer.Form.NFKC).forEach { char ->
        when (char) {
            '\u0622', '\u0623', '\u0625', '\u0671' -> append('\u0627')
            in '\u0621'..'\u063A', in '\u0641'..'\u064A' -> append(char)
        }
    }
}

internal fun readerWords(text: String): List<ReaderWord> = Regex("\\S+").findAll(text)
    .filter { wordIdentity(it.value).isNotEmpty() }
    .map { ReaderWord(it.value, it.range) }.toList()

internal fun wordOffsetAt(layout: TextLayoutResult?, position: Offset): Int? {
    layout ?: return null
    val offset = layout.getOffsetForPosition(position)
    // getOffsetForPosition snaps empty space to the closest glyph. Do not turn
    // a long press in a margin, translation gap or below the text into a word.
    return offset.takeIf { it < layout.layoutInput.text.length && layout.getBoundingBox(it).contains(position) }
}

internal fun selectedWordMeaning(verse: QuranVerseWords, arabic: String, index: Int): String? {
    val displayed = readerWords(arabic)
    // Different scripts can split/merge words. Never guess a meaning from an
    // ordinal unless the complete verse's word identities align with the API.
    if (displayed.map { wordIdentity(it.text) } != verse.words.map { wordIdentity(it.arabic) }) return null
    return verse.words.getOrNull(index)?.meaning
}

@Composable
internal fun WordMeaningDialog(
    surah: Int, ayah: Int, arabic: String, wordIndex: Int, language: String,
    onDismiss: () -> Unit, source: QuranWordByWordRepository? = null,
) {
    val context = LocalContext.current
    val repository = source ?: remember(context) { QuranWordByWordRepository.getInstance(context) }
    val word = remember(arabic, wordIndex) { readerWords(arabic).getOrNull(wordIndex)?.text }.orEmpty()
    val meaningLanguage = language.takeUnless { it == "ar" } ?: "en"
    var retry by remember(surah, ayah, wordIndex, language) { mutableIntStateOf(0) }
    var meaning by remember(surah, ayah, wordIndex, language) { mutableStateOf<String?>(null) }
    var actualLanguage by remember(surah, ayah, wordIndex, language) { mutableStateOf<String?>(null) }
    var error by remember(surah, ayah, wordIndex, language) { mutableStateOf<String?>(null) }
    LaunchedEffect(surah, ayah, arabic, wordIndex, meaningLanguage, retry) {
        meaning = null
        actualLanguage = null
        error = null
        try {
            val verse = repository.words(surah, ayah, meaningLanguage, refresh = retry > 0)
            actualLanguage = verse.languageName
            meaning = selectedWordMeaning(verse, arabic, wordIndex)
            if (meaning == null) error = "This script couldn't be matched safely to the word meanings. Try the whole-ayah word-by-word view."
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = "Couldn't load this word's meaning. Downloaded meanings work offline." }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(word, fontSize = 30.sp, lineHeight = 44.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    meaning != null -> Text(meaning!!, style = MaterialTheme.typography.bodyLarge)
                    error != null -> {
                        Text(error!!)
                        OutlinedButton(onClick = { retry++ }) { Text("Retry") }
                    }
                    else -> CircularProgressIndicator(Modifier.size(24.dp))
                }
                Text("Ayah $surah:$ayah · ${actualLanguage ?: meaningLanguage} meanings · Quran.com",
                    style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
