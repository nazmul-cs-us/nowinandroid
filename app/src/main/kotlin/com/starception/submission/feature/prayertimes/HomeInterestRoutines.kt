package com.starception.submission.feature.prayertimes

import com.starception.submission.core.duadatabase.Dua
import com.starception.submission.prayer.model.DayPrayerTimes
import java.text.Normalizer

/** Discovery windows, not rulings about when a remembrance is valid or obligatory. */
internal enum class HomeInterestRoutine(val title: String, val chapterId: Int) {
    MORNING("Morning remembrance", 27),
    EVENING("Evening remembrance", 27),
    BEDTIME("Duas before sleep", 28);

    fun accepts(dua: Dua): Boolean {
        if (dua.chapterId != chapterId) return false
        if (this == BEDTIME) return true
        // A chapter can contain separate morning/evening wordings. Never rewrite
        // the Arabic or silently recommend the morning-only form in the evening.
        val arabic = Normalizer.normalize(dua.arabic.orEmpty(), Normalizer.Form.NFD).filterNot {
            val type = Character.getType(it)
            type == Character.NON_SPACING_MARK.toInt() || type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
        }
        val text = dua.translation.orEmpty().lowercase()
        val morning = "اصبح" in arabic || listOf("entered a new day", "entered a new morning", "this morning").any(text::contains)
        val evening = "امسي" in arabic || listOf("entered a new evening", "ended another day", "this evening", "tonight").any(text::contains)
        return when (this) {
            MORNING -> !evening || morning
            EVENING -> !morning || evening
            BEDTIME -> true
        }
    }
}

/** Minute-of-day values from the same calculated local timetable displayed on Home. */
internal data class HomeRoutinePrayerSchedule(
    val fajr: Int, val sunrise: Int, val dhuhr: Int, val asr: Int, val maghrib: Int, val isha: Int,
) {
    private val times get() = listOf(fajr, sunrise, dhuhr, asr, maghrib, isha)
    private fun sinceFajr(minute: Int) = Math.floorMod(minute - fajr, 1440)
    val valid: Boolean get() = times.all { it in 0..1439 } &&
        times.map(::sinceFajr).zipWithNext().all { (a, b) -> a < b }

    fun routineAt(minute: Int): HomeInterestRoutine? {
        require(valid && minute in 0..1439)
        val offset = sinceFajr(minute)
        return when {
            offset < minOf(sinceFajr(sunrise) + 120, sinceFajr(dhuhr)) -> HomeInterestRoutine.MORNING
            offset >= sinceFajr(isha) -> HomeInterestRoutine.BEDTIME
            offset >= sinceFajr(asr) -> HomeInterestRoutine.EVENING
            else -> null
        }
    }
}

internal fun DayPrayerTimes.homeRoutineSchedule(): HomeRoutinePrayerSchedule {
    fun java.time.LocalTime.minuteOfDay() = hour * 60 + minute
    return HomeRoutinePrayerSchedule(fajr.minuteOfDay(), sunrise.minuteOfDay(), dhuhr.minuteOfDay(),
        asr.minuteOfDay(), maghrib.minuteOfDay(), isha.minuteOfDay())
}

internal val NowNudgeKnowledgeRankingContext.interestRoutine: HomeInterestRoutine?
    get() {
        if (nowMinute !in 0..1439) return null
        routinePrayerSchedule?.takeIf { it.valid }?.let { return it.routineAt(nowMinute) }
        // Missing/invalid calculations must not block locally available content.
        // An upcoming Fajr alone does NOT turn the hours before dawn into morning.
        return when (currentPrayer?.trim()?.lowercase()) {
            "fajr" -> HomeInterestRoutine.MORNING
            "maghrib" -> HomeInterestRoutine.EVENING
            "isha" -> HomeInterestRoutine.BEDTIME
            else -> when (nowMinute / 60) {
                in 5..10 -> HomeInterestRoutine.MORNING
                in 16..20 -> HomeInterestRoutine.EVENING
                in 21..23, in 0..4 -> HomeInterestRoutine.BEDTIME
                else -> null
            }
        }
    }

internal fun NowNudgeKnowledgeCandidate.isCurrentInterestRoutine(context: NowNudgeKnowledgeRankingContext): Boolean {
    val dua = (target as? NowNudgeKnowledgeTarget.FortressDua)?.dua ?: return interestRoutine == null
    if (interestRoutine == null && dua.chapterId !in setOf(27, 28)) return true
    val active = context.interestRoutine ?: return false
    return (interestRoutine == null || interestRoutine == active) && active.accepts(dua)
}

/** Reuse the same records opened from Interests; do not manufacture topic or audio identities. */
internal fun Dua.asGroundedInterestSource(): GroundedKnowledgeSource? {
    val text = translation?.takeIf(String::isEnglishGroundedText) ?: return null
    return GroundedKnowledgeSource("fortress-dua-$id", "fortress_of_the_muslim",
        "Fortress of the Muslim, $chapterTitle", chapterTitle, text, NowNudgeKnowledgeTarget.FortressDua(this))
}

internal fun timelyDuaEligible(source: GroundedKnowledgeSource, context: NowNudgeKnowledgeRankingContext): Boolean {
    val dua = (source.target as? NowNudgeKnowledgeTarget.FortressDua)?.dua ?: return true
    return dua.chapterId !in setOf(27, 28) || context.interestRoutine?.accepts(dua) == true
}

internal fun homeFeaturedReading(
    page: Int,
    candidates: Map<Int, NowNudgeKnowledgeCandidate>,
    routine: HomeInterestRoutine?,
): NowNudgeKnowledgeCandidate? = candidates[homeRecommendationSlot(page, homeFeaturedRecommendationKind(page, routine))]
    ?: candidates[homeRecommendationSlot(page, homeFeaturedRecommendationKind(page))]
    ?: candidates[page]
