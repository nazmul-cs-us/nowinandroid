package com.starception.submission.feature.quran

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.starception.submission.core.designsystem.theme.NiaTheme
import com.starception.submission.core.model.data.ThemeBrand
import com.starception.submission.media.ExpandedMediaController
import com.starception.submission.media.MediaControllerUiState
import com.starception.submission.media.MediaMiniBar
import com.starception.submission.media.MediaPlaybackState
import com.starception.submission.media.MediaSource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QdcPlaybackAppearanceTest {
    @get:Rule val compose = createComposeRule()
    private val state = MediaControllerUiState(isVisible = true, hasLanguageToggle = true,
        playback = MediaPlaybackState(isPlaying = true, title = "الفاتحة", subtitle = "Al-Fatihah",
            reciterName = "Mishary Rashid Al-Alafasy · Ayah-synced", currentPosition = 15_000, duration = 46_447,
            source = MediaSource.Quran(0)))

    @Test fun miniPlayerKeepsTheReciterControlBesideExistingPlaybackControls() {
        compose.setContent { Theme {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(8.dp)) {
                MediaMiniBar(state, onAction = {})
            }
        } }
        compose.onNodeWithContentDescription("Change reciter").assertIsDisplayed()
        compose.onNodeWithContentDescription("Pause").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/qdc-playback/mini-player.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun expandedPlayerHasATextLabelForChangingReciter() {
        compose.setContent { Theme { ExpandedMediaController(state, onAction = {}) } }
        compose.onNodeWithText("Change reciter").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/qdc-playback/expanded-player.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Composable private fun Theme(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
        }
        NiaTheme(darkTheme = false, themeBrand = ThemeBrand.PURPLE_GOLD, content = content)
    }
}
