package com.starception.submission.feature.surah

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.starception.submission.core.qurandatabase.Ayah
import com.starception.submission.core.qurandatabase.QuranVerseWords
import com.starception.submission.core.qurandatabase.QuranWordByWordRepository
import com.starception.submission.core.qurandatabase.QuranWordMeaning
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WordMeaningLongPressTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val files = TemporaryFolder()
    private val arabic = "بِسْمِ ٱللَّهِ"
    private val json = """{"verse":{"verse_key":"1:1","words":[
        {"position":1,"char_type_name":"word","text_uthmani":"بِسْمِ","translation":{"text":"In the name","language_name":"english"}},
        {"position":2,"char_type_name":"word","text_uthmani":"ٱللَّهِ","translation":{"text":"of Allah","language_name":"english"}}
    ]}}"""

    @Test fun longPressingTheSecondArabicWordShowsOnlyItsMeaningWithoutTheAyahMenu() {
        val repository = QuranWordByWordRepository(files.newFolder()) { json }
        var menuOpens = 0
        var followPauses = 0
        compose.setContent { MaterialTheme { Box(Modifier.width(360.dp)) {
            AyahTrackItem(Ayah(1, 1, arabic, 1, 1, 1, 1, 1, 1, false),
                meaningLanguage = "ar", wordMeaningSource = repository,
                onClick = {}, onLongPress = { menuOpens++ }, onWordLongPress = { followPauses++ })
        } } }
        val layouts = mutableListOf<TextLayoutResult>()
        val text = compose.onNodeWithText(arabic, useUnmergedTree = true)
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val point = layouts.single().getBoundingBox(arabic.indexOf('ٱ')).center
        text.performTouchInput { longClick(point) }
        compose.waitForIdle()
        compose.waitUntil(5000) { compose.onAllNodesWithText("of Allah").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("of Allah").assertIsDisplayed()
        compose.onNodeWithText("In the name").assertDoesNotExist()
        compose.onNodeWithText("Play Ayah").assertDoesNotExist()
        assertEquals(0, menuOpens)
        assertEquals(1, followPauses)
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("of Allah").assertDoesNotExist()
    }

    @Test fun alignmentIgnoresVowelsAndPauseSignsButNeverGuessesAcrossDifferentWordSplits() {
        val verse = QuranWordByWordRepository.parse(json, 1, 1)
        assertEquals("of Allah", selectedWordMeaning(verse, "بسم الله ۚ", 1))
        assertNull(selectedWordMeaning(verse, "بسم الل ه", 1))
        assertNull(selectedWordMeaning(verse, arabic, 9))
        assertEquals(2, readerWords("بِسْمِ ۚ ٱللَّهِ ۝١").size)
    }

    @Test fun mushafLongPressAlsoShowsOnlyTheWordUnderTheFinger() {
        val repository = QuranWordByWordRepository(files.newFolder()) { json }
        var menuOpens = 0
        compose.setContent { MaterialTheme {
            MushafPagerView(listOf(Ayah(1, 1, arabic, 1, 1, 1, 1, 1, 1, false)),
                "uthmani_script", 30f, false, false, emptyMap(),
                onAyahLongPress = { menuOpens++ }, embedded = true, showEdgeControls = false,
                wordMeaningSource = repository, modifier = Modifier.size(360.dp, 460.dp))
        } }
        compose.waitForIdle()
        val layouts = mutableListOf<TextLayoutResult>()
        val text = compose.onNode(hasText(arabic, substring = true), useUnmergedTree = true)
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val offset = layout.layoutInput.text.text.indexOf('ٱ')
        assertTrue(offset >= 0)
        text.performTouchInput { longClick(layout.getBoundingBox(offset).center) }
        compose.waitForIdle()
        compose.waitUntil(5000) { compose.onAllNodesWithText("of Allah").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("of Allah").assertIsDisplayed()
        compose.onNodeWithText("In the name").assertDoesNotExist()
        assertEquals(0, menuOpens)
    }

    @Test fun repeatedWordsRetainTheirOwnSourcePositionAndPageClippingRetainsTheWordIndex() {
        val verse = QuranVerseWords(1, 1, "english", listOf(
            QuranWordMeaning(1, "مِنْ", "first meaning", null),
            QuranWordMeaning(2, "مِنْ", "second meaning", null)))
        assertEquals("second meaning", selectedWordMeaning(verse, "مِنْ مِنْ", 1))
        val master = AnnotatedString.Builder("مِنْ مِنْ").apply {
            addStringAnnotation(QURAN_WORD_TAG, "1:1", 5, 9)
        }.toAnnotatedString()
        assertEquals("1:1", master.subSequence(6, 9).getStringAnnotations(QURAN_WORD_TAG, 0, 1).single().item)
    }

    @Test fun anOfflineWordShowsRetryAndThenOnlyTheRequestedMeaning() {
        var attempts = 0
        val repository = QuranWordByWordRepository(files.newFolder()) {
            if (++attempts == 1) error("Offline") else json
        }
        compose.setContent { MaterialTheme {
            WordMeaningDialog(1, 1, arabic, 1, "en", {}, source = repository)
        } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Retry").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Retry").performClick()
        compose.waitForIdle()
        compose.waitUntil(5000) { compose.onAllNodesWithText("of Allah").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("In the name").assertDoesNotExist()
    }
}
