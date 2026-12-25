package com.starception.submission.ml

/** Research-only SARM fs1 input. Values are not posture predictions or prayer evidence. */
internal class SarmFeatureStream {
    private data class Window(val time: Long, val x: Float, val y: Float, val z: Float)
    private val windows = ArrayDeque<Window>()
    private var lastEmission: Long? = null

    data class Features(val timestamp: Long, val maxX: Float, val maxY: Float, val maxZ: Float, val windowCount: Int)

    fun reset() {
        windows.clear()
        lastEmission = null
    }

    fun add(sample: SalahDataSample): Features? {
        val axes = listOf(sample.accelX, sample.accelY, sample.accelZ)
        if (axes.any { it.size != 5 || it.any { value -> !value.isFinite() } }) {
            reset()
            return null
        }
        val previous = windows.lastOrNull()?.time
        if (previous != null && sample.timestamp - previous !in 1L..400L) reset()
        windows.addLast(Window(sample.timestamp, axes[0].max(), axes[1].max(), axes[2].max()))
        // Paired sensors can deliver fewer than 120 windows in 12 seconds.
        // Report those maxima for diagnostics, but keep the training contract for inference.
        while (windows.size > 120 || sample.timestamp - windows.first().time > 13_000L) windows.removeFirst()
        val span = sample.timestamp - windows.first().time
        if (span < 11_000L || (windows.size < 120 && span < 12_000L)) return null
        if (lastEmission?.let { sample.timestamp - it < 6_000L } == true) return null
        lastEmission = sample.timestamp
        if (windows.size < 120) {
            while (sample.timestamp - windows.first().time > 12_000L) windows.removeFirst()
        }
        return Features(sample.timestamp, windows.maxOf { it.x }, windows.maxOf { it.y }, windows.maxOf { it.z }, windows.size)
    }
}
