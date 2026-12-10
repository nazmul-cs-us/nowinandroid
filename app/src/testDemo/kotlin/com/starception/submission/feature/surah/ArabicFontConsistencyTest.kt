package com.starception.submission.feature.surah

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.core.designsystem.theme.ArabicFontSettings
import com.starception.submission.core.designsystem.theme.LocalArabicContentFont
import com.starception.submission.core.designsystem.theme.NiaTheme
import com.starception.submission.core.designsystem.theme.QuranFonts as SharedFonts
import com.starception.submission.core.designsystem.theme.arabicContentText
import com.starception.submission.core.qurandatabase.QuranVerseWords
import com.starception.submission.core.qurandatabase.QuranWordMeaning
import com.starception.submission.core.ui.InterestsItem
import com.starception.submission.core.ui.NewsResourceTitle
import com.starception.submission.feature.dua.getArabicFontFamilyForDua
import com.starception.submission.feature.hadith.hadithArabicFontFamily
import com.starception.submission.feature.hadith.rememberHadithArabicFont
import com.starception.submission.feature.quran.InlineTafsirCommentary
import com.starception.submission.feature.quran.TafsirSpeechPlayer
import com.starception.submission.feature.quran.TafsirSpeechState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h1100dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArabicFontConsistencyTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    @Before fun resetSelection() { ArabicFontSettings.preferences(context).edit().clear().commit() }

    private fun layout(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    @Test fun allSevenFontChoicesResolveIdenticallyForQuranDuaHadithAndNativeMeasurements() {
        assertEquals(7, SharedFonts.selections.size)
        for (key in SharedFonts.selections) {
            val expected = SharedFonts.familyFor(key)
            assertSame(expected, getArabicFontFamilyForSelection(key))
            assertSame(expected, getArabicFontFamilyForDua(key))
            assertSame(expected, hadithArabicFontFamily(key))
            assertEquals(SharedFonts.normalResourceFor(key), getArabicFontResId(key))
            ArabicFontSettings.select(context, key)
            assertEquals(getArabicFontResId(key), com.starception.submission.widget.arabicFontResourceFor(context))
            assertNotNull(ResourcesCompat.getFont(context, getArabicFontResId(key)))
        }
        assertSame(SharedFonts.Amiri, QuranFonts.Amiri)
        assertSame(SharedFonts.Scheherazade, QuranFonts.Scheherazade)
    }

    @Test fun changingTheFontUpdatesAlreadyOpenTitlesTopicsWordCardsAndHadithPreferenceWithoutReopening() {
        val verse = QuranVerseWords(1, 1, "english", listOf(QuranWordMeaning(1, "بِسْمِ", "In the name", null)))
        compose.setContent { NiaTheme { Column {
            NewsResourceTitle("الفاتحة")
            InterestsItem("الأدعية", false, "", {}, {})
            WordByWordGrid(verse)
            Text("Hadith preference: ${rememberHadithArabicFont(context).value}")
        } } }
        val englishFamily = layout("In the name").layoutInput.style.fontFamily
        for (key in listOf("amiri", "scheherazade", "noor_e_hidayat")) {
            compose.runOnIdle { ArabicFontSettings.select(context, key) }
            compose.waitForIdle()
            for (text in listOf("الفاتحة", "الأدعية", "بِسْمِ")) {
                assertEquals("$text must follow $key", SharedFonts.familyFor(key), layout(text).layoutInput.style.fontFamily)
            }
            assertEquals(englishFamily, layout("In the name").layoutInput.style.fontFamily)
            compose.onNodeWithText("Hadith preference: $key").assertIsDisplayed()
        }
        compose.runOnIdle { ArabicFontSettings.preferences(context).edit().remove(ArabicFontSettings.KEY).apply() }
        compose.waitForIdle()
        assertEquals(SharedFonts.familyFor(ArabicFontSettings.DEFAULT), layout("بِسْمِ").layoutInput.style.fontFamily)
    }

    @Test fun ArabicTafsirFollowsTheFontWhileEnglishTafsirKeepsItsOwnTypography() {
        compose.setContent { NiaTheme { Column {
            InlineTafsirCommentary(1, 1, "saadi", loadText = { "تفسير عربي" },
                speechPlayerFactory = { SilentPlayer() }, missingAsset = {})
            InlineTafsirCommentary(1, 1, "ibn_kathir_en", loadText = { "English commentary" },
                speechPlayerFactory = { SilentPlayer() }, missingAsset = {})
        } } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("English commentary").fetchSemanticsNodes().isNotEmpty() }
        val englishFamily = layout("English commentary").layoutInput.style.fontFamily
        compose.runOnIdle { ArabicFontSettings.select(context, "scheherazade") }
        compose.waitForIdle()
        assertEquals(SharedFonts.Scheherazade, layout("تفسير عربي").layoutInput.style.fontFamily)
        assertEquals(englishFamily, layout("English commentary").layoutInput.style.fontFamily)
    }

    @Test fun mixedLanguageLabelsApplyTheSelectedFaceOnlyToArabicCharacters() {
        val label = "العربية · Arabic"
        compose.setContent { CompositionLocalProvider(LocalArabicContentFont provides SharedFonts.Amiri) {
            Text(arabicContentText(label))
        } }
        val spans = layout(label).layoutInput.text.spanStyles
        assertTrue(spans.isNotEmpty())
        assertTrue(spans.all { it.item.fontFamily == SharedFonts.Amiri && it.end <= label.indexOf(' ') })
    }

    @Test fun oneDefaultIsUsedAndInvalidChoicesCannotOverwriteTheUserSelection() {
        assertEquals(ArabicFontSettings.DEFAULT, ArabicFontSettings.current(context))
        assertEquals(ArabicFontSettings.DEFAULT, com.starception.submission.feature.hadith.DEFAULT_HADITH_ARABIC_FONT)
        ArabicFontSettings.select(context, "amiri")
        assertThrows(IllegalArgumentException::class.java) { ArabicFontSettings.select(context, "unknown-font") }
        assertEquals("amiri", ArabicFontSettings.current(context))
    }

    private class SilentPlayer : TafsirSpeechPlayer {
        override val state = MutableStateFlow(TafsirSpeechState())
        override fun play(text: String, language: String) = Unit
        override fun pause() = Unit
        override fun resume() = Unit
        override fun stop() = Unit
        override fun release() = Unit
    }
}
