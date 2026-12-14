package com.starception.submission.feature.prayertimes

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.starception.submission.core.qurandatabase.Ayah
import com.starception.submission.core.qurandatabase.IndoPakTextRepository
import com.starception.submission.core.qurandatabase.QuranDatabase
import com.starception.submission.core.qurandatabase.QuranRepository
import com.starception.submission.core.qurandatabase.QuranTranslationRepository
import com.starception.submission.core.qurandatabase.removeBismillahIfNeeded
import com.starception.submission.download.AssetRepository
import com.starception.submission.feature.surah.MushafPaginationMemory
import com.starception.submission.feature.surah.tajweed.TajweedAnnotation
import com.starception.submission.feature.surah.tajweed.TajweedEditionMapper
import com.starception.submission.feature.surah.tajweed.TajweedRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class TodayReadingContentKey(
    val surah: Int,
    val translation: String,
    val showTranslation: Boolean,
    val indoPak: Boolean,
    val tajweed: Boolean,
)

internal data class TodayReadingContent(
    val key: TodayReadingContentKey,
    val ayahs: List<Ayah>,
    val translations: Map<Int, String>,
    val annotations: Map<Int, List<TajweedAnnotation>>,
)

/** One day's reader survives tile disposal; unrelated offscreen readers stay disposed. */
internal class TodayReadingState {
    var content by mutableStateOf<TodayReadingContent?>(null)
        private set
    var page by mutableIntStateOf(0)
    var pageCount by mutableIntStateOf(1)
    val pagination = MushafPaginationMemory()

    suspend fun prepare(key: TodayReadingContentKey, load: suspend () -> TodayReadingContent) {
        if (content?.let { it.key == key && it.ayahs.isNotEmpty() } == true) return
        val prepared = load()
        currentCoroutineContext().ensureActive()
        require(prepared.key == key)
        if (content != null && content?.key?.surah != key.surah) {
            page = 0
            pageCount = 1
        }
        // Publish Arabic, translations and annotations together. Intermediate
        // Arabic-only states used to trigger multiple full-Surah paginations.
        content = prepared
    }
}

private suspend fun <T> optionalReadingData(fallback: T, load: suspend () -> T): T = try {
    load()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    fallback
}

internal suspend fun loadTodayReadingContent(
    context: Context,
    assets: AssetRepository,
    key: TodayReadingContentKey,
): TodayReadingContent = withContext(Dispatchers.IO) {
    suspend fun source(repository: QuranRepository): List<Ayah> {
        val surah = repository.getSurahByNumber(key.surah) ?: return emptyList()
        return repository.getAyahsBySurahOnce(surah.id)
    }
    var original = optionalReadingData(emptyList()) { source(QuranRepository(context, assets)) }
    if (original.isEmpty()) {
        // Preserve the existing self-heal for a Room copy created before download.
        QuranDatabase.clearInstance(context)
        original = optionalReadingData(emptyList()) { source(QuranRepository(context, assets)) }
    }
    val sourceAyahs = original.map {
        it.copy(text = removeBismillahIfNeeded(it.text, key.surah, it.numberInSurah))
    }
    val indoPak = if (key.indoPak) optionalReadingData(emptyMap()) {
        IndoPakTextRepository.getInstance(context).getSurahTexts(key.surah)
    } else emptyMap()
    val ayahs = sourceAyahs.map { ayah ->
        indoPak[ayah.numberInSurah]?.let { text ->
            ayah.copy(text = removeBismillahIfNeeded(text, key.surah, ayah.numberInSurah))
        } ?: ayah
    }
    // Arabic-only mode can still reveal a selected translation by double-tapping.
    val translations = if (key.translation.isNotBlank() && key.translation != "ar") {
        optionalReadingData(emptyMap()) {
            val repository = QuranTranslationRepository(context, key.translation, assets)
            repository.getSurahByNumber(key.surah)?.let { repository.getAyahsBySurahOnce(it.id) }
                .orEmpty().associate { it.numberInSurah to it.text.trim() }
        }
    } else emptyMap()
    val annotations = if (key.tajweed) optionalReadingData(emptyMap()) {
        TajweedRepository(context.applicationContext, assets).getAnnotationsForSurah(key.surah)
    } else emptyMap()
    val editionAnnotations = if (sourceAyahs == ayahs) annotations else {
        sourceAyahs.zip(ayahs).mapNotNull { (source, displayed) ->
            val rules = annotations[source.numberInSurah] ?: return@mapNotNull null
            source.numberInSurah to if (source.text == displayed.text) rules else {
                TajweedEditionMapper.remap(source.text, displayed.text, rules)
            }
        }.toMap()
    }
    TodayReadingContent(key, ayahs, translations, editionAnnotations)
}
