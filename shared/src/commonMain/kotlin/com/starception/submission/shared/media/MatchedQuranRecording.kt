package com.starception.submission.shared.audio

import kotlinx.serialization.json.*
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal const val QDC_MIRROR_BASE = "https://pub-aeff8de563e549db8ec4ee32f72790e4.r2.dev"
internal const val QDC_CATALOG_URL = "$QDC_MIRROR_BASE/audio/quran/matched/catalog.json"
internal data class MatchedQuranPair(val reciter: Int, val surah: Int, val recording: Long,
    val providerKey: String, val providerSha256: String, val audioKey: String, val audioSha256: String, val audioBytes: Long)
internal data class QuranAyahTime(val ayah: Int, val fromMs: Long, val toMs: Long)
internal data class MatchedQuranTiming(val reciter: Int, val surah: Int, val recording: Long,
    val durationMs: Long, val times: List<QuranAyahTime>) {
    fun matchesDuration(duration: Long) = duration > 0 && abs(times.last().toMs - duration) <= max(1500L, duration / 100)
    fun ayahAt(positionMs: Long): Int? = times.firstOrNull { positionMs >= it.fromMs && positionMs < it.toMs }?.ayah
}

internal fun parseMatchedQuranCatalog(body: String): Map<Int, Map<Int, MatchedQuranPair>> {
    val root = Json.parseToJsonElement(body).jsonObject
    require(root["schema"]?.jsonPrimitive?.content == "starception.qdc-mirror-catalog.v1")
    val result = linkedMapOf<Int, Map<Int, MatchedQuranPair>>()
    for (item in root.getValue("reciters").jsonArray) {
        val entry = item.jsonObject; val id = entry.getValue("id").jsonPrimitive.int
        require(id > 0 && id !in result)
        result[id] = entry["tracks"]?.jsonObject.orEmpty().mapNotNull { (key, value) ->
            val surah = key.toIntOrNull()?.takeIf { it in 1..114 && it.toString() == key } ?: return@mapNotNull null
            runCatching {
                val t = value.jsonObject; val provider = t.getValue("provider_key").jsonPrimitive.content
                val audio = t.getValue("audio_key").jsonPrimitive.content
                fun valid(path: String) = path.startsWith("audio/quran/matched/") && path.split('/').all {
                    it.isNotBlank() && it != "." && it != ".." && it.all { char -> char.isLetterOrDigit() || char in "_.-" }
                }
                val stem = surah.toString().padStart(3, '0')
                require(valid(provider) && valid(audio) && provider.endsWith("/$stem.provider.json") && audio.endsWith("/$stem.mp3"))
                require(provider.substringBeforeLast('/') == audio.substringBeforeLast('/'))
                val psha = t.getValue("provider_sha256").jsonPrimitive.content
                val asha = t.getValue("audio_sha256").jsonPrimitive.content
                fun digest(s: String) = s.length == 64 && s.all { it in "0123456789abcdef" }
                require(digest(psha) && digest(asha))
                val recording = t.getValue("recording_id").jsonPrimitive.long; val bytes = t.getValue("audio_bytes").jsonPrimitive.long
                require(recording > 0 && bytes > 0)
                surah to MatchedQuranPair(id, surah, recording, provider, psha, audio, asha, bytes)
            }.getOrNull()
        }.toMap()
    }
    return result
}

internal fun parseMatchedQuranTiming(body: String, pair: MatchedQuranPair, expectedAyahs: Int): MatchedQuranTiming {
    val files = Json.parseToJsonElement(body).jsonObject.getValue("audio_files").jsonArray
    require(files.size == 1)
    val file = files.single().jsonObject
    require(file.getValue("chapter_id").jsonPrimitive.int == pair.surah && file.getValue("id").jsonPrimitive.long == pair.recording)
    require(trustedQdcAudioUrl(file.getValue("audio_url").jsonPrimitive.content))
    val times = file.getValue("verse_timings").jsonArray.mapIndexed { index, item ->
        val row = item.jsonObject
        require(row.getValue("verse_key").jsonPrimitive.content == "${pair.surah}:${index + 1}")
        val from = row.getValue("timestamp_from").jsonPrimitive.long; val to = row.getValue("timestamp_to").jsonPrimitive.long
        require(from >= 0 && to > from)
        QuranAyahTime(index + 1, from, to)
    }
    require(expectedAyahs > 0 && times.size == expectedAyahs && times.zipWithNext().all { (a, b) -> b.fromMs >= a.toMs })
    return MatchedQuranTiming(pair.reciter, pair.surah, pair.recording, file.getValue("duration").jsonPrimitive.long, times)
        .also { require(it.matchesDuration(it.durationMs)) }
}

internal data class ReciterTimingSupport(val available: Boolean, val label: String)
internal fun reciterTimingSupport(source: QuranReciterSource, coverage: Map<Int, Set<Int>>?, surah: Int?): ReciterTimingSupport {
    val id = source.qdcRecordingId ?: return ReciterTimingSupport(false, "Audio only · no ayah highlighting")
    if (coverage == null) return ReciterTimingSupport(false, "Timing availability unverified")
    val timed = coverage[id].orEmpty().intersect(source.availableSurahs)
    val available = if (surah == null) timed.isNotEmpty() else surah in timed
    return ReciterTimingSupport(available, when {
        available && surah != null -> "Ayah-synced for this Surah · ${timed.size}/114 supported"
        available -> "Ayah-synced · ${timed.size}/114 surahs supported"
        surah != null && timed.isNotEmpty() -> "No verified timings for this Surah"
        else -> "No verified ayah timings"
    })
}

/** Snapshot the exact loaded pair in the playback owner; selection changes cannot retime an old track. */
internal object QuranTimingRegistry {
    private val entries = MutableStateFlow<Map<String, MatchedQuranTiming>>(emptyMap())
    fun register(url: String, timing: MatchedQuranTiming) {
        entries.update { old -> (old - url + (url to timing)).entries.toList().takeLast(4).associate { it.key to it.value } }
    }
    fun get(url: String) = entries.value[url]
}
