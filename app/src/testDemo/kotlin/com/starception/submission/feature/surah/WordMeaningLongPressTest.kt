package com.starception.submission.feature.surah

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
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

    @Test fun tappingAWordSelectsOnlyItsMeaningWhileLongPressStillOpensAyahOptions() {
        var menuOpens = 0
        var selectedWord: ReaderWordSelection? = null
        compose.setContent { MaterialTheme { Box(Modifier.width(360.dp)) {
            AyahTrackItem(Ayah(1, 1, arabic, 1, 1, 1, 1, 1, 1, false),
                arabicFont = "noor_e_hidayat", onClick = {}, onLongPress = { menuOpens++ },
                onWordTap = { selectedWord = it })
        } } }
        val layouts = mutableListOf<TextLayoutResult>()
        val text = compose.onNodeWithText(arabic, useUnmergedTree = true)
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val point = layouts.single().getBoundingBox(arabic.indexOf('ٱ')).center
        assertNotNull("The selected font's Arabic glyph must be hit-testable at $point (offset ${layouts.single().getOffsetForPosition(point)})",
            wordOffsetAt(layouts.single(), point))
        text.performTouchInput { longClick(point) }
        compose.waitForIdle()
        assertEquals(1, menuOpens)
        assertNull(selectedWord)
        text.performTouchInput { click(point) }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertEquals(1, menuOpens)
        assertEquals(1, selectedWord?.ayah)
        assertEquals(1, selectedWord?.index)
        compose.onNodeWithTag("word-meaning-overlay").assertDoesNotExist()
        compose.onNodeWithText("of Allah").assertDoesNotExist()
    }

    @Test fun choosingWordMeaningCanStillShowOnlyThatWordsMeaningInTheSelectedFont() {
        val repository = QuranWordByWordRepository(files.newFolder()) { json }
        val visible = mutableStateOf(true)
        compose.setContent { MaterialTheme {
            if (visible.value) WordMeaningOverlay(1, 1, arabic, 1, "en", Rect(100f, 300f, 140f, 340f),
                onDismiss = { visible.value = false }, source = repository,
                arabicStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = com.starception.submission.core.designsystem.theme.QuranFonts.NoorEHidayat))
        } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("of Allah").fetchSemanticsNodes().isNotEmpty() }
        val overlayLayouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("ٱللَّهِ", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(overlayLayouts) }
        assertEquals(com.starception.submission.core.designsystem.theme.QuranFonts.NoorEHidayat,
            overlayLayouts.single().layoutInput.style.fontFamily)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.IsDialog)).assertCountEquals(0)
        compose.onNodeWithText("In the name").assertDoesNotExist()
        compose.onNodeWithText("Play Ayah").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close word meaning").performClick()
        compose.onNodeWithText("of Allah").assertDoesNotExist()
    }

    @Test fun alignmentIgnoresVowelsAndPauseSignsButNeverGuessesAcrossDifferentWordSplits() {
        val verse = QuranWordByWordRepository.parse(json, 1, 1)
        assertEquals("of Allah", selectedWordMeaning(verse, "بسم الله ۚ", 1))
        assertNull(selectedWordMeaning(verse, "بسم الل ه", 1))
        assertNull(selectedWordMeaning(verse, arabic, 9))
        assertEquals(2, readerWords("بِسْمِ ۚ ٱللَّهِ ۝١").size)
    }

    @Test fun mushafWordLongPressRestoresTheOriginalAyahOptionsCallback() {
        var menuOpens = 0
        var selectedWord: ReaderWordSelection? = null
        compose.setContent { MaterialTheme {
            MushafPagerView(listOf(Ayah(1, 1, arabic, 1, 1, 1, 1, 1, 1, false)),
                "uthmani_script", 30f, false, false, emptyMap(),
                onAyahLongPress = { menuOpens++ }, embedded = true, showEdgeControls = false,
                onWordTap = { selectedWord = it },
                modifier = Modifier.size(360.dp, 460.dp))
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
        compose.onNodeWithTag("word-meaning-overlay").assertDoesNotExist()
        compose.onNodeWithText("of Allah").assertDoesNotExist()
        compose.onNodeWithText("In the name").assertDoesNotExist()
        assertEquals(1, menuOpens)
        assertNull(selectedWord)
        text.performTouchInput { click(layout.getBoundingBox(offset).center) }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertEquals(1, menuOpens)
        assertEquals(1, selectedWord?.ayah)
        assertEquals(1, selectedWord?.index)
    }

    @Test fun aDoubleTapKeepsTheExistingAyahActionAndDoesNotAlsoSelectAWord() {
        var doubles = 0
        var wordTaps = 0
        var menus = 0
        compose.setContent { MaterialTheme { Box(Modifier.width(360.dp)) {
            AyahTrackItem(Ayah(1, 1, arabic, 1, 1, 1, 1, 1, 1, false), onClick = {},
                onDoubleTap = { doubles++ }, onLongPress = { menus++ }, onWordTap = { wordTaps++ })
        } } }
        val layouts = mutableListOf<TextLayoutResult>()
        val text = compose.onNodeWithText(arabic, useUnmergedTree = true)
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        text.performTouchInput { doubleClick(layouts.single().getBoundingBox(arabic.indexOf('ٱ')).center) }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertEquals(1, doubles)
        assertEquals(0, wordTaps)
        assertEquals(0, menus)
    }

    @Test fun aMushafDoubleTapStillRevealsTheAyahTranslationWithoutOpeningAWordMeaning() {
        var wordTaps = 0
        compose.setContent { MaterialTheme {
            MushafPagerView(listOf(Ayah(1, 1, "$arabic\n\nIn the name of Allah", 1, 1, 1, 1, 1, 1, false)),
                "uthmani_script", 30f, false, false, emptyMap(),
                onAyahLongPress = {}, onWordTap = { wordTaps++ },
                embedded = true, showEdgeControls = false, modifier = Modifier.size(360.dp, 460.dp))
        } }
        compose.waitForIdle()
        val layouts = mutableListOf<TextLayoutResult>()
        val text = compose.onNode(hasText(arabic, substring = true), useUnmergedTree = true)
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        text.performTouchInput { doubleClick(layout.getBoundingBox(layout.layoutInput.text.text.indexOf('ٱ')).center) }
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        assertEquals(0, wordTaps)
        compose.onNode(hasText("In the name of Allah", substring = true), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun ayahListWithoutAWordCallbackStillOpensTheOriginalLongPressMenu() {
        var menuOpens = 0
        compose.setContent { MaterialTheme { Box(Modifier.width(360.dp)) {
            AyahTrackItem(Ayah(1, 1, arabic, 1, 1, 1, 1, 1, 1, false),
                onClick = {}, onLongPress = { menuOpens++ })
        } } }
        val layouts = mutableListOf<TextLayoutResult>()
        val text = compose.onNodeWithText(arabic, useUnmergedTree = true)
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        text.performTouchInput { longClick(layouts.single().getBoundingBox(arabic.indexOf('ٱ')).center) }
        compose.waitForIdle()
        assertEquals(1, menuOpens)
        compose.onNodeWithTag("word-meaning-overlay").assertDoesNotExist()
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
            WordMeaningOverlay(1, 1, arabic, 1, "en", Rect(100f, 300f, 140f, 340f), {}, source = repository)
        } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Retry").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Retry").performClick()
        compose.waitForIdle()
        compose.waitUntil(5000) { compose.onAllNodesWithText("of Allah").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("In the name").assertDoesNotExist()
    }

    @Test fun indoPakSeparatedConjunctionDoesNotBlockOtherWordsOrStealAJoinedWordsMeaning() {
        val sourceWords = listOf("ٱلَّذِينَ", "يُؤْمِنُونَ", "بِٱلْغَيْبِ", "وَيُقِيمُونَ", "ٱلصَّلَوٰةَ",
            "وَمِمَّا", "رَزَقْنَـٰهُمْ", "يُنفِقُونَ")
        val verse = QuranVerseWords(2, 3, "english", sourceWords.mapIndexed { i, text ->
            QuranWordMeaning(i + 1, text, listOf("Those who", "believe", "in the unseen", "and establish",
                "the prayer", "and out of what", "We have provided them", "they spend")[i], null)
        })
        // The exact IndoPak verse from the app's bundled database.
        val displayed = "الَّذِيۡنَ يُؤۡمِنُوۡنَ بِالۡغَيۡبِ وَ يُقِيۡمُوۡنَ الصَّلٰوةَ وَمِمَّا رَزَقۡنٰهُمۡ يُنۡفِقُوۡنَۙ‏"
        assertEquals("Those who", selectedWordMeaning(verse, displayed, 0))
        assertEquals("the prayer", selectedWordMeaning(verse, displayed, 5))
        assertEquals("they spend", selectedWordMeaning(verse, displayed, 8))
        assertNull(selectedWordMeaning(verse, displayed, 3))
        assertNull(selectedWordMeaning(verse, displayed, 4))
    }

    @Test fun overlayStaysNearTheWordAndWithinScreenEdgesInBothLayoutDirections() {
        val window = IntSize(393, 852)
        val size = IntSize(240, 160)
        val bottomWord = Rect(350f, 800f, 390f, 840f)
        val provider = WordMeaningPositionProvider(bottomWord, 8, 12)
        val position = provider.calculatePosition(IntRect.Zero, window, LayoutDirection.Rtl, size)
        assertEquals(141, position.x)
        assertEquals(632, position.y)
        assertEquals(position, provider.calculatePosition(IntRect.Zero, window, LayoutDirection.Ltr, size))
        val top = WordMeaningPositionProvider(Rect(0f, 0f, 20f, 30f), 8, 12)
            .calculatePosition(IntRect.Zero, window, LayoutDirection.Rtl, size)
        assertEquals(12, top.x)
        assertEquals(38, top.y)
    }

    @Test fun alBaqarah14LongAlifSpellingDoesNotBlockThePressedWordOrShiftRepeatedWords() {
        val source = listOf("وَإِذَا", "لَقُوا۟", "ٱلَّذِينَ", "ءَامَنُوا۟", "قَالُوٓا۟", "ءَامَنَّا", "وَإِذَا",
            "خَلَوْا۟", "إِلَىٰ", "شَيَـٰطِينِهِمْ", "قَالُوٓا۟", "إِنَّا", "مَعَكُمْ", "إِنَّمَا", "نَحْنُ", "مُسْتَهْزِءُونَ")
        val verse = QuranVerseWords(2, 14, "english", source.mapIndexed { i, text ->
            QuranWordMeaning(i + 1, text, "meaning-$i", null)
        })
        val displayed = "وَاِذَا لَقُوۡا الَّذِيۡنَ اٰمَنُوۡا قَالُوۡاۤ اٰمَنَّا ۖۚ وَاِذَا خَلَوۡا اِلٰى شَيٰطِيۡنِهِمۡۙ قَالُوۡاۤ اِنَّا مَعَكُمۡۙ اِنَّمَا نَحۡنُ مُسۡتَهۡزِءُوۡنَ‏ ﻿﻿"
        for (i in source.indices) assertEquals("Word $i must keep its source identity", "meaning-$i",
            selectedWordMeaning(verse, displayed, i))
        assertNull(selectedWordMeaning(verse, displayed.replace("لَقُوۡا", "كَفَرُوا"), 3))
    }

    @Test fun overlayDoesNotBlockAnOutsidePageAction() {
        val visible = mutableStateOf(true)
        var pageActions = 0
        val repository = QuranWordByWordRepository(files.newFolder()) { json }
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            TextButton(onClick = { pageActions++ }, modifier = Modifier.align(Alignment.BottomCenter)) { Text("Page action") }
            if (visible.value) WordMeaningOverlay(1, 1, arabic, 1, "en", Rect(100f, 300f, 140f, 340f),
                onDismiss = { visible.value = false }, source = repository)
        } } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("of Allah").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Page action").performClick()
        assertEquals(1, pageActions)
    }
}
