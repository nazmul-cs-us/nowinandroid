package com.starception.submission.shared.ui

/** Use the current Home at every iPhone/iPad size, including short Mac and Split View windows. */
internal fun useArtworkHomeLayout(width: Float, height: Float): Boolean = width > 0 && height > 0

internal data class HomeWindowLayout(
    val contentWidth: Float,
    val headerWidth: Float,
    val readerWidth: Float,
    val gutter: Float,
    val prayerColumns: Int,
)

/** Bound text and cards by the actual window, rather than the device's full screen. */
internal fun homeWindowLayout(width: Float, fontScale: Float = 1f, desktop: Boolean = false): HomeWindowLayout {
    val available = width.coerceAtLeast(0f)
    val gutter = minOf(if (available >= 840f) 32f else 24f, available / 4f)
    val content = (available - 2f * gutter).coerceIn(0f, if (desktop) 1200f else 960f)
    val columns = when {
        content / fontScale.coerceAtLeast(1f) >= 900f -> 3
        content / fontScale.coerceAtLeast(1f) >= 300f -> 2
        else -> 1
    }
    return HomeWindowLayout(content, content, available, gutter, columns)
}

internal fun homeAccountGreetingLabel(account: String?, displayName: String): String =
    if (account.isNullOrBlank()) "Sign In" else
        displayName.trim().takeUnless { it.isBlank() || it == "Reader" }
            ?: account.substringBefore('@').replace('.', ' ').trim()

internal data class DashboardLayout(
    val gutter: Float,
    val sideBySide: Boolean,
    val prayerColumns: Int,
    val artworkHeight: Float,
    val prayerRowHeight: Float,
    val readingColumns: Int,
)

/** SwiftUI has already reserved the rail. Measure each card against the remaining pane. */
internal fun dashboardLayout(width: Float, fontScale: Float): DashboardLayout {
    val scale = fontScale.coerceAtLeast(1f)
    val gutter = 14f + ((width - 700f) / 10f).coerceIn(0f, 10f)
    val content = (width - 2 * gutter).coerceAtLeast(0f)
    val pairedWidth = (content - 16f) / 2
    val minPrayerPair = 156f * scale * 2 + 12f
    val split = pairedWidth >= minPrayerPair
    val pane = if (split) pairedWidth else content
    val readingColumns = when {
        content >= 3 * 420f * scale + 32f -> 3
        split -> 2
        else -> 1
    }
    // At desktop widths put the reflection below two rows of three prayers.
    // Match the artwork and weather strip to the grid, gaps and reflection.
    if (split && pane >= 168f * scale * 3 + 24f) {
        val row = 96f * scale
        val artwork = row * 2 + 8f + 16f + 148f * scale - 16f - 58f
        return DashboardLayout(gutter, true, 3, artwork, row, readingColumns)
    }
    val columns = if (pane >= minPrayerPair) 2 else 1
    val artwork = (pane * .55f).coerceIn(244f * scale, 268f * scale)
    // Both headings have the same minimum height. The weather strip is 58pt
    // and the gaps below each heading add up to 24pt on either side.
    val rowHeight = if (split) (artwork + 58f) / 3 else 96f * scale
    return DashboardLayout(gutter, split, columns, artwork, rowHeight.coerceAtLeast(96f * scale), readingColumns)
}
