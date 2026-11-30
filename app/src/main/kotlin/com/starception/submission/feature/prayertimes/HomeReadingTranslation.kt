package com.starception.submission.feature.prayertimes

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.starception.submission.core.hadithdatabase.HadithRepository
import com.starception.submission.core.model.deenly.PrayerHadithCandidate
import com.starception.submission.core.translation.TranslationService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class HomeReadingText(
    val text: String,
    val notice: String,
    val machineTranslated: Boolean = false,
    val verifiedExcerpt: String? = null,
)

private val homeHadithTranslationLock = Mutex()

@Composable
internal fun rememberReadingLanguage(): String {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE) }
    var code by remember(prefs) { mutableStateOf(prefs.getString("quran_translation", "en") ?: "en") }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "quran_translation") code = prefs.getString(key, "en") ?: "en"
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return code
}

@Composable
internal fun rememberHomeHadithTranslation(source: PrayerHadithCandidate?): HomeReadingText? {
    val context = LocalContext.current
    val language = rememberReadingLanguage()
    var result by remember(source, language) { mutableStateOf<HomeReadingText?>(null) }
    LaunchedEffect(source, language) {
        source ?: return@LaunchedEffect
        result = HomeReadingText(source.text, "Loading selected translation…")
        result = try {
            loadHomeHadithTranslation(context, source, language)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            HomeReadingText(source.text, "Selected translation unavailable · Showing source text")
        }
    }
    return result
}

@Composable
internal fun rememberHomeSuggestionTranslation(candidate: NowNudgeKnowledgeCandidate?): HomeReadingText? {
    val context = LocalContext.current
    val language = rememberReadingLanguage()
    var result by remember(candidate, language) { mutableStateOf<HomeReadingText?>(null) }
    LaunchedEffect(candidate, language) {
        candidate ?: return@LaunchedEffect
        val original = candidate.nudge.supportingText?.takeIf(String::isNotBlank) ?: candidate.nudge.label
        result = HomeReadingText(original, "Loading selected translation…")
        result = try {
            when (val target = candidate.target) {
                is NowNudgeKnowledgeTarget.Hadith -> loadHomeHadithTranslation(context,
                    PrayerHadithCandidate(target.databaseFile, target.collectionName, target.hadithNumber, original), language)
                is NowNudgeKnowledgeTarget.QuranAyah -> {
                    val text = withContext(Dispatchers.IO) {
                        com.starception.submission.core.qurandatabase.QuranTranslationRepository(context, language.ifEmpty { "ar" })
                            .getAyahsBySurahNumber(target.surahNumber)
                            .firstOrNull { it.numberInSurah == target.ayahNumber }?.text
                    }
                    if (text.isNullOrBlank()) HomeReadingText(original, "Selected translation unavailable · Showing source text")
                    else HomeReadingText(text, if (language == "ar" || language.isEmpty()) "Arabic source" else "Local Quran translation")
                }
                is NowNudgeKnowledgeTarget.FortressDua -> {
                    val dua = target.dua
                    when (language) {
                        "ar", "" -> HomeReadingText(dua.arabic?.takeIf(String::isNotBlank) ?: original, "Arabic source")
                        "en" -> HomeReadingText(dua.translation?.takeIf(String::isNotBlank) ?: original, "Local English translation")
                        else -> {
                            val english = dua.translation?.takeIf(String::isNotBlank) ?: original
                            val translated = TranslationService.getInstance(context).translateFromEnglish(english, language)
                            if (translated != english && translated.isNotBlank()) HomeReadingText(translated, "Machine translation · May contain errors")
                            else HomeReadingText(original, "Selected translation unavailable · Showing source text")
                        }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            HomeReadingText(original, "Selected translation unavailable · Showing source text")
        }
    }
    return result
}

internal suspend fun loadHomeHadithTranslation(
    context: Context,
    source: PrayerHadithCandidate,
    language: String,
    preferReaderTranslation: Boolean = false,
    extractBengaliTeaching: (suspend (String) -> String?)? = null,
): HomeReadingText {
    val hadith = HadithRepository(context).getHadith(source.databaseFile, source.hadithNumber)
        ?: return HomeReadingText(source.text, "Selected translation unavailable · Showing source text")
    val local = when (language) {
        "ar", "" -> hadith?.textArabic
        "bn" -> hadith?.bengaliText ?: hadith?.textPlain?.takeIf { it.any { char -> char in '\u0980'..'\u09FF' } }
        "en" -> hadith?.englishText ?: hadith?.textPlain?.takeIf { text ->
            text.any { it in 'a'..'z' || it in 'A'..'Z' } && text.none { it in '\u0980'..'\u09ff' }
        }
        else -> null
    }?.takeIf(String::isNotBlank)
    val unavailable = HomeReadingText(source.text, "Selected translation unavailable · Showing source text")
    val needsBengaliPreview = preferReaderTranslation && language == "bn"
    val ambiguous = mutableListOf<HomeReadingText>()
    fun useIfReadable(reading: HomeReadingText): HomeReadingText? {
        if (!needsBengaliPreview || homeHadithBengaliPreview(reading.text) != null) return reading
        ambiguous.add(reading)
        return null
    }
    suspend fun extractPreview(): HomeReadingText? {
        val generate = extractBengaliTeaching ?: return null
        val readings = ambiguous.distinctBy(HomeReadingText::text)
        ambiguous.clear()
        for (reading in readings) {
            val excerpt = extractBengaliHomeHadithTeaching(reading.text, generate)
            if (excerpt != null) return reading.copy(verifiedExcerpt = excerpt)
        }
        return null
    }
    local?.let { useIfReadable(HomeReadingText(it, if (language == "ar" || language.isEmpty()) "Arabic source" else "Local translation")) }
        ?.let { return it }
    if (language in listOf("", "ar", "transliteration")) {
        return HomeReadingText(source.text, "Selected translation unavailable · Showing source text")
    }
    val service = TranslationService.getInstance(context)
    suspend fun translate(original: String, fromEnglish: Boolean = false): String {
        suspend fun request() = if (fromEnglish) service.translateFromEnglish(original, language)
            else service.translate(original, language)
        return if (preferReaderTranslation) homeHadithTranslationLock.withLock { request() } else request()
    }
    val isBukhari = source.databaseFile.contains("bukhari", ignoreCase = true)
    if (preferReaderTranslation && language == "bn" && !isBukhari) {
        // Hadith Detail translates the same record's translation section and Arabic separately.
        val originals = listOfNotNull(hadith.textPlain, hadith.textArabic).filter(String::isNotBlank).distinct()
        val uncached = mutableListOf<String>()
        for (original in originals) {
            val cached = service.getCachedTranslation(original, language)
            if (cached == null) uncached.add(original)
            else if (cached != original && cached.any { it in '\u0980'..'\u09ff' }) {
                useIfReadable(HomeReadingText(cached, "Machine translation · May contain errors", machineTranslated = true))
                    ?.let { return it }
            }
        }
        extractPreview()?.let { return it }
        for (original in uncached) {
            val translated = translate(original)
            if (translated != original && translated.any { it in '\u0980'..'\u09ff' }) {
                useIfReadable(HomeReadingText(translated, "Machine translation · May contain errors", machineTranslated = true))
                    ?.let { return it }
            }
        }
        return extractPreview() ?: unavailable
    }

    // Match the reader's source and cache key for Bukhari.
    val english = hadith.englishText?.takeIf(String::isNotBlank)
        ?: hadith.textPlain?.takeIf { text ->
            text.isNotBlank() && text.any { it in 'a'..'z' || it in 'A'..'Z' } &&
                text.none { it in '\u0980'..'\u09ff' }
        }
    val fromEnglish = isBukhari && english != null
    val original = if (fromEnglish) english!! else hadith.textArabic?.takeIf(String::isNotBlank)
        ?: english ?: return extractPreview() ?: unavailable
    val translated = translate(original, fromEnglish)
    if (translated.isNotBlank() && translated != original &&
        (language != "bn" || translated.any { it in '\u0980'..'\u09ff' })
    ) {
        useIfReadable(HomeReadingText(translated, "Machine translation · May contain errors", machineTranslated = true))
            ?.let { return it }
    }
    return extractPreview() ?: unavailable
}
