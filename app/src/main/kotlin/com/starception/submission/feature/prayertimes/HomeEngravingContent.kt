package com.starception.submission.feature.prayertimes

import java.text.BreakIterator
import java.util.Locale
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.starception.submission.core.qurandatabase.readLocalQuranVerses
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Only use a prepared, source-grounded heading, never a collection/chapter category. */
internal fun homeEngravingHeading(candidate: NowNudgeKnowledgeCandidate?): String? {
    if (candidate?.modelGenerated != true) return null
    return candidate.nudge.label.trim().takeIf {
        it.length in 6..64 && !it.contains('\n') && !it.endsWith('?') &&
            !it.equals(candidate.topic.trim(), ignoreCase = true) &&
            !it.equals(candidate.collection.trim(), ignoreCase = true)
    }
}

@Composable
internal fun rememberHomeReadingEngraving(surah: Int, language: String, isScrolling: () -> Boolean): HomeCoverSkyDetail? =
    key(surah, language) {
        val context = LocalContext.current.applicationContext
        val latestScrolling by rememberUpdatedState(isScrolling)
        val detail by produceState<HomeCoverSkyDetail?>(null, context) {
            val source = withContext(Dispatchers.IO) { loadHomeReadingEngraving(context, surah, language) }
            awaitHomeLayoutIdle(latestScrolling)
            value = source
        }
        detail
    }

internal fun loadHomeReadingEngraving(context: Context, surah: Int, language: String): HomeCoverSkyDetail? {
    for (code in listOf(language, "en").distinct()) {
        val verses = readLocalQuranVerses(context, code, surah, 1..4).entries
        val verse = verses.firstOrNull { it.value.length in 6..72 }
            ?: verses.firstOrNull { it.value.isNotBlank() } ?: continue
        val citation = quranPreviewReference(surah, verse.key.toString(), code) +
            if (code == language) "" else " · English"
        return if (verse.value.length <= 72) HomeCoverSkyDetail(verse.value, citation, headlineMaxLines = 2)
        else HomeCoverSkyDetail("Which words stand out to you?", citation, headlineMaxLines = 2)
    }
    return null
}

/** Show a complete, short source sentence, never an invented summary or a cut-off condition. */
internal fun homeEngravingTeaching(candidate: NowNudgeKnowledgeCandidate?): String? {
    val source = candidate?.nudge?.supportingText?.takeIf(String::isNotBlank) ?: return null
    val body = if (candidate.target is NowNudgeKnowledgeTarget.Hadith) {
        candidate.hadithExcerpt?.let { verifiedHomeHadithExcerpt(source, it) }
            ?: homeHadithTeachingPreview(source)
    } else source
    val text = body?.replace(Regex("\\s+"), " ")?.trim()?.trim('"', '“', '”', '\'') ?: return null
    val sentences = BreakIterator.getSentenceInstance(Locale.ROOT).apply { setText(text) }
    val end = sentences.next().takeUnless { it == BreakIterator.DONE } ?: return null
    return text.substring(0, end).trim().takeIf {
        var parentheses = 0
        var balanced = true
        for (character in it) {
            if (character == '(') parentheses++
            if (character == ')') parentheses--
            if (parentheses < 0) balanced = false
        }
        it.length in 6..72 && it.firstOrNull(Char::isLetter)?.isLowerCase() != true &&
            balanced && parentheses == 0 && it.lastOrNull() in listOf('.', '!', '?', '؟', '।', '۔')
    }
}

private val namedPrayer = Regex("""\b(fajr|dhuhr|zuhr|asr|maghrib|isha|witr|tahajjud|tarawih|duha)\b""", RegexOption.IGNORE_CASE)
private val narrativeOpening = Regex(
    """^(?:he|she|they|it|this|that|then|and|but|once|narrated|reported|when|if|whoever)\b""",
    RegexOption.IGNORE_CASE,
)

// A reading prompt is editorial copy. Keep it separate from verbatim source text.
internal fun homeArtworkTeaching(
    candidate: NowNudgeKnowledgeCandidate?,
    routine: HomeInterestRoutine? = null,
): String? {
    candidate ?: return null
    val target = candidate.target
    val source = candidate.nudge.supportingText.orEmpty()
    if (target is NowNudgeKnowledgeTarget.QuranAyah) {
        return "Reflect on Quran ${target.surahNumber}:${target.ayahNumber}"
    }
    homeEngravingTeaching(candidate)?.takeIf {
        it.count(Char::isWhitespace) >= 2 && !narrativeOpening.containsMatchIn(it) &&
            it.none(Char::isDigit) && !it.contains("...") && !it.contains('…') &&
            (target !is NowNudgeKnowledgeTarget.Hadith || !it.startsWith("I "))
    }?.let { return it }
    if (target is NowNudgeKnowledgeTarget.FortressDua) {
        return when (routine?.takeIf { it.accepts(target.dua) }) {
            HomeInterestRoutine.MORNING -> "Begin your morning with this dua"
            HomeInterestRoutine.EVENING -> "Take a moment for evening remembrance"
            HomeInterestRoutine.BEDTIME -> "Read this dua before sleep"
            null -> "Read the dua and reflect on its meaning"
        }
    }
    val prayers = namedPrayer.findAll(source + " " + candidate.topic).map {
        it.value.lowercase(Locale.ROOT).replaceFirstChar(Char::uppercase)
    }.distinct().toList()
    return when {
        prayers.size == 1 -> "What does this Hadith teach about ${prayers.single()}?"
        prayers.size > 1 -> "What does this Hadith teach about prayer?"
        source.contains("prayer", ignoreCase = true) -> "What can you apply in your next prayer?"
        else -> "What can you learn from this narration?"
    }
}

internal fun homeArtworkReading(
    page: Int,
    candidates: Map<Int, NowNudgeKnowledgeCandidate>,
    routine: HomeInterestRoutine?,
): NowNudgeKnowledgeCandidate? = homeFeaturedReading(page, candidates, routine)
    ?: homeRecommendationKinds(page).firstNotNullOfOrNull { candidates[homeRecommendationSlot(page, it)] }
