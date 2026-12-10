package com.starception.submission.feature.surah

import android.app.Application
import android.media.MediaPlayer
import com.starception.submission.core.qurandatabase.QuranRecitationTrack
import com.starception.submission.feature.quran.QuranPlaybackService
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class QuranPlaybackReadinessTest {
    private fun QuranPlaybackService.field(name: String, value: Any?) {
        QuranPlaybackService::class.java.getDeclaredField(name).apply { isAccessible = true }.set(this, value)
    }

    @Test fun pollingAndMetadataCannotTouchTheNativePlayerWhileItIsPreparingOrLoseTheTrackIdentity() {
        val service = QuranPlaybackService()
        val player = MediaPlayer()
        try {
            val shadow = shadowOf(player)
            shadow.invalidStateBehavior = ShadowMediaPlayer.InvalidStateBehavior.ASSERT
            shadow.state = ShadowMediaPlayer.State.PREPARING
            service.field("mediaPlayer", player)
            val track = QuranRecitationTrack(2, 1)
            service.field("recitationTrack", track)
            repeat(4) {
                assertFalse(service.isPlaying())
                assertEquals(0, service.getDuration())
                assertEquals(0, service.getCurrentPosition())
                assertEquals(track, service.getRecitationSnapshot()?.track)
                assertEquals(0L, service.getRecitationSnapshot()?.durationMs)
            }
            assertEquals(ShadowMediaPlayer.State.PREPARING, shadow.state)
        } finally { player.release() }
    }

    @Test fun playPauseAndSeekDuringPreparationDoNotSendInvalidNativeCommands() {
        val service = QuranPlaybackService()
        val player = MediaPlayer()
        try {
            val shadow = shadowOf(player)
            shadow.invalidStateBehavior = ShadowMediaPlayer.InvalidStateBehavior.ASSERT
            shadow.state = ShadowMediaPlayer.State.PREPARING
            service.field("mediaPlayer", player)
            service.togglePlayPause()
            service.seekTo(2500)
            assertEquals(ShadowMediaPlayer.State.PREPARING, shadow.state)
        } finally { player.release() }
    }

    @Test fun aPreparedPlayerExposesItsRealPositionAndDurationForHighlightingAndSeeking() {
        val service = QuranPlaybackService()
        val player = MediaPlayer()
        try {
            val url = "https://example.org/matched.mp3"
            ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(url), ShadowMediaPlayer.MediaInfo(6000, 0))
            player.setDataSource(url)
            player.prepare()
            shadowOf(player).setCurrentPosition(2500)
            service.field("mediaPlayer", player)
            service.field("playerReady", true)
            service.field("recitationTrack", QuranRecitationTrack(2, 1))
            assertEquals(6000, service.getDuration())
            assertEquals(2500, service.getCurrentPosition())
            assertEquals(2500L, service.getRecitationSnapshot()?.positionMs)
            player.start()
            assertTrue(service.isPlaying())
        } finally { player.release() }
    }
}
