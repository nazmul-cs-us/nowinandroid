package com.starception.submission.core.qurandatabase

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class MirroredRecitation(
    val surah: Int,
    val reciter: Int,
    val recordingId: Long,
    val providerJson: String,
    val deliveryUrl: String,
    val audioBytes: Long,
    val audioSha256: String,
)

/** A transport mirror only: original QDC recording identity and timestamps are retained. */
internal class QdcMirrorCatalog(
    private val directory: File,
    private val fetch: (String) -> ByteArray = ::fetchMirrorBytes,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()
    private var lastCheck = 0L
    private var current: JSONObject? = null
    private var loaded = false
    private val disk get() = AtomicFile(File(directory, "catalog.json"))

    private fun refreshCatalogLocked(): JSONObject? {
        if (!loaded) {
            val saved = runCatching { JSONObject(disk.readFully().toString(Charsets.UTF_8)) }.getOrNull()
            current = saved?.optJSONObject("catalog")?.takeIf(::validCatalog)
            lastCheck = saved?.optLong("checked_at", 0L) ?: 0L
            loaded = true
        }
        val age = now() - lastCheck
        // The pointer grows as verified batches finish. Do not pin an early
        // partial catalog for a day; completed local pairs bypass this entirely.
        val lifetime = 60_000L
        if (lastCheck == 0L || age !in 0 until lifetime) {
            try {
                val next = JSONObject(fetch(CATALOG_URL).toString(Charsets.UTF_8))
                require(validCatalog(next)) { "Invalid QDC mirror catalog" }
                current = next
                lastCheck = now()
                directory.mkdirs()
                val output = disk.startWrite()
                try {
                    output.write(JSONObject().put("checked_at", lastCheck).put("catalog", next).toString().toByteArray())
                    disk.finishWrite(output)
                } catch (error: Exception) { disk.failWrite(output); throw error }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                // An unpublished/unreachable mirror does not prevent exact-provider
                // downloads, nor destroy a previously valid mirror catalog.
                lastCheck = now()
            }
        }
        return current
    }

    /** Published matching-pair inventory only; does not download MP3s or every timing file. */
    suspend fun timingCoverage(): Map<Int, Set<Int>>? = lock.withLock {
        val root = refreshCatalogLocked() ?: return@withLock null
        val reciters = root.getJSONArray("reciters")
        buildMap {
            for (i in 0 until reciters.length()) {
                val entry = reciters.getJSONObject(i)
                val id = entry.getInt("id")
                require(id > 0 && !containsKey(id)) { "Ambiguous mirror recording identity" }
                val tracks = entry.optJSONObject("tracks") ?: JSONObject()
                val surahs = tracks.keys().asSequence().mapNotNull { key ->
                    val surah = key.toIntOrNull()?.takeIf { it in 1..114 } ?: return@mapNotNull null
                    val valid = runCatching {
                        val t = tracks.getJSONObject(key)
                        val provider = t.getString("provider_key"); val audio = t.getString("audio_key")
                        validKey(provider, "provider.json") && validKey(audio, "mp3") &&
                            provider.substringBeforeLast('/') == audio.substringBeforeLast('/') &&
                            provider.endsWith("/%03d.provider.json".format(java.util.Locale.US, surah)) &&
                            audio.endsWith("/%03d.mp3".format(java.util.Locale.US, surah)) &&
                            t.getString("provider_sha256").matches(Regex("[0-9a-f]{64}")) &&
                            t.getString("audio_sha256").matches(Regex("[0-9a-f]{64}")) &&
                            t.getLong("audio_bytes") > 0 && t.getLong("recording_id") > 0
                    }.getOrDefault(false)
                    surah.takeIf { valid }
                }.toSet()
                put(id, surahs)
            }
        }
    }

    suspend fun resolve(surah: Int, reciter: Int): MirroredRecitation? = lock.withLock {
        require(surah in 1..114 && reciter > 0)
        val root = refreshCatalogLocked() ?: return@withLock null
        val recordings = root.getJSONArray("reciters")
        val matches = (0 until recordings.length()).map { recordings.getJSONObject(it) }
            .filter { it.optInt("id") == reciter }
        require(matches.size <= 1) { "Ambiguous mirror recording identity" }
        val track = matches.singleOrNull()?.optJSONObject("tracks")?.optJSONObject(surah.toString())
            ?: return@withLock null
        val providerKey = track.getString("provider_key")
        val audioKey = track.getString("audio_key")
        require(validKey(providerKey, "provider.json") && validKey(audioKey, "mp3"))
        require(providerKey.substringBeforeLast('/') == audioKey.substringBeforeLast('/'))
        require(providerKey.endsWith("/%03d.provider.json".format(java.util.Locale.US, surah)) &&
            audioKey.endsWith("/%03d.mp3".format(java.util.Locale.US, surah)))
        val digest = track.getString("provider_sha256")
        val audioDigest = track.getString("audio_sha256")
        require(digest.matches(Regex("[0-9a-f]{64}")) && audioDigest.matches(Regex("[0-9a-f]{64}")))
        val raw = try { fetch("$BASE_URL/$providerKey") }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: java.io.IOException) { return@withLock null }
        require(sha(raw) == digest) { "The mirrored timestamps failed verification" }
        val source = MatchedRecitationRepository.parse(raw.toString(Charsets.UTF_8), surah, reciter)
        require(source.recordingId == track.getLong("recording_id")) { "The mirrored recording identity differs" }
        val bytes = track.getLong("audio_bytes")
        require(bytes > 0)
        MirroredRecitation(surah, reciter, source.recordingId, raw.toString(Charsets.UTF_8),
            "$BASE_URL/$audioKey", bytes, audioDigest)
    }

    private fun validCatalog(json: JSONObject): Boolean = json.optString("schema") == SCHEMA &&
        json.optJSONArray("reciters") != null

    companion object {
        const val BASE_URL = "https://pub-aeff8de563e549db8ec4ee32f72790e4.r2.dev"
        const val CATALOG_URL = "$BASE_URL/audio/quran/matched/catalog.json"
        const val SCHEMA = "starception.qdc-mirror-catalog.v1"
        private var instance: Pair<Context, QdcMirrorCatalog>? = null
        fun get(context: Context): QdcMirrorCatalog = synchronized(this) {
            val app = context.applicationContext
            instance?.takeIf { it.first === app }?.second ?: QdcMirrorCatalog(File(app.filesDir, "quran/qdc_mirror"))
                .also { instance = app to it }
        }
        private fun validKey(key: String, extension: String): Boolean =
            key.startsWith("audio/quran/matched/") && key.endsWith(".$extension") &&
                key.split('/').all { it.isNotEmpty() && it != "." && it != ".." &&
                    it.matches(Regex("[a-zA-Z0-9_.-]+")) }
        private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
    }
}

private fun fetchMirrorBytes(url: String): ByteArray {
    val connection = URL(url).openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 5_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("Accept-Encoding", "identity")
        if (connection.responseCode != 200) throw java.io.IOException("The recitation mirror is unavailable")
        check(connection.url.protocol == "https" && connection.url.host == URL(QdcMirrorCatalog.BASE_URL).host) {
            "Unexpected recitation mirror redirect"
        }
        connection.inputStream.use { input ->
            val bytes = input.readBytesLimited(4 * 1024 * 1024)
            bytes
        }
    } finally { connection.disconnect() }
}

private fun java.io.InputStream.readBytesLimited(limit: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        check(output.size() + count <= limit) { "Mirror metadata is too large" }
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}
