package com.starception.submission.shared.audio

import com.starception.submission.core.assets.AssetPlatform
import com.starception.submission.shared.quran.createQuranVerseRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import platform.AVFAudio.AVAudioFile
import platform.Foundation.NSURL
import kotlin.time.Clock

/** Transport mirror only. Never retime audio or substitute a different reciter/recording. */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
internal object IosQdcMatches {
    private val lock = Mutex()
    private var catalog: Map<Int, Map<Int, MatchedQuranPair>>? = null
    private var checkedAt = 0L
    private fun readyKey(id: Int, surah: Int) = "quran/matched/qdc-$id/${surah.toString().padStart(3, '0')}.ready.json"

    private suspend fun inventoryLocked(): Map<Int, Map<Int, MatchedQuranPair>>? {
        if (catalog == null) catalog = AssetPlatform.cachedText("quran/matched/catalog.json")?.let {
            runCatching { parseMatchedQuranCatalog(it) }.getOrNull()
        }
        val now = Clock.System.now().toEpochMilliseconds()
        if (checkedAt == 0L || now - checkedAt !in 0..60_000) {
            checkedAt = now
            try {
                AssetPlatform.fetchText(QDC_CATALOG_URL)?.let { body ->
                    val parsed = parseMatchedQuranCatalog(body)
                    catalog = parsed
                    AssetPlatform.writeCachedText("quran/matched/catalog.json", body)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Retain the last valid inventory when offline or unpublished. */ }
        }
        return catalog
    }
    suspend fun coverage(): Map<Int, Set<Int>>? = lock.withLock { inventoryLocked()?.mapValues { it.value.keys } }
    private fun ready(id: Int, surah: Int): JsonObject? = AssetPlatform.cachedText(readyKey(id, surah))?.let {
        runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull()
    }
    fun cachedUrl(id: Int, surah: Int): String? {
        val saved = ready(id, surah) ?: return null
        val key = saved["audio_key"]?.jsonPrimitive?.content ?: return null
        if (!key.startsWith("quran/reciters/qdc-$id/")) return null
        return AssetPlatform.cachedPath(key)?.let { path ->
            path.takeIf { AssetPlatform.fileSize(it) == saved["audio_bytes"]?.jsonPrimitive?.longOrNull }
                ?.let { NSURL.fileURLWithPath(it).absoluteString }
        }
    }

    suspend fun prepare(source: QuranReciterSource, surah: Int,
        onProgress: (Long, Long) -> Unit = { _, _ -> }): String = lock.withLock {
        val id = requireNotNull(source.qdcRecordingId)
        require(surah in source.availableSurahs)
        val pair = inventoryLocked()?.get(id)?.get(surah)
            ?: error("No verified matching audio/timestamps for this Surah. Choose another recording or an audio-only reciter.")
        withContext(Dispatchers.Default) {
            val stem = surah.toString().padStart(3, '0')
            val providerKey = "quran/matched/qdc-$id/$stem.${pair.recording}.${pair.providerSha256.take(16)}.provider.json"
            val provider = verifiedPath(providerKey, pair.providerSha256, null)
                ?: AssetPlatform.download("$QDC_MIRROR_BASE/${pair.providerKey}", providerKey, expectedSha256 = pair.providerSha256)
                ?: error("Unable to verify the timestamps for this recording.")
            val body = AssetPlatform.cachedText(providerKey) ?: error("The verified timing snapshot is unavailable.")
            require(AssetPlatform.fileSha256(provider).equals(pair.providerSha256, true))
            val count = createQuranVerseRepository().getSurahMetadata(surah)?.totalVerses
                ?: error("Download Quran text first so complete verse timing coverage can be verified.")
            val timing = parseMatchedQuranTiming(body, pair, count)
            val audioKey = "quran/reciters/qdc-$id/$stem.${pair.recording}.${pair.audioSha256.take(16)}.mp3"
            val audio = verifiedPath(audioKey, pair.audioSha256, pair.audioBytes)
                ?: AssetPlatform.download("$QDC_MIRROR_BASE/${pair.audioKey}", audioKey,
                    expectedSize = pair.audioBytes, expectedSha256 = pair.audioSha256, onProgress = onProgress)
                ?: error("The matching audio could not be verified.")
            val file = AVAudioFile(forReading = NSURL.fileURLWithPath(audio), error = null)
            val rate = file.processingFormat.sampleRate
            require(rate > 0 && file.length > 0)
            require(timing.matchesDuration((file.length / rate * 1000).toLong())) { "The audio duration does not match its timestamps." }
            val previous = ready(id, surah)?.get("assets")?.jsonArray.orEmpty().map { it.jsonPrimitive.content }
            val owned = (previous + listOf(providerKey, audioKey)).distinct()
            require(AssetPlatform.writeCachedText(readyKey(id, surah), buildJsonObject {
                put("reciter", id); put("surah", surah); put("recording", pair.recording)
                put("audio_key", audioKey); put("audio_bytes", pair.audioBytes)
                put("assets", buildJsonArray { owned.forEach { add(it) } })
            }.toString()))
            val url = requireNotNull(NSURL.fileURLWithPath(audio).absoluteString)
            QuranTimingRegistry.register(url, timing)
            url
        }
    }

    private fun verifiedPath(key: String, sha: String, bytes: Long?): String? = AssetPlatform.cachedPath(key)?.takeIf {
        (bytes == null || AssetPlatform.fileSize(it) == bytes) && AssetPlatform.fileSha256(it).equals(sha, true)
    }
    fun delete(id: Int, surah: Int): Boolean {
        val saved = ready(id, surah) ?: return false
        saved["assets"]?.jsonArray.orEmpty().forEach { field ->
            val key = field.jsonPrimitive.content
            if (key.startsWith("quran/reciters/qdc-$id/") || key.startsWith("quran/matched/qdc-$id/")) AssetPlatform.delete(key)
        }
        return AssetPlatform.delete(readyKey(id, surah))
    }
}
