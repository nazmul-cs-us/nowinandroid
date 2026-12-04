package com.starception.submission.feature.prayertimes

import java.time.DayOfWeek
import java.time.LocalDate

/** Home requires topical evidence in the passage or chapter, independent of general ranking. */
internal enum class HomeRecommendationTopic(
    val queries: List<String>,
    private val evidence: Regex,
    private val unrelated: Regex? = null,
) {
    PRAYER(
        listOf("salah prayer", "adhan", "prostration", "mosque"),
        Regex("""\b(?:salah|salat|prayers?|pray(?:s|ed|ing)?|adh[ae]an|azaan|prostrat\w*|sujud|ruku|mosque|masjid|jumu['’]?ah|jummah)\b""", RegexOption.IGNORE_CASE),
        Regex(
            """\b(?:funeral|janazah|burial|pilgrimage|hajj|umrah|ihram|tawaf)\b|""" +
                // Salah is also a place name in the frontier-outpost narration.
                """\b(?:frontier\s+post|outpost|town|village)\b[^.!?\n]{0,55}\b(?:be|of|called|named)\s+salah\b""",
            RegexOption.IGNORE_CASE,
        ),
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
        return evidence.containsMatchIn(text) && !excludes(text)
    }

    fun excludes(text: String): Boolean = unrelated?.containsMatchIn(text) == true

    fun contextualQueries(date: LocalDate, context: NowNudgeKnowledgeRankingContext): List<String> = when (this) {
        PRAYER -> when (val prayer = context.homePrayerName) {
            "jummah" -> fridayPrayerQueries
            "dhuhr", "zuhr" -> if (date.dayOfWeek == DayOfWeek.FRIDAY) fridayPrayerQueries + prayer else listOf(prayer)
            "fajr", "asr", "maghrib", "isha" -> listOf(prayer)
            else -> emptyList()
        }
        GUIDANCE -> listOf(context.homeReadingTime)
        READING, QIBLA -> emptyList()
    }

    companion object {
        private val fridayPrayerQueries = listOf("friday", "jumu'ah", "jummah")

        fun forPage(page: Int): HomeRecommendationTopic = when (page) {
            2 -> READING
            3 -> QIBLA
            4 -> GUIDANCE
            else -> PRAYER
        }
    }
}

internal val NowNudgeKnowledgeRankingContext.homePrayerName: String?
    get() = (currentPrayer ?: nextPrayer)?.trim()?.lowercase()?.let { name ->
        if (name.replace("'", "").replace("’", "") in setOf("jumuah", "jummah")) "jummah" else name
    }

internal val NowNudgeKnowledgeRankingContext.homeReadingTime: String
    get() = when (nowMinute / 60) {
        in 4..10 -> "morning"
        in 11..15 -> "midday"
        in 16..20 -> "evening"
        else -> "night"
    }
