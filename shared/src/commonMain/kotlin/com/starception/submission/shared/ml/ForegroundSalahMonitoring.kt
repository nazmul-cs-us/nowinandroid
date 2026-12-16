package com.starception.submission.shared.ml

import com.starception.submission.shared.salah.DetectedPrayerReviews
import com.starception.submission.shared.storage.platformKeyValueStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Clock

/** Opt-in active-app monitoring. It never claims to run through iOS suspension. */
internal object ForegroundSalahMonitoring {
    enum class Mode { DISABLED, STARTING, MONITORING, PAUSED, UNAVAILABLE }
    data class Status(val enabled: Boolean = false, val mode: Mode = Mode.DISABLED,
        val posture: SalahPosture? = null, val praying: Boolean = false, val rakahs: Int = 0, val message: String? = null)
    private const val KEY = "salah_foreground_monitor_enabled"
    private val state = MutableStateFlow(Status())
    val status = state.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var recorder: SalahSensorRecorder? = null
    private var appActive = false
    private var captureActive = false
    internal val isCaptureActive: Boolean get() = captureActive
    private var continuedSessionActive = false
    private var generation = 0L
    private var starting: Job? = null
    private var watchdog: Job? = null
    private val lastInput = MutableStateFlow(0L)
    private var factory: (() -> SalahLiveClassifier?)? = null

    fun configure(classifierFactory: (() -> SalahLiveClassifier?)?) {
        if (factory == null) factory = classifierFactory
        val enabled = platformKeyValueStore().getString(KEY) == "true"
        if (state.value.enabled != enabled) state.value = Status(enabled, if (enabled) Mode.PAUSED else Mode.DISABLED)
    }
    fun setEnabled(enabled: Boolean) {
        platformKeyValueStore().putString(KEY, enabled.toString())
        stop(if (enabled) Mode.PAUSED else Mode.DISABLED, enabled)
        if (enabled && appActive && !captureActive && !continuedSessionActive) start()
    }
    fun setAppActive(active: Boolean) {
        appActive = active
        if (!active) stop(if (state.value.enabled) Mode.PAUSED else Mode.DISABLED, state.value.enabled)
        else if (!captureActive && !continuedSessionActive && state.value.enabled && state.value.mode !in setOf(Mode.MONITORING, Mode.STARTING)) start()
    }
    fun setCaptureActive(active: Boolean) {
        captureActive = active
        if (active && continuedSessionActive) SalahContinuedProcessing.stop()
        if (active && state.value.enabled) stop(Mode.PAUSED, true, "Paused while Training Lab is open.")
        else if (!active && !continuedSessionActive && appActive && state.value.enabled) start()
    }
    fun setContinuedSessionActive(active: Boolean) {
        if (continuedSessionActive == active) return
        continuedSessionActive = active
        if (active) stop(Mode.PAUSED, state.value.enabled, "Paused during the continued-processing experiment.")
        else if (appActive && !captureActive && state.value.enabled) start()
    }
    private fun stop(mode: Mode, enabled: Boolean, reason: String? = null) {
        generation++; starting?.cancel(); starting = null; watchdog?.cancel(); watchdog = null
        recorder?.stop(); recorder = null
        state.value = Status(enabled, mode, message = reason)
    }
    private fun start() {
        val token = ++generation
        state.value = Status(true, Mode.STARTING)
        starting = scope.launch {
            val classifier = withContext(Dispatchers.Default) { runCatching { factory?.invoke() }.getOrNull() }
            if (!appActive || captureActive || continuedSessionActive || token != generation || !state.value.enabled) return@launch
            val recognition = AutomaticSalahRecognition()
            var firstConfirmedAt: Long? = null
            val capture = SalahSensorRecorder(); recorder = capture
            lastInput.value = Clock.System.now().toEpochMilliseconds()
            val started = capture.start("foreground-monitor", onInterrupted = { reason ->
                stop(Mode.PAUSED, state.value.enabled, reason)
            }) { sample ->
                lastInput.value = Clock.System.now().toEpochMilliseconds()
                val model = classifier?.classify(sample)
                if (Clock.System.now().toEpochMilliseconds() - sample.timestamp in 0L..500L) {
                    val detected = recognition.process(sample, model?.posture, model?.confidence)
                    val update = Status(true, Mode.MONITORING, detected?.validation?.confirmedPosture,
                        detected?.validation?.prayerState == SalahSequenceValidator.PrayerState.CONFIRMED,
                        detected?.validation?.rakahCount ?: 0)
                    if (update.praying && firstConfirmedAt == null) firstConfirmedAt = sample.timestamp
                    val startedAt = firstConfirmedAt
                    val source = detected?.reviewSource
                    if (detected?.validation?.prayerState == SalahSequenceValidator.PrayerState.COMPLETED) {
                        firstConfirmedAt = null
                    }
                    scope.launch updateStatus@{
                        if (token != generation || !state.value.enabled || !appActive || captureActive) return@updateStatus
                        state.value = update
                        if (source != null && startedAt != null) {
                            DetectedPrayerReviews.add(startedAt, detected.validation.rakahCount, source)
                        }
                    }
                }
            }
            if (!started) { stop(Mode.UNAVAILABLE, true, "Motion sensors are unavailable on this device."); return@launch }
            state.value = Status(true, Mode.MONITORING)
            watchdog = scope.launch {
                while (isActive && token == generation) {
                    delay(1_000)
                    if (Clock.System.now().toEpochMilliseconds() - lastInput.value > 3_000) {
                        stop(Mode.UNAVAILABLE, true, "No fresh sensor data. Keep the app active and check Motion access.")
                        break
                    }
                }
            }
        }
    }
}
