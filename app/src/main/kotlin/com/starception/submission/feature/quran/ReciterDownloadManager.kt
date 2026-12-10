package com.starception.submission.feature.quran

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.starception.submission.core.qurandatabase.CachedMatchedRecitation
import com.starception.submission.core.qurandatabase.MatchedRecitationRepository

/**
 * App-scoped coordinator for externally hosted reciter recordings.
 * MP3Quran recordings are not CDN-manifest assets: keep them in a separate namespace
 * while exposing the same progress/cancel/delete lifecycle as content downloads.
 */
class ReciterDownloadManager private constructor(private val context: Context) {
    companion object {
        @Volatile private var instance: ReciterDownloadManager? = null

        fun get(context: Context): ReciterDownloadManager =
            instance?.takeIf { it.context === context.applicationContext } ?: synchronized(this) {
                instance?.takeIf { it.context === context.applicationContext }
                    ?: ReciterDownloadManager(context.applicationContext).also { instance = it }
            }
    }

    data class DownloadStatus(
        val downloadedSurahs: Int = 0,
        val totalSurahs: Int = 0,
        val downloadedBytes: Long = 0,
        val downloading: Boolean = false,
        val error: String? = null,
        val currentFileProgress: Float = 0f,
        val failedSurahs: Set<Int> = emptySet(),
    ) {
        val progress: Float get() = if (totalSurahs == 0) 0f else
            ((downloadedSurahs + currentFileProgress) / totalSurahs).coerceIn(0f, 1f)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val revisions = MutableStateFlow(0L)
    val changes: StateFlow<Long> = revisions.asStateFlow()
    private fun contentChanged() { revisions.update { it + 1 } }
    data class TransferProgress(val label: String, val progress: Float)
    private val transfers = MutableStateFlow<Map<String, TransferProgress>>(emptyMap())
    val activeTransfer: StateFlow<TransferProgress?> = transfers.map { active ->
        when (active.size) {
            0 -> null
            1 -> active.values.first()
            else -> TransferProgress("Downloading recitations (${active.size})", active.values.map { it.progress }.average().toFloat())
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    private fun publish(key: String, label: String, progress: Float) {
        transfers.update { it + (key to TransferProgress(label, progress.coerceIn(0.001f, 1f))) }
    }
    private fun clear(key: String) { transfers.update { it - key } }

    suspend fun downloadSurah(reciter: ReciterCatalog.Reciter, surah: Int): File {
        if (reciter.qdcRecordingId != null) return downloadMatchedSurah(reciter, surah).file
        cachedFile(reciter, surah)?.let { return it }
        val key = "playback:${reciter.id}:$surah:${java.util.UUID.randomUUID()}"
        publish(key, "Downloading ${reciter.name}", 0f)
        return try {
            val file = ReciterCatalog.download(context, reciter, surah) { progress ->
                publish(key, "Downloading ${reciter.name}", progress)
            }
            // Single-surah playback downloads must refresh an open Storage
            // panel just like a bulk download does.
            withContext(Dispatchers.IO) {
                ReciterCatalog.rememberDownloaded(context, reciter)
                val saved = snapshot(reciter)
                states[reciter.id]?.update { current -> current.copy(
                    downloadedSurahs = saved.downloadedSurahs,
                    totalSurahs = saved.totalSurahs,
                    downloadedBytes = saved.downloadedBytes,
                ) }
                contentChanged()
            }
            file
        } finally { clear(key) }
    }

    suspend fun downloadMatchedSurah(reciter: ReciterCatalog.Reciter, surah: Int,
        onProgress: (Float) -> Unit = {}): CachedMatchedRecitation {
        val id = requireNotNull(reciter.qdcRecordingId)
        require(surah in reciter.surahs)
        val key = "paired:${reciter.id}:$surah:${java.util.UUID.randomUUID()}"
        publish(key, "Saving audio and timings · ${reciter.name}", 0f)
        try {
            val pair = MatchedRecitationRepository.forReciter(context, id).prepare(surah, id) {
                publish(key, "Saving audio and timings · ${reciter.name}", it)
                onProgress(it)
            }
            withContext(Dispatchers.IO) {
                ReciterCatalog.rememberDownloaded(context, reciter)
                val saved = snapshot(reciter)
                states[reciter.id]?.update { current ->
                    current.copy(downloadedSurahs = saved.downloadedSurahs, totalSurahs = saved.totalSurahs,
                        downloadedBytes = saved.downloadedBytes)
                }
                contentChanged()
            }
            return pair
        } finally { clear(key) }
    }

    private val jobs = mutableMapOf<String, Job>()
    private val generation = mutableMapOf<String, Int>()
    private val cancelled = mutableSetOf<String>()
    private val states = java.util.concurrent.ConcurrentHashMap<String, MutableStateFlow<DownloadStatus>>()

    @Synchronized
    fun observe(reciter: ReciterCatalog.Reciter): StateFlow<DownloadStatus> =
        states.getOrPut(reciter.id) { MutableStateFlow(snapshot(reciter)) }.asStateFlow()

    fun cachedFile(reciter: ReciterCatalog.Reciter, surah: Int): File? {
        if (surah !in reciter.surahs) return null
        if (!ReciterCatalog.isSupportedId(reciter.id)) return null
        reciter.qdcRecordingId?.let { id ->
            return MatchedRecitationRepository.forReciter(context, id).cachedPair(surah, id)?.file
        }
        val file = File(context.filesDir, "quran/reciters/${reciter.id}/%03d.mp3".format(java.util.Locale.US, surah))
        return file.takeIf { it.isFile && it.length() > 0 }
    }

    fun localReciterIds(): Set<String> = File(context.filesDir, "quran/reciters")
        .listFiles()?.filter(File::isDirectory)?.map(File::getName)?.toSet().orEmpty()

    fun snapshot(reciter: ReciterCatalog.Reciter): DownloadStatus {
        val files = reciter.surahs.mapNotNull { cachedFile(reciter, it) }
        return DownloadStatus(
            downloadedSurahs = files.size,
            totalSurahs = reciter.surahs.size,
            downloadedBytes = files.sumOf { it.length() },
        )
    }

    /** One reciter has one active job; repeated taps do not start duplicate transfers. */
    @Synchronized
    fun download(reciter: ReciterCatalog.Reciter, surahs: Set<Int> = reciter.surahs) {
        if (jobs[reciter.id]?.isActive == true) return
        require(surahs.all { it in reciter.surahs })
        val state = states.getOrPut(reciter.id) { MutableStateFlow(snapshot(reciter)) }
        cancelled.remove(reciter.id)
        val token = (generation[reciter.id] ?: 0) + 1
        generation[reciter.id] = token
        state.value = state.value.copy(downloading = true, error = null, currentFileProgress = 0f)
        publish(reciter.id, "Downloading ${reciter.name}", state.value.progress)
        val job = scope.launch {
            if (generation[reciter.id] == token) state.value = snapshot(reciter).copy(downloading = true)
            try {
                // Skip saved recordings entirely instead of stepping through
                // every cached file and making resumed progress jump around.
                val remaining = surahs.sorted().filter { cachedFile(reciter, it) == null }
                val failed = mutableSetOf<Int>()
                for ((index, surah) in remaining.withIndex()) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    if (reciter.id in cancelled) throw CancellationException("Cancelled")
                    try {
                        ReciterCatalog.download(context, reciter, surah) { fraction ->
                            if (generation[reciter.id] == token) {
                                state.update { it.copy(currentFileProgress = fraction) }
                                publish(reciter.id,
                                    "Downloading ${reciter.name} · ${index + 1}/${remaining.size}",
                                    state.value.progress)
                            }
                        }
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: Exception) {
                        if (reciter.qdcRecordingId == null) throw error
                        failed += surah
                        continue
                    }
                    ReciterCatalog.rememberDownloaded(context, reciter)
                    if (generation[reciter.id] == token) state.value = snapshot(reciter).copy(downloading = true)
                }
                if (generation[reciter.id] == token) state.value = snapshot(reciter).copy(
                    failedSurahs = failed,
                    error = if (failed.isEmpty()) null else "Audio/timing verification failed for surahs ${failed.sorted().joinToString()}. Saved pairs are safe.")
            } catch (cancelled: CancellationException) {
                if (generation[reciter.id] == token) state.value = snapshot(reciter)
                throw cancelled
            } catch (error: Exception) {
                if (generation[reciter.id] == token) state.value = snapshot(reciter).copy(error = error.message ?: "Download failed")
            } finally {
                if (generation[reciter.id] == token) clear(reciter.id)
                contentChanged()
            }
        }
        jobs[reciter.id] = job
    }

    @Synchronized
    fun cancel(reciterId: String) {
        clear(reciterId)
        cancelled.add(reciterId)
        generation[reciterId] = (generation[reciterId] ?: 0) + 1
        jobs.remove(reciterId)?.cancel()
        states[reciterId]?.let { it.value = it.value.copy(downloading = false, currentFileProgress = 0f) }
    }

    @Synchronized
    fun delete(reciter: ReciterCatalog.Reciter) {
        require(ReciterCatalog.isSupportedId(reciter.id))
        cancel(reciter.id)
        val directory = File(context.filesDir, "quran/reciters/${reciter.id}")
        directory.deleteRecursively()
        ReciterCatalog.forgetDownloaded(context, reciter.id)
        states[reciter.id]?.value = snapshot(reciter)
        contentChanged()
    }
}
