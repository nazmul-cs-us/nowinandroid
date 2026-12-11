package com.starception.submission.feature.surah

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.starception.submission.core.qurandatabase.QuranRecitationSnapshot
import com.starception.submission.core.qurandatabase.QuranRecitationTrack
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class SurahPlaybackPosition(val positionMs: Int = 0, val durationMs: Int = 0) {
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

@Stable
internal class SurahSeekPreview {
    var draggingTo by mutableStateOf<Int?>(null)
        private set
    var pendingSeek by mutableStateOf<Int?>(null)
        private set

    fun dragTo(positionMs: Int) { draggingTo = positionMs }

    fun commit(): Int? = draggingTo?.also {
        pendingSeek = it
        draggingTo = null
    }

    fun confirm(positionMs: Int) {
        val target = pendingSeek ?: return
        if (abs(positionMs.toLong() - target) <= 500) pendingSeek = null
    }

    fun clearPending() { pendingSeek = null }

    fun shownPosition(playback: SurahPlaybackPosition): Int =
        (draggingTo ?: pendingSeek ?: playback.positionMs).coerceIn(0, playback.durationMs.coerceAtLeast(0))
}

/** Track changes affect the reader; frequent position ticks update only the playback controls. */
@Stable
internal class SurahPlaybackState {
    var track by mutableStateOf<QuranRecitationTrack?>(null)
        private set
    var hasDuration by mutableStateOf(false)
        private set
    private val mutablePosition = mutableStateOf(SurahPlaybackPosition())
    val position: State<SurahPlaybackPosition> = mutablePosition

    fun update(snapshot: QuranRecitationSnapshot?) {
        track = snapshot?.track
        val duration = snapshot?.durationMs?.coerceIn(0, Int.MAX_VALUE.toLong())?.toInt() ?: 0
        val position = snapshot?.positionMs?.coerceIn(0, duration.toLong())?.toInt() ?: 0
        hasDuration = duration > 0
        mutablePosition.value = SurahPlaybackPosition(position, duration)
    }

    fun isSeekableFor(surah: Int): Boolean =
        hasDuration && track?.surah == surah && track?.singleAyah == null
}

internal fun surahSeekPosition(fraction: Float, durationMs: Int): Int =
    if (durationMs <= 0 || !fraction.isFinite()) 0
    else (fraction.coerceIn(0f, 1f).toDouble() * durationMs).roundToInt().coerceIn(0, durationMs)

internal fun formatSurahPlaybackTime(milliseconds: Int): String {
    val seconds = milliseconds.coerceAtLeast(0) / 1_000
    return if (seconds >= 3_600) {
        String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3_600, seconds / 60 % 60, seconds % 60)
    } else {
        String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    }
}

/** A reserved footer, not an overlay on the ayahs. Seeking never changes play/pause state. */
@Composable
internal fun SurahPlaybackSeekBar(
    track: QuranRecitationTrack,
    position: State<SurahPlaybackPosition>,
    isPlaying: Boolean,
    onSeekTo: (Int) -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playback by position
    val preview = remember(track) { SurahSeekPreview() }
    val duration = playback.durationMs.coerceAtLeast(0)
    val shownPosition = preview.shownPosition(playback)

    // MediaPlayer seeking is asynchronous. Retain the preview until the engine
    // catches up, rather than snapping the thumb back to its old position.
    LaunchedEffect(track, preview.pendingSeek, playback.positionMs) {
        preview.confirm(playback.positionMs)
    }
    LaunchedEffect(track, preview.pendingSeek) {
        if (preview.pendingSeek != null) {
            delay(2_000)
            preview.clearPending()
        }
    }

    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconButton(onClick = onPlayPause, modifier = Modifier.size(48.dp)) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause Surah audio" else "Resume Surah audio",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Slider(
                        value = if (duration > 0) shownPosition.toFloat() / duration else 0f,
                        onValueChange = { preview.dragTo(surahSeekPosition(it, duration)) },
                        onValueChangeFinished = {
                            preview.commit()?.let(onSeekTo)
                        },
                        enabled = duration > 0,
                        modifier = Modifier.fillMaxWidth().semantics {
                            contentDescription = "Seek Surah audio"
                            stateDescription = "${formatSurahPlaybackTime(shownPosition)} of ${formatSurahPlaybackTime(duration)}"
                        },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatSurahPlaybackTime(shownPosition), style = MaterialTheme.typography.labelSmall)
                        Text(formatSurahPlaybackTime(duration), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
