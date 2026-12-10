package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.core.duadatabase.Dua
import com.starception.submission.core.model.deenly.DeenlyNudge
import com.starception.submission.core.model.deenly.DeenlyNudgeAction
import com.starception.submission.core.model.deenly.InsightSearchProgress
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class AiSuggestionRotationTest {
    @get:Rule val compose = createComposeRule()
    @Before fun englishReading() {
        ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("quran_prefs", 0)
            .edit().putString("quran_translation", "en").commit()
    }

    private fun candidate(number: Int): NowNudgeKnowledgeCandidate {
        val text = "Verified reading $number"
        val dua = Dua(number, 1, "Invocation", number, null, null, text, null, null, null, null, null)
        return NowNudgeKnowledgeCandidate(
            DeenlyNudge("suggestion-$number", DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
                "Source $number", supportingText = text, sourceLabel = "Fortress $number"),
            NowNudgeKnowledgeTarget.FortressDua(dua), "dua:$number", "Fortress", "Prayer", 1f, modelGenerated = true)
    }

    @Test fun nextIsAvailableForAnExistingSuggestionAndDisplaysTheNewVerifiedReading() {
        val reading = mutableStateOf(candidate(1))
        var requests = 0
        compose.setContent { MaterialTheme(colorScheme = darkColorScheme()) { Box(Modifier.size(360.dp, 640.dp)) {
            RecommendationExpandedStage(reading.value, false, InsightSearchProgress(), false, 0f,
                onNext = { requests++; reading.value = candidate(2) })
        } } }
        compose.onNodeWithText("Verified reading 1").assertIsDisplayed()
        compose.onNodeWithText("Next").assertIsEnabled().performClick()
        compose.waitForIdle()
        assertEquals(1, requests)
        compose.onNodeWithText("Verified reading 2").assertIsDisplayed()
        compose.onNodeWithText("Verified reading 1").assertDoesNotExist()
        compose.onNodeWithText("Source 2").assertIsDisplayed()
    }

    @Test fun preparingNextKeepsTheCurrentReadingVisibleAndPreventsDuplicateRequests() {
        compose.setContent { MaterialTheme(colorScheme = darkColorScheme()) { Box(Modifier.size(360.dp, 640.dp)) {
            RecommendationExpandedStage(candidate(1), true, InsightSearchProgress(), false, 0f)
        } } }
        compose.onNodeWithText("Verified reading 1").assertIsDisplayed()
        compose.onNodeWithText("Next").assertIsNotEnabled()
    }

    @Test fun anUnavailableNewSuggestionExplainsWhyTheSavedReadingRemains() {
        compose.setContent { MaterialTheme(colorScheme = darkColorScheme()) { Box(Modifier.size(360.dp, 640.dp)) {
            RecommendationExpandedStage(candidate(1), false, InsightSearchProgress(), true, 0f)
        } } }
        compose.onNodeWithText("Verified reading 1").assertIsDisplayed()
        compose.onNodeWithText("Couldn't prepare a different reading. Keeping the saved reading.").assertIsDisplayed()
        compose.onNodeWithText("Next").assertIsEnabled()
    }
}
