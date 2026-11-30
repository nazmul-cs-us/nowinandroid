package com.starception.submission.core.qurandatabase

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File

internal fun existingQuranTranslationFile(context: Context, code: String): File? {
    if (!code.matches(Regex("[a-z]{2,3}"))) return null
    return listOf(File(context.filesDir, "cdn_assets/${QuranTranslationHelper.cdnKeyFor(code)}"),
        context.getDatabasePath("quran_${code}_instance"))
        .firstOrNull { it.isFile && it.length() > 1024 }
}

/** Exact source-authored text from an existing file. Never create a DB or translate scripture. */
internal fun readLocalQuranPassage(context: Context, code: String, surah: Int, ayah: Int): String? =
    readLocalQuranVerses(context, code, surah, ayah..ayah)[ayah]

internal fun readLocalQuranVerses(context: Context, code: String, surah: Int, ayahs: IntRange): Map<Int, String> {
    if (surah !in 1..114 || ayahs.first <= 0 || ayahs.isEmpty()) return emptyMap()
    val file = existingQuranTranslationFile(context, code) ?: return emptyMap()
    return runCatching {
        SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { database ->
            database.rawQuery(
                "SELECT a.number_in_surah, a.text FROM ayahs a JOIN surahs s ON s.id = a.surah_id " +
                    "WHERE s.number = ? AND a.number_in_surah BETWEEN ? AND ? ORDER BY a.number_in_surah",
                arrayOf(surah.toString(), ayahs.first.toString(), ayahs.last.toString()),
            ).use { cursor ->
                buildMap {
                    while (cursor.moveToNext()) {
                        val text = cursor.getString(1)?.trim()?.takeIf(String::isNotBlank) ?: continue
                        put(cursor.getInt(0), text)
                    }
                }
            }
        }
    }.getOrDefault(emptyMap())
}
