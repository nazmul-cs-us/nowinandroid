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

package com.starception.submission.ui.search

import com.starception.submission.feature.search.VoiceBannerFeedback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Process-wide bus for "open the search bar pre-filled with this query" requests.
 *
 * Used by ambient surfaces that live outside [com.starception.submission.ui.AppTopSearchBar]
 * (e.g. the Islamic-event banner in PullToSyncContainer) so they can hand off
 * to the same search experience without needing a direct reference to the
 * SearchView. AppTopSearchBar collects from this bus and reacts by opening
 * its SearchView and filling the EditText.
 *
 * Uses [MutableSharedFlow] (not StateFlow) so re-emitting the same query
 * re-opens the search bar, and one buffered slot guarantees a tap is never
 * dropped while no collectors are active during a recomposition.
 */
object SearchPrefillBus {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _requests = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 1,
    )
    val requests: SharedFlow<String> = _requests.asSharedFlow()

    fun requestSearch(query: String) {
        _requests.tryEmit(query)
    }

    // "Start voice search" requests from ambient surfaces (e.g. the home
    // screen's bottom Ask bar) — AppTopSearchBar collects and runs the same
    // mic flow as its own mic button (permission check, model download page,
    // Whisper capture).
    private val _voiceRequests = MutableSharedFlow<Unit>(
        replay = 0,
        extraBufferCapacity = 1,
    )
    val voiceRequests: SharedFlow<Unit> = _voiceRequests.asSharedFlow()

    fun requestVoiceSearch() {
        if (!_listening.value && !_processing.value) voiceBanner.starting()
        _voiceRequests.tryEmit(Unit)
    }

    // Recognition feedback belongs in the same persistent top strip as the
    // other app statuses, rather than in a short-lived Android Toast. The
    // prompt remains long enough to act on, can be dismissed by the strip, and
    // expires so it never leaves the page held down indefinitely.
    private val voiceBanner = VoiceBannerFeedback(scope)
    val voiceFeedbackState = voiceBanner.state

    fun showVoiceRetryPrompt() {
        voiceBanner.retry()
    }

    fun clearVoiceFeedback() {
        voiceBanner.clear()
    }

    fun beginVoiceCaptureFeedback() = voiceBanner.starting()
    fun beginVoiceProcessingFeedback() = voiceBanner.processing()
    fun cancelVoiceCaptureFeedback() = voiceBanner.cancelActive()
    fun showVoiceInputError() = voiceBanner.failed()
    fun showVoiceCommandResult(message: String) = voiceBanner.result(message)

    // Whether the search overlay (AppTopSearchBar's SearchView) is currently
    // open — ambient surfaces like the home Ask bar hide themselves while the
    // user is inside search.
    private val _isSearchOpen = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isSearchOpen: kotlinx.coroutines.flow.StateFlow<Boolean> = _isSearchOpen

    fun setSearchOpen(open: Boolean) {
        _isSearchOpen.value = open
    }

    // Live on-device voice-capture state, published by AppTopSearchBar (which
    // owns the Whisper service): whether capture is active, and the current mic
    // amplitude while it is. Ambient surfaces like the bottom voice-assistant
    // button read these to animate in sync with the real listening session.
    private val _listening = kotlinx.coroutines.flow.MutableStateFlow(false)
    val listening: kotlinx.coroutines.flow.StateFlow<Boolean> = _listening

    fun setListening(value: Boolean) {
        _listening.value = value
        if (value) voiceBanner.listening() else voiceBanner.captureStopped()
    }

    // Whisper stops recording before it begins its comparatively expensive
    // on-device transcription pass. Publishing that second phase separately
    // prevents ambient voice controls from looking idle while work continues.
    private val _processing = kotlinx.coroutines.flow.MutableStateFlow(false)
    val processing: kotlinx.coroutines.flow.StateFlow<Boolean> = _processing

    fun setProcessing(value: Boolean) {
        _processing.value = value
        if (value) voiceBanner.processing()
    }

    private val _voiceLevel = kotlinx.coroutines.flow.MutableStateFlow(0f)
    val voiceLevel: kotlinx.coroutines.flow.StateFlow<Float> = _voiceLevel

    fun setVoiceLevel(value: Float) {
        _voiceLevel.value = value
    }
}
