package com.starception.submission.feature.prayertimes

import kotlin.math.abs

/** Session-local behavior. Movement is in dp and time is monotonic milliseconds. */
internal class CatPettingModel {
    enum class Touch { TAP, HOLD, STROKE }
    enum class Mood(val label: String) {
        CURIOUS("Curious"), RELAXED("Relaxed"), CONTENT("Content"),
    }

    data class Response(val mood: Mood, val comfort: Float, val lean: Float) {
        val lingerMs get() = 800L + (comfort * 1800).toLong()
    }

    private var comfort = 0f
    private var lastPet: Long? = null

    // A light tap gets attention. Patient contact builds comfort faster. Time
    // away lets it fade without keeping a frame loop or storing user gestures.
    fun pet(touch: Touch, now: Long, position: Float): Response {
        val elapsed = lastPet?.let { (now - it).coerceAtLeast(0) } ?: 0L
        val remaining = (comfort - (elapsed - 2500).coerceAtLeast(0) / 12_000f).coerceAtLeast(0f)
        val gain = when (touch) {
            Touch.TAP -> .16f
            Touch.HOLD -> .36f
            Touch.STROKE -> .30f
        }
        comfort = (remaining + gain).coerceAtMost(1f)
        lastPet = now
        val mood = when {
            comfort >= .72f -> Mood.CONTENT
            comfort >= .30f -> Mood.RELAXED
            else -> Mood.CURIOUS
        }
        return Response(mood, comfort, position.coerceIn(-1f, 1f))
    }

    /** Claim a short, deliberate rub. Leave a quick swipe or vertical scroll to the parent. */
    class Gesture(private val started: Long) {
        enum class Action { WAIT, STROKE, TRACK, PASS }
        private var anchor = 0f
        private var last = started
        var rubbing = false
            private set

        fun move(dx: Float, dy: Float, time: Long): Action {
            if (!rubbing) {
                if (abs(dy) > 7f || abs(dx) > 26f) return Action.PASS
                if (abs(dx) < 5f) return Action.WAIT
                if (time - started < 75) return Action.PASS
                rubbing = true
            }
            if (abs(dx) > 38f || abs(dy) > 22f) return Action.PASS
            if (abs(dx - anchor) < 9f || time - last < 95) return Action.TRACK
            anchor = dx
            last = time
            return Action.STROKE
        }
    }
}
