package com.starception.submission.feature.prayertimes

import android.app.Application
import android.text.Spanned
import android.text.style.TypefaceSpan
import android.widget.TextView
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.longClick
import androidx.test.espresso.matcher.ViewMatchers.withId
import com.starception.submission.R
import com.starception.submission.core.designsystem.theme.ArabicFontSettings
import com.starception.submission.core.designsystem.theme.LocalArabicContentFont
import com.starception.submission.core.designsystem.theme.NiaTheme
import com.starception.submission.core.designsystem.theme.QuranFonts
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeArabicFontTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val arabic = "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ"

    @Before fun selectIndoPak() { ArabicFontSettings.select(context, "indopak_script") }

    private fun nativeText(id: Int): TextView {
        lateinit var result: TextView
        onView(withId(id)).check { view, error ->
            if (error != null) throw error
            result = view as TextView
        }
        return result
    }

    private fun showCard(inline: Boolean = false) {
        compose.setContent { NiaTheme {
            MaterialFurtherReadingListItem("Sahih al-Bukhari", "Sahih al-Bukhari", "Hadith", "Record #1135",
                excerpt = arabic, inlinePassage = arabic.takeIf { inline }, expanded = false,
                onExpandedChange = {}, onOpen = {}, previewContent = ReadingDetailContent(arabic))
        } }
    }

    private fun assertNativeFace(id: Int, key: String) {
        val text = nativeText(id).text as Spanned
        val spans = text.getSpans(0, text.length, TypefaceSpan::class.java)
        assertTrue("The native Arabic text must have the selected typeface, not Android fallback", spans.isNotEmpty())
        val expected = ResourcesCompat.getFont(context, QuranFonts.normalResourceFor(key))
        assertTrue(spans.all { it.typeface == expected })
        assertEquals(arabic, text.toString())
    }

    @Test fun nativeQuranAndDuaExcerptPathUsesIndoPakAndUpdatesWhileTheHomeCardStaysOpen() {
        showCard()
        assertNativeFace(R.id.reading_excerpt, "indopak_script")
        val latinTypeface = nativeText(R.id.reading_source).typeface
        compose.runOnIdle { ArabicFontSettings.select(context, "amiri") }
        compose.waitForIdle()
        assertNativeFace(R.id.reading_excerpt, "amiri")
        assertEquals(latinTypeface, nativeText(R.id.reading_source).typeface)
        compose.runOnIdle { ArabicFontSettings.select(context, "indopak_script") }
        compose.waitForIdle()
        assertNativeFace(R.id.reading_excerpt, "indopak_script")
    }

    @Test fun theHadithInlinePassageUsesTheSameSelectedFaceInsteadOfItsNativeTitleFont() {
        showCard(inline = true)
        assertNativeFace(R.id.reading_title, "indopak_script")
    }

    @Test fun mixedNativeTextPreservesEnglishContentAndStylesOnlyItsArabicRanges() {
        val original = "Quran: $arabic · English translation"
        val face = ResourcesCompat.getFont(context, QuranFonts.normalResourceFor("indopak_script"))
        val result = readingTextWithArabicFont(original, face) as Spanned
        assertEquals(original, result.toString())
        val spans = result.getSpans(0, result.length, TypefaceSpan::class.java)
        assertTrue(spans.isNotEmpty())
        assertTrue(spans.all { result.getSpanStart(it) >= original.indexOf(arabic) &&
            result.getSpanEnd(it) <= original.indexOf(arabic) + arabic.length })
        val english = "English translation"
        assertSame(english, readingTextWithArabicFont(english, face))
    }

    @Test fun openingTheHomePreviewRetainsTheSelectedArabicTypeface() {
        showCard()
        onView(withId(R.id.reading_card)).perform(longClick())
        compose.waitForIdle()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(arabic, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val spans = layouts.single().layoutInput.text.spanStyles
        assertTrue(spans.isNotEmpty())
        assertTrue(spans.all { it.item.fontFamily == QuranFonts.IndoPakScript })
    }

    @Test fun sharedReadingCardsAlsoUseArabicSpansWithoutChangingTheEnglishTitleStyle() {
        compose.setContent { NiaTheme {
            CompositionLocalProvider(LocalArabicContentFont provides QuranFonts.IndoPakScript) {
                Column { FurtherReadingListItem("Quran reading", "Quran", "1:2", arabic,
                    FurtherReadingKind.Quran, false, {}, {}) }
            }
        } }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(arabic, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue(layouts.single().layoutInput.text.spanStyles.all { it.item.fontFamily == QuranFonts.IndoPakScript })
        val titleLayouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Quran reading", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(titleLayouts) }
        assertTrue(titleLayouts.single().layoutInput.text.spanStyles.isEmpty())
    }
}
