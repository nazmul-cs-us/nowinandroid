package com.starception.submission.core.contentdatabase

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.starception.submission.core.testing.data.userNewsResourcesTestData
import com.starception.submission.core.testing.repository.emptyUserData
import com.starception.submission.core.model.data.NewsResource
import com.starception.submission.core.model.data.UserNewsResource
import com.starception.submission.core.ui.ChapterAudioController
import com.starception.submission.core.ui.NewsResourceCardExpanded
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FortressNewsPlayButtonTest {
    @get:Rule val compose = createComposeRule()

    private fun resource(content: String, type: String = "Dua 🤲") = UserNewsResource(
        NewsResource(id = "1001", title = "When waking up: Dua 1", content = content, url = "",
            headerImageUrl = null, publishDate = userNewsResourcesTestData.first().publishDate,
            type = type, topics = emptyList()), emptyUserData,
    )

    @Test fun addingAudioToTheSameNewsItemRestoresPlayWithoutStartingPlayback() {
        val content = mutableStateOf("**Translation:**\nPraise belongs to Allah.")
        val previousUrl = ChapterAudioController.currentUrl
        val previouslyPlaying = ChapterAudioController.isPlaying
        compose.setContent {
            MaterialTheme {
                NewsResourceCardExpanded(
                    userNewsResource = resource(content.value),
                    isBookmarked = false, hasBeenViewed = false,
                    onToggleBookmark = {}, onClick = {}, onTopicClick = {},
                )
            }
        }
        compose.onNodeWithContentDescription("Play chapter recitation").assertDoesNotExist()
        compose.runOnIdle {
            content.value += "\n\n**Audio:**\nhttps://example.test/audio/fortress/arabic/dua/1.mp3"
        }
        compose.onNodeWithContentDescription("Play chapter recitation").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(previousUrl, ChapterAudioController.currentUrl)
            assertEquals(previouslyPlaying, ChapterAudioController.isPlaying)
        }
    }

    @Test fun anUnrelatedNewsTypeDoesNotGainAFortressPlayButton() {
        compose.setContent {
            MaterialTheme {
                NewsResourceCardExpanded(
                    userNewsResource = resource(type = "Hadith",
                        content = "**Audio:**\nhttps://example.test/audio/fortress/arabic/dua/1.mp3"),
                    isBookmarked = false, hasBeenViewed = false,
                    onToggleBookmark = {}, onClick = {}, onTopicClick = {},
                )
            }
        }
        compose.onNodeWithContentDescription("Play chapter recitation").assertDoesNotExist()
    }
}
