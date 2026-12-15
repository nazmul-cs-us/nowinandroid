package com.starception.submission.shared.ml

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Native host owns scheduling and expiration; this bridge never grants background runtime. */
interface SalahContinuedProcessingProvider {
    fun start()
    fun stop()
}

/** Main-thread only. Experimental sessions are explicit, ephemeral and never auto-start. */
object SalahContinuedProcessing {
    data class Status(val available: Boolean = false, val running: Boolean = false,
        val message: String = "Requires iOS 26 or later and a supported native host.")
    private var provider: SalahContinuedProcessingProvider? = null
    private val mutableStatus = MutableStateFlow(Status())
    internal val status = mutableStatus.asStateFlow()
    fun register(provider: SalahContinuedProcessingProvider) { this.provider = provider }
    fun update(available: Boolean, running: Boolean, message: String) {
        mutableStatus.value = Status(available, running, message)
        ForegroundSalahMonitoring.setContinuedSessionActive(running)
    }
    internal fun start() {
        if (!mutableStatus.value.available || mutableStatus.value.running) return
        if (ForegroundSalahMonitoring.isCaptureActive) {
            mutableStatus.value = mutableStatus.value.copy(message = "Close Training Lab, then start this experiment from prayer settings.")
            return
        }
        provider?.start()
    }
    fun stop() { provider?.stop() }
}

/** Main-queue confined raw-sensor adapter. No model, target, labels, files or prayer marks. */
class SalahContinuedSensorEngine(private val wallAnchorMs: Long, private val sensorAnchorNs: Long) {
    private val buffer = SalahSensorWindowBuffer()
    private val recognition = AutomaticSalahRecognition()
    var processedWindows: Long = 0; private set
    var lastWindowArrivalNs: Long = 0; private set
    var observedRakahs: Int = 0; private set
    var failureMessage: String? = null; private set
    private var lastSensorWindowNs: Long = 0
    val staleSamples: Long get() = buffer.staleSamples
    val droppedSamples: Long get() = buffer.droppedSamples
    fun accelerometer(timeNs: Long, x: Double, y: Double, z: Double, arrivalNs: Long) {
        accept(buffer.addAccelerometer(timeNs, SalahSensorWindowBuffer.coreMotionAcceleration(x),
            SalahSensorWindowBuffer.coreMotionAcceleration(y), SalahSensorWindowBuffer.coreMotionAcceleration(z), arrivalNs), arrivalNs)
    }
    fun gyroscope(timeNs: Long, x: Double, y: Double, z: Double, arrivalNs: Long) {
        accept(buffer.addGyroscope(timeNs, x.toFloat(), y.toFloat(), z.toFloat(), arrivalNs), arrivalNs)
    }
    private fun accept(window: SalahSensorWindowBuffer.Window?, arrivalNs: Long) {
        if (failureMessage != null || window == null || !SalahSensorWindowBuffer.isCurrent(window.sensorTimestampNs, arrivalNs)) return
        if (lastSensorWindowNs != 0L && (window.sensorTimestampNs <= lastSensorWindowNs ||
                window.sensorTimestampNs - lastSensorWindowNs > 2_000_000_000L)) {
            failureMessage = "Sensor timeline interrupted; start a new experiment."
            return
        }
        lastSensorWindowNs = window.sensorTimestampNs
        val result = recognition.process(window.asSample(wallAnchorMs, sensorAnchorNs, "continued-processing-experiment"), null, null)
        processedWindows++
        lastWindowArrivalNs = arrivalNs
        // Display only this session's observed estimate; never mark completion.
        result?.validation?.let { observedRakahs = maxOf(observedRakahs, it.rakahCount) }
    }
}
