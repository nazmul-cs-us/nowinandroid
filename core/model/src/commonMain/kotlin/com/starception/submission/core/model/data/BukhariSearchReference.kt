package com.starception.submission.core.model.data

/**
 * Published references do not share the app's row numbering. See docs/HADITH_SOURCE_INTEGRITY.md.
 * Check the entire Arabic narration, including the chain, before presenting a citation.
 */
object BukhariSearchReference {
    const val localId = 6069
    const val title = "Sayyid al-Istighfar"
    const val citation = "Sahih al-Bukhari 6306"

    // AhmedBaset/hadith-json v1.2.0, verified against hadith-api/1/ara-bukhari/6306.
    // This comparison key is never displayed or substituted for the installed text.
    private const val arabicLetters =
            "حدثناأبومعمرحدثناعبدالوارثحدثناالحسينحدثناعبداللهبنبريدةعنبشيربن" +
                "كعبالعدويقالحدثنيشدادبنأوسرضىاللهعنهعنالنبيصلىاللهعليهوسلمسيدالا" +
                "ستغفارأنتقولاللهمأنتربيلاإلهإلاأنتخلقتنيوأناعبدكوأناعلىعهدكووعدك" +
                "مااستطعتأعوذبكمنشرماصنعتأبوءلكبنعمتكعلىوأبوءلكبذنبيفاغفرليفإنهلا" +
                "يغفرالذنوبإلاأنتقالومنقالهامنالنهارموقنابهافماتمنيومهقبلأنيمسيفه" +
                "ومنأهلالجنةومنقالهامنالليلوهوموقنبهافماتقبلأنيصبحفهومنأهلالجنة"

    fun verifies(id: Int, arabic: String): Boolean =
        id == localId && arabic.filter { it.isLetter() && it != 'ـ' } == arabicLetters

    private val name = Regex("sayy?[ie]d(?:al|ul|il|u|el)?istigh?fa{1,2}r")
    private val chapterName = Regex("afdal(?:al)?istigh?fa{1,2}r")
    private val reference = Regex("(?:(?:sahih)?(?:al)?bukh?ari)?(?:hadith|hadis|hadeeth)?(?:no|number)?6306")
    private val chapterAliases = setOf("istigfar", "istighfar")

    fun matchesQuery(query: String): Boolean {
        val key = query.lowercase().filter { it.isLetterOrDigit() && it != 'ـ' }
            .replace('ā', 'a').replace('ī', 'i')
        val normalizedArabic = key
            .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
            .replace('ى', 'ي')
        return name.matches(key) || chapterName.matches(key) || key in chapterAliases ||
            reference.matches(key) || normalizedArabic in setOf("سيدالاستغفار", "افضلالاستغفار")
    }
}
