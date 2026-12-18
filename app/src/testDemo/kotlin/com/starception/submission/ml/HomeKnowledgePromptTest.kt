package com.starception.submission.ml

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class HomeKnowledgePromptTest {
    @Test fun answerPromptIncludesSituationAtEveryTimeBoundary() {
        val model = DeenlyKnowledgeModel(ApplicationProvider.getApplicationContext())
        for (time in listOf("morning", "midday", "evening", "night", "before Fajr", "after Isha", "midnight")) {
            val source = DeenlySourceEnvelope("Source", "Reference", "Teaching", "Local situation: $time",
                "What is the teaching?", "An unchanged source passage.", "unused")
            val prompt = model.run { source.toPrompt(DeenlyKnowledgeTask.ANSWER) }
            assertTrue(prompt.contains("App situation: Local situation: $time"))
            assertTrue(prompt.endsWith("An unchanged source passage."))
        }
    }
    @Test fun passageSelectionCannotBypassTheOriginalChecksum() = runBlocking {
        val model = DeenlyKnowledgeModel(ApplicationProvider.getApplicationContext())
        val source = DeenlySourceEnvelope("Source", "Reference", "Teaching", sourceText = "Tampered source.", sourceTextSha256 = "bad")
        assertNull(model.generate(DeenlyKnowledgeTask.KNOWLEDGE, source))
    }
}
