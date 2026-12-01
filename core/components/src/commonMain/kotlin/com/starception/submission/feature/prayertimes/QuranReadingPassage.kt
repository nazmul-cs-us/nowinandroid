package com.starception.submission.feature.prayertimes

/** Consecutive, unchanged verses from one source translation. */
data class QuranReadingPassage(
    val text: String,
    val firstAyah: Int,
    val lastAyah: Int,
    val languageCode: String,
) {
    val ayahRange: String get() = if (firstAyah == lastAyah) "$firstAyah" else "$firstAyah–$lastAyah"
}

/** Fill a useful preview with whole verses, stopping at a missing verse or the end of the surah. */
fun selectQuranReadingPassage(
    verses: Map<Int, String>,
    firstAyah: Int,
    languageCode: String,
    targetCharacters: Int = 280,
): QuranReadingPassage? {
    if (firstAyah < 1) return null
    val text = StringBuilder()
    var lastAyah = firstAyah
    for (offset in 0 until 4) {
        if (text.isNotEmpty() && text.length >= targetCharacters) break
        val ayah = firstAyah + offset
        val verse = verses[ayah]?.trim()?.replace(passageWhitespace, " ")?.takeIf(String::isNotBlank) ?: break
        if (text.isNotEmpty()) text.append(' ')
        text.append(verse)
        lastAyah = ayah
    }
    return text.takeIf { it.isNotEmpty() }?.let {
        QuranReadingPassage(it.toString(), firstAyah, lastAyah, languageCode)
    }
}

private val passageWhitespace = Regex("\\s+")
