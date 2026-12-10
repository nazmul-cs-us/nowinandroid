package com.starception.submission.feature.surah

import android.app.Application
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
class MushafAyahJumpTest {
    @get:Rule val compose = createComposeRule()
    private fun ayahs(count: Int = 18, surah: Int = 87) = (1..count).map { number ->
        Ayah(number, number, "سَبِّحِ اسْمَ رَبِّكَ الْأَعْلَىٰ سَبِّحِ اسْمَ رَبِّكَ الْأَعْلَىٰ", number,
            591, surah, surah, 119, 30, false)
    }

    @Test fun alMaunRangeOpensTheMushafRowRatherThanAnInvalidSixthListRow() {
        val verses = ayahs(7, 107)
        assertEquals(1, readerAyahJumpIndex(verses, 5, mushaf = true, showBismillah = true))
        assertEquals(1, readerAyahJumpIndex(verses, 5, mushaf = true, showBismillah = false))
        assertEquals(6, readerAyahJumpIndex(verses, 5, mushaf = false, showBismillah = true))
        assertEquals(5, readerAyahJumpIndex(verses, 5, mushaf = false, showBismillah = false))
        assertNull(readerAyahJumpIndex(verses, 8, mushaf = true, showBismillah = true))
    }

    @Test fun explicitAyahWinsOverSavedPageRestorationAfterThePagerReceivesItsRealPageCount() {
        val verses = ayahs()
        var page = -1
        var count = 0
        compose.setContent { MaterialTheme {
            MushafPagerView(verses, "uthmani_script", 41f, false, false, emptyMap(),
                initialPage = 1, scrollToAyah = 18, highlightedAyahNumber = 18,
                onAyahLongPress = {}, onPageChange = { p, c -> page = p; count = c },
                embedded = true, showEdgeControls = false, modifier = Modifier.size(360.dp, 460.dp))
        } }
        compose.waitUntil(10000) { count > 2 && page == count - 1 }
        compose.waitForIdle()
        assertEquals(count - 1, page)
    }

    @Test fun aNewAyahRequestJumpsButOrdinaryManualPagingDoesNotSnapBackToTheOldRequest() {
        val verses = ayahs()
        val target = mutableIntStateOf(0)
        var page = -1
        var count = 0
        compose.setContent { MaterialTheme {
            MushafPagerView(verses, "uthmani_script", 41f, false, false, emptyMap(),
                scrollToAyah = target.intValue, onAyahLongPress = {}, onPageChange = { p, c -> page = p; count = c },
                embedded = true, showEdgeControls = false, modifier = Modifier.size(360.dp, 460.dp).testTag("jump-reader"))
        } }
        compose.waitUntil(10000) { count > 2 }
        compose.runOnIdle { target.intValue = 18 }
        compose.waitUntil(10000) { page == count - 1 }
        compose.waitForIdle()
        compose.onNodeWithTag("jump-reader").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertTrue(page < count - 1)
        compose.runOnIdle { target.intValue = 1 }
        compose.waitUntil(10000) { page == 0 }
    }
}
