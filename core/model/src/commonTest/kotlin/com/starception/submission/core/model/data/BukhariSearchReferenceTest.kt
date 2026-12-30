package com.starception.submission.core.model.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BukhariSearchReferenceTest {
    @Test fun findsTheNamedSupplicationAndItsPublishedReference() {
        for (query in listOf(
            "Sayyid al-Istighfar", "sayyidul istighfar", "SAYYID AL‑ISTIGHFĀR",
            "سَيِّدُ الِاسْتِغْفَارِ", "Afdal Al-Istighfar", "Afdal Istighfār",
            "أَفْضَلِ الاِسْتِغْفَارِ", "istigfar", "istighfar",
            "Sahih al-Bukhari 6306", "Bukhari:6306", "6306",
        )) assertTrue(BukhariSearchReference.matchesQuery(query), query)
        for (query in listOf("Muslim 6306", "Bukhari 6307", "Local record 6306")) {
            assertFalse(BukhariSearchReference.matchesQuery(query), query)
        }
    }

    @Test fun rejectsDifferentTextOrAnEqualNumberedLocalRow() {
        val arabic = "حَدَّثَنَا أَبُو مَعْمَرٍ، حَدَّثَنَا عَبْدُ الْوَارِثِ، حَدَّثَنَا الْحُسَيْنُ، حَدَّثَنَا عَبْدُ اللَّهِ بْنُ بُرَيْدَةَ، عَنْ بُشَيْرِ بْنِ كَعْبٍ الْعَدَوِيِّ، قَالَ حَدَّثَنِي شَدَّادُ بْنُ أَوْسٍ ـ رضى الله عنه ـ عَنِ النَّبِيِّ صلى الله عليه وسلم ‏\"‏ سَيِّدُ الاِسْتِغْفَارِ أَنْ تَقُولَ اللَّهُمَّ أَنْتَ رَبِّي، لاَ إِلَهَ إِلاَّ أَنْتَ، خَلَقْتَنِي وَأَنَا عَبْدُكَ، وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ، أَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ، أَبُوءُ لَكَ بِنِعْمَتِكَ عَلَىَّ وَأَبُوءُ لَكَ بِذَنْبِي، فَاغْفِرْ لِي، فَإِنَّهُ لاَ يَغْفِرُ الذُّنُوبَ إِلاَّ أَنْتَ ‏\"‏‏.‏ قَالَ ‏\"‏ وَمَنْ قَالَهَا مِنَ النَّهَارِ مُوقِنًا بِهَا، فَمَاتَ مِنْ يَوْمِهِ قَبْلَ أَنْ يُمْسِيَ، فَهُوَ مِنْ أَهْلِ الْجَنَّةِ، وَمَنْ قَالَهَا مِنَ اللَّيْلِ وَهْوَ مُوقِنٌ بِهَا، فَمَاتَ قَبْلَ أَنْ يُصْبِحَ، فَهْوَ مِنْ أَهْلِ الْجَنَّةِ ‏\"‏‏.‏"
        assertTrue(BukhariSearchReference.verifies(6069, arabic))
        assertFalse(BukhariSearchReference.verifies(6306, arabic))
        assertFalse(BukhariSearchReference.verifies(6069, arabic + " ا"))
        assertFalse(BukhariSearchReference.verifies(6069, ""))
    }
}
