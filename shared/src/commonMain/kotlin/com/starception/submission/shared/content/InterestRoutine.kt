package com.starception.submission.shared.content

import com.starception.submission.shared.SharedPrayerDay

/** Recommendation discovery periods, not religious rulings about adhkar validity. */
@kotlinx.serialization.Serializable
enum class InterestRoutine(val title: String, val chapter: Int) {
    MORNING("Morning remembrance", 27), EVENING("Evening remembrance", 27), BEDTIME("Duas before sleep", 28);
    fun accepts(invocation: FortressInvocation): Boolean = accepts(invocation.chapterId, invocation.arabic, invocation.translation)
    fun accepts(chapterId: Int, arabicText: String, translation: String): Boolean {
        if (chapterId != chapter) return false
        if (this == BEDTIME) return true
        val arabic = arabicText.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
            .filterNot { it.category in setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK, CharCategory.ENCLOSING_MARK) }
        val text = translation.lowercase()
        val morning = "اصبح" in arabic || listOf("entered a new day", "entered a new morning", "this morning").any(text::contains)
        val evening = "امسي" in arabic || listOf("entered a new evening", "ended another day", "this evening", "tonight").any(text::contains)
        return if (this == MORNING) !evening || morning else !morning || evening
    }
}

data class RoutinePrayerSchedule(val fajr: Int, val sunrise: Int, val dhuhr: Int, val asr: Int, val maghrib: Int, val isha: Int) {
    private fun offset(minute: Int) = (minute - fajr).mod(1440)
    val valid get() = listOf(fajr, sunrise, dhuhr, asr, maghrib, isha).let { times ->
        times.all { it in 0..1439 } && times.map(::offset).zipWithNext().all { (a, b) -> a < b }
    }
    fun at(minute: Int): InterestRoutine? {
        require(valid && minute in 0..1439)
        val now = offset(minute)
        return when {
            now < minOf(offset(sunrise) + 120, offset(dhuhr)) -> InterestRoutine.MORNING
            now >= offset(isha) -> InterestRoutine.BEDTIME
            now >= offset(asr) -> InterestRoutine.EVENING
            else -> null
        }
    }
}

fun SharedPrayerDay.interestRoutine(): InterestRoutine? {
    if (nowMinute !in 0..1439) return null
    fun minute(name: String) = slots.firstOrNull { it.name.equals(name, true) }?.let { it.hour * 60 + it.minute }
    val values = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha").map(::minute)
    if (values.all { it != null }) {
        val t = values.filterNotNull()
        val schedule = RoutinePrayerSchedule(t[0], t[1], t[2], t[3], t[4], t[5])
        if (schedule.valid) return schedule.at(nowMinute)
    }
    return when (currentPrayer?.lowercase()) {
        "fajr" -> InterestRoutine.MORNING
        "maghrib" -> InterestRoutine.EVENING
        "isha" -> InterestRoutine.BEDTIME
        else -> when (nowMinute / 60) {
            in 5..10 -> InterestRoutine.MORNING
            in 16..20 -> InterestRoutine.EVENING
            in 21..23, in 0..4 -> InterestRoutine.BEDTIME
            else -> null
        }
    }
}
