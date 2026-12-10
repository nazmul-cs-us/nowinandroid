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

    @Test fun audioAndTimingsReopenOfflineForANonDefaultQdcRecording() = runTest {
        val directory = files.newFolder()
        val repository = MatchedRecitationRepository(directory, { url ->
            assertTrue(url.contains("/reciters/97/"))
            metadata()
        }, expectedAyahs = { 2 }, probeDuration = { 4000 }) { _, audio, _ -> audio.writeText("fixture audio") }
        val downloaded = repository.prepare(1, 97)
        val offline = MatchedRecitationRepository(directory, { error("Must use saved timestamp JSON") },
            expectedAyahs = { 2 }, probeDuration = { 4000 }) { _, _, _ -> error("Must use saved MP3") }
        assertEquals(downloaded, offline.prepare(1, 97))
        assertEquals(97, offline.cachedPair(1, 97)?.source?.reciter)
        assertNull(offline.cachedPair(1, 7))
    }

    @Test fun missingAyahsOrWrongMeasuredAudioNeverCreateACompletedPair() = runTest {
        val incomplete = files.newFolder()
        val noAyah = MatchedRecitationRepository(incomplete, { metadata() }, expectedAyahs = { 7 }) { _, _, _ ->
            fail("Incomplete timestamp coverage must fail before downloading")
        }
        try { noAyah.prepare(1, 97); fail("Incomplete timings accepted") }
        catch (_: IllegalArgumentException) { }
        assertNull(noAyah.cachedPair(1, 97))
        val wrong = files.newFolder()
        val badAudio = MatchedRecitationRepository(wrong, { metadata() }, probeDuration = { 20_000L }) { _, file, _ ->
            file.writeText("a different length recording")
        }
        try { badAudio.prepare(1, 97); fail("Mismatched audio accepted") }
        catch (_: IllegalStateException) { }
        assertNull(badAudio.cachedPair(1, 97))
        assertTrue(wrong.listFiles().orEmpty().isEmpty())
    }

    @Test fun missingProviderFileSizeStillUsesVerifiedActualTransferBytes() = runTest {
        val directory = files.newFolder()
        val json = metadata().replace("\"file_size\":999", "\"file_size\":null")
        val pair = MatchedRecitationRepository(directory, { json }, probeDuration = { 4000 }) { _, file, _ ->
            file.writeText("measured transfer")
        }.prepare(1, 168)
        assertEquals(0L, pair.source.bytes)
        assertEquals("measured transfer", pair.file.readText())
        val saved = JSONObject(java.io.File(directory, "168-1.json").readText())
        assertEquals(pair.file.length(), saved.getLong("audio_bytes"))
        assertEquals(64, saved.getString("audio_sha256").length)
    }

    @Test fun plausibleCachedTimingCorruptionIsDetectedWithoutRedownloadingGoodAudio() = runTest {
        val directory = files.newFolder()
        var metadataRequests = 0
        var downloads = 0
        val repository = MatchedRecitationRepository(directory, { metadataRequests++; metadata() }) { _, audio, _ ->
            downloads++; audio.writeText("audio")
        }
        repository.prepare(1, 97)
        val manifest = java.io.File(directory, "97-1.json")
        val corrupted = JSONObject(manifest.readText())
        corrupted.getJSONObject("provider_response").getJSONArray("audio_files").getJSONObject(0)
            .getJSONArray("verse_timings").getJSONObject(0).put("timestamp_to", 1800)
        manifest.writeText(corrupted.toString())
        assertNull(repository.cachedPair(1, 97))
        assertEquals(2000L, repository.prepare(1, 97).source.timings.first().endMs)
        assertEquals(2, metadataRequests)
        assertEquals(1, downloads)
    }
}
