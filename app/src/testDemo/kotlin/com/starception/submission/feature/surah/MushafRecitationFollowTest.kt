package com.starception.submission.feature.surah

import android.app.Application
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.starception.submission.core.qurandatabase.Ayah
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp-mdpi", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MushafRecitationFollowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun recitationFollowsTheVerseButManualPagingPausesUntilFollowIsRequested() {
        val selected = mutableStateOf<Int?>(null)
        val verses = (1..18).map { number ->
            Ayah(number, number, "سَبِّحِ اسْمَ رَبِّكَ الْأَعْلَىٰ سَبِّحِ اسْمَ رَبِّكَ الْأَعْلَىٰ", number,
                591, 87, 87, 119, 30, false)
        }
        var currentPage = 0
        var totalPages = 0
        compose.setContent { MaterialTheme {
            MushafPagerView(verses, "uthmani_script", 41f, false, false, emptyMap(),
                recitingAyah = selected.value, followRecitation = true, onAyahLongPress = {},
                onPageChange = { page, count -> currentPage = page; totalPages = count }, embedded = true,
                showEdgeControls = false, modifier = Modifier.size(360.dp, 460.dp).testTag("follow-mushaf"))
        } }
        compose.waitUntil(10000) { totalPages > 2 }
        compose.runOnIdle { selected.value = 18 }
        compose.waitUntil(10000) { currentPage > 0 }
        compose.waitForIdle()
        compose.onNodeWithTag("follow-mushaf").performTouchInput { swipeRight() }
        compose.onNodeWithText("Auto-follow paused").assertIsDisplayed()
        val manuallySelected = currentPage
        compose.runOnIdle { selected.value = 1 }
        compose.waitForIdle()
        assertEquals(manuallySelected, currentPage)
        compose.onNodeWithText("Follow ayah").performClick()
        compose.waitForIdle()
        compose.waitUntil(10000) { currentPage == 0 }
    }
}
