package com.starception.submission.feature.prayertimes

import android.app.Application
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.withId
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

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp-mdpi", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadingContextualOverflowTest {
    @get:Rule val compose = createComposeRule()
    private var opens = 0
    private fun render(): ReadingSwipeListLayout {
        compose.setContent { MaterialTheme {
            MaterialFurtherReadingListItem("A readable passage", "Source", "Hadith", "Record #42",
                "The complete preview keeps its full width while the contextual action comes and goes.",
                expanded = false, onExpandedChange = {}, onOpen = { opens++ })
        } }
        lateinit var row: ReadingSwipeListLayout
        onView(withId(R.id.reading_card)).check { view, error ->
            if (error != null) throw error
            row = view.parent as ReadingSwipeListLayout
        }
        return row
    }
    private fun touch(row: View, action: Int) {
        val time = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(time, time, action, row.width / 2f, row.height / 2f, 0)
        row.dispatchTouchEvent(event); event.recycle()
    }
    private fun advance(ms: Long) {
        compose.runOnIdle { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)) }
        compose.waitForIdle()
    }

    @Test fun pressSlidesOverflowInWithoutChangingPassageWidthOrRowHeight() {
        val row = render(); val menu = row.findViewById<View>(R.id.reading_end)
        val passage = row.findViewById<View>(R.id.reading_title)
        val width = passage.width; val height = row.height
        assertEquals(View.GONE, menu.visibility)
        compose.runOnIdle { touch(row, MotionEvent.ACTION_DOWN) }
        advance(200)
        assertEquals(View.VISIBLE, menu.visibility)
        assertEquals(0f, menu.translationX, .1f)
        assertEquals(width, passage.width)
        assertEquals(height, row.height)
        assertEquals(0, opens)
        compose.runOnIdle { touch(row, MotionEvent.ACTION_CANCEL) }
        advance(3500)
        assertEquals(View.GONE, menu.visibility)
        assertEquals(width, passage.width)
        assertEquals(height, row.height)
    }

    @Test fun ordinaryTapStillOpensTheReadingExactlyOnce() {
        val row = render()
        compose.runOnIdle { touch(row, MotionEvent.ACTION_DOWN); touch(row, MotionEvent.ACTION_UP) }
        // View posts performClick after ACTION_UP; don't assert before the
        // native UI queue has delivered that click.
        advance(200)
        assertEquals(1, opens)
    }

    @Test fun firstTapAtTheTrailingEdgeExposesTheMenuWithoutNavigating() {
        val row = render()
        compose.runOnIdle {
            val t = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(t, t, action, row.width - 8f, row.height / 2f, 0)
                row.dispatchTouchEvent(event); event.recycle()
            }
        }
        advance(200)
        assertEquals(0, opens)
        assertEquals(View.VISIBLE, row.findViewById<View>(R.id.reading_end).visibility)
    }

    @Test fun keyboardFocusExposesTheSameActionWithoutWaitingForTouch() {
        val row = render(); val card = row.findViewById<View>(R.id.reading_card)
        // Keyboard focus is not requestable on this non-touch-focusable card
        // while the test window is still in touch mode.
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.runOnIdle {
            // Robolectric's window-session stub doesn't propagate that request
            // back to the already attached root. Deliver the same local mode
            // transition that ViewRootImpl performs for a hardware key event.
            val root = org.robolectric.util.ReflectionHelpers.callInstanceMethod<Any>(card, "getViewRootImpl")
            org.robolectric.util.ReflectionHelpers.callInstanceMethod<Boolean>(root, "ensureTouchModeLocally",
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(java.lang.Boolean.TYPE, false))
            assertFalse(card.isInTouchMode)
            val parents = generateSequence(card.parent) { it.parent }.filterIsInstance<android.view.ViewGroup>()
                .joinToString { "${it.javaClass.simpleName}:${it.descendantFocusability}" }
            assertTrue("focusable=${card.isFocusable} touchFocusable=${card.isFocusableInTouchMode} touchMode=${card.isInTouchMode} shown=${card.isShown} parents=$parents", card.requestFocus())
        }
        advance(200)
        assertEquals(View.VISIBLE, row.findViewById<View>(R.id.reading_end).visibility)
        assertEquals(0, opens)
    }
}
