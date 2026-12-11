package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.core.designsystem.theme.ArabicFontSettings
import com.starception.submission.core.designsystem.theme.NiaTheme
import com.starception.submission.core.designsystem.theme.QuranFonts
import com.starception.submission.core.duadatabase.Dua
import com.starception.submission.core.model.deenly.DeenlyNudge
import com.starception.submission.core.model.deenly.DeenlyNudgeAction
import com.starception.submission.core.model.deenly.InsightSearchProgress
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
class AiSuggestionArabicFontTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val arabic = "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ"

    @Before fun reset() {
        ArabicFontSettings.select(context, "indopak_script")
        context.getSharedPreferences("quran_prefs", 0).edit().putString("quran_translation", "ar").commit()
    }

    private fun showReading(text: String) {
        val dua = Dua(1, 1, "Invocation", 1, text, null, "English translation", null, null, null, null, null)
        val candidate = NowNudgeKnowledgeCandidate(
            DeenlyNudge("font-test", DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
                "Verified source", supportingText = text, sourceLabel = "Fortress"),
            NowNudgeKnowledgeTarget.FortressDua(dua), "dua:1", "Fortress", "Prayer", 1f, modelGenerated = true)
        compose.setContent { NiaTheme { Box(Modifier.size(360.dp, 640.dp)) {
            RecommendationExpandedStage(candidate, false, InsightSearchProgress(), false, 0f)
        } } }
    }

    private fun layout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    @Test fun arabicUsesTheSelectedFontAndUpdatesWithoutReopeningTheTile() {
        showReading(arabic)
        val initial = layout(arabic).layoutInput.text
        assertEquals(arabic, initial.text)
        assertTrue(initial.spanStyles.isNotEmpty())
        assertTrue(initial.spanStyles.all { it.item.fontFamily == QuranFonts.IndoPakScript })
        val title = layout("Verified source").layoutInput.style
        compose.runOnIdle { ArabicFontSettings.select(context, "amiri") }
        compose.waitForIdle()
        val changed = layout(arabic).layoutInput.text
        assertEquals(arabic, changed.text)
        assertTrue(changed.spanStyles.isNotEmpty())
        assertTrue(changed.spanStyles.all { it.item.fontFamily == QuranFonts.Amiri })
        assertEquals(title.fontFamily, layout("Verified source").layoutInput.style.fontFamily)
        assertTrue(layout("Verified source").layoutInput.text.spanStyles.isEmpty())
    }

    @Test fun mixedReadingsStyleOnlyArabicAndKeepTheExactSourceWording() {
        val text = "Reading: $arabic · Translation"
        showReading(text)
        val styled = layout(text).layoutInput.text
        assertEquals(text, styled.text)
        assertTrue(styled.spanStyles.isNotEmpty())
        assertTrue(styled.spanStyles.all { it.start >= text.indexOf(arabic) &&
            it.end <= text.indexOf(arabic) + arabic.length && it.item.fontFamily == QuranFonts.IndoPakScript })
    }

    @Test fun englishReadingsKeepTheirNormalFont() {
        context.getSharedPreferences("quran_prefs", 0).edit().putString("quran_translation", "en").commit()
        showReading(arabic)
        val initial = layout("English translation").layoutInput
        assertTrue(initial.text.spanStyles.isEmpty())
        compose.runOnIdle { ArabicFontSettings.select(context, "amiri") }
        compose.waitForIdle()
        val changed = layout("English translation").layoutInput
        assertTrue(changed.text.spanStyles.isEmpty())
        assertEquals(initial.style.fontFamily, changed.style.fontFamily)
    }
}
