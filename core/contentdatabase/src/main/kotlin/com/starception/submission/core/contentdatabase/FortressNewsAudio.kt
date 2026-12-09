package com.starception.submission.core.contentdatabase

import android.database.sqlite.SQLiteDatabase
import java.text.Normalizer

/** Resolve clips by source text and chapter identity, never by a legacy news-row number. */
internal object FortressNewsAudio {
    private val sectionHeader = Regex("""(?m)^\*\*([^*\r\n]+):\*\*[ \t]*(?:\r?\n)?""")
    private data class Section(val name: String, val text: String, val start: Int, val end: Int)
    private fun sections(content: String): List<Section> {
        val headers = sectionHeader.findAll(content).toList()
        return headers.mapIndexed { index, header ->
            val end = headers.getOrNull(index + 1)?.range?.first ?: content.length
            Section(header.groupValues[1], content.substring(header.range.last + 1, end).trim(), header.range.first, end)
        }
    }
    private fun String.validUrl(): String? = trim().takeIf { it.startsWith("https://") || it.startsWith("http://") }
    fun hasAudio(content: String): Boolean = sections(content).firstOrNull { it.name.equals("Audio", true) }?.text?.validUrl() != null

    private data class Clip(val chapterId: Int, val arabic: String, val url: String)
    private fun arabicKey(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC)
        .filter { it.isLetter() && it != '\u0640' }.replace('\u0671', '\u0627')

    fun repairs(sourcePath: String, legacyPath: String?, cards: List<NewsResourceEntity>): List<FortressNewsAudioUpdate> {
        val aliases = mutableMapOf<String, MutableSet<Int>>()
        fun addAlias(title: String, id: Int) { aliases.getOrPut(title.trim()) { mutableSetOf() }.add(id) }
        val chapterAudio = mutableMapOf<Int, String>()
        val clips = mutableListOf<Clip>()
        SQLiteDatabase.openDatabase(sourcePath, null, SQLiteDatabase.OPEN_READONLY).use { source ->
            val columns = source.rawQuery("PRAGMA table_info(chapters)", null).use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
            }
            if ("audio_url" !in columns) return emptyList()
            source.rawQuery("SELECT id, title, audio_url FROM chapters", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getInt(0)
                    addAlias(cursor.getString(1), id)
                    cursor.getString(2)?.validUrl()?.let { chapterAudio[id] = it }
                }
            }
            val invocationColumns = source.rawQuery("PRAGMA table_info(invocations)", null).use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
            }
            if ("audio_url" in invocationColumns) {
                source.rawQuery("SELECT chapter_id, arabic, audio_url FROM invocations", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val text = cursor.getString(1).orEmpty()
                        val url = cursor.getString(2)?.validUrl() ?: continue
                        if (text.isNotBlank()) clips += Clip(cursor.getInt(0), arabicKey(text), url)
                    }
                }
            }
        }
        // The legacy edition uses the same Fortress chapter IDs but different
        // English titles and per-dua numbering. Read its title aliases explicitly.
        if (legacyPath != null && legacyPath != sourcePath) {
            SQLiteDatabase.openDatabase(legacyPath, null, SQLiteDatabase.OPEN_READONLY).use { legacy ->
                legacy.rawQuery("SELECT id, title FROM chapters", null).use { cursor ->
                    while (cursor.moveToNext()) addAlias(cursor.getString(1), cursor.getInt(0))
                }
            }
        }
        return cards.mapNotNull { card ->
            val original = card.content ?: return@mapNotNull null
            if (hasAudio(original)) return@mapNotNull null
            val chapter = aliases[card.title.substringBeforeLast(": Dua ").trim()]?.singleOrNull() ?: return@mapNotNull null
            val parsed = sections(original)
            val arabic = parsed.firstOrNull { it.name.equals("Arabic", true) }?.text?.takeIf(String::isNotBlank)
                ?: return@mapNotNull null
            val key = arabicKey(arabic)
            if (key.isEmpty()) return@mapNotNull null
            val matches = clips.filter { it.chapterId == chapter && it.arabic == key }.map { it.url }.distinct()
            val url = matches.singleOrNull() ?: chapterAudio[chapter] ?: return@mapNotNull null
            var body = original
            parsed.filter { it.name.equals("Audio", true) }.asReversed().forEach {
                body = body.removeRange(it.start, it.end)
            }
            val repaired = body.trimEnd() + "\n\n**Audio:**\n$url"
            FortressNewsAudioUpdate(card.id, original, repaired)
        }
    }
}
