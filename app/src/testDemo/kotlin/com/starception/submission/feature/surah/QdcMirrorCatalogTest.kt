package com.starception.submission.feature.surah

import android.app.Application
import com.starception.submission.core.qurandatabase.*
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class QdcMirrorCatalogTest {
    @get:Rule val files = TemporaryFolder()
    private val prefix = "audio/quran/matched/test-release"
    private val metadata = """{"audio_files":[{"id":911,"chapter_id":1,
        "audio_url":"https://download.quranicaudio.com/qdc/test/911.mp3","file_size":999,"duration":4000,
        "verse_timings":[{"verse_key":"1:1","timestamp_from":0,"timestamp_to":2000},
        {"verse_key":"1:2","timestamp_from":2000,"timestamp_to":4000}]}]}""".toByteArray()
    private val audio = "paired test recording".toByteArray()
    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private fun catalog(): JSONObject = JSONObject().put("schema", QdcMirrorCatalog.SCHEMA)
        .put("reciters", JSONArray().put(JSONObject().put("id", 97).put("tracks", JSONObject().put("1", JSONObject()
            .put("recording_id", 911).put("provider_key", "$prefix/001.provider.json")
            .put("provider_sha256", sha(metadata)).put("audio_key", "$prefix/001.mp3")
            .put("audio_sha256", sha(audio)).put("audio_bytes", audio.size)))))

    @Test fun mirroredAudioAndOriginalTimingsAreCachedAsOneOfflinePair() = runTest {
        var metadataRequests = 0
        val mirror = QdcMirrorCatalog(files.newFolder(), { url ->
            metadataRequests++
            when (url) {
                QdcMirrorCatalog.CATALOG_URL -> catalog().toString().toByteArray()
                "${QdcMirrorCatalog.BASE_URL}/$prefix/001.provider.json" -> metadata
                else -> error("Unexpected mirror request: $url")
            }
        })
        val directory = files.newFolder()
        val repo = MatchedRecitationRepository(directory, { error("Must use the published provider snapshot") },
            probeDuration = { 4000 }, mirror = mirror::resolve) { url, file, _ ->
            assertEquals("${QdcMirrorCatalog.BASE_URL}/$prefix/001.mp3", url)
            file.writeBytes(audio)
        }
        val pair = repo.prepare(1, 97)
        assertEquals("https://download.quranicaudio.com/qdc/test/911.mp3", pair.source.audioUrl)
        assertEquals(2, pair.source.timings.size)
        val offline = MatchedRecitationRepository(directory, { error("Offline") }, probeDuration = { 4000 },
            mirror = { _, _ -> error("A completed pair must not contact R2 again") }) { _, _, _ -> error("Offline") }
        assertEquals(pair, offline.prepare(1, 97))
        assertEquals(2, metadataRequests)
    }

    @Test fun unpublishedMirrorFallsBackWithoutRepeatedNegativeProbes() = runTest {
        var calls = 0
        val mirror = QdcMirrorCatalog(files.newFolder(), { calls++; throw java.io.IOException("Not published") })
        assertNull(mirror.resolve(1, 97))
        assertNull(mirror.resolve(2, 97))
        assertEquals(1, calls)
    }

    @Test fun timingInventoryIsCachedAndNeverDownloadsProviderOrAudioFiles() = runTest {
        val directory = files.newFolder()
        var calls = 0
        val mirror = QdcMirrorCatalog(directory, { url ->
            assertEquals(QdcMirrorCatalog.CATALOG_URL, url)
            calls++
            catalog().toString().toByteArray()
        }, now = { 1_000 })
        assertEquals(mapOf(97 to setOf(1)), mirror.timingCoverage())
        assertEquals(mapOf(97 to setOf(1)), mirror.timingCoverage())
        assertEquals(1, calls)
        val offline = QdcMirrorCatalog(directory, { error("Fresh disk cache must be reused") }, now = { 2_000 })
        assertEquals(mapOf(97 to setOf(1)), offline.timingCoverage())
        val stale = QdcMirrorCatalog(directory, { throw java.io.IOException("Offline") }, now = { 70_000 })
        assertEquals(mapOf(97 to setOf(1)), stale.timingCoverage())
    }

    @Test fun timingInventoryRejectsAmbiguousIdsAndOmitsInvalidPairs() = runTest {
        val root = catalog()
        val tracks = root.getJSONArray("reciters").getJSONObject(0).getJSONObject("tracks")
        tracks.put("2", JSONObject(tracks.getJSONObject("1").toString())) // wrong Surah keys
        tracks.put("115", JSONObject(tracks.getJSONObject("1").toString()))
        val broken = JSONObject(tracks.getJSONObject("1").toString()).put("audio_sha256", "invalid")
        root.getJSONArray("reciters").put(JSONObject().put("id", 4).put("tracks", JSONObject().put("1", broken)))
        val mirror = QdcMirrorCatalog(files.newFolder(), { root.toString().toByteArray() })
        assertEquals(mapOf(97 to setOf(1), 4 to emptySet<Int>()), mirror.timingCoverage())
        root.getJSONArray("reciters").put(JSONObject().put("id", 97))
        val ambiguous = QdcMirrorCatalog(files.newFolder(), { root.toString().toByteArray() })
        try { ambiguous.timingCoverage(); fail("Duplicate recording identity accepted") }
        catch (_: IllegalArgumentException) { }
    }

    @Test fun timingInventoryPropagatesCancellationAndKeepsUnknownDistinctFromEmpty() = runTest {
        val cancelled = QdcMirrorCatalog(files.newFolder(), { throw kotlinx.coroutines.CancellationException("Stopped") })
        try { cancelled.timingCoverage(); fail("Cancellation swallowed") }
        catch (_: kotlinx.coroutines.CancellationException) { }
        val unavailable = QdcMirrorCatalog(files.newFolder(), { throw java.io.IOException("Offline") })
        assertNull(unavailable.timingCoverage())
        val empty = QdcMirrorCatalog(files.newFolder(), {
            JSONObject().put("schema", QdcMirrorCatalog.SCHEMA).put("reciters", JSONArray()).toString().toByteArray()
        })
        assertEquals(emptyMap<Int, Set<Int>>(), empty.timingCoverage())
    }

    @Test fun incrementalPublicationBecomesDiscoverableWithoutWaitingADay() = runTest {
        var clock = 1_000L
        var root = catalog()
        val mirror = QdcMirrorCatalog(files.newFolder(), { url ->
            if (url == QdcMirrorCatalog.CATALOG_URL) root.toString().toByteArray() else metadata
        }, now = { clock })
        assertNotNull(mirror.resolve(1, 97))
        assertNull(mirror.resolve(1, 4))
        val added = JSONObject(root.getJSONArray("reciters").getJSONObject(0).toString()).put("id", 4)
        root.getJSONArray("reciters").put(added)
        clock += 61_000
        assertEquals(4, mirror.resolve(1, 4)?.reciter)
    }

    @Test fun aBadTimestampDigestOrUnsafeKeyFailsBeforeAnyAudioCanBeSaved() = runTest {
        for (unsafe in listOf(false, true)) {
            val root = catalog()
            val track = root.getJSONArray("reciters").getJSONObject(0).getJSONObject("tracks").getJSONObject("1")
            if (unsafe) track.put("provider_key", "audio/quran/matched/../secret/001.provider.json")
            else track.put("provider_sha256", "0".repeat(64))
            val mirror = QdcMirrorCatalog(files.newFolder(), { url ->
                if (url == QdcMirrorCatalog.CATALOG_URL) root.toString().toByteArray() else metadata
            })
            val directory = files.newFolder()
            val repo = MatchedRecitationRepository(directory, { error("Must not silently fall back from corrupt metadata") },
                mirror = mirror::resolve) { _, _, _ -> fail("Must not download audio for invalid metadata") }
            try { repo.prepare(1, 97); fail("Invalid mirror accepted") } catch (_: IllegalArgumentException) { }
            assertNull(repo.cachedPair(1, 97))
        }
    }

    @Test fun wrongMirroredAudioBytesNeverProduceACompletionManifest() = runTest {
        val mirror = QdcMirrorCatalog(files.newFolder(), { url ->
            if (url == QdcMirrorCatalog.CATALOG_URL) catalog().toString().toByteArray() else metadata
        })
        val directory = files.newFolder()
        val repo = MatchedRecitationRepository(directory, { error("No fallback") }, mirror = mirror::resolve) { _, file, _ ->
            file.writeBytes(ByteArray(audio.size))
        }
        try { repo.prepare(1, 97); fail("Corrupt mirror accepted") } catch (_: IllegalStateException) { }
        assertNull(repo.cachedPair(1, 97))
        assertTrue(directory.listFiles().orEmpty().isEmpty())
    }
}
