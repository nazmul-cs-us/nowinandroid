package com.starception.submission.feature.prayertimes

import android.app.Application
import android.text.Layout
import android.widget.TextView
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.withId
import com.starception.submission.R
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
class HomeReadingJustificationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun excerptParagraphIsJustifiedButHeadingAndCitationAreNot() {
        compose.setContent { MaterialTheme {
            MaterialFurtherReadingListItem("A reading heading", "Source collection", "Dua", "Dua 42",
                "A longer source passage flows across several lines without manually inserted spaces or changed words.",
                expanded = false, onExpandedChange = {}, onOpen = {})
        } }
        onView(withId(R.id.reading_excerpt)).check { view, error ->
            if (error != null) throw error
            assertEquals(Layout.JUSTIFICATION_MODE_INTER_WORD, (view as TextView).justificationMode)
        }
        for (id in listOf(R.id.reading_title, R.id.reading_source, R.id.reading_reference)) {
            onView(withId(id)).check { view, error ->
                if (error != null) throw error
                assertEquals(Layout.JUSTIFICATION_MODE_NONE, (view as TextView).justificationMode)
            }
        }
    }

    @Test fun inlinePassageKeepsItsOriginalScriptAndAReusedHeadingResetsAlignment() {
        val inline = mutableStateOf(true)
        val passage = "সালাত ও স্মরণ। اللَّهُمَّ أَعِنِّي عَلَى ذِكْرِكَ وَشُكْرِكَ"
        compose.setContent { MaterialTheme {
            MaterialFurtherReadingListItem("Reading heading", "Source", "Hadith", "Record #42", passage,
                expanded = false, onExpandedChange = {}, onOpen = {}, inlinePassage = passage.takeIf { inline.value })
        } }
        onView(withId(R.id.reading_title)).check { view, error ->
            if (error != null) throw error
            assertEquals(passage, (view as TextView).text.toString())
            assertEquals(Layout.JUSTIFICATION_MODE_INTER_WORD, view.justificationMode)
        }
        compose.runOnIdle { inline.value = false }
        compose.waitForIdle() // Deliver recomposition/AndroidView.update before Espresso reads it.
        onView(withId(R.id.reading_title)).check { view, error ->
            if (error != null) throw error
            assertEquals("Reading heading", (view as TextView).text.toString())
            assertEquals(Layout.JUSTIFICATION_MODE_NONE, view.justificationMode)
        }
    }
}
