package com.starception.submission.core.qurandatabase

import kotlin.math.abs
import kotlin.math.max

/** Identity of the actual loaded audio, not the reader's currently selected language. */
data class QuranRecitationTrack(
    val surah: Int,
    val generation: Long,
    val singleAyah: Int? = null,
    val timingReciterId: Int? = null,
    val matchedSource: MatchedRecitationSource? = null,
)

data class QuranRecitationSnapshot(val track: QuranRecitationTrack, val positionMs: Long, val durationMs: Long)

fun recitationTimingMatchesDuration(timings: List<AyahTiming>, durationMs: Long): Boolean =
    durationMs > 0 && timings.isNotEmpty() &&
        abs(timings.last().endMs - durationMs) <= max(1500L, durationMs / 100)

/** No estimated/proportional timestamps: unsupported tracks must not highlight the wrong verse. */
fun recitingAyah(snapshot: QuranRecitationSnapshot, displayedSurah: Int, timings: List<AyahTiming>): Int? {
    if (snapshot.track.surah != displayedSurah || snapshot.positionMs < 0) return null
    snapshot.track.singleAyah?.takeIf { it > 0 }?.let { return it }
    snapshot.track.matchedSource?.let {
        if (it.surah != displayedSurah || it.reciter != snapshot.track.timingReciterId || it.timings != timings) return null
    }
    if (snapshot.track.timingReciterId == null || !recitationTimingMatchesDuration(timings, snapshot.durationMs)) return null
    return AyahTimingRepository.findAyahAt(timings, snapshot.positionMs)
}
