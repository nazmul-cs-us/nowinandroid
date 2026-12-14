/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.shared.media

import com.starception.submission.shared.audio.QuranAudioPlayer
import com.starception.submission.shared.audio.quranAudioUrl
import com.starception.submission.feature.quran.QuranData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * App-wide Quran/Fortress playback state — the shared counterpart of
 * Android's MediaMiniBar bus. Screens report playback as they start it; the
 * bus then owns the truth: it polls the player, so pause, resume, and natural
 * end-of-track all surface here without every screen reporting them. The
 * home strip renders the playing item from [state], matching Android's
 * pull-to-sync mini-bar.
 */
object QuranPlaybackBus {
    data class PlaybackState(
        /** Surah number for Quran recitations; null for Fortress invocations. */
        val surahNumber: Int? = null,
        val title: String,
        val playing: Boolean,
        val positionSeconds: Float,
        val durationSeconds: Float,
        val sourceUrl: String? = null,
        val reciterName: String? = null,
        /** Separate from recitation identity so Quran play buttons never toggle tafsir. */
        val tafsirSurahNumber: Int? = null,
        val recitingAyah: Int? = null,
        val timingReciterId: Int? = null,
        val timingRecordingId: Long? = null,
        val trackGeneration: Long = 0,
    ) {
        val readerSurahNumber get() = surahNumber ?: tafsirSurahNumber
        val albumTitle get() = when {
            tafsirSurahNumber != null -> "Surah tafsir"
            surahNumber != null -> "Quran recitation"
            else -> "Dua & remembrance"
        }
        val bannerTitle: String get() = listOfNotNull(title, reciterName?.takeIf { it.isNotBlank() }).joinToString(" · ")
    }

    private const val POLL_MILLIS = 500L
    private const val END_EPSILON_SECONDS = 1.5f

    // The playback owner and UIKit-backed player are controlled on Main. Keeping
    // polling there also prevents an old ticker from stopping a newly bound track.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<PlaybackState?>(null)
    private var ticker: Job? = null
    private var activePlayer: QuranAudioPlayer? = null
    private var activeUrl: String? = null
    private val generation = MutableStateFlow(0L)
    private val speechScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tafsirObserver: Job? = null
    private var tafsirEntry: com.starception.submission.feature.quran.SurahTafsirPlaybackOwner.Entry? = null

    /** Registers app-owned speech with the same banner and system controls as recitation. */
    fun startTafsir() {
        val owner = com.starception.submission.feature.quran.SurahTafsirPlayback.owner
        val narration = owner.state.value ?: return
        if (tafsirEntry === narration.entry) return
        activePlayer?.stop()
        clear()
        com.starception.submission.shared.voice.NarrationQueue.stop()
        tafsirEntry = narration.entry
        fun publish(update: com.starception.submission.feature.quran.SurahTafsirPlaybackOwner.Playback) {
            _state.value = PlaybackState(title = update.entry.title, reciterName = update.subtitle,
                playing = update.playing, positionSeconds = 0f, durationSeconds = 0f, tafsirSurahNumber = update.entry.surah)
        }
        publish(narration)
        tafsirObserver = speechScope.launch {
            owner.state.collect { update ->
                if (update == null) clear()
                else if (update.entry === tafsirEntry) publish(update)
            }
        }
    }

    /** The playing item, or null when nothing plays. The home strip's data source. */
    val state: StateFlow<PlaybackState?> = _state.asStateFlow()

    /** Reports a surah recitation that just started; resolves its name async. */
    fun startSurah(
        player: QuranAudioPlayer,
        surahNumber: Int,
        audioUrl: String = quranAudioUrl(surahNumber),
        reciterName: String? = com.starception.submission.shared.audio.QuranReciterPreferences()
            .selectedSource()?.displayName ?: "Mishary Rashid Al-Alafasy",
    ) {
        val title = QuranData.surahs
            .firstOrNull { it.number == surahNumber }
            ?.nameEnglish
            ?.takeIf(String::isNotBlank)
            ?: "Surah $surahNumber"
        begin(player, audioUrl, title, surahNumber, reciterName = reciterName)
    }

    /** Reports a Fortress invocation that just started. */
    fun startFortress(player: QuranAudioPlayer, audioUrl: String, title: String, sourceUrl: String = audioUrl) {
        begin(player, audioUrl, title.ifBlank { "Fortress of the Muslim" }, surahNumber = null, sourceUrl = sourceUrl)
    }

    /** Pauses when playing and resumes when paused — the mini-bar's button. */
    fun toggle() {
        tafsirEntry?.let {
            if (it.player.state.value.status == com.starception.submission.feature.quran.TafsirSpeechStatus.PAUSED) it.player.resume() else it.player.pause()
            return
        }
        val player = activePlayer ?: return
        val current = _state.value ?: return
        if (current.playing) {
            player.pause()
            _state.value = current.copy(playing = false)
        } else {
            val url = activeUrl ?: return
            if (player.play(url)) {
                _state.value = current.copy(playing = true)
            }
        }
    }

    /** Seeks the active recitation from the system Now Playing scrubber. */
    fun seekTo(seconds: Float) {
        val player = activePlayer ?: return
        val current = _state.value ?: return
        val target = seconds.coerceIn(0f, current.durationSeconds.coerceAtLeast(0f))
        player.seekTo(target)
        _state.value = current.copy(positionSeconds = target)
    }

    /** Stops the active player and removes its system and in-app playback state. */
    fun stop() {
        activePlayer?.stop()
        clear()
    }

    /** Clears the row — explicit stops and natural end-of-track. */
    fun clear() {
        generation.update { it + 1 }
        tafsirObserver?.cancel(); tafsirObserver = null
        val previousTafsir = tafsirEntry
        tafsirEntry = null
        val owner = com.starception.submission.feature.quran.SurahTafsirPlayback.owner
        if (previousTafsir != null && owner.state.value?.entry === previousTafsir) owner.stop()
        ticker?.cancel()
        ticker = null
        activePlayer = null
        activeUrl = null
        _state.value = null
    }

    private fun begin(
        player: QuranAudioPlayer,
        url: String,
        fallbackTitle: String,
        surahNumber: Int?,
        sourceUrl: String = url,
        reciterName: String? = null,
    ) {
        clear()
        val token = generation.value
        activePlayer = player
        activeUrl = url
        val timing = surahNumber?.let { number ->
            com.starception.submission.shared.audio.QuranTimingRegistry.get(url)?.takeIf {
                it.surah == number && it.matchesDuration((player.durationSeconds() * 1000).toLong())
            }
        }
        _state.value = PlaybackState(
            surahNumber = surahNumber,
            title = fallbackTitle,
            sourceUrl = sourceUrl,
            reciterName = reciterName,
            playing = true,
            positionSeconds = 0f,
            durationSeconds = player.durationSeconds(),
            timingReciterId = timing?.reciter,
            timingRecordingId = timing?.recording,
            recitingAyah = timing?.ayahAt(0), trackGeneration = token,
        )
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                delay(POLL_MILLIS)
                if (generation.value != token) return@launch
                val boundPlayer = player
                val playing = boundPlayer.isPlaying()
                val position = boundPlayer.positionSeconds()
                val duration = boundPlayer.durationSeconds()
                val current = _state.value ?: return@launch
                if (current.trackGeneration != token || generation.value != token) return@launch
                // A finished track reports paused with the playhead at the
                // end; a user pause reports paused mid-track and keeps the row
                // until an explicit stop clears it.
                val finished = !playing && duration > 0f &&
                    position >= duration - END_EPSILON_SECONDS
                if (finished) {
                    boundPlayer.stop()
                    clear()
                    return@launch
                }
                _state.compareAndSet(current, current.copy(
                    playing = playing,
                    positionSeconds = position,
                    durationSeconds = duration,
                    recitingAyah = timing?.takeIf { it.matchesDuration((duration * 1000).toLong()) }?.ayahAt((position * 1000).toLong()),
                ))
            }
        }
    }
}
