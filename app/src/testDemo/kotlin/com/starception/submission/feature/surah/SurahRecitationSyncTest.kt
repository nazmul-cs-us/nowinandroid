package com.starception.submission.feature.surah

import android.app.Application
import com.starception.submission.core.qurandatabase.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class SurahRecitationSyncTest {
    private val timings = listOf(AyahTiming(1, 0, 2000), AyahTiming(2, 2000, 4000), AyahTiming(3, 4500, 6000))
    private val track = QuranRecitationTrack(1, 1, timingReciterId = 7)
    private fun at(position: Long, chapter: Int = 1, source: QuranRecitationTrack = track, duration: Long = 6000) =
        recitingAyah(QuranRecitationSnapshot(source, position, duration), chapter, timings)

    @Test fun matchingRecordingSelectsTheAyahAndRespondsToForwardAndBackwardSeeks() {
        assertEquals(1, at(1000))
        assertEquals(2, at(2000))
        assertEquals(3, at(5000))
        assertEquals(1, at(200))
        assertNull(at(4200))
    }

    @Test fun anotherChapterCannotInheritTheSameNumberedAyahHighlight() {
        assertNull(at(1000, chapter = 2))
    }

    @Test fun alternateOrTranslatedRecordingsNeverReuseTheDefaultRecitersTimings() {
        assertNull(at(1000, source = QuranRecitationTrack(1, 2)))
        assertNull(at(1000, duration = 20000))
        assertFalse(recitationTimingMatchesDuration(timings, 0))
    }

    @Test fun individualAyahPlaybackUsesItsActualIdentityNotTheClipsZeroBasedPosition() {
        val single = QuranRecitationTrack(2, 3, singleAyah = 255)
        assertEquals(255, recitingAyah(QuranRecitationSnapshot(single, 0, 30000), 2, emptyList()))
        assertNull(recitingAyah(QuranRecitationSnapshot(single, 0, 30000), 1, emptyList()))
    }

    @Test fun timingResponsesCannotSilentlyContainAnotherChapterOrOverlappingRanges() {
        fun json(second: String, start: Int) = """{"audio_files":[{"verse_timings":[
            {"verse_key":"1:1","timestamp_from":0,"timestamp_to":2000},
            {"verse_key":"$second","timestamp_from":$start,"timestamp_to":4000}]}]}"""
        assertEquals(listOf(AyahTiming(1, 0, 2000), AyahTiming(2, 2000, 4000)),
            AyahTimingRepository.parseTimings(json("1:2", 2000), 1))
        assertThrows(IllegalArgumentException::class.java) { AyahTimingRepository.parseTimings(json("2:2", 2000), 1) }
        assertThrows(IllegalArgumentException::class.java) { AyahTimingRepository.parseTimings(json("1:2", 1500), 1) }
    }

    @Test fun theTimingRequestMustAskForSegmentsRatherThanOnlyAudioMetadata() {
        assertTrue(AyahTimingRepository.timingUrl(1, 7).endsWith("chapter=1&segments=true"))
        assertTrue(AyahTimingRepository.parseTimings("""{"audio_files":[{"id":911,"duration":46000}]}""", 1).isEmpty())
    }
}
