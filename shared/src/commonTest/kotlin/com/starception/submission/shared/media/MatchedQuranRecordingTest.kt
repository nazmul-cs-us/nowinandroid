package com.starception.submission.shared.audio

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import kotlin.test.*

class MatchedQuranRecordingTest {
    private val pair = MatchedQuranPair(7, 1, 911, "audio/quran/matched/release/001.provider.json", "a".repeat(64),
        "audio/quran/matched/release/001.mp3", "b".repeat(64), 100)
    private val provider = """{"audio_files":[{"id":911,"chapter_id":1,"audio_url":"https://download.quranicaudio.com/qdc/exact/1.mp3","duration":4000,"verse_timings":[{"verse_key":"1:1","timestamp_from":0,"timestamp_to":2000},{"verse_key":"1:2","timestamp_from":2000,"timestamp_to":4000}]}]}"""

    @Test fun recordingAndSurahMustMatchAndTimingsAreNeverStretched() {
        val timing = parseMatchedQuranTiming(provider, pair, 2)
        assertEquals(1, timing.ayahAt(1999)); assertEquals(2, timing.ayahAt(2000))
        assertNull(timing.ayahAt(4000)); assertFalse(timing.matchesDuration(20_000))
        assertFailsWith<IllegalArgumentException> { parseMatchedQuranTiming(provider, pair.copy(recording = 912), 2) }
        assertFailsWith<IllegalArgumentException> { parseMatchedQuranTiming(provider, pair.copy(surah = 2), 2) }
        assertFailsWith<IllegalArgumentException> { parseMatchedQuranTiming(provider, pair, 7) }
    }

    @Test fun samePersonDifferentRecordingAndWithheldSurahsDoNotInheritSupport() {
        val source = QuranReciterSource("qdc-7", "Same person", "https://example.org/", (1..114).toSet())
        val coverage = mapOf(7 to ((1..114).toSet() - setOf(14, 60, 82)), 4 to (1..114).toSet())
        assertTrue(reciterTimingSupport(source, coverage, 1).available)
        assertFalse(reciterTimingSupport(source, coverage, 14).available)
        assertFalse(reciterTimingSupport(source.copy(id = "7-1"), coverage, 1).available)
        assertFalse(reciterTimingSupport(source, null, 1).available)
        assertTrue(reciterTimingSupport(source.copy(id = "qdc-4"), coverage, 14).available)
    }

    @Test fun qdcUrlsRetainTheProviderFilenameAndNeverUseAPersonCacheKey() {
        val source = QuranReciterSource("qdc-7", "A voice", "https://api.qurancdn.com/", (1..114).toSet(),
            audioUrls = mapOf(1 to "https://download.quranicaudio.com/qdc/exact/1.mp3"))
        assertEquals("https://download.quranicaudio.com/qdc/exact/1.mp3", source.urlForSurah(1))
        assertNull(source.urlForSurah(2))
        assertNull(source.copy(audioUrls = mapOf(1 to "https://evil.example/1.mp3")).urlForSurah(1))
    }

    private fun catalog(audio: String = pair.audioKey, hash: String = pair.audioSha256) = buildJsonObject {
        put("schema", "starception.qdc-mirror-catalog.v1")
        put("reciters", buildJsonArray { add(buildJsonObject {
            put("id", 7)
            put("tracks", buildJsonObject { put("1", buildJsonObject {
                put("recording_id", 911); put("provider_key", pair.providerKey); put("provider_sha256", pair.providerSha256)
                put("audio_key", audio); put("audio_sha256", hash); put("audio_bytes", 100)
            }) })
        }) })
    }.toString()

    @Test fun inventoryRejectsTraversalMalformedHashesAndMismatchedSurahFiles() {
        assertEquals(setOf(1), parseMatchedQuranCatalog(catalog())[7]?.keys)
        for (path in listOf("audio/quran/matched/../001.mp3", "audio/quran/matched/release/002.mp3",
            "https://evil.example/001.mp3", "audio/quran/matched/release/001.mp3?override=1")) {
            assertTrue(parseMatchedQuranCatalog(catalog(audio = path))[7].isNullOrEmpty())
        }
        assertTrue(parseMatchedQuranCatalog(catalog(hash = "unverified"))[7].isNullOrEmpty())
        assertFails { parseMatchedQuranCatalog("{}") }
    }

    @Test fun cachedSelectionRoundTripsWithoutChangingExistingIdsOrProviderUrls() {
        val source = QuranReciterSource("qdc-7", "Original display name", "https://api.qurancdn.com/", (1..114).toSet(),
            "Hafs", mapOf(1 to "https://download.quranicaudio.com/qdc/exact/1.mp3"))
        assertEquals(source, Json.decodeFromString<QuranReciterSource>(Json.encodeToString(source)))
        val legacy = Json.decodeFromString<QuranReciterSource>("""{"id":"7-1","displayName":"Existing reciter","baseUrl":"https://example.org/","availableSurahs":[1]}""")
        assertEquals("7-1", legacy.id)
        assertEquals("https://example.org/001.mp3", legacy.urlForSurah(1))
        assertNull(legacy.qdcRecordingId)
    }

    @Test fun playbackTimingSnapshotsCannotLeakIntoAnUnsupportedOrDifferentTrack() {
        val first = parseMatchedQuranTiming(provider, pair, 2)
        QuranTimingRegistry.register("file:///version-a.mp3", first)
        val heldSnapshot = QuranTimingRegistry.get("file:///version-a.mp3")
        val next = first.copy(recording = 912, reciter = 4)
        QuranTimingRegistry.register("file:///version-b.mp3", next)
        assertSame(first, heldSnapshot)
        assertEquals(912L, QuranTimingRegistry.get("file:///version-b.mp3")?.recording)
        assertNull(QuranTimingRegistry.get("file:///audio-only.mp3"))
        assertEquals(911L, heldSnapshot?.recording)
    }
}
