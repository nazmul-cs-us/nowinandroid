package com.starception.submission.feature.prayertimes

import kotlin.math.abs

/** Session-local behavior. Movement is in dp and time is monotonic milliseconds. */
internal class CatPettingModel {
    enum class Touch { TAP, HOLD, STROKE }
    enum class Mood(val label: String) {
        CURIOUS("Curious"), RELAXED("Relaxed"), CONTENT("Content"), PLAYFUL("Playful"),
    }

    data class Response(val mood: Mood, val comfort: Float, val lean: Float, val playfulness: Float) {
        val lingerMs get() = 800L + (comfort * 1800).toLong()
    }

    private var comfort = 0f
    private var lastPet: Long? = null

    // A light tap gets attention. Patient contact builds comfort faster. Time
    // away lets it fade without keeping a frame loop or storing user gestures.
    fun pet(touch: Touch, now: Long, position: Float, playfulScore: Float = 0f): Response {
        val elapsed = lastPet?.let { (now - it).coerceAtLeast(0) } ?: 0L
        val remaining = (comfort - (elapsed - 2500).coerceAtLeast(0) / 12_000f).coerceAtLeast(0f)
        val gain = when (touch) {
            Touch.TAP -> .16f
            Touch.HOLD -> .36f
            Touch.STROKE -> .30f
        }
        comfort = (remaining + gain).coerceAtMost(1f)
        lastPet = now
        val playfulness = if (touch == Touch.STROKE) playfulScore.coerceIn(0f, 1f) else 0f
        val mood = when {
            playfulness >= .7f -> Mood.PLAYFUL
            comfort >= .72f -> Mood.CONTENT
            comfort >= .30f -> Mood.RELAXED
            else -> Mood.CURIOUS
        }
        return Response(mood, comfort, position.coerceIn(-1f, 1f), playfulness)
    }

    /** Claim a short, deliberate rub. Leave a quick swipe or vertical scroll to the parent. */
    class Gesture(private val started: Long, private val network: PettingNetwork = PettingNetwork.bundled) {
        enum class Action { WAIT, STROKE, TRACK, PASS }
        private var anchor = 0f
        private var last = started
        // Signed distances and elapsed time for this contact only. Keep the same
        // five most recent accepted movements as the offline training pipeline.
        private val distances = FloatArray(5)
        private val intervals = LongArray(5)
        private var count = 0
        var playfulScore = 0f
            private set
        var rubbing = false
            private set

        fun move(dx: Float, dy: Float, time: Long): Action {
            if (!rubbing) {
                if (abs(dy) > 7f || abs(dx) > 26f) return Action.PASS
                if (abs(dx) < 5f || (abs(dx) < 8f && time - started < 75)) return Action.WAIT
                if (time - started < 75) return Action.PASS
                rubbing = true
            }
            if (abs(dx) > 38f || abs(dy) > 22f) return Action.PASS
            if (abs(dx - anchor) < 9f || time - last < 95) return Action.TRACK
            observe(dx - anchor, time - last)
            anchor = dx
            last = time
            return Action.STROKE
        }

        private fun observe(distance: Float, elapsed: Long) {
            if (count == distances.size) {
                distances.copyInto(distances, startIndex = 1)
                intervals.copyInto(intervals, startIndex = 1)
                count--
            }
            distances[count] = distance
            intervals[count] = elapsed
            count++
            if (count < 3) return
            var travel = 0f
            var ms = 0L
            var turns = 0
            for (i in 0 until count) {
                travel += abs(distances[i])
                ms += intervals[i]
                if (i > 0 && distances[i - 1] * distances[i] < 0f) turns++
            }
            playfulScore = network.playfulScore(travel * 1000f / ms, turns * 1000f / ms, travel / count)
        }
    }
}
