package com.starception.submission.shared.ml

import kotlin.test.*
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain

@OptIn(ExperimentalCoroutinesApi::class)
class HomeKnowledgeHeadingTest {
    @BeforeTest fun installMainDispatcher() { Dispatchers.setMain(StandardTestDispatcher()) }
    @AfterTest fun restoreMainDispatcher() { Dispatchers.resetMain() }
    @Test fun headingsUseTheAnswerArtifactAndKeepContextForAllTimes() = runTest {
        val previous = DeenlyKnowledgeRuntime.service
        try {
            for (time in listOf("morning", "midday", "evening", "night", "before Fajr", "midnight")) {
                val teaching = "Remember Allah with gratitude in the $time."
                var called = false
                DeenlyKnowledgeRuntime.service = object : DeenlyKnowledgeService {
                    override fun modelPathForTask(task: String) = if (task == "answer") "verified-knowledge-v3" else null
                    override fun run(modelPath: String, task: String, systemPrompt: String, userPrompt: String, onComplete: (String?) -> Unit) {
                        called = true
                        assertEquals("answer", task)
                        assertEquals("verified-knowledge-v3", modelPath)
                        assertTrue(userPrompt.contains("App situation: $time"))
                        assertTrue(userPrompt.contains(teaching))
                        onComplete("""{"contentType":"answer","answer":"$teaching","evidence":"$teaching"}""")
                    }
                }
                val source = "Narrated a chain of narrators with biographical details. ".repeat(30) + teaching
                assertEquals(teaching, DeenlyKnowledgeRuntime.generateKnowledgeTitle("Collection", "Reference", "Gratitude", time, source))
                assertTrue(called)
            }
        } finally { DeenlyKnowledgeRuntime.service = previous }
    }
    @Test fun aHeadingCannotInventEvidenceOrSupplyOnlyAnOldTitleSchema() {
        val source = "Remember Allah with gratitude."
        assertNull(DeenlyKnowledgeRuntime.parseGroundedHeading("""{"contentType":"knowledge","title":"Invented heading"}""", source))
        assertNull(DeenlyKnowledgeRuntime.parseGroundedHeading("""{"contentType":"answer","answer":"Invented teaching","evidence":"Invented teaching"}""", source))
        assertEquals(source, DeenlyKnowledgeRuntime.parseGroundedHeading("""{"contentType":"answer","answer":"$source","evidence":"$source"}""", source))
    }
}
