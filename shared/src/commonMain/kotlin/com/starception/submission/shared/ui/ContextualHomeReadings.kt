package com.starception.submission.shared.ui

import com.starception.submission.core.model.deenly.PrayerHadithCandidate
import com.starception.submission.feature.quran.QuranData
import com.starception.submission.feature.quran.dailyReading
import com.starception.submission.prayer.model.prayerHadithContext
import com.starception.submission.shared.content.createSharedFortressRepository
import com.starception.submission.shared.hadith.createSharedHadithRepository
import com.starception.submission.shared.ml.DeenlyKnowledgeRuntime
import com.starception.submission.shared.quran.QuranTranslationLanguage
import com.starception.submission.shared.quran.createQuranVerseRepository
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

internal data class HomeReadingContext(val prayer: String?, val timeOfDay: String) {
    fun searchTerms(day: LocalDate, page: Int): List<String> = when (page) {
        0, 1 -> {
            val prayerName = prayer.orEmpty().lowercase()
            val fridayMidday = day.dayOfWeek == DayOfWeek.FRIDAY &&
                (prayerName in setOf("dhuhr", "zuhr") || prayerName.startsWith("jum"))
            val timed = if (fridayMidday) prayerHadithContext(prayer, day).queries
                .filter { it.all { char -> char in ' '..'~' } }
                .map { if (it == "Jumu") "Jumu'ah" else it }
            else listOfNotNull(prayer?.takeIf(String::isNotBlank))
            timed + listOf("salah", "prayer", "prostration")
        }
        2 -> listOf("recitation", "recite", "Quran")
        3 -> listOf("qibla", "Kaaba", "Sacred Mosque", "direction of prayer")
        else -> listOf(timeOfDay, "forgiveness", "mercy", "gratitude", "guidance")
    }
}

internal fun homeReadingPeriod(nowMinute: Int): String = when (nowMinute / 60) {
    in 4..10 -> "morning"
    in 11..15 -> "midday"
    in 16..20 -> "evening"
    else -> "night"
}

internal suspend fun contextualHomeReading(
    day: LocalDate,
    page: Int,
    context: HomeReadingContext,
    kind: HomeReadingKind,
    excluded: Set<DeenlyKnowledgeTarget>,
    modelAvailable: Boolean,
): DeenlyKnowledgeCard? {
    if (page == 2 && kind == HomeReadingKind.Quran) {
        val number = dailyReading(day).number
        if (DeenlyKnowledgeTarget.Surah(number) in excluded) return null
        return generateInsightKnowledgeCard(day, null, emptyMap(), sourceKind = kind, readingSurah = number, generateHeading = false)
    }
    val terms = context.searchTerms(day, page)
    return when (kind) {
        HomeReadingKind.Hadith -> {
            val repository = createSharedHadithRepository()
            val hadiths = terms.firstNotNullOfOrNull { term ->
                repository.searchBukhari(term, limit = 12).filter {
                    DeenlyKnowledgeTarget.BukhariHadith(it.id) !in excluded && it.english.isNotBlank() &&
                        matchesHomeReading(page, term, it.english)
                }.takeIf { it.isNotEmpty() }
            } ?: return null
            val candidates = hadiths.take(5).map {
                PrayerHadithCandidate("sahih_bukhari.db", "Sahih al-Bukhari", it.id, it.english)
            }
            val selected = if (modelAvailable) {
                try {
                    DeenlyKnowledgeRuntime.selectPrayerHadith(
                        "Local date $day. ${context.timeOfDay}. ${homeFeedKnowledgeQuery(page)}. Prayer: ${context.prayer.orEmpty()}.",
                        candidates,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            } else null
            val source = selected ?: candidates[day.toEpochDays().mod(candidates.size)]
            DeenlyKnowledgeCard("Hadith", source.text, "Sahih al-Bukhari · ${source.hadithNumber}",
                DeenlyKnowledgeTarget.BukhariHadith(source.hadithNumber))
        }
        HomeReadingKind.Dua -> {
            val repository = createSharedFortressRepository()
            val matching = terms.firstNotNullOfOrNull { term ->
                repository.searchFortressInvocations(term, limit = 12).filter {
                    DeenlyKnowledgeTarget.FortressDua(it.chapterId) !in excluded && it.translation.isNotBlank() &&
                        matchesHomeReading(page, term, listOf(it.translation, it.description, it.context).joinToString(" "))
                }.distinctBy { it.chapterId }.takeIf { it.isNotEmpty() }
            } ?: return null
            val dua = matching[day.toEpochDays().mod(matching.size)]
            val title = repository.getChapters().firstOrNull { it.id == dua.chapterId }?.title ?: "Dua"
            DeenlyKnowledgeCard(title, dua.translation, "Chapter ${dua.chapterId} · Dua ${dua.position}",
                DeenlyKnowledgeTarget.FortressDua(dua.chapterId))
        }
        HomeReadingKind.Quran -> {
            val verses = createQuranVerseRepository().shortLocalTranslations(QuranTranslationLanguage.English)
                .filterNot { DeenlyKnowledgeTarget.Surah(it.surahNumber) in excluded }
            val matching = terms.firstNotNullOfOrNull { term ->
                verses.filter { matchesHomeReading(page, term, it.text) }
                    .distinctBy { it.surahNumber }.takeIf { it.isNotEmpty() }
            } ?: return null
            val verse = matching[day.toEpochDays().mod(matching.size)]
            val title = QuranData.surahs.firstOrNull { it.number == verse.surahNumber }?.nameEnglish.orEmpty()
            DeenlyKnowledgeCard("Surah $title", verse.text, "Quran ${verse.surahNumber}:${verse.ayahNumber}",
                DeenlyKnowledgeTarget.Surah(verse.surahNumber))
        }
    }
}

internal fun matchesHomeReading(page: Int, term: String, text: String): Boolean {
    if (!Regex("\\b${Regex.escape(term)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) return false
    return when (page) {
        0, 1 -> !Regex("""\b(?:funeral|janazah|burial|pilgrimage|hajj|umrah|outpost)\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(text)
        4 -> Regex("""\b(?:forgiv\w*|mercy|gratitude|thank\w*|guidance|remembr\w*|remember|faith)\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(text)
        else -> true
    }
}
