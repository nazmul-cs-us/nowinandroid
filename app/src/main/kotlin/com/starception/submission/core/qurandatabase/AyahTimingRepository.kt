/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.core.qurandatabase

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.net.HttpURLConnection
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import java.io.File
import android.util.AtomicFile

data class AyahTiming(
    val ayahNumber: Int,
    val startMs: Long,
    val endMs: Long,
)

/**
 * Fetches per-ayah timing data from the quran.com QDC API and caches it per
 * (surah, reciter) so the surah-detail screen can highlight the ayah that is
 * currently being recited.
 *
 * Default reciter id 7 = Mishary Rashid al-`Afasy, matching the app's audio.
 */
object AyahTimingRepository {

    private const val TAG = "AyahTiming"
    const val DEFAULT_RECITER_ID = 7

    private val cache = ConcurrentHashMap<Long, List<AyahTiming>>()

    suspend fun getTimings(
        surahNumber: Int,
        reciterId: Int = DEFAULT_RECITER_ID,
        cacheDirectory: File? = null,
    ): List<AyahTiming> = withContext(Dispatchers.IO) {
        require(surahNumber in 1..114 && reciterId > 0)
        val key = (reciterId.toLong() shl 32) or surahNumber.toLong()
        cache[key]?.let { return@withContext it }
        val disk = cacheDirectory?.let { AtomicFile(File(it, "$reciterId-$surahNumber.json")) }
        runCatching { disk?.readFully()?.toString(Charsets.UTF_8)?.let { parseTimings(it, surahNumber) } }
            .getOrNull()?.takeIf { it.isNotEmpty() }?.let { cache[key] = it; return@withContext it }
        try {
            val urlStr = timingUrl(surahNumber, reciterId)
            val connection = URL(urlStr).openConnection() as HttpURLConnection
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            val json = try { connection.inputStream.bufferedReader().use { it.readText() } }
                finally { connection.disconnect() }
            val parsed = parseTimings(json, surahNumber)
            if (parsed.isEmpty()) return@withContext emptyList()
            if (disk != null) runCatching {
                cacheDirectory?.mkdirs()
                val stream = disk.startWrite()
                try { stream.write(json.toByteArray()); disk.finishWrite(stream) }
                catch (error: Exception) { disk.failWrite(stream); throw error }
            }
            cache[key] = parsed
            Log.d(TAG, "Loaded ${parsed.size} ayah timings for surah=$surahNumber reciter=$reciterId")
            parsed
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (e: Exception) {
            Log.w(TAG, "Failed to fetch timings for surah=$surahNumber", e)
            emptyList()
        }
    }

    internal fun timingUrl(surah: Int, reciter: Int): String =
        "https://api.qurancdn.com/api/qdc/audio/reciters/$reciter/audio_files?chapter=$surah&segments=true"

    internal fun parseTimings(json: String, surah: Int): List<AyahTiming> {
        val files = JSONObject(json).optJSONArray("audio_files") ?: return emptyList()
        if (files.length() == 0) return emptyList()
        val source = files.getJSONObject(0).optJSONArray("verse_timings") ?: return emptyList()
        val result = (0 until source.length()).map { index ->
            val row = source.getJSONObject(index)
            val key = row.getString("verse_key").split(':')
            require(key.size == 2 && key[0].toInt() == surah && key[1].toInt() > 0)
            AyahTiming(key[1].toInt(), row.getLong("timestamp_from"), row.getLong("timestamp_to"))
        }.sortedBy { it.startMs }
        require(result.all { it.startMs >= 0 && it.endMs > it.startMs })
        require(result.map { it.ayahNumber }.distinct().size == result.size)
        require(result.zipWithNext().all { (a, b) -> a.endMs <= b.startMs && a.ayahNumber < b.ayahNumber })
        return result
    }

    /** Binary search for the ayah covering [positionMs], or null if none. */
    fun findAyahAt(timings: List<AyahTiming>, positionMs: Long): Int? {
        if (timings.isEmpty()) return null
        // Linear search is fine here (≤ ~290 ayahs in Al-Baqarah).
        for (t in timings) {
            if (positionMs in t.startMs until t.endMs) return t.ayahNumber
        }
        // Past end → return last ayah's number while audio is finishing.
        return if (positionMs >= timings.last().endMs) timings.last().ayahNumber else null
    }
}
