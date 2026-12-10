package com.starception.submission.feature.quran

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A QDC recording ID is not an MP3Quran person/moshaf ID. Never share their cache keys. */
object QdcReciterCatalog {
    const val ENDPOINT = "https://api.qurancdn.com/api/qdc/audio/reciters"
    private var cache: Pair<Context, ReciterCatalogCache<ReciterCatalog.Reciter>>? = null

    fun recordingId(id: String): Int? = Regex("qdc-([1-9][0-9]*)").matchEntire(id)
        ?.groupValues?.get(1)?.toIntOrNull()

    internal fun cached(context: Context): List<ReciterCatalog.Reciter>? = runCatching {
        context.getSharedPreferences("quran_reciter", Context.MODE_PRIVATE)
            .getString("qdc_catalog_json", null)?.let(::parse)
    }.getOrNull()

    private fun persistentCache(context: Context) = synchronized(this) {
        val application = context.applicationContext
        cache?.takeIf { it.first === application }?.second ?: run {
            val prefs = application.getSharedPreferences("quran_reciter", Context.MODE_PRIVATE)
            ReciterCatalogCache(
                read = { prefs.getString("qdc_catalog_json", null) },
                write = { prefs.edit().putString("qdc_catalog_json", it).apply() },
                readUpdatedAt = { if (prefs.contains("qdc_catalog_updated_at")) prefs.getLong("qdc_catalog_updated_at", 0) else null },
                writeUpdatedAt = { prefs.edit().putLong("qdc_catalog_updated_at", it).apply() },
                parse = ::parse,
            ).also { cache = application to it }
        }
    }

    suspend fun fetch(context: Context? = null, forceRefresh: Boolean = false): List<ReciterCatalog.Reciter> =
        withContext(Dispatchers.IO) {
            if (context == null) parse(downloadCatalog())
            else persistentCache(context).load(forceRefresh) {
                val connectivity = context.getSystemService(android.net.ConnectivityManager::class.java)
                check(connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
                    ?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) {
                    "Connect to load Quran.com reciters."
                }
                downloadCatalog()
            }
        }

    private suspend fun downloadCatalog(): String = coroutineScope {
        val root = JSONObject(readJson(ENDPOINT))
        val reciters = root.getJSONArray("reciters")
        val permits = Semaphore(3)
        // The reciter list alone does not establish complete-Quran coverage. Its
        // audio-file inventory also supplies exact preview URLs, including 001 vs 1.
        (0 until reciters.length()).map { index -> async {
            permits.withPermit {
                val reciter = reciters.getJSONObject(index)
                val id = reciter.getInt("id")
                require(id > 0)
                val audio = JSONObject(readJson("$ENDPOINT/$id/audio_files")).getJSONArray("audio_files")
                index to audio
            }
        } }.awaitAll().forEach { (index, audio) -> reciters.getJSONObject(index).put("audio_files", audio) }
        root.toString()
    }

    internal fun parse(body: String): List<ReciterCatalog.Reciter> {
        val reciters = JSONObject(body).getJSONArray("reciters")
        return buildList {
            for (index in 0 until reciters.length()) {
                val entry = reciters.getJSONObject(index)
                val id = entry.getInt("id")
                require(id > 0)
                val files = entry.getJSONArray("audio_files")
                val urls = linkedMapOf<Int, String>()
                for (i in 0 until files.length()) {
                    val file = files.getJSONObject(i)
                    // Sudais and Rifai inventories include an unassigned row with
                    // both chapter and URL null. It is not a surah recording.
                    if (file.isNull("chapter_id") && file.isNull("audio_url")) continue
                    val chapter = file.getInt("chapter_id")
                    require(chapter in 1..114 && chapter !in urls) { "Ambiguous QDC chapter inventory" }
                    val url = URL(file.getString("audio_url"))
                    require(url.protocol == "https" && url.host == "download.quranicaudio.com" &&
                        url.userInfo == null && url.port == -1 && url.path.endsWith(".mp3"))
                    urls[chapter] = url.toExternalForm()
                }
                if (!hasCompleteQuran(urls.keys)) continue
                val style = entry.optJSONObject("style")?.optString("name").orEmpty()
                val qirat = entry.optJSONObject("qirat")?.optString("name").orEmpty()
                val name = entry.getString("name").trim()
                require(name.isNotBlank())
                add(ReciterCatalog.Reciter("qdc-$id", name, "$ENDPOINT/$id/", urls.keys,
                    listOf("Quran.com", qirat, style, if (id == 173) "Streaming" else "")
                        .filter(String::isNotBlank).joinToString(" · "), audioUrls = urls))
            }
        }.distinctBy { it.id }.sortedWith(compareBy({ it.name }, { it.riwaya }, { it.id }))
    }

    private fun readJson(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 12_000
            connection.readTimeout = 20_000
            check(connection.responseCode == 200) { "Couldn't load Quran.com reciters" }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally { connection.disconnect() }
    }
}
