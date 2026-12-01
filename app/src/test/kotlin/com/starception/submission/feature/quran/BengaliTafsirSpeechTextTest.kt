package com.starception.submission.feature.quran

import org.junit.Assert.*
import org.junit.Test

class BengaliTafsirSpeechTextTest {
    @Test fun companionAbbreviationUsesTheRequestedSpokenPhrase() {
        for (name in listOf("আবু হুরাইরা", "উমর")) {
            assertEquals("$name রাদিয়াল্লাহু আনহু বলেন।",
                normalizeTafsirSpeechText("$name (রাঃ) বলেন।", "bn"))
        }
    }
    @Test fun companionMercyPropheticAndPeaceAbbreviationsHaveDifferentExpansions() {
        assertEquals("রাদিয়াল্লাহু আনহু", normalizeTafsirSpeechText("(রাঃ)", "bn"))
        assertEquals("রহমাতুল্লাহি আলাইহি", normalizeTafsirSpeechText("(রঃ)", "bn"))
        assertEquals("রহমাতুল্লাহি আলাইহি", normalizeTafsirSpeechText("(রহঃ)", "bn"))
        assertEquals("সাল্লাল্লাহু আলাইহি ওয়া সাল্লাম", normalizeTafsirSpeechText("(সঃ)", "bn"))
        assertEquals("সাল্লাল্লাহু আলাইহি ওয়া সাল্লাম", normalizeTafsirSpeechText("(সাঃ)", "bn"))
        assertEquals("আলাইহিস সালাম", normalizeTafsirSpeechText("(আঃ)", "bn"))
    }
    @Test fun punctuationAndSpacingVariantsAndRegionalBengaliAreHandled() {
        for (token in listOf("(রা.)", "(রা:)", "( রাঃ )", "(রা .)"))
            assertEquals("রাদিয়াল্লাহু আনহু", normalizeTafsirSpeechText(token, "bn-BD"))
        assertEquals("রাদিয়াল্লাহু আনহু", normalizeTafsirSpeechText("(র.)", "bn_IN"))
        assertEquals("হযরত রাদিয়াল্লাহু আনহু বলেন।", normalizeTafsirSpeechText("হযরত(রাঃ)বলেন।", "bn"))
        for (token in listOf("(সা.)", "(স.)", "(সা:)"))
            assertEquals("সাল্লাল্লাহু আলাইহি ওয়া সাল্লাম", normalizeTafsirSpeechText(token, "bn"))
        assertEquals("আলাইহিস সালাম", normalizeTafsirSpeechText("(আ.)", "bn"))
        assertEquals("রহমাতুল্লাহি আলাইহি", normalizeTafsirSpeechText("(রহ.)", "bn"))
    }
    @Test fun honorificsInsideLargerParenthesesAreExpandedWithoutRemovingTheirWords() {
        assertEquals("(হে নবী সাল্লাল্লাহু আলাইহি ওয়া সাল্লাম!)",
            normalizeTafsirSpeechText("(হে নবী সঃ!)", "bn"))
        assertEquals("ইবনে কাসীর রহমাতুল্লাহি আলাইহি বলেছেন।", normalizeTafsirSpeechText("ইবনে কাসীর রঃ বলেছেন।", "bn"))
    }
    @Test fun ordinaryWordsInitialsVerseReferencesAndMissingArabicPlaceholdersArePreserved() {
        val text = "তারা। রাগ। ধারা: আলোচনা। র. ক. নাম। (২:২৫৫) (আরবি) (আরবী)"
        assertEquals(text, normalizeTafsirSpeechText(text, "bn"))
    }
    @Test fun bengaliHonorificsAreNotExpandedInOtherLanguages() {
        val text = "A quotation (রাঃ), ﷺ, رضي الله عنه."
        assertEquals(text, normalizeTafsirSpeechText(text, "en"))
        assertEquals(text, normalizeTafsirSpeechText(text, "ar"))
    }
    @Test fun expansionIsIdempotentAndAlsoHandlesHonorificSymbols() {
        val text = normalizeTafsirSpeechText("নবী ﷺ ও সাহাবী ؓ", "bn")
        assertEquals(text, normalizeTafsirSpeechText(text, "bn"))
        assertTrue(text.contains("সাল্লাল্লাহু আলাইহি ওয়া সাল্লাম"))
        assertTrue(text.contains("রাদিয়াল্লাহু আনহু"))
    }
    @Test fun alreadyWrittenFullHonorificsAndTheirPronounsArePreserved() {
        val text = "আয়েশা (রাদিয়াল্লাহু আনহা), সাহাবিগণ (রাদিয়াল্লাহু আনহুম), নবী (সাল্লাল্লাহু আলাইহি ওয়া সাল্লাম)।"
        assertEquals(text, normalizeTafsirSpeechText(text, "bn"))
    }

    @Test fun decorativeDividersAreRemovedWithoutChangingWordsOrReferences() {
        val source = "সূরাটি নাযিল হয়েছে।\n\n-----------------------\n\nতিনি অবগত---যখন তিনি সৃষ্টি করেন।\n\n____________________\n\n[সূরা ত্বা-হা: ১০৫-১০৭]"
        val spoken = normalizeTafsirSpeechText(source, "bn")
        assertEquals("সূরাটি নাযিল হয়েছে।\n\nতিনি অবগত যখন তিনি সৃষ্টি করেন।\n\n[সূরা ত্বা-হা: ১০৫-১০৭]", spoken)
        assertEquals(spoken, normalizeTafsirSpeechText(spoken, "bn"))
        assertEquals("﴾قۤ﴿ «Къаф» — это одна буква.", normalizeTafsirSpeechText(
            "--------------\n﴾قۤ﴿ «Къаф» — это одна буква.", "ru",
        ))
        assertEquals("«مَنْ صَدَقَ»\n«نَجَا»", normalizeTafsirSpeechText("«مَنْ صَدَقَ» *** «نَجَا»", "ur"))
        assertEquals("", normalizeTafsirSpeechText("----\n_______\n* * *", "en"))
    }

    @Test fun pairedFootnoteNumbersAreSilentAndNotesAndQuotationsAreRetained() {
        val source = "রাতে সালাতে দাঁড়ান [১] , কিছু অংশ ছাড়া। [২:২৫৫]\n\n" +
            "[১] এখানে বলা হয়েছে: مَـــنْ مَـــاتَ। [আবু দাউদ: ১৩০৪]"
        assertEquals(
            "রাতে সালাতে দাঁড়ান, কিছু অংশ ছাড়া। [২:২৫৫]\n\nএখানে বলা হয়েছে: مَـــنْ مَـــاتَ। [আবু দাউদ: ১৩০৪]",
            normalizeTafsirSpeechText(source, "bn"),
        )
        assertEquals("[9] An unmatched note.", normalizeTafsirSpeechText("[9] An unmatched note.", "en"))
    }

}
