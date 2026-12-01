package com.starception.submission.feature.prayertimes

import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.starception.submission.core.model.deenly.PrayerHadithCandidate
import com.starception.submission.core.qurandatabase.readLocalQuranPassage
import com.starception.submission.core.qurandatabase.readLocalQuranVerses
import com.starception.submission.ml.DeenlyKnowledgeModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun rememberHomeTranslationLanguage(context: Context): String {
    val preferences = remember(context) { context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE) }
    var language by remember(preferences) { mutableStateOf(preferences.getString("quran_translation", "ar") ?: "ar") }
    DisposableEffect(preferences) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == "quran_translation") language = prefs.getString(key, "ar") ?: "ar"
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return language
}

internal suspend fun awaitHomeLayoutIdle(
    isScrolling: () -> Boolean,
    canUpdate: () -> Boolean = { true },
) {
    // Leave time for a fling or a fresh drag to start before changing measured content.
    do {
        snapshotFlow { !isScrolling() && canUpdate() }.first { it }
        delay(100)
    } while (isScrolling() || !canUpdate())
}

internal data class HomeDailyReadingExcerpt(val text: String, val citation: String)

private const val DAILY_READING_PREVIEW_LENGTH = 280
private val dailyReadingPreviewAyahs = 1..4

@Composable
internal fun rememberHomeDailyReadingExcerpt(
    surah: Int, language: String, isFocused: Boolean, isScrolling: () -> Boolean,
): HomeDailyReadingExcerpt? =
    key(surah, language) {
        val context = LocalContext.current.applicationContext
        val latestIsScrolling by rememberUpdatedState(isScrolling)
        produceState<HomeDailyReadingExcerpt?>(null, context, isFocused) {
            if (isFocused && value == null) {
                val excerpt = withContext(Dispatchers.IO) { loadHomeDailyReadingExcerpt(context, surah, language) }
                if (excerpt != null) {
                    awaitHomeLayoutIdle(latestIsScrolling)
                    value = excerpt
                }
            }
        }.value
    }

internal fun loadHomeDailyReadingExcerpt(context: Context, surah: Int, language: String): HomeDailyReadingExcerpt? {
    for (code in listOf(language, "en").distinct()) {
        val verses = readLocalQuranVerses(context, code, surah, dailyReadingPreviewAyahs)
        val passage = StringBuilder()
        var lastAyah = 0
        for (ayah in dailyReadingPreviewAyahs) {
            val verse = verses[ayah] ?: break
            if (passage.isNotEmpty() && passage.length + 1 + verse.length > DAILY_READING_PREVIEW_LENGTH) break
            if (passage.isNotEmpty()) passage.append(' ')
            passage.append(verse)
            lastAyah = ayah
        }
        if (passage.isNotEmpty()) {
            val range = if (lastAyah == 1) "1" else "1–$lastAyah"
            val reference = quranPreviewReference(surah, range, code)
            return HomeDailyReadingExcerpt(passage.toString(), if (code == language) reference else "$reference · English")
        }
    }
    return null
}

@Composable
internal fun rememberHomePassageTranslation(
    target: NowNudgeKnowledgeTarget?,
    language: String,
    visible: Boolean,
    isScrolling: () -> Boolean,
    loadWhenVisible: Boolean = false,
    modelAvailable: Boolean = false,
): State<HomeReadingText?> = key(target, language) {
    val context = LocalContext.current.applicationContext
    val latestVisible by rememberUpdatedState(visible)
    val latestIsScrolling by rememberUpdatedState(isScrolling)
    produceState<HomeReadingText?>(null, context, modelAvailable) {
        if (target == null || language == "en") return@produceState
        if (loadWhenVisible) snapshotFlow { latestVisible }.first { it }
        val extract: (suspend (String) -> String?)? =
            if (modelAvailable && language == "bn" && target is NowNudgeKnowledgeTarget.Hadith) {
                { text ->
                    awaitHomeLayoutIdle(latestIsScrolling) { latestVisible }
                    DeenlyKnowledgeModel(context).extractBengaliHadithTeaching(target.collectionName, text)
                }
            } else null
        val translation = loadHomePassageTranslation(context, target, language, extractBengaliTeaching = extract) {
            snapshotFlow { latestVisible }.first { it }
        }
        if (translation != null) {
            awaitHomeLayoutIdle(latestIsScrolling)
            value = translation
        }
    }
}

/** Localize the displayed source by its canonical target, not by translating model output. */
internal fun readHomePassageTranslation(context: Context, target: NowNudgeKnowledgeTarget, language: String): String? =
    when (target) {
        is NowNudgeKnowledgeTarget.QuranAyah -> readLocalQuranPassage(context, language, target.surahNumber, target.ayahNumber)
        is NowNudgeKnowledgeTarget.FortressDua -> when (language) {
            "ar" -> target.dua.arabic
            "bn" -> target.dua.translation?.takeIf { it.hasBengaliSourceText() }
            else -> null
        }
        is NowNudgeKnowledgeTarget.Hadith -> localHadithPassage(context, target, language)
    }?.trim()?.takeIf(String::isNotBlank)

/** Use the reader's translation fallback when a hadith has no local target-language text. */
internal suspend fun loadHomePassageTranslation(
    context: Context,
    target: NowNudgeKnowledgeTarget,
    language: String,
    extractBengaliTeaching: (suspend (String) -> String?)? = null,
    awaitFallback: suspend () -> Unit = {},
): HomeReadingText? {
    val local = withContext(Dispatchers.IO) { readHomePassageTranslation(context, target, language) }
    if (local != null &&
        (target !is NowNudgeKnowledgeTarget.Hadith || language != "bn" || homeHadithBengaliPreview(local) != null)
    ) return HomeReadingText(local, "Local translation")
    if (target !is NowNudgeKnowledgeTarget.Hadith || language in setOf("", "ar", "en", "transliteration") ||
        !target.databaseFile.matches(Regex("[a-z0-9_]+\\.db"))
    ) return null
    awaitFallback()
    return try {
        if (local != null && extractBengaliTeaching != null) {
            val excerpt = extractBengaliHomeHadithTeaching(local, extractBengaliTeaching)
            if (excerpt != null) return HomeReadingText(local, "Local translation", verifiedExcerpt = excerpt)
        }
        loadHomeHadithTranslation(context, PrayerHadithCandidate(
            target.databaseFile, target.collectionName, target.hadithNumber, "",
        ), language, preferReaderTranslation = true, extractBengaliTeaching = extractBengaliTeaching)
            .takeIf { it.text.isNotBlank() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}

private fun localHadithPassage(context: Context, target: NowNudgeKnowledgeTarget.Hadith, language: String): String? {
    if (!target.databaseFile.matches(Regex("[a-z0-9_]+\\.db")) || language !in setOf("ar", "bn")) return null
    // The candidate/reader came from Room's installed collection. A newer CDN
    // file may use another edition; never translate an old row from that file.
    val file = listOf(context.getDatabasePath("hadith_${target.databaseFile}"),
        File(context.filesDir, "cdn_assets/databases/hadith/${target.databaseFile}"))
        .firstOrNull { it.isFile && it.length() > 1024 } ?: return null
    return runCatching {
        SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { database ->
            fun query(sql: String): String? = runCatching {
                database.rawQuery(sql, arrayOf(target.hadithNumber.toString())).use {
                    if (it.moveToFirst()) it.getString(0)?.takeIf(String::isNotBlank) else null
                }
            }.getOrNull()
            when (language) {
                "ar" -> query("SELECT text_arabic FROM hadiths WHERE id = ? LIMIT 1")
                else -> query("SELECT bengali_text FROM hadith_details WHERE hadith_id = ? LIMIT 1")
                    ?.takeIf { text -> text.any { it in '\u0980'..'\u09ff' } }
                    ?: query("SELECT text_plain FROM hadiths WHERE id = ? LIMIT 1")?.takeIf { it.hasBengaliSourceText() }
            }
        }
    }.getOrNull()
}

private fun String.hasBengaliSourceText() = any { it in '\u0980'..'\u09ff' } && none { it in 'A'..'Z' || it in 'a'..'z' }

internal fun homeTranslationReference(target: NowNudgeKnowledgeTarget, reference: String, language: String): String {
    if (language != "bn" || target !is NowNudgeKnowledgeTarget.QuranAyah) return reference
    return quranPreviewReference(target.surahNumber, target.ayahNumber.toString(), language)
}

private fun quranPreviewReference(surah: Int, ayahs: String, language: String): String {
    if (language != "bn") return "Quran $surah:$ayahs"
    return "কুরআন $surah:$ayahs".toBengaliReferenceDigits()
}

internal fun String.toBengaliReferenceDigits(): String = map { char ->
    if (char in '0'..'9') ('\u09e6'.code + (char - '0')).toChar() else char
}.joinToString("")

/** Expand Further Reading's selected ayah using its existing local translation. */
@Composable
internal fun rememberFurtherReadingQuranPassage(
    target: NowNudgeKnowledgeTarget,
    language: String,
    visible: Boolean,
    isScrolling: () -> Boolean,
): QuranReadingPassage? {
    val ayah = target as? NowNudgeKnowledgeTarget.QuranAyah ?: return null
    return key(ayah, language) {
        val context = LocalContext.current.applicationContext
        val latestVisible by rememberUpdatedState(visible)
        val latestScrolling by rememberUpdatedState(isScrolling)
        produceState<QuranReadingPassage?>(null, context) {
            snapshotFlow { latestVisible }.first { it }
            val passage = withContext(Dispatchers.IO) {
                loadFurtherReadingQuranPassage(context, ayah.surahNumber, ayah.ayahNumber, language)
            }
            if (passage != null) {
                awaitHomeLayoutIdle(latestScrolling)
                value = passage
            }
        }.value
    }
}

internal fun loadFurtherReadingQuranPassage(
    context: Context,
    surah: Int,
    firstAyah: Int,
    language: String,
): QuranReadingPassage? {
    for (code in listOf(language.ifBlank { "ar" }, "en").distinct()) {
        val verses = readLocalQuranVerses(context, code, surah, firstAyah..firstAyah + 3)
        selectQuranReadingPassage(verses, firstAyah, code)?.let { return it }
    }
    return null
}
