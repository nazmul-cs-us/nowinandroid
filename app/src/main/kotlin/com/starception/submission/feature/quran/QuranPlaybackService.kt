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

package com.starception.submission.feature.quran

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.media.session.MediaButtonReceiver
import com.starception.submission.R
import com.starception.submission.download.AudioDownloadHelper
import com.starception.submission.download.AssetDownloadManager
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.starception.submission.core.qurandatabase.MatchedRecitationRepository
import com.starception.submission.core.qurandatabase.CachedMatchedRecitation
import com.starception.submission.core.qurandatabase.recitationTimingMatchesDuration

data class MatchedAudioDownloadState(val surah: Int? = null, val downloading: Boolean = false,
    val progress: Float = 0f, val error: String? = null)

@AndroidEntryPoint
class QuranPlaybackService : Service() {

    private val reciterScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var reciterJob: Job? = null
    private val matchedDownload = MutableStateFlow(MatchedAudioDownloadState())
    val matchedAudioDownload = matchedDownload.asStateFlow()
    private var matchedRequest = 0L
    private val binder = QuranBinder()
    private var mediaPlayer: MediaPlayer? = null
    // Querying duration/position while MediaPlayer is preparing can emit an
    // asynchronous -38 error on Samsung, even inside runCatching.
    private var playerReady = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var mediaSession: MediaSessionCompat? = null
    private val handler = Handler(Looper.getMainLooper())
    private var progressUpdateRunnable: Runnable? = null

    private var currentSurahIndex = 0
    private var audioLanguage = AudioLanguage.ARABIC_ONLY
    private var wasPlayingBeforeChange = false

    @Inject lateinit var audioDownloadHelper: AudioDownloadHelper

    var onPlaybackStateChanged: ((Boolean) -> Unit)? = null
    var onSurahChanged: ((Int) -> Unit)? = null
    var onProgressChanged: ((Int, Int) -> Unit)? = null

    // Secondary callbacks for the global media controller (does not overwrite primary callbacks)
    var onGlobalPlaybackStateChanged: ((Boolean) -> Unit)? = null
    var onGlobalSurahChanged: ((Int) -> Unit)? = null

    // Callback when audio file needs downloading (cdnKey, fileSize)
    var onAudioNeedsDownload: ((String, Long?) -> Unit)? = null

    // Course mode callbacks and state
    var onPositionChanged: ((Int) -> Unit)? = null
    var onSurahCompleted: ((Int) -> Unit)? = null
    private var isPlayingForCourse = false
    private var coursePositionUpdateRunnable: Runnable? = null

    companion object {
        private var activeService: java.lang.ref.WeakReference<QuranPlaybackService>? = null
        internal fun pauseActive() {
            activeService?.get()?.let {
                it.wasPlayingBeforeChange = false
                it.cancelMatchedAudioDownload()
                it.reciterJob?.cancel()
                it.reciterJob = null
                if (it.isPlaying()) it.togglePlayPause()
            }
        }
        private const val NOTIFICATION_ID = 2001
        private const val CHANNEL_ID = "quran_playback_channel"
        const val ACTION_PLAY = "com.starception.submission.ACTION_PLAY"
        const val ACTION_PLAY_SURAH = "com.starception.submission.ACTION_PLAY_SURAH"
        const val ACTION_CHANGE_RECITER = "com.starception.submission.ACTION_CHANGE_RECITER"
        const val EXTRA_AUTO_PLAY = "auto_play"
        const val ACTION_RESUME = "com.starception.submission.ACTION_RESUME"
        const val EXTRA_SURAH_NUMBER = "surah_number"
        const val ACTION_PAUSE = "com.starception.submission.ACTION_PAUSE"
        const val ACTION_NEXT = "com.starception.submission.ACTION_NEXT"
        const val ACTION_PREVIOUS = "com.starception.submission.ACTION_PREVIOUS"
        const val ACTION_STOP = "com.starception.submission.ACTION_STOP"

        /** Control only an existing player; do not create an idle service/wake lock for “pause”. */
        internal fun handleHandsFreeControl(action: String): Boolean {
            val service = activeService?.get() ?: return false
            val active = service.mediaSession?.controller?.playbackState?.state in
                listOf(PlaybackStateCompat.STATE_PLAYING, PlaybackStateCompat.STATE_PAUSED) || service.reciterJob?.isActive == true
            return when (action) {
                ACTION_PAUSE -> if (service.isPlaying()) { service.togglePlayPause(); true } else false
                ACTION_RESUME -> if (service.mediaSession?.controller?.playbackState?.state == PlaybackStateCompat.STATE_PAUSED) {
                    service.togglePlayPause(); true
                } else false
                ACTION_NEXT -> if (active) { service.playNext(); true } else false
                ACTION_PREVIOUS -> if (active) { service.playPrevious(); true } else false
                ACTION_STOP -> if (active) { service.stopPlayback(); true } else false
                else -> false
            }
        }
    }

    inner class QuranBinder : Binder() {
        fun getService(): QuranPlaybackService = this@QuranPlaybackService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        activeService = java.lang.ref.WeakReference(this)
        super.onCreate()
        Log.d("QuranService", "Service created")
        createNotificationChannel()
        acquireWakeLock()
        initializeMediaSession()
        initializePlayer()
        com.starception.submission.media.TravelDuaInterruption.controller.register(this) {
            val player = mediaPlayer
            if (player?.isPlaying == true) {
                togglePlayPause()
                val resume: () -> Unit = {
                    if (mediaPlayer === player && !player.isPlaying) togglePlayPause()
                }
                resume
            } else null
        }
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "QuranPlayer::WakeLock",
        ).apply {
            acquire(10 * 60 * 60 * 1000L) // 10 hours
        }
    }

    private fun initializeMediaSession() {
        mediaSession = MediaSessionCompat(this, "QuranPlaybackService").apply {
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS,
            )

            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    if (!isPlaying()) {
                        togglePlayPause()
                    }
                }

                override fun onPause() {
                    com.starception.submission.media.TravelDuaInterruption.controller.cancel(this@QuranPlaybackService)
                    if (isPlaying()) {
                        togglePlayPause()
                    }
                }

                override fun onSkipToNext() {
                    if (recitationTrack?.matchedSource != null) {
                        playSurah((currentSurahIndex + 1) % QuranData.surahs.size, shouldAutoPlay = true)
                    } else playNext()
                }

                override fun onSkipToPrevious() {
                    playPrevious()
                }

                override fun onSeekTo(pos: Long) {
                    seekTo(pos.toInt())
                }

                override fun onStop() {
                    stopSelf()
                }
            })

            isActive = true
        }
    }

    private fun initializePlayer() {
        playerReady = false
        mediaPlayer = MediaPlayer().apply {
            setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            setOnSeekCompleteListener { player ->
                if (mediaPlayer !== player || !playerReady) return@setOnSeekCompleteListener
                onProgressChanged?.invoke(getCurrentPosition(), getDuration())
                updatePlaybackState(if (player.isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED)
            }
            setOnCompletionListener {
                if (recitationTrack?.singleAyah != null) {
                    recitationTrack = null
                    stopProgressUpdates()
                    stopCoursePositionUpdates()
                    isPlayingForCourse = false
                    onPlaybackStateChanged?.invoke(false)
                    onGlobalPlaybackStateChanged?.invoke(false)
                    updatePlaybackState(PlaybackStateCompat.STATE_STOPPED)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else if (isPlayingForCourse) {
                    // In course mode, notify completion instead of auto-playing next
                    Log.i("QuranService", "🕌 Surah $currentSurahIndex completed in course mode")
                    stopCoursePositionUpdates()
                    onSurahCompleted?.invoke(currentSurahIndex)
                } else {
                    // Normal mode - auto-play next
                    playNext()
                }
            }
            setOnPreparedListener { mp ->
                if (mediaPlayer !== mp) return@setOnPreparedListener
                playerReady = true
                recitationTrack?.matchedSource?.let { source ->
                    if (!recitationTimingMatchesDuration(source.timings, mp.duration.toLong())) {
                        recitationTrack = null
                        matchedDownload.value = MatchedAudioDownloadState(source.surah,
                            error = "The downloaded recording's duration doesn't match its ayah timings.")
                        onPlaybackStateChanged?.invoke(false)
                        onGlobalPlaybackStateChanged?.invoke(false)
                        updatePlaybackState(PlaybackStateCompat.STATE_ERROR)
                        return@setOnPreparedListener
                    }
                }
                // Only auto-start if we were playing before the track change
                if (wasPlayingBeforeChange) {
                    if (deferForTravelDua(mp)) return@setOnPreparedListener
                    mp.start()
                    onPlaybackStateChanged?.invoke(true)
                    onGlobalPlaybackStateChanged?.invoke(true)
                    updatePlaybackState(PlaybackStateCompat.STATE_PLAYING)
                    startProgressUpdates()
                    onProgressChanged?.invoke(mp.currentPosition, mp.duration)
                } else {
                    // Stay paused
                    onPlaybackStateChanged?.invoke(false)
                    onGlobalPlaybackStateChanged?.invoke(false)
                    updatePlaybackState(PlaybackStateCompat.STATE_PAUSED)
                }
                onProgressChanged?.invoke(0, mp.duration)
                updateMediaSessionMetadata() // Update with actual duration
                updateNotification()
            }
            setOnErrorListener { failedPlayer, what, extra ->
                if (mediaPlayer !== failedPlayer) return@setOnErrorListener true
                playerReady = false
                recitationTrack = null
                Log.e("QuranService", "MediaPlayer error: what=$what, extra=$extra")
                true
            }
        }
    }

    var currentReciterName: String? = null
        private set
    private var recitationGeneration = 0L
    private var recitationTrack: com.starception.submission.core.qurandatabase.QuranRecitationTrack? = null

    fun getRecitationSnapshot(): com.starception.submission.core.qurandatabase.QuranRecitationSnapshot? {
        val track = recitationTrack ?: return null
        return com.starception.submission.core.qurandatabase.QuranRecitationSnapshot(track,
            getCurrentPosition().toLong(), getDuration().toLong())
    }

    fun playSurah(index: Int, shouldAutoPlay: Boolean = true) {
        if (shouldAutoPlay) com.starception.submission.feature.quran.SurahTafsirPlayback.owner.stop()
        reciterJob?.cancel()
        reciterJob = null
        matchedRequest++
        matchedDownload.value = MatchedAudioDownloadState()
        try {
            Log.d("PlaybackTrace", "🎵 playSurah(index=$index, shouldAutoPlay=$shouldAutoPlay) | mediaPlayer=${mediaPlayer != null} | lang=$audioLanguage")
            // Save the current playing state before changing tracks
            wasPlayingBeforeChange = shouldAutoPlay

            currentSurahIndex = index
            val reciterPreferences = getSharedPreferences("quran_reciter", Context.MODE_PRIVATE)
            val selectedId = if (audioLanguage == AudioLanguage.ARABIC_ONLY)
                reciterPreferences.getString("selected_id", null) else null
            val qdcId = selectedId?.let(QdcReciterCatalog::recordingId)
            if (qdcId != null) {
                val reciter = ReciterCatalog.Reciter(selectedId,
                    reciterPreferences.getString("selected_name", DEFAULT_RECITER_NAME).orEmpty(),
                    "${QdcReciterCatalog.ENDPOINT}/$qdcId/", (1..114).toSet(),
                    reciterPreferences.getString("selected_riwayah", "Quran.com").orEmpty())
                prepareMatchedAudio(index, shouldAutoPlay, selectSource = false, reciter = reciter)
                return
            }
            if (audioLanguage == AudioLanguage.ARABIC_ONLY && selectedId == null &&
                reciterPreferences.getBoolean("selected_matched_audio", false)) {
                prepareMatchedAudio(index, shouldAutoPlay, selectSource = false)
                return
            }
            val selectedFile = selectedId?.takeIf { it.matches(Regex("[0-9]+-[0-9]+")) }
                ?.let { id ->
                    File(filesDir, "quran/reciters/$id/%03d.mp3".format(java.util.Locale.US, index + 1))
                        .takeIf { it.isFile && it.length() > 0L }
                }
            val selectedServer = reciterPreferences.getString("selected_server", null)
            val selectedSurahs = reciterPreferences.getString("selected_surahs", "").orEmpty()
                .split(',').mapNotNull { it.toIntOrNull() }.filter { it in 1..114 }.toSet()
            if (selectedFile == null && selectedId != null && selectedId.matches(Regex("[0-9]+-[0-9]+"))) {
                if (isPlaying()) mediaPlayer?.pause()
                onPlaybackStateChanged?.invoke(false)
                onGlobalPlaybackStateChanged?.invoke(false)
                reciterJob = reciterScope.launch {
                    try {
                        val source = if (selectedServer != null && selectedSurahs.isNotEmpty()) {
                            ReciterCatalog.Reciter(selectedId,
                                reciterPreferences.getString("selected_name", "Reciter").orEmpty(),
                                selectedServer, selectedSurahs, "")
                        } else {
                            ReciterCatalog.fetch(this@QuranPlaybackService).firstOrNull { it.id == selectedId }
                                ?: error("Selected reciter is no longer available")
                        }
                        ReciterDownloadManager.get(this@QuranPlaybackService).downloadSurah(source, index + 1)
                        ensureActive()
                        reciterJob = null
                        playSurah(index, shouldAutoPlay)
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: Exception) {
                        Log.e("QuranService", "Selected reciter download failed", error)
                        android.widget.Toast.makeText(this@QuranPlaybackService,
                            "Unable to download reciter audio. Please retry.", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
                return
            }
            var audioFile = selectedFile ?: resolveAudioFile(index)
            Log.d("PlaybackTrace", "🎵 audioFile=${audioFile?.absolutePath} | exists=${audioFile?.exists()} | size=${audioFile?.length()}")

            if (audioFile == null || !audioFile.exists()) {
                // Fetch the chosen translation from our CDN even when Arabic
                // is already cached. Play Arabic in the meantime; the download
                // completion callback switches to the requested language.
                if (audioLanguage != AudioLanguage.ARABIC_ONLY) {
                    audioDownloadHelper.getQuranCdnKey(index, audioLanguage)?.let { cdnKey ->
                        onAudioNeedsDownload?.invoke(cdnKey, null)
                    }
                    val arabicFile = resolveAudioFile(index, AudioLanguage.ARABIC_ONLY)
                    if (arabicFile != null && arabicFile.exists()) {
                        Log.i(
                            "QuranService",
                            "Audio for $audioLanguage not found; falling back to Arabic for surah $index",
                        )
                        audioFile = arabicFile
                    }
                }
            }

            if (audioFile == null || !audioFile.exists()) {
                // Still no audio: trigger on-demand download for Arabic,
                // since it is the most universally available rendition.
                val cdnKey = audioDownloadHelper.getQuranCdnKey(
                    index,
                    if (audioLanguage != AudioLanguage.ARABIC_ONLY) AudioLanguage.ARABIC_ONLY else audioLanguage,
                )
                if (cdnKey != null && onAudioNeedsDownload != null) {
                    Log.i("QuranService", "Audio not found, requesting download: $cdnKey")
                    onAudioNeedsDownload?.invoke(cdnKey, null)
                } else {
                    Log.e("QuranService", "Audio file not found and no download handler available | cdnKey=$cdnKey | hasHandler=${onAudioNeedsDownload != null}")
                }
                return
            }

            currentReciterName = when {
                selectedFile != null -> ReciterSelectionStore(this).current().name
                // CDN translation recordings are also recited by Mishary.
                else -> DEFAULT_RECITER_NAME
            }

            // Samsung's MediaPlayer can enter an unrecoverable native error
            // state after a failed prepare — reset() does not clear it, and
            // every subsequent setDataSource/prepareAsync fails with -38.
            // Always play through a freshly created player, and pass the
            // file by descriptor: some Samsung builds reject path-based
            // data sources for OGG files in app-private storage.
            runCatching { mediaPlayer?.release() }
            initializePlayer()
            mediaPlayer?.apply {
                Log.d("PlaybackTrace", "🎵 fresh player: setDataSource(fd)+prepareAsync")
                try {
                    java.io.FileInputStream(audioFile).use { fis ->
                        setDataSource(fis.fd)
                    }
                } catch (e: Exception) {
                    Log.e("PlaybackTrace", "🎵 setDataSource(fd) failed: ${e.message}, falling back to path")
                    setDataSource(audioFile.absolutePath)
                }
                recitationTrack = com.starception.submission.core.qurandatabase.QuranRecitationTrack(index + 1,
                    ++recitationGeneration)
                prepareAsync()
            } ?: Log.e("PlaybackTrace", "🎵 mediaPlayer is NULL after init!")

            onSurahChanged?.invoke(index)
            onGlobalSurahChanged?.invoke(index)
            updateMediaSessionMetadata()
            startForeground(NOTIFICATION_ID, createNotification())
        } catch (e: Exception) {
            Log.e("QuranService", "Failed to play surah", e)
        }
    }

    /** User explicitly requests switching recordings; keep current audio until the pair is ready. */
    fun enableMatchedAudio(index: Int) {
        require(index in QuranData.surahs.indices)
        reciterJob?.cancel()
        reciterJob = null
        prepareMatchedAudio(index, shouldAutoPlay = true, selectSource = true)
    }

    private fun prepareMatchedAudio(index: Int, shouldAutoPlay: Boolean, selectSource: Boolean,
        reciter: ReciterCatalog.Reciter? = null) {
        val request = ++matchedRequest
        matchedDownload.value = MatchedAudioDownloadState(index + 1, downloading = true)
        if (!selectSource) {
            if (isPlaying()) mediaPlayer?.pause()
            onPlaybackStateChanged?.invoke(false)
            onGlobalPlaybackStateChanged?.invoke(false)
        }
        reciterJob = reciterScope.launch {
            try {
                val progressCallback: (Float) -> Unit = { progress ->
                    if (matchedRequest == request) matchedDownload.value =
                        MatchedAudioDownloadState(index + 1, downloading = true, progress = progress)
                }
                val recording = if (reciter == null) {
                    MatchedRecitationRepository.get(this@QuranPlaybackService).prepare(index + 1, progress = progressCallback)
                } else {
                    ReciterDownloadManager.get(this@QuranPlaybackService).downloadMatchedSurah(reciter, index + 1, progressCallback)
                }
                ensureActive()
                if (matchedRequest != request) return@launch
                reciterJob = null
                if (selectSource) {
                    audioLanguage = AudioLanguage.ARABIC_ONLY
                    ReciterSelectionStore(this@QuranPlaybackService).selectMatchedAudio()
                }
                matchedDownload.value = MatchedAudioDownloadState()
                playMatchedRecording(index, recording, shouldAutoPlay, reciter?.name ?: DEFAULT_RECITER_NAME)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (matchedRequest == request) {
                    reciterJob = null
                    matchedDownload.value = MatchedAudioDownloadState(index + 1,
                        error = "Audio and its timings couldn't be verified or downloaded. Your existing recordings are unchanged.")
                    android.widget.Toast.makeText(this@QuranPlaybackService,
                        "This surah's paired audio and timings couldn't be verified or downloaded. Saved recordings are unchanged.",
                        android.widget.Toast.LENGTH_LONG).show()
                    Log.e("QuranService", "Matched audio download failed for ${index + 1}", error)
                }
            }
        }
    }

    fun cancelMatchedAudioDownload() {
        if (!matchedDownload.value.downloading) return
        matchedRequest++
        reciterJob?.cancel()
        reciterJob = null
        matchedDownload.value = MatchedAudioDownloadState()
    }

    private fun playMatchedRecording(index: Int, recording: CachedMatchedRecitation, autoPlay: Boolean,
        reciterName: String = DEFAULT_RECITER_NAME) {
        stopCoursePositionUpdates()
        isPlayingForCourse = false
        stopProgressUpdates()
        currentSurahIndex = index
        currentReciterName = "$reciterName · Ayah-synced"
        wasPlayingBeforeChange = autoPlay
        runCatching { mediaPlayer?.release() }
        initializePlayer()
        mediaPlayer?.apply {
            java.io.FileInputStream(recording.file).use { setDataSource(it.fd) }
            recitationTrack = com.starception.submission.core.qurandatabase.QuranRecitationTrack(index + 1,
                ++recitationGeneration, timingReciterId = recording.source.reciter, matchedSource = recording.source)
            prepareAsync()
        }
        onSurahChanged?.invoke(index)
        onGlobalSurahChanged?.invoke(index)
        updateMediaSessionMetadata()
        startForeground(NOTIFICATION_ID, createNotification())
    }

    /**
     * Re-resolve and play after a download completes.
     * Called by the ViewModel once the on-demand download finishes.
     */
    fun playAfterDownload(index: Int) {
        Log.i("QuranService", "Playing after download: surah $index")
        playSurah(index, shouldAutoPlay = true)
    }

    /** Play a downloaded alternate reciter track using the existing media session. */
    fun playDownloadedReciterSurah(index: Int, file: File, reciterName: String) {
        require(index in 0 until QuranData.surahs.size)
        require(file.isFile && file.length() > 0L)
        reciterJob?.cancel()
        reciterJob = null
        matchedRequest++
        matchedDownload.value = MatchedAudioDownloadState()
        audioLanguage = AudioLanguage.ARABIC_ONLY
        currentReciterName = reciterName
        currentSurahIndex = index
        wasPlayingBeforeChange = true
        runCatching {
            mediaPlayer?.release()
            initializePlayer()
            mediaPlayer?.apply {
                setDataSource(file.absolutePath)
                recitationTrack = com.starception.submission.core.qurandatabase.QuranRecitationTrack(index + 1, ++recitationGeneration)
                prepareAsync()
            }
            onSurahChanged?.invoke(index)
            onGlobalSurahChanged?.invoke(index)
            updateMediaSessionMetadata()
            startForeground(NOTIFICATION_ID, createNotification())
        }.onFailure { Log.e("QuranService", "Alternate reciter playback failed: $reciterName", it) }
    }

    fun togglePlayPause() {
        if (reciterJob?.isActive == true) {
            val controlExistingAudio = matchedDownload.value.downloading && isPlaying()
            reciterJob?.cancel()
            reciterJob = null
            matchedRequest++
            matchedDownload.value = MatchedAudioDownloadState()
            if (!controlExistingAudio) return
        }
        if (!playerReady) {
            wasPlayingBeforeChange = !wasPlayingBeforeChange
            return
        }
        mediaPlayer?.let { player ->
            if (player.isPlaying) {
                player.pause()
                onPlaybackStateChanged?.invoke(false)
                onGlobalPlaybackStateChanged?.invoke(false)
                updatePlaybackState(PlaybackStateCompat.STATE_PAUSED)
                updateNotification()
                stopProgressUpdates()
                onProgressChanged?.invoke(player.currentPosition, player.duration)
            } else {
                if (deferForTravelDua(player)) return
                com.starception.submission.feature.quran.SurahTafsirPlayback.owner.stop()
                player.start()
                onPlaybackStateChanged?.invoke(true)
                onGlobalPlaybackStateChanged?.invoke(true)
                updatePlaybackState(PlaybackStateCompat.STATE_PLAYING)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForeground(NOTIFICATION_ID, createNotification())
                } else {
                    updateNotification()
                }
                startProgressUpdates()
                onProgressChanged?.invoke(player.currentPosition, player.duration)
            }
        }
    }

    fun playNext() {
        // Preserve the current playing state
        val shouldAutoPlay = isPlaying()
        currentSurahIndex = (currentSurahIndex + 1) % QuranData.surahs.size
        playSurah(currentSurahIndex, shouldAutoPlay)
    }

    private fun deferForTravelDua(player: MediaPlayer): Boolean =
        com.starception.submission.media.TravelDuaInterruption.controller.deferIfInterrupted(this) {
            if (mediaPlayer === player && !player.isPlaying) togglePlayPause()
        }

    fun playPrevious() {
        // Preserve the current playing state
        val shouldAutoPlay = isPlaying()
        currentSurahIndex = if (currentSurahIndex > 0) currentSurahIndex - 1 else QuranData.surahs.size - 1
        playSurah(currentSurahIndex, shouldAutoPlay)
    }

    fun setAudioLanguage(language: AudioLanguage) {
        if (audioLanguage != language) cancelMatchedAudioDownload()
        audioLanguage = language
    }

    fun getAudioLanguage(): AudioLanguage = audioLanguage

    fun isPlaying(): Boolean = playerReady && runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)

    fun getCurrentPosition(): Int = if (playerReady) runCatching { mediaPlayer?.currentPosition ?: 0 }.getOrDefault(0) else 0

    fun getDuration(): Int = if (playerReady) runCatching { mediaPlayer?.duration ?: 0 }.getOrDefault(0) else 0

    fun seekTo(position: Int) {
        if (!playerReady) return
        val duration = getDuration()
        if (duration <= 0) return
        mediaPlayer?.seekTo(position.coerceIn(0, duration))
        onProgressChanged?.invoke(getCurrentPosition(), getDuration())
    }

    fun setVolume(volume: Float) {
        // Volume range is 0.0f to 1.0f
        mediaPlayer?.setVolume(volume, volume)
    }

    /**
     * Play a specific ayah by URL
     * Uses online audio from EveryAyah.com API
     *
     * @param audioUrl Complete URL to the ayah audio file
     * @param surahName Name of the surah for display
     * @param ayahNumber Ayah number for display
     * @param shouldAutoPlay Whether to start playing immediately
     */
    fun playAyahByUrl(
        audioUrl: String,
        surahName: String,
        ayahNumber: Int,
        shouldAutoPlay: Boolean = true,
        surahNumber: Int? = null,
    ) {
        try {
            reciterJob?.cancel()
            reciterJob = null
            matchedRequest++
            matchedDownload.value = MatchedAudioDownloadState()
            stopCoursePositionUpdates()
            isPlayingForCourse = false
            // Save the current playing state
            wasPlayingBeforeChange = shouldAutoPlay

            Log.d("QuranService", "Playing ayah from URL: $audioUrl")

            stopProgressUpdates()
            runCatching { mediaPlayer?.release() }
            initializePlayer()
            mediaPlayer?.apply {
                setDataSource(audioUrl)
                recitationTrack = surahNumber?.takeIf { it in 1..114 }?.let {
                    currentSurahIndex = it - 1
                    com.starception.submission.core.qurandatabase.QuranRecitationTrack(it, ++recitationGeneration, singleAyah = ayahNumber)
                }
                prepareAsync()
            }

            // Update metadata for notification
            surahNumber?.takeIf { it in 1..114 }?.let {
                onSurahChanged?.invoke(it - 1)
                onGlobalSurahChanged?.invoke(it - 1)
            }
            mediaSession?.setMetadata(
                MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE, "$surahName - Ayah $ayahNumber")
                    .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, "ٱلْقُرْآنُ ٱلْكَرِيم")
                    .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, "Quran")
                    .build(),
            )

            startForeground(NOTIFICATION_ID, createNotification())
        } catch (e: Exception) {
            Log.e("QuranService", "Failed to play ayah from URL: $audioUrl", e)
        }
    }

    fun getCurrentSurahIndex(): Int = currentSurahIndex

    // ==================== Course Mode Methods ====================

    /**
     * Start playback for course from saved position
     * @param surahIndex Which surah to play (0-113)
     * @param startPosition Position within surah (milliseconds)
     * @param forCourse True if playing as part of course listening
     */
    fun playSurahForCourse(
        surahIndex: Int,
        startPosition: Int = 0,
        forCourse: Boolean = true,
    ) {
        try {
            cancelMatchedAudioDownload()
            isPlayingForCourse = forCourse
            wasPlayingBeforeChange = true // Always auto-play for course
            currentSurahIndex = surahIndex

            val audioFile = resolveAudioFile(surahIndex)

            if (audioFile == null || !audioFile.exists()) {
                Log.e("QuranService", "🕌 Audio file not found for course")
                // For course mode, try triggering download, otherwise skip
                val cdnKey = audioDownloadHelper.getQuranCdnKey(surahIndex, audioLanguage)
                if (cdnKey != null && onAudioNeedsDownload != null) {
                    Log.i("QuranService", "🕌 Course: requesting download for $cdnKey")
                    onAudioNeedsDownload?.invoke(cdnKey, null)
                } else if (forCourse) {
                    onSurahCompleted?.invoke(surahIndex) // Treat as completed to advance
                }
                return
            }

            Log.i("QuranService", "🕌 Playing for course: Surah ${surahIndex + 1}, resuming at ${startPosition / 1000}s")

            stopProgressUpdates()
            runCatching { mediaPlayer?.release() }
            initializePlayer()
            mediaPlayer?.apply {
                setDataSource(audioFile.absolutePath)

                // Custom prepared listener for course mode with seek
                recitationTrack = com.starception.submission.core.qurandatabase.QuranRecitationTrack(surahIndex + 1,
                    ++recitationGeneration)
                setOnPreparedListener { mp ->
                    if (mediaPlayer !== mp) return@setOnPreparedListener
                    playerReady = true
                    if (startPosition > 0 && startPosition < mp.duration) {
                        mp.seekTo(startPosition)
                        Log.d("QuranService", "🕌 Seeked to position: ${startPosition / 1000}s")
                    }
                    if (deferForTravelDua(mp)) return@setOnPreparedListener
                    mp.start()
                    onPlaybackStateChanged?.invoke(true)
                    onGlobalPlaybackStateChanged?.invoke(true)
                    updatePlaybackState(PlaybackStateCompat.STATE_PLAYING)
                    startProgressUpdates()

                    // Start course position tracking (every 5 seconds)
                    if (forCourse) {
                        startCoursePositionUpdates()
                    }

                    onProgressChanged?.invoke(mp.currentPosition, mp.duration)
                    updateMediaSessionMetadata()
                    updateNotification()
                }

                prepareAsync()
            }

            onSurahChanged?.invoke(surahIndex)
            onGlobalSurahChanged?.invoke(surahIndex)
            updateMediaSessionMetadata()
            startForeground(NOTIFICATION_ID, createNotification())
        } catch (e: Exception) {
            Log.e("QuranService", "🕌 Failed to play surah for course", e)
        }
    }

    /**
     * Stop course mode and reset to normal playback behavior
     */
    fun stopCourseMode() {
        isPlayingForCourse = false
        stopCoursePositionUpdates()
        Log.d("QuranService", "🕌 Course mode stopped")
    }

    /**
     * Check if currently playing in course mode
     */
    fun isInCourseMode(): Boolean = isPlayingForCourse

    /**
     * Start periodic position updates for course progress saving (every 5 seconds)
     */
    private fun startCoursePositionUpdates() {
        stopCoursePositionUpdates()
        coursePositionUpdateRunnable = object : Runnable {
            override fun run() {
                if (isPlaying() && isPlayingForCourse) {
                    val position = getCurrentPosition()
                    onPositionChanged?.invoke(position)
                    handler.postDelayed(this, 5000) // Update every 5 seconds
                }
            }
        }
        handler.post(coursePositionUpdateRunnable!!)
    }

    /**
     * Stop course position updates
     */
    private fun stopCoursePositionUpdates() {
        coursePositionUpdateRunnable?.let {
            handler.removeCallbacks(it)
            coursePositionUpdateRunnable = null
        }
    }

    // ==================== End Course Mode Methods ====================

    /**
     * Resolve audio file via AudioDownloadHelper (CDN first, then legacy SD card).
     * Returns null if file is not available locally.
     */
    private fun resolveAudioFile(index: Int): File? =
        audioDownloadHelper.resolveQuranAudioFile(index, audioLanguage)

    private fun resolveAudioFile(index: Int, language: AudioLanguage): File? =
        audioDownloadHelper.resolveQuranAudioFile(index, language)

    private fun updateMediaSessionMetadata() {
        val surah = QuranData.surahs[currentSurahIndex]

        // Load app icon as album art
        val appIcon = BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)

        mediaSession?.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, surah.nameEnglish)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, "ٱلْقُرْآنُ ٱلْكَرِيم")
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, "Quran - ${surah.nameArabic}")
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, getDuration().toLong())
                .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, appIcon)
                .putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, appIcon)
                .build(),
        )
    }

    private fun updatePlaybackState(state: Int) {
        val position = if (state == PlaybackStateCompat.STATE_STOPPED) 0L else getCurrentPosition().toLong()
        mediaSession?.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackStateCompat.ACTION_SEEK_TO or
                        PlaybackStateCompat.ACTION_STOP,
                )
                .setState(state, position, 1.0f)
                .build(),
        )
    }

    private fun startProgressUpdates() {
        stopProgressUpdates()
        progressUpdateRunnable = object : Runnable {
            override fun run() {
                if (isPlaying()) {
                    updatePlaybackState(PlaybackStateCompat.STATE_PLAYING)
                    onProgressChanged?.invoke(
                        getCurrentPosition(),
                        getDuration(),
                    )
                    handler.postDelayed(this, 1000) // Update every second
                } else {
                    // Still update once while paused to keep UI in sync
                    onProgressChanged?.invoke(
                        getCurrentPosition(),
                        getDuration(),
                    )
                }
            }
        }
        handler.post(progressUpdateRunnable!!)
    }

    private fun stopProgressUpdates() {
        progressUpdateRunnable?.let {
            handler.removeCallbacks(it)
            progressUpdateRunnable = null
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Quran Playback",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows currently playing Surah"
                setShowBadge(false)
            }
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val surah = QuranData.surahs[currentSurahIndex]
        val isPlaying = isPlaying()

        // Create intent for opening the app
        val contentIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(surah.nameEnglish)
            .setContentText("${surah.nameArabic} - ٱلْقُرْآنُ ٱلْكَرِيم")
            .setSubText("Quran Player")
            .setSmallIcon(R.drawable.ic_audio_notification)
            .setContentIntent(contentPendingIntent)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            // Add media session token for media controls
            .setStyle(
                androidx.media.app.NotificationCompat.MediaStyle()
                    .setMediaSession(mediaSession?.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2),
            )
            // Add media control actions
            .addAction(
                android.R.drawable.ic_media_previous,
                "Previous",
                MediaButtonReceiver.buildMediaButtonPendingIntent(
                    this,
                    PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS,
                ),
            )
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pause" else "Play",
                MediaButtonReceiver.buildMediaButtonPendingIntent(
                    this,
                    if (isPlaying) PlaybackStateCompat.ACTION_PAUSE else PlaybackStateCompat.ACTION_PLAY,
                ),
            )
            .addAction(
                android.R.drawable.ic_media_next,
                "Next",
                MediaButtonReceiver.buildMediaButtonPendingIntent(
                    this,
                    PlaybackStateCompat.ACTION_SKIP_TO_NEXT,
                ),
            )
            .build()
    }

    private fun updateNotification() {
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.notify(NOTIFICATION_ID, createNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MediaButtonReceiver.handleIntent(mediaSession, intent)

        when (intent?.action) {
            ACTION_CHANGE_RECITER -> {
                val number = intent.getIntExtra(EXTRA_SURAH_NUMBER, 0)
                if (number !in 1..114) return START_NOT_STICKY
                startForeground(NOTIFICATION_ID, createNotification())
                audioLanguage = AudioLanguage.ARABIC_ONLY
                playSurah(number - 1, intent.getBooleanExtra(EXTRA_AUTO_PLAY, true))
            }
            ACTION_PLAY_SURAH -> {
                val number = intent.getIntExtra(EXTRA_SURAH_NUMBER, 0)
                if (number !in 1..114) { stopSelf(); return START_NOT_STICKY }
                currentSurahIndex = number - 1
                audioLanguage = AudioLanguage.ARABIC_ONLY
                // Meet the foreground-service deadline even while the first recording downloads.
                startForeground(NOTIFICATION_ID, createNotification())
                reciterJob?.cancel()
                reciterJob = reciterScope.launch {
                    try {
                        val selected = getSharedPreferences("quran_reciter", Context.MODE_PRIVATE).getString("selected_id", null)
                        val alternateReciter = selected?.let(ReciterCatalog::isSupportedId) == true ||
                            getSharedPreferences("quran_reciter", Context.MODE_PRIVATE).getBoolean("selected_matched_audio", false)
                        if (!alternateReciter && withContext(Dispatchers.IO) { resolveAudioFile(number - 1) } == null) {
                            val key = audioDownloadHelper.getQuranCdnKey(number - 1, AudioLanguage.ARABIC_ONLY)
                                ?: error("No recording is available for this surah")
                            check(audioDownloadHelper.downloadAudio(key) is AssetDownloadManager.DownloadState.Completed) {
                                "Download the recitation in Deenly before playing offline."
                            }
                        }
                        ensureActive()
                        reciterJob = null
                        playSurah(number - 1, shouldAutoPlay = true)
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: Exception) {
                        Log.w("QuranService", "Unable to prepare hands-free Quran playback", error)
                        stopPlayback()
                    }
                }
            }
            ACTION_PLAY -> togglePlayPause()
            ACTION_RESUME -> handleHandsFreeControl(ACTION_RESUME)
            ACTION_PAUSE -> {
                com.starception.submission.media.TravelDuaInterruption.controller.cancel(this)
                if (isPlaying()) togglePlayPause()
            }
            ACTION_NEXT -> playNext()
            ACTION_PREVIOUS -> playPrevious()
            ACTION_STOP -> stopPlayback()
        }
        return START_STICKY
    }

    private fun stopPlayback() {
        cancelMatchedAudioDownload()
        reciterJob?.cancel()
        reciterJob = null
        wasPlayingBeforeChange = false
        runCatching { mediaPlayer?.stop() }
        playerReady = false
        recitationTrack = null
        stopProgressUpdates()
        stopCoursePositionUpdates()
        isPlayingForCourse = false
        onPlaybackStateChanged?.invoke(false)
        onGlobalPlaybackStateChanged?.invoke(false)
        updatePlaybackState(PlaybackStateCompat.STATE_STOPPED)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        playerReady = false
        recitationTrack = null
        if (activeService?.get() === this) activeService = null
        com.starception.submission.media.TravelDuaInterruption.controller.unregister(this)
        reciterScope.cancel()
        super.onDestroy()
        Log.d("QuranService", "Service destroyed")
        stopProgressUpdates()
        stopCoursePositionUpdates()
        isPlayingForCourse = false
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        mediaPlayer?.release()
        mediaPlayer = null
        wakeLock?.release()
        wakeLock = null
    }
}
