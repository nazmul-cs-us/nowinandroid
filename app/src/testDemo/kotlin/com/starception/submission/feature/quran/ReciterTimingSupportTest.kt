package com.starception.submission.feature.quran

import org.junit.Assert.*
import org.junit.Test

class ReciterTimingSupportTest {
    private fun recording(id: String, surahs: Set<Int> = (1..114).toSet()) =
        ReciterCatalog.Reciter(id, "Same person", "https://example.org/$id/", surahs, "Hafs")

    @Test fun audioOnlyAndUnverifiedSourcesNeverClaimSyncedCapability() {
        assertEquals("Audio only · no ayah highlighting", reciterTimingSupport(recording("7-1"), mapOf(7 to setOf(1)), 1).label)
        assertEquals("Timing availability unverified", reciterTimingSupport(recording("qdc-7"), null, 1).label)
        assertFalse(reciterTimingSupport(recording("qdc-7"), null, null).available)
        assertFalse(reciterTimingSupport(recording("qdc-10"), emptyMap(), 1).available)
    }

    @Test fun currentSurahMustBePublishedForThatExactRecording() {
        val coverage = mapOf(7 to ((1..114).toSet() - setOf(14, 60, 82)), 4 to (1..114).toSet())
        assertEquals("Ayah-synced for this Surah · 111/114 supported", reciterTimingSupport(recording("qdc-7"), coverage, 1).label)
        listOf(14, 60, 82).forEach { surah ->
            assertEquals("No verified timings for this Surah", reciterTimingSupport(recording("qdc-7"), coverage, surah).label)
            assertFalse(reciterTimingSupport(recording("qdc-7"), coverage, surah).available)
            assertTrue(reciterTimingSupport(recording("qdc-4"), coverage, surah).available)
        }
        assertFalse(reciterTimingSupport(recording("qdc-9"), coverage, 1).available)
    }

    @Test fun partialAudioAndInventoryAreIntersectedWithoutChangingIdentity() {
        val source = recording("qdc-7", setOf(1, 2))
        val coverage = mapOf(7 to setOf(1, 3))
        assertEquals(ReciterTimingSupport(true, "Ayah-synced · 1/114 surahs supported"), reciterTimingSupport(source, coverage, null))
        assertFalse(reciterTimingSupport(source, coverage, 2).available)
        assertFalse(reciterTimingSupport(source, coverage, 3).available)
        assertEquals("qdc-7", source.id)
        assertEquals(setOf(1, 2), source.surahs)
    }
}
