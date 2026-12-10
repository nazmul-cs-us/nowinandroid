package com.starception.submission.feature.quran

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.core.qurandatabase.MatchedRecitationRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class QdcReciterCatalogTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    @Before fun reset() { context.getSharedPreferences("quran_reciter", 0).edit().clear().commit() }

    private fun row(id: Int = 7, person: Int = 6, chapters: List<Int> = (1..114).toList()): JSONObject =
        JSONObject().put("id", id).put("reciter_id", person).put("name", "Mishari Rashid al-`Afasy")
            .put("style", JSONObject().put("name", "Murattal"))
            .put("qirat", JSONObject().put("name", "Hafs"))
            .put("audio_files", JSONArray().apply { chapters.forEach {
                put(JSONObject().put("chapter_id", it)
                    .put("audio_url", "https://download.quranicaudio.com/qdc/test-$id/$it.mp3"))
            } })
    private fun body(vararg rows: JSONObject) = JSONObject().put("reciters", JSONArray(rows.toList())).toString()

    @Test fun catalogUsesRecordingIdsNotPersonIdsAndKeepsVariantsSeparate() {
        val reciters = QdcReciterCatalog.parse(body(row(), row(173)))
        assertEquals(setOf("qdc-7", "qdc-173"), reciters.map { it.id }.toSet())
        assertFalse(reciters.any { it.id == "qdc-6" })
        assertEquals(7, reciters.first { it.id == "qdc-7" }.qdcRecordingId)
        assertEquals(114, reciters.first().surahs.size)
        assertTrue(reciters.first { it.id == "qdc-173" }.riwaya.contains("Streaming"))
        assertEquals(1, groupReciters(reciters, { it.id }, { it.name }).size)
    }

    @Test fun previewUrlsComeFromProviderInventoryNotPaddedFilenameGuesses() {
        val entry = row()
        entry.getJSONArray("audio_files").getJSONObject(0)
            .put("audio_url", "https://download.quranicaudio.com/quran/mishari//001.mp3")
        val reciter = QdcReciterCatalog.parse(body(entry)).single()
        assertEquals("https://download.quranicaudio.com/quran/mishari//001.mp3", reciter.audioUrls[1])
        assertEquals(reciter.audioUrls[1], ReciterCatalog.previewUrl(context, reciter, 1))
    }

    @Test fun partialAndAmbiguousInventoriesAreNotOfferedAsCompleteRecordings() {
        assertTrue(QdcReciterCatalog.parse(body(row(chapters = (1..113).toList()))).isEmpty())
        assertThrows(IllegalArgumentException::class.java) {
            QdcReciterCatalog.parse(body(row(chapters = (1..114).toList() + 1)))
        }
    }

    @Test fun unassignedNullRowsInTheLiveSudaisAndRifaiInventoriesAreNotTreatedAsSurahs() {
        val entry = row(3)
        entry.getJSONArray("audio_files").put(JSONObject().put("id", 12156)
            .put("chapter_id", JSONObject.NULL).put("audio_url", JSONObject.NULL))
        val recording = QdcReciterCatalog.parse(body(entry)).single()
        assertEquals(114, recording.surahs.size)
        assertEquals("qdc-3", recording.id)
    }

    @Test fun unsupportedAudioHostsHttpAndCredentialUrlsAreRejected() {
        for (url in listOf("http://download.quranicaudio.com/1.mp3", "https://example.org/1.mp3",
            "https://someone@download.quranicaudio.com/1.mp3")) {
            val entry = row()
            entry.getJSONArray("audio_files").getJSONObject(0).put("audio_url", url)
            assertThrows(IllegalArgumentException::class.java) { QdcReciterCatalog.parse(body(entry)) }
        }
    }

    @Test fun freshQdcCatalogReopensOfflineIndependentlyOfTheLegacyCatalog() = runBlocking {
        context.getSharedPreferences("quran_reciter", 0).edit()
            .putString("qdc_catalog_json", body(row()))
            .putLong("qdc_catalog_updated_at", System.currentTimeMillis()).commit()
        assertEquals(listOf("qdc-7"), QdcReciterCatalog.fetch(context).map { it.id })
        assertEquals(listOf("qdc-7"), ReciterCatalog.cached(context)?.map { it.id })
        assertNull(context.getSharedPreferences("quran_reciter", 0).getString("selected_id", null))
    }

    @Test fun onlyAnAudioAndTimingPairCountsAsDownloadedForQdc() = runBlocking {
        val reciter = QdcReciterCatalog.parse(body(row())).single()
        val directory = File(context.filesDir, "quran/reciters/qdc-7").apply { mkdirs() }
        val manager = ReciterDownloadManager.get(context)
        try {
            File(directory, "001.mp3").writeText("orphan audio, not a completed download")
            assertEquals(0, manager.snapshot(reciter).downloadedSurahs)
            val timings = JSONArray().apply { (1..7).forEach {
                put(JSONObject().put("verse_key", "1:$it").put("timestamp_from", (it - 1) * 1000)
                    .put("timestamp_to", it * 1000))
            } }
            val metadata = JSONObject().put("audio_files", JSONArray().put(JSONObject()
                .put("id", 911).put("chapter_id", 1).put("file_size", 999).put("duration", 7000)
                .put("audio_url", reciter.audioUrls.getValue(1)).put("verse_timings", timings))).toString()
            val pair = MatchedRecitationRepository(directory, { metadata }, expectedAyahs = { 7 },
                probeDuration = { 7000 }) { _, file, _ -> file.writeText("synthetic unit-test audio") }.prepare(1)
            assertEquals(1, manager.snapshot(reciter).downloadedSurahs)
            assertEquals(pair.file, manager.cachedFile(reciter, 1))
            File(directory, "7-1.json").delete()
            assertEquals(0, manager.snapshot(reciter).downloadedSurahs)
            assertTrue(pair.file.isFile)
        } finally { directory.deleteRecursively() }
    }

    @Test fun selectionPreservesTheNamespacedProviderWithoutChangingExistingDownloadIds() {
        val store = ReciterSelectionStore(context)
        val reciter = QdcReciterCatalog.parse(body(row(173))).single()
        store.select(reciter)
        assertEquals("qdc-173", store.current().id)
        assertFalse(store.current().matchedAudio) // Not the separate legacy matched-Alafasy switch.
        assertTrue(ReciterCatalog.isSupportedId("54-54"))
        assertTrue(ReciterCatalog.isSupportedId("qdc-173"))
        listOf("../qdc-7", "qdc-0", "qdc-01", "qdc-7/other").forEach {
            assertFalse(ReciterCatalog.isSupportedId(it))
        }
    }
}
