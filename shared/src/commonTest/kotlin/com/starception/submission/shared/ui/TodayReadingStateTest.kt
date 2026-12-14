package com.starception.submission.shared.ui

import com.starception.submission.shared.quran.QuranVerse
import com.starception.submission.shared.quran.QuranTranslationLanguage
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class TodayReadingStateTest {
    private val key = TodayReadingKey(6, QuranTranslationLanguage.Bengali, false)
    private fun content(k: TodayReadingKey = key) = TodayReadingContent(k,
        listOf(QuranVerse(1, k.surah, 1, "Original Arabic", 128, 7, "Selected translation")), emptyMap())

    @Test fun warmSwipesReusePreparedContentAndPagePosition() = runTest {
        val state = TodayReadingState()
        state.prepare(key) { content() }; state.page = 3; state.pageCount = 20
        repeat(3) { state.prepare(key) { error("Do not re-read the Surah on a swipe") } }
        assertEquals(3, state.page); assertEquals(20, state.pageCount)
        assertEquals("Selected translation", state.content?.verses?.single()?.translation)
        val changed = key.copy(language = QuranTranslationLanguage.English)
        state.prepare(changed) { content(changed) }
        assertEquals(changed, state.content?.key)
    }

    @Test fun cancelledPreparationCannotPublishPartialOrStaleContent() = runTest {
        val state = TodayReadingState(); val ready = CompletableDeferred<TodayReadingContent>()
        val task = launch { state.prepare(key) { ready.await() } }
        runCurrent(); assertNull(state.content)
        task.cancelAndJoin(); ready.complete(content()); assertNull(state.content)
    }
}
