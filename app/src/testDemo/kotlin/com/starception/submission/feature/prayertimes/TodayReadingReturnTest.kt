package com.starception.submission.feature.prayertimes

import android.app.Application
import android.os.Looper
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.qurandatabase.Ayah
import com.starception.submission.feature.surah.*
import java.util.concurrent.atomic.AtomicBoolean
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
class TodayReadingReturnTest {
    @get:Rule val compose = createComposeRule()
    private val verses = (1..18).map { number ->
        Ayah(number, number, "سَبِّحِ اسْمَ رَبِّكَ الْأَعْلَىٰ سَبِّحِ اسْمَ رَبِّكَ الْأَعْلَىٰ", number,
            591, 87, 87, 119, 30, false)
    }

    @Test fun returningToTheTileReusesPaginationAndDoesNotOverwriteItsReadingPosition() {
        val reading = TodayReadingState()
        val visible = mutableStateOf(true)
        compose.setContent { MaterialTheme {
            if (visible.value) TodayQuranMushaf(verses, emptyMap(), "uthmani_script", 41f,
                false, false, emptyMap(), "justify", "en", {}, Modifier.size(360.dp, 460.dp),
                readingState = reading)
        } }
        compose.waitUntil(10_000) { reading.pageCount > 2 }
        compose.onNodeWithContentDescription("Next Mushaf page").performClick()
        compose.waitUntil(10_000) { reading.page == 1 }
        val builds = reading.pagination.buildCount
        repeat(2) {
            compose.runOnIdle { visible.value = false }
            compose.onNodeWithTag("todayQuranMushaf").assertDoesNotExist()
            compose.runOnIdle { visible.value = true }
            compose.onNodeWithTag("todayQuranMushaf").assertExists()
            compose.waitForIdle()
            compose.runOnIdle {
                assertEquals("The bootstrap page must not reset the retained page", 1, reading.page)
                assertEquals("Swiping back must not re-typeset the full Surah", builds, reading.pagination.buildCount)
            }
        }
    }

    @Test fun coldPaginationRunsOffTheUiThreadAndWarmRemountsDoNoWork() {
        val memory = MushafPaginationMemory()
        val visible = mutableStateOf(true)
        val worker = AtomicBoolean(false)
        val key = MushafPaginationKey(AnnotatedString("Prepared Quran page"), emptyList(), emptyList(), emptyList(),
            TextStyle(fontSize = 28.sp), 360, 500f, 464f, 1f, 1f, LayoutDirection.Ltr, true, true, null, 6)
        compose.setContent { MaterialTheme {
            if (visible.value) {
                val pages = rememberMushafPages(memory, key, rememberTextMeasurer()) { _, checkCancellation ->
                    worker.set(Looper.myLooper() != Looper.getMainLooper())
                    checkCancellation()
                    listOf(MushafPaginatedPage(key.text, 1, true, emptyList(), lineHeightSp = 43.4f))
                }
                Text(if (pages.isEmpty()) "Preparing" else "Ready")
            }
        } }
        compose.waitUntil(10_000) { memory.buildCount == 1 }
        compose.onNodeWithText("Ready").assertExists()
        assertTrue("Full-Surah text measurement must not block the UI thread", worker.get())
        compose.runOnIdle { visible.value = false }
        compose.runOnIdle { visible.value = true }
        compose.onNodeWithText("Ready").assertExists()
        assertEquals(1, memory.buildCount)
    }

    @Test fun preparedPagesKeepTheSameArabicAndBengaliTypesettingAsTheExistingReader() {
        val reading = TodayReadingState()
        val asynchronous = mutableStateOf(false)
        val translations = verses.associate { it.numberInSurah to "সব প্রশংসা আল্লাহর জন্য।" }
        compose.setContent { MaterialTheme {
            TodayQuranMushaf(verses, translations, "uthmani_script", 41f, true, false,
                emptyMap(), "justify", "bn", {}, Modifier.size(360.dp, 460.dp),
                readingState = reading.takeIf { asynchronous.value })
        } }
        fun pageText(): AnnotatedString {
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            compose.onAllNodes(hasText("سَبِّحِ", substring = true), useUnmergedTree = true)[0]
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single().layoutInput.text
        }
        val original = pageText()
        compose.runOnIdle { asynchronous.value = true }
        compose.waitUntil(10_000) { reading.pagination.buildCount == 1 }
        assertEquals("Background preparation must not change page breaks, verse markers or translations", original, pageText())
    }
}
