package com.starception.submission.ml

/** Research-only SARM fs1 input. Values are not posture predictions or prayer evidence. */
internal class SarmFeatureStream {
    private data class Window(val time: Long, val x: Float, val y: Float, val z: Float)
    private val windows = ArrayDeque<Window>()
    private var windowsSinceEmission: Int? = null

    data class Features(val timestamp: Long, val maxX: Float, val maxY: Float, val maxZ: Float)

    fun reset() {
        windows.clear()
        windowsSinceEmission = null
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
        windowsSinceEmission = windowsSinceEmission?.plus(1)
        if (windows.size > 120) windows.removeFirst()
        if (windows.size != 120 || sample.timestamp - windows.first().time !in 11_000L..13_000L) return null
        if (windowsSinceEmission != null && requireNotNull(windowsSinceEmission) < 60) return null
        windowsSinceEmission = 0
        return Features(sample.timestamp, windows.maxOf { it.x }, windows.maxOf { it.y }, windows.maxOf { it.z })
    }
}
