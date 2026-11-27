package com.starception.submission.feature.prayertimes

/** Home requires topical evidence in the passage or chapter, independent of general ranking. */
internal enum class HomeRecommendationTopic(
    val queries: List<String>,
    private val evidence: Regex,
    private val unrelated: Regex? = null,
) {
    PRAYER(
        listOf("salah prayer", "adhan", "prostration", "mosque"),
        Regex("""\b(?:salah|salat|prayers?|pray(?:s|ed|ing)?|adh[ae]an|azaan|prostrat\w*|sujud|ruku|mosque|masjid)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:funeral|janazah|burial|pilgrimage|hajj|umrah|ihram|tawaf)\b""", RegexOption.IGNORE_CASE),
    ),
    READING(
        listOf("quran recitation", "recite", "recitation", "revelation"),
        Regex("""\b(?:qur['’]?an|recit\w*|revelation|book of allah|book of god)\b""", RegexOption.IGNORE_CASE),
    ),
    QIBLA(
        listOf("qibla", "kaaba", "sacred mosque", "prayer direction"),
        Regex("""\b(?:qiblah?|ka['’]?a?ba(?:h)?|sacred mosque|sacred house|direction of prayer)\b""", RegexOption.IGNORE_CASE),
    ),
    GUIDANCE(
        listOf("guidance faith", "mercy", "forgiveness"),
        Regex("""\b(?:guidance|guide us|faith|belie\w*|mercy|forgiv\w*)\b""", RegexOption.IGNORE_CASE),
    );

    fun matches(source: GroundedKnowledgeSource): Boolean {
        val text = "${source.topic} ${source.sourceText}"
        return evidence.containsMatchIn(text) && unrelated?.containsMatchIn(text) != true
    }

    companion object {
        fun forPage(page: Int): HomeRecommendationTopic = when (page) {
            2 -> READING
            3 -> QIBLA
            4 -> GUIDANCE
            else -> PRAYER
        }
    }
}
