package com.starception.submission.shared.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.starception.submission.shared.quran.QuranVerse
import com.starception.submission.shared.quran.SharedTajweedAnnotation
import com.starception.submission.shared.quran.QuranTranslationLanguage
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class TodayReadingKey(val surah: Int, val language: QuranTranslationLanguage, val tajweed: Boolean)
internal data class TodayReadingContent(val key: TodayReadingKey, val verses: List<QuranVerse>,
    val annotations: Map<Int, List<SharedTajweedAnnotation>>)
internal class TodayReadingState {
    var content by mutableStateOf<TodayReadingContent?>(null)
        private set
    var page by mutableIntStateOf(1)
    var pageCount by mutableIntStateOf(1)
    suspend fun prepare(key: TodayReadingKey, load: suspend () -> TodayReadingContent) {
        if (content?.let { it.key == key && it.verses.isNotEmpty() } == true) return
        val prepared = load()
        currentCoroutineContext().ensureActive()
        require(prepared.key == key)
        if (content != null && content?.key?.surah != key.surah) { page = 1; pageCount = 1 }
        content = prepared
    }
}
