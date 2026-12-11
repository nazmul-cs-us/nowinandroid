package com.starception.submission.feature.search

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class VoiceBannerPhase { IDLE, STARTING, LISTENING, PROCESSING, RETRY, RESULT }

data class VoiceBannerState(val phase: VoiceBannerPhase = VoiceBannerPhase.IDLE, val message: String? = null) {
    val canRetry: Boolean get() = phase == VoiceBannerPhase.RETRY
}

/** UI feedback, not recognition state: capture flags still come from the actual recorder. */
class VoiceBannerFeedback(private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(VoiceBannerState())
    val state = mutableState.asStateFlow()
    private var expiration: Job? = null

    private fun show(phase: VoiceBannerPhase, message: String) {
        expiration?.cancel()
        expiration = null
        mutableState.value = VoiceBannerState(phase, message)
    }

    fun starting() = show(VoiceBannerPhase.STARTING, "Starting voice input…")
    fun listening() = show(VoiceBannerPhase.LISTENING, "Listening…")
    fun processing() = show(VoiceBannerPhase.PROCESSING, "Processing voice…")

    fun captureStopped() {
        if (state.value.phase == VoiceBannerPhase.LISTENING) processing()
    }

    fun retry() = showTransient(VoiceBannerPhase.RETRY, "Didn’t catch that")
    fun failed() = showTransient(VoiceBannerPhase.RETRY, "Voice input failed")
    fun result(message: String) = showTransient(VoiceBannerPhase.RESULT, message)

    private fun showTransient(phase: VoiceBannerPhase, message: String) {
        show(phase, message)
        expiration = scope.launch {
            delay(10_000)
            mutableState.value = VoiceBannerState()
        }
    }

    fun clear() {
        expiration?.cancel()
        expiration = null
        mutableState.value = VoiceBannerState()
    }

    fun cancelActive() {
        if (state.value.phase in setOf(VoiceBannerPhase.STARTING, VoiceBannerPhase.LISTENING, VoiceBannerPhase.PROCESSING)) {
            clear()
        }
    }
}
