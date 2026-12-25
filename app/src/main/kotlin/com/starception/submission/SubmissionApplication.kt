/*
 * Copyright 2022 The Android Open Source Project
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

package com.starception.submission

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import android.os.StrictMode.ThreadPolicy.Builder
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.starception.submission.ml.GeneratedHadithBooksStore
import com.starception.submission.ml.asBookEntries
import com.starception.submission.prayer.util.FileLogger
import com.starception.submission.services.PrayerNotificationService
import com.starception.submission.sync.initializers.Sync
import com.starception.submission.ui.search.InMemorySearchService
import com.starception.submission.util.AnrPreventionConfig
import com.starception.submission.util.PrayerNotificationManager
import com.starception.submission.util.ProfileVerifierLogger
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * [Application] class for Submission
 */
@HiltAndroidApp
class SubmissionApplication : Application(), ImageLoaderFactory {
    @Inject
    lateinit var imageLoader: dagger.Lazy<ImageLoader>

    @Inject
    lateinit var profileVerifierLogger: ProfileVerifierLogger

    @Inject
    lateinit var inMemorySearchService: InMemorySearchService

    @Inject
    lateinit var settingsSyncManager: com.starception.submission.usersettings.sync.SettingsSyncManager

    @Inject
    lateinit var contentCoordinator: com.starception.submission.download.ContentCoordinator

    @Inject
    lateinit var audioDownloadHelper: com.starception.submission.download.AudioDownloadHelper

    @Inject
    lateinit var fortressTtsService: com.starception.submission.voice.SherpaOnnxTtsService

    override fun onCreate() {
        Log.d("SubmissionApplication", "Application onCreate started")
        super.onCreate()

        // Initialize FileLogger for prayer/adhan debugging
        FileLogger.init(this)
        FileLogger.i("SubmissionApplication", "Application onCreate started - FileLogger initialized")
        // Disk-backed weather cache so a fresh offline launch still shows the
        // last known conditions next to the cached location.
        com.starception.submission.feature.prayertimes.weather.CurrentWeatherRepository.attach(this)

        // Initialize Prayer Tracker for tracking completed prayers
        com.starception.submission.util.PrayerTracker.initialize(this)
        Log.d("SubmissionApplication", "Prayer Tracker initialized")

        // Verify ANR prevention configuration
        AnrPreventionConfig.isOptimizedForAnrPrevention()

        // Clean up any existing service instances to prevent conflicts
        cleanupExistingServices()

        setStrictModePolicy()

        // Feed cards live in core/ui, so bridge them to the app's CDN-backed
        // resolver before any screen can compose. Detail pages already download
        // artwork on demand; For You and Saved cards must do the same rather than
        // only checking the cache once and permanently showing the placeholder.
        val surahArtworkResolver =
            com.starception.submission.feature.quran.SurahArtworkResolver.from(this)
        com.starception.submission.core.ui.SurahArtworkBridge.artworkFileResolver =
            surahArtworkResolver::resolveArtworkFile
        com.starception.submission.core.ui.SurahArtworkBridge.artworkFileDownloader =
            surahArtworkResolver::ensureArtworkDownloaded

        // Bridge the AI hadith-book generator's persisted output into the shared
        // model so collection browsing falls back to generated books when the
        // registry carries none. Feature modules read through the bridge; the
        // app process owns the store.
        com.starception.submission.core.model.data.GeneratedHadithBooks.provider =
            { databaseFile ->
                com.starception.submission.ml.GeneratedHadithBooksStore
                    .load(this, databaseFile)
                    ?.asBookEntries()
                    .orEmpty()
            }

        // Use background thread for heavy initialization to prevent ANR
        Thread {
            try {
                // ENABLE Sync initialization to populate topics data for interests pages
                if (AnrPreventionConfig.ENABLE_BACKGROUND_SYNC) {
                    Sync.initialize(context = this)
                    Log.d("SubmissionApplication", "Sync initialized to populate topics data")
                } else {
                    Log.w("SubmissionApplication", "Sync disabled - interests pages will be empty")
                }
                profileVerifierLogger()

                // DISABLE prayer notification manager initialization to prevent ANR
                if (AnrPreventionConfig.ENABLE_AUTO_SERVICE_START) {
                    PrayerNotificationManager.initialize(this)
                }

                // Start cloud settings-sync (push on change, pull on login) when signed in.
                settingsSyncManager.start()

                // Rebuild derived content (news.db) when a content category finishes downloading.
                contentCoordinator.start()

                // Wire the news-card chapter play button (core/ui) to play-local-else-download-
                // then-cache fortress audio. core/ui can't see the download system, so we supply
                // the resolver here; a null return falls back to streaming the URL.
                com.starception.submission.core.ui.ChapterAudioController.localAudioResolver = { url ->
                    audioDownloadHelper.resolveFortressAudioUrlToLocalPath(url)
                }

                // Bridge ChapterAudioController <-> GlobalMediaViewModel so Fortress chapter
                // playback surfaces the shared media mini-bar with a progress sweep (like Surah/
                // Hadith). core/ui can't reference the app-module media layer, so wire it here.
                com.starception.submission.core.ui.ChapterAudioController.onPlaybackStateChanged =
                    { playing, title ->
                        com.starception.submission.media.GlobalMediaViewModel
                            .onFortressPlaybackChanged?.invoke(playing, title)
                    }
                com.starception.submission.core.ui.ChapterAudioController.onProgressChanged =
                    { pos, dur ->
                        com.starception.submission.media.GlobalMediaViewModel
                            .onFortressProgressChanged?.invoke(pos, dur)
                    }
                com.starception.submission.media.GlobalMediaViewModel.onFortressPlayPauseRequested =
                    { com.starception.submission.core.ui.ChapterAudioController.togglePlayPause() }
                com.starception.submission.media.GlobalMediaViewModel.onFortressSeekRequested =
                    { pos -> com.starception.submission.core.ui.ChapterAudioController.seekTo(pos) }

                // Route Fortress chapter playback through ChapterRecitationService so it shows a
                // system notification + lock-screen media controls (like Surah). The controller
                // resolves the CDN/local source here, then hands the final source to the service.
                val appCtx = applicationContext
                val delegateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

                // Spoken announcements for Fortress playback, via the on-device TTS:
                // the chapter (topic) name is announced whenever playback crosses into
                // a different chapter, and the dua number before every clip. Lives in
                // the play delegate so ONE hook covers both a user tapping play and
                // the app-level auto-advance. Speaks nothing (fast no-op) when the TTS
                // engine isn't downloaded; a timeout guards against the announcement
                // ever stalling playback.
                var lastAnnouncedChapter: String? = null
                val announceFortressTrack: suspend (String) -> Unit = announce@{ title ->
                    if (title.isBlank()) return@announce
                    val hasDuaSuffix = title.contains(": Dua ")
                    val chapter = if (hasDuaSuffix) title.substringBeforeLast(": Dua ").trim() else title.trim()
                    val duaNumber = if (hasDuaSuffix) title.substringAfterLast(": Dua ").trim() else null
                    // Reference BOOK names only (e.g. "Al-Bukhari and Muslim") —
                    // hadith numbers are deliberately not spoken. The database's
                    // collection_name column is empty, so match the prose
                    // reference strings against the canonical collections and
                    // speak the first two mentioned (the primary citation leads
                    // the string; later mentions are usually grading notes).
                    val referenceBooks = if (duaNumber?.toIntOrNull() != null) {
                        val refText = runCatching {
                            com.starception.submission.core.duadatabase.DuaDatabase
                                .getInstance(appCtx).duaDao()
                                .getDuaReferenceStringsByTitleAndPosition(chapter, duaNumber.toInt())
                        }.getOrNull().orEmpty().joinToString(" ")
                        // (match pattern in text) -> spoken form; Tirmithi/Tirmidhi
                        // spellings collapse to one spoken name.
                        val knownBooks = listOf(
                            "Al-Bukhari" to "Al-Bukhari",
                            "Muslim" to "Muslim",
                            "Abu Dawud" to "Abu Dawud",
                            "At-Tirmithi" to "At-Tirmidhi",
                            "At-Tirmidhi" to "At-Tirmidhi",
                            "An-Nasa'i" to "An-Nasa'i",
                            "Ibn Majah" to "Ibn Majah",
                            "Ahmad" to "Ahmad",
                            "Malik" to "Malik",
                            "Ad-Darimi" to "Ad-Darimi",
                            "Al-Hakim" to "Al-Hakim",
                        )
                        knownBooks.mapNotNull { (pattern, spoken) ->
                            val idx = refText.indexOf(pattern, ignoreCase = true)
                            if (idx >= 0) idx to spoken else null
                        }
                            .sortedBy { it.first }
                            .map { it.second }
                            .distinct()
                            .take(2)
                    } else {
                        emptyList()
                    }
                    val announcement = buildString {
                        if (!chapter.equals(lastAnnouncedChapter, ignoreCase = true)) {
                            append(chapter)
                            if (duaNumber != null) append(". ")
                        }
                        if (duaNumber != null) append("Dua $duaNumber")
                        if (referenceBooks.isNotEmpty()) {
                            append(". From ")
                            append(referenceBooks.joinToString(" and "))
                        }
                    }.trim()
                    if (announcement.isEmpty()) return@announce
                    lastAnnouncedChapter = chapter
                    try {
                        kotlinx.coroutines.withTimeoutOrNull(30_000) {
                            // The Fortress player lives at the application level, so it does
                            // not observe the Settings screen's Compose state. Resolve the
                            // persisted selection for every announcement; this also makes a
                            // newly selected speaker take effect without restarting playback
                            // or recreating the application.
                            val ttsPrefs = appCtx.getSharedPreferences(
                                "tts_settings",
                                Context.MODE_PRIVATE,
                            )
                            val selectedVoice = runCatching {
                                com.starception.submission.settings.components.TtsVoice.valueOf(
                                    ttsPrefs.getString(
                                        "selected_voice",
                                        com.starception.submission.settings.components.TtsVoice
                                            .KOKORO_EN.name,
                                    ) ?: com.starception.submission.settings.components.TtsVoice
                                        .KOKORO_EN.name,
                                )
                            }.getOrDefault(
                                com.starception.submission.settings.components.TtsVoice.KOKORO_EN,
                            )
                            val selectedSpeakerId = ttsPrefs
                                .getInt("selected_speaker_id", 0)
                                .coerceIn(0, (selectedVoice.totalSpeakers - 1).coerceAtLeast(0))

                            // A partial optional voice download must never be handed to Sherpa's
                            // native constructor. The relevant screen exposes its download card;
                            // meanwhile the authentic dua recording can play without a spoken
                            // English track announcement.
                            if (!fortressTtsService.hasRequiredAssets(selectedVoice)) {
                                Log.w(
                                    "DuaAutoPlay",
                                    "Voice package incomplete; skipping track announcement",
                                )
                                return@withTimeoutOrNull
                            }

                            fortressTtsService.setVoice(selectedVoice)
                            val done = kotlinx.coroutines.CompletableDeferred<Unit>()
                            val started = fortressTtsService.speak(
                                text = announcement,
                                speakerId = selectedSpeakerId,
                                onComplete = { done.complete(Unit) },
                            )
                            if (started) done.await() // speak() invokes onComplete itself on failure
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("DuaAutoPlay", "TTS announcement failed, playing audio directly", e)
                    }
                }

                com.starception.submission.core.ui.ChapterAudioController.playbackDelegate =
                    object : com.starception.submission.core.ui.ChapterAudioController.PlaybackDelegate {
                        private var pendingPlayJob: Job? = null
                        private var playGeneration = 0L

                        override fun play(url: String, title: String, announceTitle: Boolean) {
                            val controller = com.starception.submission.core.ui.ChapterAudioController
                            val podcast = controller.activePlaylistId?.startsWith("yaqeen:") == true
                            val collection = controller.playlistTopic
                            val generation = ++playGeneration
                            pendingPlayJob?.cancel()
                            pendingPlayJob = delegateScope.launch {
                                if (podcast) {
                                    com.starception.submission.services.ChapterRecitationService.play(
                                        appCtx, url, title, "Yaqeen Institute · $collection", yaqeen = true,
                                    )
                                    return@launch
                                }
                                val source = runCatching {
                                    audioDownloadHelper.resolveFortressAudioUrlToLocalPath(url)
                                }.getOrNull() ?: url
                                ensureActive()
                                if (generation != playGeneration) return@launch
                                // Resolve the Interests topic for THIS track from the news DB —
                                // fortress news titles are exactly "Chapter: Dua N", matching the
                                // playback title — so the subtitle shows the topic on every entry
                                // path (news card, auto-advance to the next chapter), not just
                                // when the Dua screen set it. Always assign, so the topic follows
                                // chapter changes instead of going stale.
                                val resolvedTopic = runCatching {
                                    val newsDao = com.starception.submission.core.contentdatabase
                                        .NewsDatabase.getInstance(appCtx).newsDao()
                                    newsDao.getNewsIdByExactTitle(title.trim())?.let { newsId ->
                                        newsDao.getTopicIdsForNews(newsId).takeIf { it.isNotEmpty() }
                                            ?.let { topicIds ->
                                                com.starception.submission.core.contentdatabase
                                                    .TopicsDatabase.getInstance(appCtx).topicsDao()
                                                    .getTopicsByIds(topicIds).firstOrNull()?.name
                                            }
                                    }
                                }.getOrNull()
                                kotlinx.coroutines.withContext(Dispatchers.Main) {
                                    com.starception.submission.core.ui
                                        .ChapterAudioController.currentTopic =
                                            com.starception.submission.core.ui.ChapterAudioController.playlistTopic ?: resolvedTopic
                                }
                                // Announce after the (possibly slow) download resolve so
                                // the spoken title leads straight into the audio.
                                if (announceTitle) announceFortressTrack(title)
                                ensureActive()
                                if (generation != playGeneration) return@launch
                                // Mirror the mini-bar: include the Interests topic name on
                                // the notification's subtitle line when the Dua screen set it.
                                val notifTopic = com.starception.submission.core.ui
                                    .ChapterAudioController.currentTopic
                                    ?.trim()?.takeIf { it.isNotEmpty() }
                                val notifSubtitle = if (notifTopic != null) {
                                    "Fortress of the Muslim · $notifTopic"
                                } else {
                                    "Fortress of the Muslim"
                                }
                                com.starception.submission.services.ChapterRecitationService.play(
                                    appCtx,
                                    source,
                                    title,
                                    notifSubtitle,
                                )
                            }
                        }
                        override fun togglePlayPause() {
                            com.starception.submission.services.ChapterRecitationService.toggle(appCtx)
                        }
                        override fun seekTo(positionMs: Int) { /* seek from bar not wired for service yet */ }
                        override fun stop() {
                            playGeneration += 1
                            pendingPlayJob?.cancel()
                            pendingPlayJob = null
                            com.starception.submission.services.ChapterRecitationService.stop(appCtx)
                        }
                    }

                // Bridge the service's playback state/progress back to the in-app media bar
                // (GlobalMediaViewModel) and the news-card play/pause icons (ChapterAudioController).
                com.starception.submission.services.ChapterRecitationState.onStateChanged =
                    { playing, title, subtitle ->
                        val recordId = com.starception.submission.services.ChapterRecitationState.hadithRecordId
                        if (recordId != null) {
                            com.starception.submission.media.GlobalMediaViewModel
                                .onHadithPlaybackChanged
                                ?.invoke(playing, recordId, subtitle, title)
                        } else if (!subtitle.startsWith("Tafsir")) {
                            com.starception.submission.core.ui.ChapterAudioController
                                .updateExternalState(playing, title)
                            com.starception.submission.media.GlobalMediaViewModel
                                .onFortressPlaybackChanged?.invoke(playing, title)
                        }
                    }
                com.starception.submission.services.ChapterRecitationState.onProgressChanged =
                    { pos, dur ->
                        com.starception.submission.media.GlobalMediaViewModel.onFortressProgressChanged?.invoke(pos, dur)
                    }
                // Fortress-of-the-Muslim continuous playback: when a per-dua recitation
                // ("Chapter: Dua N") finishes on its own, play the next dua of the SAME
                // chapter (every dua has its own clip), then fall through to the next
                // chapter. Lives at the app level so it keeps going in the background
                // even after the Dua screen is closed. Chapter-level playback (news
                // card — title without ": Dua ") is left alone, and running past the
                // end of the book simply stops.
                val autoAdvanceNextDua: () -> Unit = {
                    val controller = com.starception.submission.core.ui.ChapterAudioController
                    val completedTitle = controller.currentTitle
                    val completedUrl = controller.currentUrl
                    Log.d("DuaAutoPlay", "onCompletion | completed='$completedTitle'")
                    // Only per-dua/chapter recitations ("Chapter: Dua N") auto-advance.
                    if (controller.advancePlaylistOnCompletion()) {
                        Log.d("DuaAutoPlay", "Handled explicit topic playlist completion")
                    } else if (completedTitle != null && completedTitle.contains(": Dua ")) {
                        // Chapter titles can themselves contain colons ("Invocation for
                        // someone who says: \"...\""), so split on the ": Dua N" suffix.
                        val completedChapter = completedTitle.substringBeforeLast(": Dua ").trim()
                        val completedPosition = completedTitle.substringAfterLast(": Dua ").trim().toIntOrNull()
                        // Topic playlist set by the Dua screen. When the user is listening
                        // inside a topic-filtered list ("Forgiveness & Repentance", ...),
                        // the next track must be the next dua of that TOPIC — the book-order
                        // neighbor chapter usually belongs to a different topic entirely.
                        val playlist = controller.playlistTitles
                        val playlistIndex = playlist.indexOf(completedTitle)
                        delegateScope.launch {
                            val dao = com.starception.submission.core.duadatabase.DuaDatabase
                                .getInstance(appCtx).duaDao()
                            if (playlistIndex >= 0) {
                                // Walk forward through the topic playlist to the first entry
                                // whose audio resolves (per-dua clip, else chapter recitation).
                                for (i in playlistIndex + 1 until playlist.size) {
                                    val nextTitle = playlist[i]
                                    if (!nextTitle.contains(": Dua ")) continue
                                    val nextChapter = nextTitle.substringBeforeLast(": Dua ").trim()
                                    val nextPosition = nextTitle.substringAfterLast(": Dua ").trim().toIntOrNull() ?: continue
                                    val audio = runCatching {
                                        dao.getDuaAudioByTitleAndPosition(nextChapter, nextPosition)
                                    }.getOrNull()?.takeIf { it.isNotBlank() }
                                        ?: runCatching {
                                            dao.getChapterAudioByTitle(nextChapter)
                                        }.getOrNull()?.takeIf { it.isNotBlank() }
                                    if (audio != null) {
                                        Log.d("DuaAutoPlay", "next in topic playlist -> '$nextTitle'")
                                        kotlinx.coroutines.withContext(Dispatchers.Main) {
                                            if (controller.currentUrl != completedUrl || controller.activePlaylistId != null) return@withContext
                                            controller.currentTitle = nextTitle
                                            controller.toggle(audio)
                                        }
                                        return@launch
                                    }
                                }
                                Log.d("DuaAutoPlay", "topic playlist finished — stopping")
                                return@launch
                            }
                            // No topic playlist (news-card chapter playback): fall through to
                            // book order. Next dua within the same chapter first.
                            val nextInChapter = if (completedPosition != null) {
                                runCatching {
                                    dao.getDuaAudioByTitleAndPosition(completedChapter, completedPosition + 1)
                                }.getOrNull()?.takeIf { it.isNotBlank() }
                            } else {
                                null
                            }
                            if (nextInChapter != null) {
                                val nextTitle = "$completedChapter: Dua ${completedPosition!! + 1}"
                                Log.d("DuaAutoPlay", "next in chapter -> '$nextTitle'")
                                kotlinx.coroutines.withContext(Dispatchers.Main) {
                                    if (controller.currentUrl != completedUrl || controller.activePlaylistId != null) return@withContext
                                    controller.currentTitle = nextTitle
                                    controller.toggle(nextInChapter)
                                }
                                return@launch
                            }
                            // Chapter exhausted — move to the following chapter, preferring
                            // its Dua 1 per-dua clip (matches what the page play buttons
                            // resolve) over the whole-chapter recitation.
                            val next = runCatching {
                                dao.getNextChapterAfter(completedChapter)
                            }.getOrNull()
                            Log.d("DuaAutoPlay", "completedChapter='$completedChapter' nextChapter='${next?.title}'")
                            if (next != null) {
                                val firstDuaClip = runCatching {
                                    dao.getDuaAudioByTitleAndPosition(next.title, 1)
                                }.getOrNull()?.takeIf { it.isNotBlank() }
                                val audio = firstDuaClip ?: next.audioUrl
                                if (audio.isNotBlank()) {
                                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                                        if (controller.currentUrl != completedUrl || controller.activePlaylistId != null) return@withContext
                                        controller.currentTitle = "${next.title}: Dua 1"
                                        controller.toggle(audio)
                                    }
                                }
                            }
                        }
                    }
                }
                com.starception.submission.services.ChapterRecitationState.onFortressWillContinue = {
                    com.starception.submission.services.ChapterRecitationState.subtitle.let {
                        it.startsWith("Fortress") || it.startsWith("Yaqeen Institute")
                    } &&
                        com.starception.submission.core.ui.ChapterAudioController.canAdvancePlaylist
                }
                com.starception.submission.services.ChapterRecitationState.onCompletion = {
                    if (!com.starception.submission.services.ChapterRecitationState.subtitle.startsWith("Tafsir")) autoAdvanceNextDua()
                }
                com.starception.submission.core.ui.ChapterAudioController.onCompletion = { autoAdvanceNextDua() }

                Log.d("SubmissionApplication", "Background initialization completed")
            } catch (e: Exception) {
                Log.e("SubmissionApplication", "Error during background initialization", e)
            }
        }.apply {
            // Set thread priority to prevent blocking main thread
            priority = AnrPreventionConfig.getBackgroundThreadPriority()
            name = "AppInitThread"
        }.start()

        // Pre-warm the in-memory search indices (surahs + quranic duas + verses
        // + fortress chapters) on a background coroutine. Without this, the very
        // first keystroke pays ~160ms to build all four indices, so SQL hits
        // (fortress / ayahs) show before the in-memory hits — the gap is visible
        // to the user.
        val searchIndexScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        searchIndexScope.launch {
            try {
                inMemorySearchService.preload()
            } catch (e: Exception) {
                Log.w("SubmissionApplication", "Search index preload failed", e)
            }
        }

        // Content databases arrive after first launch — the Quran text and the Fortress
        // invocations are downloaded rather than bundled — and an index built before they
        // landed matches nothing from them. Coming back to the foreground is when that is
        // most likely to have changed, and costs one file stat per source when it has not.
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : androidx.lifecycle.DefaultLifecycleObserver {
                override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
                    searchIndexScope.launch {
                        try {
                            inMemorySearchService.refresh()
                        } catch (e: Exception) {
                            Log.w("SubmissionApplication", "Search index refresh failed", e)
                        }
                    }
                }
            },
        )

        Log.d("SubmissionApplication", "Application onCreate completed")

        // DISABLE automatic service startup from Application to prevent service timeout ANR
        // Service will only be started from MainActivity.onResume() after user interaction
        Log.d("SubmissionApplication", "Application initialized, service will start only from MainActivity")
    }

    /**
     * Clean up any existing service instances to prevent conflicts when app reopens
     */
    private fun cleanupExistingServices() {
        try {
            // Stop any existing prayer notification service to prevent conflicts
            val intent = Intent(this, PrayerNotificationService::class.java)
            stopService(intent)
            Log.d("SubmissionApplication", "Cleaned up existing service instances")
        } catch (e: Exception) {
            Log.e("SubmissionApplication", "Error cleaning up existing services", e)
        }
    }

    override fun newImageLoader(): ImageLoader = imageLoader.get()

    /**
     * Return true if the application is debuggable.
     */
    private fun isDebuggable(): Boolean {
        return 0 != applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE
    }

    /**
     * Set a thread policy that detects all potential problems on the main thread, such as network
     * and disk access.
     *
     * If a problem is found, the offending call will be logged and the application will be killed.
     */
    private fun setStrictModePolicy() {
        if (isDebuggable()) {
            StrictMode.setThreadPolicy(
                Builder().detectAll().penaltyLog().build(),
            )
        }
    }
}
