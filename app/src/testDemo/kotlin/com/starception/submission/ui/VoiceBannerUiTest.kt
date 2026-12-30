package com.starception.submission.ui

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.starception.submission.feature.prayertimes.wobble.PullToSyncContainer
import com.starception.submission.feature.prayertimes.wobble.SyncBarFeedback
import com.starception.submission.feature.prayertimes.wobble.SyncBarRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class VoiceBannerUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun automaticallyMarkedPrayerConfirmationAppearsInTheTopBanner() {
        val message = "Prayer complete · 4 rak’ahs counted as Asr."
        compose.setContent { MaterialTheme {
            Box(Modifier.width(360.dp).fillMaxSize()) {
                PullToSyncContainer(
                    isRefreshing = true,
                    onRefresh = {},
                    foregroundFeedback = SyncBarFeedback(message, episodeKey = "auto-prayer-mark:session-1"),
                ) { Box(Modifier.fillMaxSize()) }
            }
        } }

        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithText("Syncing your data").assertDoesNotExist()
    }

    @Test fun voiceFeedbackTakesPriorityAndRetryNeverOpensThePlayingSurah() {
        var retries = 0
        var navigations = 0
        val feedback = mutableStateOf<SyncBarFeedback?>(SyncBarFeedback("Listening…"))
        compose.setContent { MaterialTheme {
            Box(Modifier.width(360.dp).fillMaxSize()) {
                PullToSyncContainer(
                    isRefreshing = true,
                    onRefresh = {},
                    isOffline = true,
                    foregroundFeedback = feedback.value,
                    mediaBar = SyncBarRow(isVisible = true, minimumHeight = 44.dp) {
                        Text("Playing surah", Modifier.clickable { navigations++ })
                    },
                ) { Box(Modifier.fillMaxSize()) }
            }
        } }
        compose.onNodeWithText("Listening…").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertDoesNotExist()
        compose.onNodeWithText("Syncing your data").assertDoesNotExist()
        compose.onNodeWithText("No internet connection").assertDoesNotExist()
        compose.runOnIdle {
            feedback.value = SyncBarFeedback("Didn’t catch that", "Try again") {
                retries++
                feedback.value = SyncBarFeedback("Starting voice input…")
            }
        }
        compose.onNodeWithText("Didn’t catch that").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        compose.onNodeWithText("Starting voice input…").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertDoesNotExist()
        assertEquals(1, retries)
        assertEquals(0, navigations)
        compose.runOnIdle { feedback.value = null }
        compose.onNodeWithText("Playing surah").assertIsDisplayed().performClick()
        assertEquals(1, navigations)
    }

    @Test fun progressUpdatesDoNotRecomposeTheScreenContent() {
        val progress = mutableFloatStateOf(.1f)
        var compositions = 0
        compose.setContent { MaterialTheme {
            PullToSyncContainer(
                isRefreshing = false,
                onRefresh = {},
                mediaBar = SyncBarRow(
                    isVisible = true,
                    progressProvider = { progress.floatValue },
                ) { Text("Playing") },
            ) {
                SideEffect { compositions++ }
                Box(Modifier.fillMaxSize())
            }
        } }
        compose.waitForIdle()
        val before = compositions
        repeat(5) { tick ->
            compose.runOnIdle { progress.floatValue = .2f + tick * .1f }
            compose.waitForIdle()
        }
        assertEquals("A sweep update should redraw, not recompose Home", before, compositions)
    }
}
