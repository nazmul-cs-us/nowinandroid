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
    val artworkWidth: Float,
    val artworkHeight: Float,
    val prayerColumns: Int,
    val prayerRowHeight: Float,
    val readingColumns: Int,
)

/** SwiftUI has already reserved the rail. Measure each card against the remaining pane. */
internal fun dashboardLayout(width: Float, fontScale: Float, windowHeight: Float = 900f): DashboardLayout {
    val scale = fontScale.coerceAtLeast(1f)
    val gutter = 14f + ((width - 700f) / 10f).coerceIn(0f, 10f)
    // A fixed scene and an independently scrolling reading pane on wide
    // windows. Keep both usable at large text sizes and short window heights.
    val split = width >= 1080f * scale && windowHeight >= 520f * scale && 480f * scale <= 760f
    val sceneWidth = if (split) minOf(width * .45f, 760f, windowHeight * 1.35f) else width
    val height = if (split) windowHeight else (windowHeight * .48f).coerceIn(360f, 560f)
        .coerceAtMost(width * .67f).coerceAtLeast(348f * scale)
    val feed = if (split) minOf(width - sceneWidth, desktopFeedLimit) else width
    val content = (feed - 2 * gutter).coerceAtLeast(0f)
    val columns = when {
        content >= 3 * 168f * scale + 24f -> 3
        content >= 2 * 156f * scale + 12f -> 2
        else -> 1
    }
    val readingColumns = if (content >= 2 * 320f * scale + 16f) 2 else 1
    return DashboardLayout(gutter, split, sceneWidth, height, columns, 110f * scale, readingColumns)
}

internal const val desktopFeedLimit = 1200f
