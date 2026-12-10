package com.starception.submission.feature.surah

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import android.os.SystemClock
import com.starception.submission.core.qurandatabase.*
import com.starception.submission.feature.quran.QuranPlaybackService
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File

internal data class SurahRecitationSelection(val ayah: Int? = null, val message: String? = null)

/** Poll only while this reader is visible; emit UI state only when the selected verse changes. */
@Composable
internal fun rememberSurahRecitationSelection(service: QuranPlaybackService?, surah: Int): State<SurahRecitationSelection> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val cache = File(LocalContext.current.applicationContext.filesDir, "quran/ayah_timings")
    return rememberReaderRecitationSelection(service, surah, lifecycle,
        snapshot = { service?.getRecitationSnapshot() },
        loadTimings = { chapter, reciter -> AyahTimingRepository.getTimings(chapter, reciter, cache) })
}

@Composable
internal fun rememberReaderRecitationSelection(
    owner: Any?, surah: Int, lifecycle: Lifecycle,
    snapshot: () -> QuranRecitationSnapshot?,
    loadTimings: suspend (Int, Int) -> List<AyahTiming>,
): State<SurahRecitationSelection> {
    val currentSnapshot by rememberUpdatedState(snapshot)
    val timingLoader by rememberUpdatedState(loadTimings)
    return produceState(SurahRecitationSelection(), owner, surah, lifecycle) {
        // A visible Nav/interop reader can be STARTED while its transition or
        // overlay owns RESUMED. Backgrounded/hidden readers still stop at CREATED.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var loadedTrack: QuranRecitationTrack? = null
            var timings = emptyList<AyahTiming>()
            var lastTimingAttempt = 0L
            while (isActive) {
                val snapshot = currentSnapshot()?.takeIf { it.track.surah == surah }
                if (snapshot == null) {
                    value = SurahRecitationSelection()
                } else {
                    if (loadedTrack != snapshot.track || (timings.isEmpty() && snapshot.track.timingReciterId != null &&
                            SystemClock.elapsedRealtime() - lastTimingAttempt >= 30_000L)) {
                        lastTimingAttempt = SystemClock.elapsedRealtime()
                        value = SurahRecitationSelection()
                        timings = snapshot.track.matchedSource?.timings
                            ?: snapshot.track.timingReciterId?.let { timingLoader(surah, it) }.orEmpty()
                        loadedTrack = snapshot.track
                    }
                    val current = currentSnapshot()?.takeIf { it.track == snapshot.track }
                    if (current != null) {
                        val ayah = recitingAyah(current, surah, timings)
                        val message = when {
                            current.track.singleAyah != null -> null
                            current.track.timingReciterId == null -> "Ayah auto-follow isn't available for this recording."
                            timings.isEmpty() -> "Connect to load this recording's ayah timings for auto-follow."
                            current.durationMs > 0 && !recitationTimingMatchesDuration(timings, current.durationMs) ->
                                "This recording doesn't match the available ayah timings."
                            else -> null
                        }
                        value = SurahRecitationSelection(ayah, message)
                    }
                }
                delay(250)
            }
        }
    }
}
