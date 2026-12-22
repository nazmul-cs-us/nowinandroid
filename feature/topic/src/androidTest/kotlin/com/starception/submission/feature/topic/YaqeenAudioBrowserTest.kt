package com.starception.submission.feature.topic

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import com.starception.submission.core.designsystem.theme.NiaTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class YaqeenAudioBrowserTest {
    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test fun collectionTileLoadsEpisodesAndCanReturnToCollections() {
        val requested = mutableListOf<YaqeenAudioSource>()
        composeTestRule.setContent {
            NiaTheme {
                YaqeenAudioBrowser(load = { source ->
                    requested.add(source)
                    listOf(YaqeenAudioEpisode("Example lecture", "https://www.buzzsprout.com/a.mp3"))
                })
            }
        }
        composeTestRule.onAllNodesWithText("1 EPISODE").assertCountEquals(5)
        composeTestRule.onNodeWithTag("yaqeen:collection:FIRSTS").performClick()
        composeTestRule.onNodeWithText("Example lecture").assertIsDisplayed()
        composeTestRule.runOnIdle { assertTrue(YaqeenAudioSource.FIRSTS in requested) }
        composeTestRule.onNodeWithText("‹ Collections").performClick()
        composeTestRule.onNodeWithTag("yaqeen:collection:FIRSTS").assertExists()
    }

    @Test fun failedCollectionShowsUnavailableRatherThanZero() {
        composeTestRule.setContent {
            NiaTheme {
                YaqeenAudioBrowser(load = { source ->
                    if (source == YaqeenAudioSource.FIRSTS) error("offline")
                    listOf(YaqeenAudioEpisode("Example lecture", "https://www.buzzsprout.com/a.mp3"))
                })
            }
        }
        composeTestRule.onNodeWithText("COUNT UNAVAILABLE").assertExists()
        composeTestRule.onNodeWithTag("yaqeen:collection:FIRSTS").performClick()
        composeTestRule.onNodeWithText("Retry").assertExists()
    }
}
