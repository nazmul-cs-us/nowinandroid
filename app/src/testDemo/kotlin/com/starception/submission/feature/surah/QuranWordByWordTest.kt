package com.starception.submission.feature.surah

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.starception.submission.core.qurandatabase.QuranWordByWordRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuranWordByWordTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val files = TemporaryFolder()

    private fun json(key: String = "1:1", language: String = "english"): String = JSONObject().put("verse",
        JSONObject().put("verse_key", key).put("words", JSONArray()
            .put(JSONObject().put("position", 2).put("char_type_name", "word").put("text_uthmani", "ٱللَّهِ")
                .put("translation", JSONObject().put("text", "(of) Allah").put("language_name", language)))
            .put(JSONObject().put("position", 1).put("char_type_name", "word").put("text_uthmani", "بِسْمِ")
                .put("translation", JSONObject().put("text", "In &amp; by the name").put("language_name", language)))
            .put(JSONObject().put("position", 3).put("char_type_name", "end").put("text_uthmani", "١")
                .put("translation", JSONObject().put("text", "(1)").put("language_name", language))))).toString()

    @Test fun sourceWordAlignmentIsPreservedAndVerseMarkersAreNotInventedWords() {
        val verse = QuranWordByWordRepository.parse(json(), 1, 1)
        assertEquals(listOf(1, 2), verse.words.map { it.position })
        assertEquals("بِسْمِ", verse.words[0].arabic)
        assertEquals("In & by the name", verse.words[0].meaning)
        assertEquals("english", verse.languageName)
    }

    @Test fun aDifferentAyahOrDuplicatePositionsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { QuranWordByWordRepository.parse(json("2:1"), 1, 1) }
        val source = JSONObject(json())
        source.getJSONObject("verse").getJSONArray("words").getJSONObject(0).put("position", 1)
        assertThrows(IllegalArgumentException::class.java) { QuranWordByWordRepository.parse(source.toString(), 1, 1) }
    }

    @Test fun downloadedMeaningsWorkOfflineAfterReopeningTheRepository() = runTest {
        val directory = files.newFolder()
        val first = QuranWordByWordRepository(directory) { json() }.words(1, 1, "en")
        val offline = QuranWordByWordRepository(directory) { error("Network must not be used for cached words") }
        assertEquals(first, offline.words(1, 1, "en"))
    }

    @Test fun concurrentRequestsShareOneDownloadAndTheActualResponseLanguageIsRetained() = runTest {
        val requests = AtomicInteger()
        val repository = QuranWordByWordRepository(files.newFolder()) { url ->
            assertTrue(url.contains("word_translation_language=bn"))
            requests.incrementAndGet()
            json(language = "bengali")
        }
        val results = coroutineScope { List(4) { async { repository.words(1, 1, "bn") } }.awaitAll() }
        assertEquals(1, requests.get())
        assertTrue(results.all { it.languageName == "bengali" })
    }

    @Test fun theUiKeepsArabicWordsInRightToLeftOrderWithTheirMeaningsUnderneath() {
        compose.setContent { MaterialTheme { Box(Modifier.width(360.dp)) {
            WordByWordGrid(QuranWordByWordRepository.parse(json(), 1, 1))
        } } }
        val first = compose.onNodeWithTag("word-1").fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithTag("word-2").fetchSemanticsNode().boundsInRoot
        assertTrue(first.center.x > second.center.x)
        compose.onNodeWithText("In & by the name").assertIsDisplayed()
        compose.onNodeWithText("(of) Allah").assertIsDisplayed()
    }

    @Test fun unavailableWordsShowRetryInsteadOfAnEndlessSpinnerOrFabricatedMeanings() {
        var attempts = 0
        val repository = QuranWordByWordRepository(files.newFolder()) {
            attempts++
            if (attempts == 1) error("Offline") else json()
        }
        compose.setContent { MaterialTheme { WordByWordContent(1, 1, "en", {}, source = repository) } }
        compose.waitUntil(5000) { attempts > 0 }
        compose.onNodeWithText("Retry").assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.waitUntil(5000) { attempts == 2 }
        compose.onNodeWithText("(of) Allah").assertIsDisplayed()
    }
}
