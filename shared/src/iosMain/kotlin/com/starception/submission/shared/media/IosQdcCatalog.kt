package com.starception.submission.shared.audio

import com.starception.submission.core.assets.AssetPlatform
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.*

internal object IosQdcCatalog {
    private const val ENDPOINT = "https://api.qurancdn.com/api/qdc/audio/reciters"
    suspend fun fetch(): List<QuranReciterSource> = coroutineScope {
        val body = AssetPlatform.fetchText(ENDPOINT) ?: return@coroutineScope emptyList()
        val reciters = Json.parseToJsonElement(body).jsonObject.getValue("reciters").jsonArray
        val permits = Semaphore(3)
        reciters.map { item -> async {
            permits.withPermit {
                val entry = item.jsonObject; val id = entry.getValue("id").jsonPrimitive.int
                require(id > 0)
                val audio = AssetPlatform.fetchText("$ENDPOINT/$id/audio_files") ?: return@withPermit null
                val files = Json.parseToJsonElement(audio).jsonObject.getValue("audio_files").jsonArray
                val urls = linkedMapOf<Int, String>()
                for (file in files) {
                    val row = file.jsonObject
                    if (row["chapter_id"] == JsonNull && row["audio_url"] == JsonNull) continue
                    val surah = row.getValue("chapter_id").jsonPrimitive.int
                    val url = row.getValue("audio_url").jsonPrimitive.content
                    require(surah in 1..114 && surah !in urls && trustedQdcAudioUrl(url))
                    urls[surah] = url
                }
                if (!com.starception.submission.feature.quran.hasCompleteQuran(urls.keys)) return@withPermit null
                val name = entry.getValue("name").jsonPrimitive.content.trim(); require(name.isNotBlank())
                val style = listOf("Quran.com", entry["qirat"]?.jsonObject?.get("name")?.jsonPrimitive?.content.orEmpty(),
                    entry["style"]?.jsonObject?.get("name")?.jsonPrimitive?.content.orEmpty()).filter(String::isNotBlank).joinToString(" · ")
                QuranReciterSource("qdc-$id", name, "$ENDPOINT/$id/", urls.keys, style, urls)
            }
        } }.awaitAll().filterNotNull().distinctBy { it.id }
    }
}
