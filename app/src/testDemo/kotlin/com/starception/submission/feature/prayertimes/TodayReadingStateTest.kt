package com.starception.submission.feature.prayertimes

import com.starception.submission.core.qurandatabase.Ayah
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TodayReadingStateTest {
    private val key = TodayReadingContentKey(6, "bn", true, false, false)
    private val ayah = Ayah(1, 1, "الْحَمْدُ لِلَّهِ", 1, 128, 6, 6, 13, 7, false)
    private fun content(key: TodayReadingContentKey = this.key) =
        TodayReadingContent(key, listOf(ayah.copy(surahNumber = key.surah)), mapOf(1 to "Selected translation"), emptyMap())

    @Test fun oneCompleteSnapshotIsPublishedAndWarmReturnsDoNotReloadOrResetThePage() = runTest {
        val state = TodayReadingState()
        val ready = CompletableDeferred<TodayReadingContent>()
        val job = launch { state.prepare(key) { ready.await() } }
        runCurrent()
        assertNull(state.content)
        ready.complete(content())
        job.join()
        assertEquals(listOf(ayah), state.content?.ayahs)
        assertEquals("Selected translation", state.content?.translations?.get(1))
        state.page = 3
        state.pageCount = 108
        repeat(3) { state.prepare(key) { error("Swiping back must reuse the complete snapshot") } }
        assertEquals(3, state.page)
        assertEquals(108, state.pageCount)
    }

    @Test fun readerPreferencesInvalidateThePreparedContentButNotTheSelectedSurahPage() = runTest {
        val state = TodayReadingState()
        state.prepare(key) { content() }
        state.page = 3
        listOf(key.copy(translation = "en"), key.copy(indoPak = true),
            key.copy(tajweed = true), key.copy(showTranslation = false)).forEach { changed ->
            var loaded = false
            state.prepare(changed) { loaded = true; content(changed) }
            assertTrue(loaded)
            assertEquals(changed, state.content?.key)
            assertEquals(3, state.page)
        }
    }

    @Test fun cancellingAReaderDoesNotPublishPartialOrStaleContent() = runTest {
        val state = TodayReadingState()
        val ready = CompletableDeferred<TodayReadingContent>()
        val job = launch { state.prepare(key) { ready.await() } }
        runCurrent()
        job.cancelAndJoin()
        ready.complete(content())
        assertNull(state.content)
        state.prepare(key.copy(translation = "en")) { content(key.copy(translation = "en")) }
        assertEquals("en", state.content?.key?.translation)
    }

    @Test fun unavailableDownloadsCanRetryAndADifferentSurahGetsItsOwnPagePosition() = runTest {
        val state = TodayReadingState()
        state.prepare(key) { TodayReadingContent(key, emptyList(), emptyMap(), emptyMap()) }
        state.prepare(key) { content() }
        assertEquals(1, state.content?.ayahs?.size)
        state.page = 3
        state.pageCount = 108
        val next = key.copy(surah = 7)
        state.prepare(next) { content(next) }
        assertEquals(0, state.page)
        assertEquals(1, state.pageCount)
    }
}
