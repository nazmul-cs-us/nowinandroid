package com.starception.submission.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MediaBannerProgressTest {
    @Test fun positionTicksDoNotChangeBannerMetadataButPlaybackControlsStillDo() {
        val playing = MediaControllerUiState(
            isVisible = true,
            playback = MediaPlaybackState(
                isPlaying = true, title = "Al-Kahf", reciterName = "Alafasy",
                currentPosition = 1_000, duration = 10_000, source = MediaSource.Quran(17),
            ),
        )
        val tick = playing.copy(playback = playing.playback.copy(currentPosition = 5_000))
        assertEquals(playing.withoutPlaybackProgress(), tick.withoutPlaybackProgress())
        assertEquals(.5f, tick.playbackFraction(), .001f)
        val paused = tick.copy(playback = tick.playback.copy(isPlaying = false))
        assertNotEquals(tick.withoutPlaybackProgress(), paused.withoutPlaybackProgress())
        val reciterChange = tick.copy(playback = tick.playback.copy(reciterName = "Husary"))
        assertNotEquals(tick.withoutPlaybackProgress(), reciterChange.withoutPlaybackProgress())
    }

    @Test fun invalidOrOutOfRangeProgressCannotBreakTheSweep() {
        val empty = MediaControllerUiState()
        assertEquals(0f, empty.playbackFraction(), 0f)
        assertEquals(1f, empty.copy(playback = MediaPlaybackState(currentPosition = 20, duration = 10))
            .playbackFraction(), 0f)
        assertEquals(0f, empty.copy(playback = MediaPlaybackState(currentPosition = -1, duration = 10))
            .playbackFraction(), 0f)
    }
}
