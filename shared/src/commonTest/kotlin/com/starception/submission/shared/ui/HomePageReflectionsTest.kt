package com.starception.submission.shared.ui

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HomePageReflectionsTest {
    @Test fun persistedEvidenceKeepsItsExactDestination() {
        listOf(
            DeenlyKnowledgeTarget.Surah(18),
            DeenlyKnowledgeTarget.FortressDua(12),
            DeenlyKnowledgeTarget.BukhariHadith(25),
            DeenlyKnowledgeTarget.ShamayelBook(3),
        ).forEach { target ->
            val card = DeenlyKnowledgeCard("A reflection", "Source text\nwith vocalization: السَّلَامُ", "Verified source", target)
            assertEquals(card, Json.decodeFromString<DeenlyKnowledgeCard>(Json.encodeToString(card)))
        }
    }

    @Test fun furtherReadingSeparatesTheSourceFromItsDisplayReference() {
        val card = DeenlyKnowledgeCard("A reflection", "Source text", "Surah 107 · Al-Maun", DeenlyKnowledgeTarget.Surah(107))
        assertEquals("Quran" to "Surah 107", homeReadingCitation(card))
        assertEquals("কুরআন" to "সূরা ১০৭", homeReadingCitation(card.copy(sourceText = "বাংলা অনুবাদ")))
        assertEquals("Fortress of the Muslim" to "Chapter 9 · Dua 1", homeReadingCitation(card.copy(
            reference = "Chapter 9 · Dua 1", target = DeenlyKnowledgeTarget.FortressDua(9),
        )))
        assertEquals("Sahih al-Bukhari" to null, homeReadingCitation(card.copy(
            reference = "Local record 615 · Call to Prayers", target = DeenlyKnowledgeTarget.BukhariHadith(615),
        )))
    }

    @Test fun furtherReadingLetsLineWrappingDetermineHowMuchOfAnExcerptFits() {
        val excerpt = "When you prepare for prayer, arrive with care and leave time to listen to the call. " +
            "A short headline should leave room for more of this passage."
        val passage = "The Prophet said: \"$excerpt\""
        assertEquals(excerpt, homeEvidencePreview(passage, maxCharacters = null))
        assertTrue(homeEvidencePreview(passage).endsWith("…"))
    }
}
