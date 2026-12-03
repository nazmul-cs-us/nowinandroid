package com.starception.submission.feature.prayertimes

data class HadithReadingPreview(val title: String, val excerpt: String?)

private val sentenceBoundary = Regex("[.!?।؟](?=\\s|$)")
private val readingWhitespace = Regex("\\s+")

/** Use the passage's own words and keep the readable remainder directly below them. */
fun hadithReadingPreview(fallbackTitle: String, sourceExcerpt: String?): HadithReadingPreview {
    val text = sourceExcerpt?.replace(readingWhitespace, " ")?.trim().orEmpty()
    if (text.isEmpty()) return HadithReadingPreview(fallbackTitle, sourceExcerpt)

    val limit = 72
    val sentenceEnd = sentenceBoundary.find(text)?.range?.last?.plus(1)
    val titleEnd = when {
        sentenceEnd != null && sentenceEnd in 20..limit -> sentenceEnd
        text.length <= limit -> text.length
        else -> text.lastIndexOf(' ', limit).takeIf { it > 0 }
            ?: return HadithReadingPreview(fallbackTitle, sourceExcerpt)
    }
    return HadithReadingPreview(
        text.substring(0, titleEnd).trimEnd(),
        text.substring(titleEnd).trimStart().takeIf(String::isNotEmpty),
    )
}
