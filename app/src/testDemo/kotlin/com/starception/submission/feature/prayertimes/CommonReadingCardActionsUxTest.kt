package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CommonReadingCardActionsUxTest {
    @get:Rule val compose = createComposeRule()
    private var opened = 0
    private var deleted = 0
    private val title = "A source reading"

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    private fun render(rtl: Boolean = false) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                var expanded by remember { mutableStateOf(false) }
                FurtherReadingListItem(title, "Collection", "Record #5", "A source-authored passage.",
                    FurtherReadingKind.Hadith, expanded, { expanded = it }, onOpen = { opened++ },
                    onDelete = { deleted++ }, previewContent = ReadingDetailContent("The complete local passage."))
            }
        } }
    }

    @Test fun rightSwipeRevealsDeleteButNeverDeletesOrOpensUntilAnExplicitTap() {
        render()
        compose.onNodeWithText(title).performTouchInput { swipeRight() }
        compose.onNodeWithContentDescription("Delete recommendation: $title").assertIsDisplayed()
        assertEquals(0, deleted)
        assertEquals(0, opened)
        compose.onNodeWithContentDescription("Delete recommendation: $title").performClick()
        assertEquals(1, deleted)
        assertEquals(0, opened)
    }

    @Test fun swipeBackClosesDeleteRatherThanOpeningTheOppositeMenu() {
        render()
        compose.onNodeWithText(title).performTouchInput { swipeRight() }
        compose.onNodeWithContentDescription("Delete recommendation: $title").assertIsDisplayed()
        compose.onNodeWithText(title).performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Delete recommendation: $title").assertDoesNotExist()
        compose.onNodeWithContentDescription("Open $title").assertDoesNotExist()
        assertEquals(0, deleted)
        assertEquals(0, opened)
    }

    @Test fun deleteRevealMirrorsInRightToLeftLayouts() {
        render(rtl = true)
        compose.onNodeWithText(title).performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Delete recommendation: $title").assertIsDisplayed()
        assertEquals(0, deleted)
        assertEquals(0, opened)
    }

    @Test fun sharedLongPressPreviewDoesNotNavigate() {
        render()
        compose.onNodeWithText(title).performTouchInput { longClick() }
        compose.onNodeWithTag("readingDetailsPopup").assertIsDisplayed()
        compose.onNodeWithText("The complete local passage.").assertIsDisplayed()
        assertEquals(0, opened)
        assertEquals(0, deleted)
        compose.onNodeWithText("Open full reading").performClick()
        compose.waitForIdle()
        compose.waitUntil(5000) { opened == 1 }
        assertEquals(1, opened)
    }

    @Test fun previewOpenButtonAcceptsTouchAfterTheSheetIsShown() {
        render()
        compose.onNodeWithText(title).performSemanticsAction(SemanticsActions.OnLongClick) { it() }
        compose.onNodeWithText("The complete local passage.").assertIsDisplayed()
        compose.onNodeWithText("Open full reading").performClick()
        compose.waitUntil(5000) { opened == 1 }
        assertEquals(0, deleted)
    }
}
