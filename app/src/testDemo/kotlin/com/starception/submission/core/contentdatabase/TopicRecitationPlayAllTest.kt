package com.starception.submission.core.contentdatabase

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.starception.submission.core.model.data.NewsResource
import com.starception.submission.core.model.data.UserNewsResource
import com.starception.submission.core.testing.data.userNewsResourcesTestData
import com.starception.submission.core.testing.repository.emptyUserData
import com.starception.submission.core.ui.ChapterAudioController
import com.starception.submission.core.ui.TopicRecitationPlayAll
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TopicRecitationPlayAllTest {
    @get:Rule val compose = createComposeRule()
    private var previousDelegate: ChapterAudioController.PlaybackDelegate? = null
    private var starts = 0
    private var publishPrepared = true

    @Before fun setUp() {
        previousDelegate = ChapterAudioController.playbackDelegate
        ChapterAudioController.playbackDelegate = object : ChapterAudioController.PlaybackDelegate {
            override fun play(url: String, title: String, announceTitle: Boolean) {
                starts++
                if (publishPrepared) ChapterAudioController.updateExternalState(true, title)
            }
            override fun togglePlayPause() {
                ChapterAudioController.updateExternalState(!ChapterAudioController.isPlaying, ChapterAudioController.currentTitle.orEmpty())
            }
            override fun seekTo(positionMs: Int) = Unit
            override fun stop() = Unit
        }
        ChapterAudioController.stop()
    }

    @After fun tearDown() {
        ChapterAudioController.stop()
        ChapterAudioController.playbackDelegate = previousDelegate
    }

    private fun resource(url: String?) = UserNewsResource(NewsResource("1001", "When waking up: Dua 1",
        "**Translation:**\nA source passage." + (url?.let { "\n\n**Audio:**\n$it" } ?: ""), "", null,
        userNewsResourcesTestData.first().publishDate, "Dua 🤲", emptyList()), emptyUserData)

    @Test fun playAllRequiresATapAndTogglesPauseAndResumeWithoutRestarting() {
        compose.setContent {
            TestTheme {
                Box(Modifier.size(393.dp, 100.dp).background(Color(0xFFF9F5E9)).padding(24.dp)) {
                    TopicRecitationPlayAll("34", "Guidance & Faith", listOf(resource("https://example.test/one.mp3")))
                }
            }
        }
        assertEquals(0, starts)
        compose.onRoot().captureRoboImage("src/testDemo/screenshots/topic_recitation_play_all.png")
        compose.onNodeWithText("Play all").assertIsDisplayed().performClick()
        compose.onNodeWithText("Pause all").assertIsDisplayed().performClick()
        compose.onNodeWithText("Play all").assertIsDisplayed().performClick()
        assertEquals("Resume must not restart the playlist", 1, starts)
        assertEquals("Guidance & Faith", ChapterAudioController.currentTopic)
    }

    @Test fun preparingAudioShowsProgressAndDoesNotAllowAnotherStart() {
        publishPrepared = false
        compose.setContent { TestTheme {
            TopicRecitationPlayAll("34", "Guidance & Faith", listOf(resource("https://example.test/one.mp3")))
        } }
        compose.onNodeWithText("Play all").performClick()
        compose.onNodeWithText("Preparing…").assertIsDisplayed()
        compose.onNodeWithTag("topicRecitationPlayAll").assertIsNotEnabled()
        assertEquals(1, starts)
        compose.runOnIdle { ChapterAudioController.updateExternalState(true, ChapterAudioController.currentTitle.orEmpty()) }
        compose.onNodeWithText("Pause all").assertIsDisplayed()
        compose.onNodeWithTag("topicRecitationPlayAll").assertIsEnabled()
    }

    @Test fun topicsWithoutRecordedAudioDoNotExposeADeadPlayAllButton() {
        compose.setContent { TestTheme { TopicRecitationPlayAll("34", "Guidance & Faith", listOf(resource(null))) } }
        compose.onNodeWithTag("topicRecitationPlayAll").assertDoesNotExist()
        assertEquals(0, starts)
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Composable
    private fun TestTheme(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
        }
        MaterialTheme(colorScheme = lightColorScheme(), content = content)
    }
}
