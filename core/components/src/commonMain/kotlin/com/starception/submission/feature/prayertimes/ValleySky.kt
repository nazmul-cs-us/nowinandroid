package com.starception.submission.feature.prayertimes

import kotlin.math.abs

enum class ValleySeason { Spring, Summer, Autumn, Winter }

fun valleySeason(month: Int, latitude: Double): ValleySeason {
    val localMonth = if (latitude < 0) (month + 5) % 12 + 1 else month
    return when (localMonth) {
        in 3..5 -> ValleySeason.Spring
        in 6..8 -> ValleySeason.Summer
        in 9..11 -> ValleySeason.Autumn
        else -> ValleySeason.Winter
    }
}

/** Position within the artwork, independent of the animation clock and pager. */
data class ValleySky(
    val night: Boolean,
    val progress: Float,
    val daylight: Float,
    val warmth: Float,
    val season: ValleySeason = ValleySeason.Winter,
    val prayerActivity: Float = 0f,
) {
    // Keep the disc between the rotating header and the engraved text.
    // A stylized daily arc. Daylight and overnight each cover one pass.
    val x: Float get() = .5f + .68f * (progress - .5f)
    val y: Float get() {
        val offset = 2f * progress - 1f
        return .232f + .035f * offset * offset
    }
}

/** All inputs are local seconds since midnight. The moon illustrates the overnight interval. */
fun valleySky(
    now: Int,
    sunrise: Int? = null,
    dhuhr: Int? = null,
    asr: Int? = null,
    maghrib: Int? = null,
    season: ValleySeason = ValleySeason.Winter,
): ValleySky {
    val day = 86400
    val valid = sunrise != null && maghrib != null && sunrise in 0 until maghrib && maghrib < day
    val rise = if (valid) sunrise!! else 6 * 3600
    val set = if (valid) maghrib!! else 18 * 3600
    val noon = dhuhr?.takeIf { it > rise && it < set } ?: (rise + set) / 2
    val afternoon = asr?.takeIf { it > noon && it < set } ?: (noon + set) / 2
    val time = now.mod(day)
    val night = time !in rise until set
    fun fraction(from: Int, to: Int) = (time - from).toFloat() / (to - from)
    val progress = when {
        night -> (time - set).mod(day).toFloat() / (day - set + rise)
        time < noon -> .5f * fraction(rise, noon)
        time < afternoon -> .5f + .25f * fraction(noon, afternoon)
        else -> .75f + .25f * fraction(afternoon, set)
    }
    val elapsed = (time - if (night) set else rise).mod(day)
    val duration = if (night) day - set + rise else set - rise
    val horizon = minOf(elapsed, duration - elapsed)
    // Crossfade through twilight for 40 minutes on either side of the horizon.
    val twilight = (horizon / 2400f).coerceAtMost(1f)
    val light = .5f + (if (night) -.5f else .5f) * twilight
    val warmth = if (night) 1f - twilight else abs(2f * progress - 1f)
    return ValleySky(night, progress, light, warmth, season)
}

/** Preview the opposite lighting without moving the disc or changing prayer times. */
fun ValleySky.withSkyPreview(enabled: Boolean): ValleySky =
    if (!enabled) this else copy(night = !night, daylight = if (night) 1f else 0f, warmth = 0f)

// A visual cue for the local prayer schedule. Sunrise and sky preview do not trigger arrivals.
fun ValleySky.withPrayerActivity(
    now: Int, fajr: Int?, dhuhr: Int?, asr: Int?, maghrib: Int?, isha: Int?,
): ValleySky {
    fun activity(start: Int?): Float {
        if (start == null) return 0f
        val elapsed = (now - start + 43200).mod(86400) - 43200
        return when (elapsed) {
            in -300..0 -> (elapsed + 300) / 300f
            in 1..900 -> (900 - elapsed) / 900f
            else -> 0f
        }
    }
    return copy(prayerActivity = maxOf(activity(fajr), activity(dhuhr), activity(asr),
        activity(maghrib), activity(isha)))
}
