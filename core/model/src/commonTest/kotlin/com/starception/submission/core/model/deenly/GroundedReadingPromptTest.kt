package com.starception.submission.core.model.deenly

import kotlin.test.*

class GroundedReadingPromptTest {
    @Test fun relevantEvidenceBeyondTheOpeningIsAvailableForEveryTimeWindow() {
        for (time in listOf("morning", "midday", "evening", "night")) {
            val teaching = "Remember Allah with gratitude in the $time and seek forgiveness."
            val source = "Narrated a chain of narrators with biographical details. ".repeat(35) + teaching
            val window = groundedPromptWindow(source, "Which teaching is relevant?", "Time of day: $time")
            assertTrue(window.contains(teaching), time)
            assertTrue(window.length <= 600)
            assertTrue(source.contains(window))
        }
    }
    @Test fun shortSourcesAndOriginalScriptAreNotRewritten() {
        val source = "সালাত ও স্মরণ। اللَّهُمَّ أَعِنِّي عَلَى ذِكْرِكَ"
        assertEquals(source, groundedPromptWindow(source, null, "night"))
    }
    @Test fun onlySuppliedCandidateAliasesCanResolveToCanonicalSourceIds() {
        val choices = listOf(GroundedReadingChoice("verified-a", "A", "Mercy", "A source about mercy."),
            GroundedReadingChoice("verified-b", "B", "Prayer", "A source about prayer."))
        assertEquals("verified-b", GroundedReadingChoices.selected("reading_choice_2", choices))
        for (invalid in listOf(null, "verified-b", "reading_choice_4", "Choose reading_choice_2", "invented")) {
            assertNull(GroundedReadingChoices.selected(invalid, choices))
        }
    }
}
