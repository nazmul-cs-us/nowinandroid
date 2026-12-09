package com.starception.submission.feature.prayertimes

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.os.Looper
import android.view.Gravity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.longClick
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import com.google.android.material.button.MaterialButton
import com.google.android.material.listitem.ListItemCardView
import com.google.android.material.listitem.ListItemLayout
import com.google.android.material.listitem.ListItemRevealLayout
import com.google.android.material.listitem.RevealableListItem
import com.google.android.material.listitem.SwipeableListItem
import com.starception.submission.R
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.io.File
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalRoborazziApi::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadingCardActionsUxTest {
    @get:Rule val compose = createComposeRule()
    private var opened = 0
    private var deleted = 0
    private var saveChanges = 0
    private val title = "A teaching about prayer"
    private val fullText = "This complete source passage stays in the preview without navigating away."

    private fun previewFile(name: String): String = File(
        File(System.getProperty("java.io.tmpdir"), "opencode/feed-preview-screens").apply { mkdirs() }, "$name.png",
    ).absolutePath

    private fun render(kind: String = "Hadith") {
        compose.setContent { MaterialTheme {
            var expanded by remember { mutableStateOf(false) }
            var saved by remember { mutableStateOf(false) }
            MaterialFurtherReadingListItem(title, "Source collection", kind, "Record #42", "A short excerpt.",
                expanded, { expanded = it }, onOpen = { opened++ }, onDelete = { deleted++ },
                saved = saved, onSave = { saved = !saved; saveChanges++ },
                previewContent = ReadingDetailContent("A short excerpt."),
                loadPreviewContent = { ReadingDetailContent(fullText, "نص عربي", "Source-authored notes.") })
        } }
    }

    private fun layout(): ListItemLayout {
        lateinit var result: ListItemLayout
        onView(withId(R.id.reading_card)).check { view, error ->
            if (error != null) throw error
            result = view.parent as ListItemLayout
        }
        return result
    }

    private fun settle() {
        compose.runOnIdle { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2)) }
        compose.waitForIdle()
    }

    @Test fun leadingDeleteExpandsFullyButStillRequiresATap() {
        render()
        val row = layout()
        val leading = row.findViewById<ListItemRevealLayout>(R.id.reading_start_actions)
        assertEquals(RevealableListItem.PRIMARY_ACTION_SWIPE_INDIRECT, leading.primaryActionSwipeMode)
        compose.runOnIdle { row.setSwipeState(SwipeableListItem.STATE_OPEN, Gravity.START, false) }
        settle()
        onView(withId(R.id.reading_primary)).check(matches(isDisplayed()))
        val revealedWidth = row.findViewById<MaterialButton>(R.id.reading_primary).width
        compose.onRoot().captureRoboImage(previewFile("right-swipe-delete"),
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        compose.runOnIdle { row.setSwipeState(SwipeableListItem.STATE_SWIPE_PRIMARY_ACTION, Gravity.START, false) }
        settle()
        assertEquals(SwipeableListItem.STATE_SWIPE_PRIMARY_ACTION, row.swipeState)
        assertTrue("The native Delete action must grow beyond its initial reveal width",
            row.findViewById<MaterialButton>(R.id.reading_primary).width > revealedWidth)
        assertEquals(0, deleted)
        assertEquals(0, opened)
        compose.runOnIdle { row.findViewById<MaterialButton>(R.id.reading_primary).performClick() }
        assertEquals(1, deleted)
        assertEquals(0, opened)
    }

    @Test fun nativeRevealKeepsThePassageStableWithoutCustomShapeOrScaleOverrides() {
        render()
        val row = layout()
        val card = row.findViewById<ListItemCardView>(R.id.reading_card)
        val height = card.height
        val padding = card.contentPaddingLeft to card.contentPaddingRight
        val textWidth = row.findViewById<android.widget.TextView>(R.id.reading_title).width
        val closedCorner = card.shapeAppearanceModel.topLeftCornerSize.getCornerSize(RectF(0f, 0f, card.width.toFloat(), card.height.toFloat()))
        compose.runOnIdle { row.setSwipeState(SwipeableListItem.STATE_OPEN, Gravity.END, false) }
        settle()
        assertEquals(height, card.height)
        assertEquals(padding, card.contentPaddingLeft to card.contentPaddingRight)
        assertEquals(textWidth, row.findViewById<android.widget.TextView>(R.id.reading_title).width)
        val openCorner = card.shapeAppearanceModel.topLeftCornerSize.getCornerSize(RectF(0f, 0f, card.width.toFloat(), card.height.toFloat()))
        assertEquals("The library, not an onSwipe callback, owns the card shape", closedCorner, openCorner, .01f)
        for (id in listOf(R.id.reading_save, R.id.reading_open, R.id.reading_delete)) {
            val button = row.findViewById<MaterialButton>(id)
            assertEquals("Use the catalog's full-height reveal actions", card.height, button.height)
            assertEquals("Do not layer extra icon-button scaling over Material's resize", 1f, button.scaleX, 0f)
            assertEquals(1f, button.scaleY, 0f)
        }
        compose.onRoot().captureRoboImage(previewFile("morphing-actions"),
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        compose.runOnIdle {
            card.performClick()
            // Finish ViewDragHelper synchronously: its zero-delay settling posts
            // cannot advance time under Robolectric's paused native looper.
            row.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END, false)
        }
        settle()
        assertEquals("Tapping an open card closes its tray instead of navigating accidentally", 0, opened)
        assertEquals(SwipeableListItem.STATE_CLOSED, row.swipeState)
    }

    @Test fun theMenuAlwaysRemainsThreeDotsInsteadOfACloseCross() {
        render()
        val row = layout()
        val icon = row.findViewById<MaterialButton>(R.id.reading_end).icon!!.apply { setBounds(0, 0, 48, 48) }
        for (state in listOf(SwipeableListItem.STATE_CLOSED, SwipeableListItem.STATE_OPEN, SwipeableListItem.STATE_CLOSED)) {
            compose.runOnIdle { row.setSwipeState(state, Gravity.END, false) }
            assertSame(icon, row.findViewById<MaterialButton>(R.id.reading_end).icon)
            icon.setBounds(0, 0, 48, 48)
            val bitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
            icon.draw(Canvas(bitmap))
            for (x in listOf(12, 24, 36)) assertTrue(Color.alpha(bitmap.getPixel(x, 24)) > 0)
            assertEquals("No diagonal close stroke should appear", 0, Color.alpha(bitmap.getPixel(14, 14)))
        }
    }

    @Test fun saveUsesTheBookmarkStateAndOpenRemainsSeparate() {
        render()
        val row = layout()
        compose.runOnIdle {
            row.setSwipeState(SwipeableListItem.STATE_OPEN, Gravity.END, false)
            row.findViewById<MaterialButton>(R.id.reading_save).performClick()
            row.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END, false)
        }
        compose.waitForIdle()
        val save = row.findViewById<MaterialButton>(R.id.reading_save)
        assertEquals(1, saveChanges)
        assertTrue(save.isSelected)
        assertEquals("Remove from Saved: $title", save.contentDescription)
        assertEquals(0, opened)
        compose.runOnIdle {
            row.setSwipeState(SwipeableListItem.STATE_OPEN, Gravity.END, false)
            save.performClick()
            row.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END, false)
        }
        compose.waitForIdle()
        assertEquals(2, saveChanges)
        assertFalse(save.isSelected)
        assertEquals("Save reading: $title", save.contentDescription)
        compose.runOnIdle {
            row.setSwipeState(SwipeableListItem.STATE_OPEN, Gravity.END, false)
            row.findViewById<MaterialButton>(R.id.reading_open).performClick()
        }
        assertEquals(1, opened)
        assertEquals(0, deleted)
    }

    @Test fun longPressShowsACompleteHadithPreviewWithoutOpeningOrDeleting() {
        render()
        onView(withId(R.id.reading_card)).perform(longClick())
        compose.onNodeWithTag("readingDetailsPopup").assertIsDisplayed()
        compose.onNodeWithText(fullText).assertIsDisplayed()
        compose.onNodeWithText("نص عربي").assertIsDisplayed()
        compose.onNodeWithTag("readingDetailsPopup").captureRoboImage(previewFile("hadith-long-press"),
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        assertEquals(0, opened)
        assertEquals(0, deleted)
        pressBack()
        compose.waitForIdle()
        compose.onNodeWithTag("readingDetailsPopup").assertDoesNotExist()
        onView(withId(R.id.reading_card)).check(matches(isDisplayed()))
        assertEquals(0, opened)
    }

    @Test fun duaPreviewNavigatesOnlyWhenTheExplicitOpenActionIsTapped() {
        render("Dua")
        onView(withId(R.id.reading_card)).perform(longClick())
        compose.onNodeWithText(fullText).assertIsDisplayed()
        assertEquals(0, opened)
        compose.onNodeWithText("Open full reading").performClick()
        compose.waitForIdle()
        assertEquals(1, opened)
        assertEquals(0, deleted)
    }
}
