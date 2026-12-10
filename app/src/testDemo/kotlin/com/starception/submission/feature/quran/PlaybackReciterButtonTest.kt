package com.starception.submission.feature.quran

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.media.MediaControllerUiState
import com.starception.submission.media.MediaMiniBar
import com.starception.submission.media.MediaPlaybackState
import com.starception.submission.media.MediaSource
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class PlaybackReciterButtonTest {
    @get:Rule val compose = createComposeRule()

    @Test fun sourceSwitchKeepsTheExactSurahAndPlaybackIntent() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val intent = reciterChangeIntent(context, 107, false)
        assertEquals(QuranPlaybackService.ACTION_CHANGE_RECITER, intent.action)
        assertEquals(QuranPlaybackService::class.java.name, intent.component?.className)
        assertEquals(107, intent.getIntExtra(QuranPlaybackService.EXTRA_SURAH_NUMBER, 0))
        assertFalse(intent.getBooleanExtra(QuranPlaybackService.EXTRA_AUTO_PLAY, true))
        assertThrows(IllegalArgumentException::class.java) { reciterChangeIntent(context, 115, true) }
    }

    @Test fun theGlobalQuranMiniPlayerAlwaysExposesChangeReciter() {
        compose.setContent { MaterialTheme {
            MediaMiniBar(MediaControllerUiState(isVisible = true,
                playback = MediaPlaybackState(title = "Al-Fatihah", source = MediaSource.Quran(0))), onAction = {})
        } }
        compose.onNodeWithContentDescription("Change reciter").assertExists()
    }

    @Test fun unrelatedMediaDoesNotShowAnIncorrectQuranReciterControl() {
        compose.setContent { MaterialTheme {
            MediaMiniBar(MediaControllerUiState(isVisible = true,
                playback = MediaPlaybackState(title = "Hadith", source = MediaSource.Hadith())), onAction = {})
        } }
        compose.onNodeWithContentDescription("Change reciter").assertDoesNotExist()
    }
}
