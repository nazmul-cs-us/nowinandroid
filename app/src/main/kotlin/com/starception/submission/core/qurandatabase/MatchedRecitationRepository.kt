package com.starception.submission.core.qurandatabase

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import android.media.MediaMetadataRetriever
import java.io.FileInputStream

/** One provider response binds the recording URL, identity and timestamps together. */
data class MatchedRecitationSource(
    val surah: Int,
    val reciter: Int,
    val recordingId: Long,
    val audioUrl: String,
    val bytes: Long, // Provider hint only; zero means absent. Cache integrity uses measured bytes + SHA-256.
    val durationMs: Long,
    val timings: List<AyahTiming>,
)

data class CachedMatchedRecitation(val source: MatchedRecitationSource, val file: File)

class MatchedRecitationRepository(
    private val directory: File,
    private val fetchMetadata: (String) -> String = ::fetchMatchedMetadata,
    private val expectedAyahs: ((Int) -> Int)? = null,
    private val probeDuration: ((File) -> Long)? = null,
    private val mirror: (suspend (Int, Int) -> MirroredRecitation?)? = null,
    private val download: suspend (String, File, (Float) -> Unit) -> Unit = ::downloadMatchedAudio,
) {
    private val locks = ConcurrentHashMap<String, Mutex>()

    private fun providerJson(saved: JSONObject): String? {
        val json = saved.optJSONObject("provider_response")?.toString() ?: return null
        val expected = saved.optString("provider_response_sha256")
        // Earlier paired caches did not store this field. Preserve those valid
        // caches and add the digest on their next verified prepare.
        if (expected.isNotEmpty() && expected != textSha256(json)) return null
        return json
    }

    private fun source(json: String, surah: Int, reciter: Int): MatchedRecitationSource {
        val source = parse(json, surah, reciter)
        expectedAyahs?.let { require(source.timings.size == it(surah)) { "The recording has incomplete ayah timings." } }
        return source
    }

    private fun audioFile(source: MatchedRecitationSource): File {
        val identity = MessageDigest.getInstance("SHA-256").digest(
            "${source.recordingId}|${source.audioUrl}|${source.bytes}|${source.durationMs}".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(directory, "${source.reciter}-${source.surah}-$identity.mp3")
    }

    /** Fast library check. Playback still verifies the full digest in [prepare]. */
    fun cachedPair(surah: Int, reciter: Int): CachedMatchedRecitation? = runCatching {
        require(surah in 1..114 && reciter > 0)
        val saved = JSONObject(AtomicFile(File(directory, "$reciter-$surah.json")).readFully().toString(Charsets.UTF_8))
        require(saved.optInt("reciter", reciter) == reciter && saved.optInt("surah", surah) == surah)
        val source = source(requireNotNull(providerJson(saved)), surah, reciter)
        val audio = audioFile(source)
        require(audio.isFile && audio.length() > 0 && audio.length() == saved.getLong("audio_bytes"))
        require(saved.getString("audio_sha256").matches(Regex("[0-9a-f]{64}")))
        if (probeDuration != null) require(recitationTimingMatchesDuration(source.timings, saved.optLong("audio_duration_ms", -1)))
        CachedMatchedRecitation(source, audio)
    }.getOrNull()

    suspend fun prepare(surah: Int, reciter: Int = AyahTimingRepository.DEFAULT_RECITER_ID,
        progress: (Float) -> Unit = {}): CachedMatchedRecitation = withContext(Dispatchers.IO) {
        require(surah in 1..114 && reciter > 0)
        locks.getOrPut("$reciter-$surah") { Mutex() }.withLock {
            directory.mkdirs()
            val manifest = AtomicFile(File(directory, "$reciter-$surah.json"))
            val saved = runCatching { JSONObject(manifest.readFully().toString(Charsets.UTF_8)) }.getOrNull()
            val cachedJson = saved?.takeIf { it.optInt("reciter", reciter) == reciter && it.optInt("surah", surah) == surah }
                ?.let(::providerJson)
                ?.takeIf { runCatching { source(it, surah, reciter) }.isSuccess }
            val mirrored = if (cachedJson == null) mirror?.invoke(surah, reciter) else null
            val json = cachedJson ?: mirrored?.providerJson ?: fetchMetadata(AyahTimingRepository.timingUrl(surah, reciter))
            val source = source(json, surah, reciter)
            mirrored?.let { require(it.surah == surah && it.reciter == reciter && it.recordingId == source.recordingId) }
            // Never reuse a legacy/CDN file or a different provider recording.
            val file = audioFile(source)
            // Provider file_size is sometimes stale (109 reports 878720 bytes,
            // but the paired URL serves 713080). Validate the actual transfer
            // against HTTP Content-Length and persist our own length + digest.
            val cached = file.isFile && file.length() == saved?.optLong("audio_bytes", -1) &&
                sha256(file) == saved?.optString("audio_sha256")
            if (!cached) {
                val temporary = File.createTempFile("$reciter-$surah-", ".part", directory)
                try {
                    download(mirrored?.deliveryUrl ?: source.audioUrl, temporary, progress)
                    currentCoroutineContext().ensureActive()
                    check(temporary.length() > 0) { "The recording download was empty. Please retry." }
                    mirrored?.let {
                        check(temporary.length() == it.audioBytes && sha256(temporary) == it.audioSha256) {
                            "The mirrored recording failed verification."
                        }
                    }
                    probeDuration?.let {
                        check(recitationTimingMatchesDuration(source.timings, it(temporary))) {
                            "This recording does not match its ayah timings. It has not been saved as ready."
                        }
                    }
                    check(temporary.renameTo(file)) { "Couldn't save the matched recording." }
                } finally { temporary.delete() }
            }
            currentCoroutineContext().ensureActive()
            val provider = JSONObject(json)
            val localManifest = JSONObject().put("provider_response", provider)
                .put("provider_response_sha256", textSha256(provider.toString()))
                .put("reciter", reciter).put("surah", surah)
                .put("audio_bytes", file.length()).put("audio_sha256", sha256(file))
            probeDuration?.let {
                val duration = it(file)
                check(recitationTimingMatchesDuration(source.timings, duration)) { "The cached audio does not match its timestamps." }
                localManifest.put("audio_duration_ms", duration)
            }
            val stream = manifest.startWrite()
            try { stream.write(localManifest.toString().toByteArray()); manifest.finishWrite(stream) }
            catch (error: Exception) { manifest.failWrite(stream); throw error }
            progress(1f)
            CachedMatchedRecitation(source, file)
        }
    }

    companion object {
        @Volatile private var instance: MatchedRecitationRepository? = null
        fun get(context: Context): MatchedRecitationRepository = instance ?: synchronized(this) {
            instance ?: productionRepository(File(context.applicationContext.filesDir, "quran/matched_audio"), context)
                .also { instance = it }
        }

        private var reciterContext: Context? = null
        private val reciterInstances = mutableMapOf<Int, MatchedRecitationRepository>()
        fun forReciter(context: Context, reciter: Int): MatchedRecitationRepository = synchronized(this) {
            require(reciter > 0)
            val application = context.applicationContext
            if (reciterContext !== application) { reciterInstances.clear(); reciterContext = application }
            reciterInstances.getOrPut(reciter) {
                productionRepository(File(application.filesDir, "quran/reciters/qdc-$reciter"), application)
            }
        }

        private fun productionRepository(directory: File, context: Context) = MatchedRecitationRepository(directory,
            expectedAyahs = { com.starception.submission.feature.quran.BengaliIbnKathir.ayahCounts[it - 1] },
            probeDuration = ::measuredAudioDuration, mirror = QdcMirrorCatalog.get(context)::resolve)

        internal fun parse(json: String, surah: Int, reciter: Int): MatchedRecitationSource {
            val files = JSONObject(json).getJSONArray("audio_files")
            require(files.length() == 1) { "Expected one full-Surah recording." }
            val audio = files.getJSONObject(0)
            require(audio.getInt("chapter_id") == surah)
            val url = URL(audio.getString("audio_url"))
            require(url.protocol == "https" && url.host == "download.quranicaudio.com" &&
                url.userInfo == null && url.port == -1) { "Unsupported recording source." }
            val timings = AyahTimingRepository.parseTimings(json, surah)
            require(timings.isNotEmpty() && timings.first().ayahNumber == 1 &&
                timings.zipWithNext().all { (a, b) -> b.ayahNumber == a.ayahNumber + 1 })
            val duration = audio.getLong("duration")
            require(recitationTimingMatchesDuration(timings, duration)) { "Recording metadata doesn't match the timings." }
            // Kids-repeat and streaming variants omit file_size. The transfer's
            // measured byte count, not this optional/stale hint, verifies the file.
            val bytes = audio.optLong("file_size", 0L).coerceAtLeast(0L)
            val id = audio.getLong("id")
            require(id > 0)
            return MatchedRecitationSource(surah, reciter, id, url.toExternalForm(), bytes, duration, timings)
        }
    }
}

private fun textSha256(json: String): String = MessageDigest.getInstance("SHA-256")
    .digest(json.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

private fun measuredAudioDuration(file: File): Long {
    val metadata = MediaMetadataRetriever()
    return try {
        FileInputStream(file).use { metadata.setDataSource(it.fd) }
        metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            ?.takeIf { it > 0 } ?: error("Couldn't verify the recording duration.")
    } finally { metadata.release() }
}

private suspend fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

private fun matchedConnection(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
    connectTimeout = 15_000
    readTimeout = 30_000
    setRequestProperty("Accept-Encoding", "identity")
}

private fun fetchMatchedMetadata(url: String): String {
    val connection = matchedConnection(url)
    return try {
        check(connection.responseCode == HttpURLConnection.HTTP_OK) { "Couldn't load matched audio metadata." }
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally { connection.disconnect() }
}

private suspend fun downloadMatchedAudio(url: String, file: File, progress: (Float) -> Unit) {
    val connection = matchedConnection(url)
    try {
        check(connection.responseCode == HttpURLConnection.HTTP_OK && connection.url.protocol == "https") {
            "Couldn't download matched audio."
        }
        val length = connection.contentLengthLong
        connection.inputStream.use { input -> FileOutputStream(file).use { output ->
            val buffer = ByteArray(64 * 1024)
            var copied = 0L
            var lastProgress = -1
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                currentCoroutineContext().ensureActive()
                output.write(buffer, 0, count)
                copied += count
                val percent = if (length > 0) ((copied * 100) / length).toInt().coerceIn(0, 100) else 0
                if (percent != lastProgress) { progress(percent / 100f); lastProgress = percent }
            }
            check(copied > 0 && (length <= 0 || copied == length)) { "Incomplete recording download." }
            output.fd.sync()
        } }
    } finally { connection.disconnect() }
}
