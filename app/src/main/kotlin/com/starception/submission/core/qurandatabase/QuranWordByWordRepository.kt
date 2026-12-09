package com.starception.submission.core.qurandatabase

import android.content.Context
import android.util.AtomicFile
import android.util.LruCache
import androidx.core.text.HtmlCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

data class QuranWordMeaning(val position: Int, val arabic: String, val meaning: String, val transliteration: String?)
data class QuranVerseWords(val surah: Int, val ayah: Int, val languageName: String, val words: List<QuranWordMeaning>)

/** Source-aligned words, never a verse translation split into guessed word meanings. */
class QuranWordByWordRepository(
    private val directory: File,
    private val fetch: (String) -> String = ::fetchQuranWords,
) {
    private val memory = LruCache<String, QuranVerseWords>(48)
    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun words(surah: Int, ayah: Int, language: String, refresh: Boolean = false): QuranVerseWords =
        withContext(Dispatchers.IO) {
            require(surah in 1..114 && ayah > 0)
            val code = language.lowercase().substringBefore('-').substringBefore('_')
                .takeIf { it.matches(Regex("[a-z]{2,3}")) } ?: "en"
            val key = "$code-$surah-$ayah"
            locks.getOrPut(key) { Mutex() }.withLock {
                if (!refresh) memory.get(key)?.let { return@withLock it }
                val file = AtomicFile(File(directory, "$key.json"))
                if (!refresh) {
                    val cached = runCatching { parse(file.readFully().toString(Charsets.UTF_8), surah, ayah) }.getOrNull()
                    if (cached != null) { memory.put(key, cached); return@withLock cached }
                }
                val json = fetch("https://api.qurancdn.com/api/qdc/verses/by_key/$surah:$ayah" +
                    "?words=true&word_fields=text_uthmani&word_translation_language=$code")
                val parsed = parse(json, surah, ayah)
                directory.mkdirs()
                // A cache write failure must not hide a successfully loaded reading.
                runCatching {
                    val stream = file.startWrite()
                    try { stream.write(json.toByteArray()); file.finishWrite(stream) }
                    catch (error: Exception) { file.failWrite(stream); throw error }
                }
                memory.put(key, parsed)
                parsed
            }
        }

    companion object {
        @Volatile private var instance: QuranWordByWordRepository? = null
        fun getInstance(context: Context): QuranWordByWordRepository = instance ?: synchronized(this) {
            instance ?: QuranWordByWordRepository(File(context.applicationContext.filesDir, "quran/word_meanings"))
                .also { instance = it }
        }

        fun parse(json: String, surah: Int, ayah: Int): QuranVerseWords {
            val verse = JSONObject(json).getJSONObject("verse")
            require(verse.getString("verse_key") == "$surah:$ayah") { "Word meanings belong to a different ayah" }
            val source = verse.getJSONArray("words")
            val words = ArrayList<QuranWordMeaning>()
            var actualLanguage: String? = null
            for (i in 0 until source.length()) {
                val word = source.getJSONObject(i)
                if (word.optString("char_type_name") != "word") continue
                val translation = word.getJSONObject("translation")
                val languageName = translation.getString("language_name").trim()
                require(languageName.isNotEmpty() && languageName != "null" && (actualLanguage == null || actualLanguage == languageName))
                actualLanguage = languageName
                val arabic = word.optString("text_uthmani").ifBlank { word.optString("text") }.trim()
                val meaning = HtmlCompat.fromHtml(translation.getString("text"), HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
                val position = word.getInt("position")
                require(position > 0 && arabic.isNotEmpty() && arabic != "null" && meaning.isNotEmpty() && meaning != "null") { "Incomplete word meaning" }
                words += QuranWordMeaning(position, arabic, meaning,
                    word.optJSONObject("transliteration")?.optString("text")?.takeUnless { it.isBlank() || it == "null" })
            }
            require(words.isNotEmpty() && words.map { it.position }.distinct().size == words.size)
            return QuranVerseWords(surah, ayah, requireNotNull(actualLanguage), words.sortedBy { it.position })
        }
    }
}

private fun fetchQuranWords(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 8000
    connection.readTimeout = 8000
    return try {
        check(connection.responseCode == HttpURLConnection.HTTP_OK) { "Word meanings are temporarily unavailable" }
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally { connection.disconnect() }
}
