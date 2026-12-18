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

    fun matchesNow(source: GroundedKnowledgeSource, date: LocalDate, context: NowNudgeKnowledgeRankingContext): Boolean {
        if (!matches(source)) return false
        val text = "${source.topic} ${source.sourceText}".lowercase().replace('’', '\'')
        if (this == PRAYER && date.dayOfWeek != DayOfWeek.FRIDAY &&
            listOf("friday", "jumu'ah", "jummah").any { containsWordBoundary(text, it) } &&
            listOf("daily", "every day", "five prayers").none { containsWordBoundary(text, it) }) return false
        if (this != GUIDANCE) return true
        val groups = mapOf("morning" to listOf("morning", "dawn", "sunrise"),
            "midday" to listOf("midday", "noon"), "evening" to listOf("evening", "sunset"),
            "night" to listOf("night", "sleep", "bedtime"))
        val mentioned = groups.filterValues { terms -> terms.any { containsWordBoundary(text, it) } }.keys
        return mentioned.isEmpty() || context.homeReadingTime in mentioned
    }

    fun contextualQueries(date: LocalDate, context: NowNudgeKnowledgeRankingContext): List<String> = when (this) {
        PRAYER -> when (val prayer = context.homePrayerName) {
            "jummah" -> fridayPrayerQueries
            "dhuhr", "zuhr" -> if (date.dayOfWeek == DayOfWeek.FRIDAY) fridayPrayerQueries + prayer else listOf(prayer)
            "fajr", "asr", "maghrib", "isha" -> listOf(prayer)
            else -> emptyList()
        }
        GUIDANCE -> when (context.homeReadingTime) {
            "morning" -> listOf("morning", "dawn")
            "midday" -> listOf("midday", "noon")
            "evening" -> listOf("evening", "sunset")
            else -> listOf("night", "sleep")
        }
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
    get() {
        routinePrayerSchedule?.takeIf { it.valid && nowMinute in 0..1439 }?.let { schedule ->
            return when (schedule.routineAt(nowMinute)) {
                HomeInterestRoutine.MORNING -> "morning"
                HomeInterestRoutine.EVENING -> "evening"
                HomeInterestRoutine.BEDTIME -> "night"
                null -> "midday"
            }
        }
        when (currentPrayer?.lowercase()) {
            "fajr" -> return "morning"
            "dhuhr", "zuhr", "jumuah", "jumu'ah", "jummah" -> return "midday"
            "asr", "maghrib" -> return "evening"
            "isha" -> return "night"
        }
        return when (nowMinute / 60) {
        in 4..10 -> "morning"
        in 11..15 -> "midday"
        in 16..20 -> "evening"
        else -> "night"
        }
    }
