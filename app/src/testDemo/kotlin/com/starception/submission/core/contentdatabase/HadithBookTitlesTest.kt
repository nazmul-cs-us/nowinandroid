package com.starception.submission.core.contentdatabase

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.starception.submission.core.ui.HadithBookTitles
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HadithBookTitlesTest {
    @get:Rule val compose = createComposeRule()
    private val english = listOf("Musnad of the Rightly Guided Caliphs",
        "Musnad of the Remaining Ten Who Were Promised Paradise")
    private val arabic = listOf("مسند الخلفاء الراشدين رضي الله عنهم", "مسند العشرة المبشرين بالجنة رضي الله عنهم")

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    private fun render(width: Int = 393, fontScale: Float = 1f) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Box(Modifier.size(width.dp, 750.dp).padding(16.dp)) {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(2) { index ->
                                Card(Modifier.weight(1f).fillMaxHeight().testTag("book-$index")) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("0${index + 1}", style = MaterialTheme.typography.headlineSmall)
                                        HadithBookTitles(english[index], arabic[index], secondaryIsArabic = true)
                                        Spacer(Modifier.weight(1f))
                                        Text("Book details", Modifier.testTag("details-$index"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun assertCompleteTitlesAndAlignedCards() {
        for (title in english + arabic) {
            val layouts = mutableListOf<TextLayoutResult>()
            val text = compose.onNodeWithText(title, useUnmergedTree = true).assertIsDisplayed()
            text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertFalse("Full title must fit without clipping: $title", layout.hasVisualOverflow)
            assertFalse("The title must not end in an ellipsis", layout.isLineEllipsized(layout.lineCount - 1))
        }
        val left = compose.onNodeWithTag("book-0").fetchSemanticsNode().boundsInRoot
        val right = compose.onNodeWithTag("book-1").fetchSemanticsNode().boundsInRoot
        assertEquals("Paired cards must grow to the same height", left.bottom, right.bottom, .5f)
        for (index in 0..1) {
            val title = compose.onNodeWithText(arabic[index], useUnmergedTree = true).getUnclippedBoundsInRoot()
            val details = compose.onNodeWithTag("details-$index").getUnclippedBoundsInRoot()
            assertTrue("Growing titles must not collide with the footer", title.bottom <= details.top)
        }
    }

    @Test fun bothLanguagesWrapFullyAndKeepTheTwoColumnCardsAligned() {
        render()
        assertCompleteTitlesAndAlignedCards()
        compose.onRoot().captureRoboImage("src/testDemo/screenshots/hadith_book_full_titles.png")
    }

    @Test fun narrowCardsAndLargerFontsStillShowTheCompleteNames() {
        render(width = 320, fontScale = 1.6f)
        assertCompleteTitlesAndAlignedCards()
    }
}
