package com.starception.submission.feature.surah

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.core.qurandatabase.*
import com.starception.submission.feature.quran.ReciterSelectionStore
import com.starception.submission.feature.quran.ReciterCatalog
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class MatchedRecitationTest {
    @get:Rule val files = TemporaryFolder()
    private fun metadata(surah: Int = 1, id: Int = 911) = """{"audio_files":[{
        "id":$id,"chapter_id":$surah,"audio_url":"https://download.quranicaudio.com/qdc/test/$id.mp3",
        "file_size":999,"duration":4000,"verse_timings":[
        {"verse_key":"$surah:1","timestamp_from":0,"timestamp_to":2000},
        {"verse_key":"$surah:2","timestamp_from":2000,"timestamp_to":4000}]}]}"""

    @Test fun theExactProviderUrlAndItsTimingsAreSavedTogetherAndReopenOffline() = runTest {
        val directory = files.newFolder()
        val repo = MatchedRecitationRepository(directory, { metadata() }) { url, file, _ ->
            assertEquals("https://download.quranicaudio.com/qdc/test/911.mp3", url)
            file.writeText("audio") // API file_size is stale; HTTP transfer owns length validation.
        }
        val first = repo.prepare(1)
        val offline = MatchedRecitationRepository(directory, { error("Offline: metadata must be cached") }) { _, _, _ ->
            error("Offline: audio must be cached")
        }.prepare(1)
        assertEquals(first, offline)
        assertEquals(911L, offline.source.recordingId)
        assertEquals(2, offline.source.timings.size)
        assertEquals("audio", offline.file.readText())
    }

    @Test fun concurrentRequestsShareOneFullSurahTransfer() = runTest {
        val metadataRequests = AtomicInteger()
        val transfers = AtomicInteger()
        val repo = MatchedRecitationRepository(files.newFolder(), { metadataRequests.incrementAndGet(); metadata() }) { _, file, _ ->
            transfers.incrementAndGet(); file.writeText("audio")
        }
        val results = coroutineScope { List(4) { async { repo.prepare(1) } }.awaitAll() }
        assertEquals(1, metadataRequests.get())
        assertEquals(1, transfers.get())
        assertEquals(1, results.map { it.file }.distinct().size)
    }

    @Test fun aCancelledPartialTransferIsNeverPublishedOrReused() = runTest {
        val directory = files.newFolder()
        val started = CompletableDeferred<Unit>()
        val repo = MatchedRecitationRepository(directory, { metadata() }) { _, file, _ ->
            file.writeText("partial"); started.complete(Unit); awaitCancellation()
        }
        val job = launch { repo.prepare(1) }
        started.await()
        job.cancelAndJoin()
        assertTrue(directory.listFiles().orEmpty().isEmpty())
    }

    @Test fun equalLengthCacheCorruptionIsDetectedAndRedownloaded() = runTest {
        val directory = files.newFolder()
        var downloads = 0
        val repo = MatchedRecitationRepository(directory, { metadata() }) { _, file, _ ->
            downloads++; file.writeText("audio")
        }
        val first = repo.prepare(1)
        first.file.writeText("wrong")
        assertEquals("audio", repo.prepare(1).file.readText())
        assertEquals(2, downloads)
    }

    @Test fun wrongChapterNonHttpsAndUnmatchedMetadataAreRejectedBeforeDownloading() = runTest {
        val bad = listOf(metadata(2), metadata().replace("https://", "http://"),
            metadata().replace("download.quranicaudio.com", "example.org"),
            metadata().replace("\"duration\":4000", "\"duration\":20000"))
        for (json in bad) {
            val repo = MatchedRecitationRepository(files.newFolder(), { json }) { _, _, _ -> fail("Must not download invalid sources") }
            try { repo.prepare(1); fail("Invalid metadata accepted") }
            catch (_: IllegalArgumentException) { }
        }
    }

    @Test fun theTrackCannotReuseDifferentTimingsEvenWhenDurationsAreIdentical() {
        val source = MatchedRecitationRepository.parse(metadata(), 1, 7)
        val track = QuranRecitationTrack(1, 1, timingReciterId = 7, matchedSource = source)
        val snapshot = QuranRecitationSnapshot(track, 2500, 4000)
        assertEquals(2, recitingAyah(snapshot, 1, source.timings))
        assertNull(recitingAyah(snapshot, 1, listOf(AyahTiming(1, 0, 3000), AyahTiming(2, 3000, 4000))))
        assertNull(recitingAyah(snapshot.copy(durationMs = 20000), 1, source.timings))
        assertNull(recitingAyah(snapshot.copy(track = QuranRecitationTrack(1, 2)), 1, source.timings))
    }

    @Test fun matchedAudioIsAnExplicitPersistedChoiceAndChoosingAnotherSourceClearsIt() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        context.getSharedPreferences("quran_reciter", 0).edit().clear().commit()
        val store = ReciterSelectionStore(context)
        assertFalse(store.current().matchedAudio)
        store.selectMatchedAudio()
        assertTrue(ReciterSelectionStore(context).current().matchedAudio)
        assertTrue(store.current().riwayah.contains("Quran.com"))
        store.select(null)
        assertFalse(store.current().matchedAudio)
        store.selectMatchedAudio()
        store.select(ReciterCatalog.Reciter("1-2", "Another reciter", "https://example.org/", setOf(1), "Hafs"))
        assertFalse(store.current().matchedAudio)
        assertEquals("1-2", store.current().id)
    }
}
