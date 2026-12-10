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

/** One provider response binds the recording URL, identity and timestamps together. */
data class MatchedRecitationSource(
    val surah: Int,
    val reciter: Int,
    val recordingId: Long,
    val audioUrl: String,
    val bytes: Long,
    val durationMs: Long,
    val timings: List<AyahTiming>,
)

data class CachedMatchedRecitation(val source: MatchedRecitationSource, val file: File)

class MatchedRecitationRepository(
    private val directory: File,
    private val fetchMetadata: (String) -> String = ::fetchMatchedMetadata,
    private val download: suspend (String, File, (Float) -> Unit) -> Unit = ::downloadMatchedAudio,
) {
    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun prepare(surah: Int, reciter: Int = AyahTimingRepository.DEFAULT_RECITER_ID,
        progress: (Float) -> Unit = {}): CachedMatchedRecitation = withContext(Dispatchers.IO) {
        require(surah in 1..114 && reciter > 0)
        locks.getOrPut("$reciter-$surah") { Mutex() }.withLock {
            directory.mkdirs()
            val manifest = AtomicFile(File(directory, "$reciter-$surah.json"))
            val saved = runCatching { JSONObject(manifest.readFully().toString(Charsets.UTF_8)) }.getOrNull()
            val cachedJson = saved?.optJSONObject("provider_response")?.toString()
                ?.takeIf { runCatching { parse(it, surah, reciter) }.isSuccess }
            val json = cachedJson ?: fetchMetadata(AyahTimingRepository.timingUrl(surah, reciter))
            val source = parse(json, surah, reciter)
            // Never reuse a legacy/CDN file or a different provider recording.
            val identity = MessageDigest.getInstance("SHA-256").digest(
                "${source.recordingId}|${source.audioUrl}|${source.bytes}|${source.durationMs}".toByteArray())
                .joinToString("") { "%02x".format(it) }
            val file = File(directory, "$reciter-$surah-$identity.mp3")
            // Provider file_size is sometimes stale (109 reports 878720 bytes,
            // but the paired URL serves 713080). Validate the actual transfer
            // against HTTP Content-Length and persist our own length + digest.
            val cached = file.isFile && file.length() == saved?.optLong("audio_bytes", -1) &&
                sha256(file) == saved?.optString("audio_sha256")
            if (!cached) {
                val temporary = File.createTempFile("$reciter-$surah-", ".part", directory)
                try {
                    download(source.audioUrl, temporary, progress)
                    currentCoroutineContext().ensureActive()
                    check(temporary.length() > 0) { "The recording download was empty. Please retry." }
                    check(temporary.renameTo(file)) { "Couldn't save the matched recording." }
                } finally { temporary.delete() }
            }
            currentCoroutineContext().ensureActive()
            val localManifest = JSONObject().put("provider_response", JSONObject(json))
                .put("audio_bytes", file.length()).put("audio_sha256", sha256(file)).toString()
            val stream = manifest.startWrite()
            try { stream.write(localManifest.toByteArray()); manifest.finishWrite(stream) }
            catch (error: Exception) { manifest.failWrite(stream); throw error }
            progress(1f)
            CachedMatchedRecitation(source, file)
        }
    }

    companion object {
        @Volatile private var instance: MatchedRecitationRepository? = null
        fun get(context: Context): MatchedRecitationRepository = instance ?: synchronized(this) {
            instance ?: MatchedRecitationRepository(File(context.applicationContext.filesDir, "quran/matched_audio"))
                .also { instance = it }
        }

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
            val bytes = audio.getLong("file_size")
            val id = audio.getLong("id")
            require(bytes > 0 && id > 0)
            return MatchedRecitationSource(surah, reciter, id, url.toExternalForm(), bytes, duration, timings)
        }
    }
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
