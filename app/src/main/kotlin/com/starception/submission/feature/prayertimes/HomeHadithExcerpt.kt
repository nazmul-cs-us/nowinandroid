package com.starception.submission.feature.prayertimes

private val paragraphBreak = Regex("\\r?\\n[ \\t]*\\r?\\n")
private val attribution = Regex(
    "(?i)^(?:narrated\\b|it (?:was|is) narrated\\b|on the authority of\\b)|\\b(?:narrated|reported)\\s+(?:that|to us)\\b|" +
        "বর্ণিত|বর্ণনা\\s+কর(?:েন|ে?ছেন)|আমাদের(?:কে)?\\s+বলেছেন|সূত্রে|^عن\\s",
)
private val propheticSpeech = Regex(
    "(?i)(?:the prophet|messenger of allah|allah['’]s messenger|রাসূল|রাসুল|নবী|رسول الله|النبي)" +
        "[^.!?।\"“”\\n]{0,100}?(?:\\b(?:said|saying|replied|observed)\\b|বলেছেন|বললেন|বলেন|قال)\\s*[:,：ঃ]\\s*",
)
private val compilerNote = Regex("(?im)^\\s*\\[?\\s*(?:abu\\s+[`'’]?e?isa|(?:shaikh\\s+)?ibn\\s+as-sunni)\\s+said\\s*:")
private val bengaliPropheticTitle = Regex("রাসূল|রাসুল|নবী")
private val bengaliNarratorPrefix = Regex("^[^।!?\\n,]{1,100}বর্ণিত\\s*[,ঃ:]\\s*")
private val doubleQuotedPassage = Regex("\"[^\"]+\"|“[^”]+”")
private val bengaliCompilerOpening = Regex("^আবু\\s+(?:দা[উঊ]দ|[ঈই]সা)\\s+বল(?:েন|লেন|েছেন)\\s*[:ঃ：]")

/** Keep the stored narration intact while taking the body that follows its separate attribution. */
internal fun homeHadithBody(source: String): String {
    val text = source.trim()
    val separator = paragraphBreak.find(text)
    val intro = separator?.let { text.substring(0, it.range.first) }
    val body = if (separator != null && intro != null && (intro.endsWith(":") || intro.endsWith("ঃ") ||
            attribution.containsMatchIn(intro))
    ) {
        text.substring(separator.range.last + 1)
    } else text
    val note = compilerNote.find(body)
    return (note?.let { body.substring(0, it.range.first) } ?: body).trim()
}

/** Return original database characters, allowing the model to normalize line breaks in its output. */
internal fun verifiedHomeHadithExcerpt(source: String, proposal: String): String? {
    val body = homeHadithBody(source)
    val excerpt = proposal.trim()
    if (excerpt.isEmpty() || excerpt.length > 420 || attribution.containsMatchIn(excerpt)) return null
    val speech = homeHadithSpeech(body)
    val candidates = speech ?: body
    val pattern = excerpt.split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }
    return Regex(pattern).findAll(candidates).firstOrNull { match ->
        !candidates.getOrNull(match.range.first - 1).isWordCharacterWith(match.value.first()) &&
            !candidates.getOrNull(match.range.last + 1).isWordCharacterWith(match.value.last())
    }?.value
}

private fun Char?.isWordCharacterWith(other: Char): Boolean =
    this?.isLetterOrDigit() == true && other.isLetterOrDigit()

internal fun homeHadithTeachingPreview(source: String): String? {
    val body = homeHadithBody(source).replaceFirst(bengaliNarratorPrefix, "")
    return (homeHadithSpeech(body) ?: body.takeUnless { attribution.containsMatchIn(it) })
        ?.takeIf(String::isNotBlank)
}

internal fun homeHadithBengaliPreview(source: String): String? {
    val preview = homeHadithTeachingPreview(source) ?: homeHadithBody(source)
    val opening = preview.take(360)
    return preview.takeIf {
        it.isNotBlank() && !bengaliCompilerOpening.containsMatchIn(opening) &&
            attribution.findAll(opening).drop(1).none()
    }
}

internal suspend fun extractBengaliHomeHadithTeaching(
    translation: String,
    generate: suspend (String) -> String?,
): String? {
    val input = homeHadithBody(translation).replace(Regex("\\s+"), " ").take(1_800).trimEnd()
    if (input.isBlank()) return null
    val proposal = generate(input) ?: return null
    if (verifiedHomeHadithExcerpt(input, proposal) == null) return null
    return verifiedHomeHadithExcerpt(translation, proposal)?.takeIf { excerpt ->
        excerpt.any { it in '\u0980'..'\u09ff' && it.isLetter() } &&
            !bengaliCompilerOpening.containsMatchIn(excerpt) &&
            excerpt.trimEnd('"', '”', '’').lastOrNull() in listOf('।', '.', '!', '?')
    }
}

private fun homeHadithSpeech(body: String): String? {
    val marker = propheticSpeech.find(body)
    if (marker == null) {
        val quote = doubleQuotedPassage.find(body) ?: return null
        val intro = body.substring(0, quote.range.first)
        if (!bengaliPropheticTitle.containsMatchIn(intro) || !attribution.containsMatchIn(intro)) return null
        return quote.value.drop(1).dropLast(1).trim().takeIf { it.isNotBlank() && !it.endsWith('?') }
    }
    val speech = body.substring(marker.range.last + 1).trimStart()
    val closing = when (speech.firstOrNull()) {
        '"' -> '"'
        '“' -> '”'
        else -> null
    }
    return if (closing == null) speech.takeIf(String::isNotBlank)
    else speech.indexOf(closing, startIndex = 1).takeIf { it > 1 }?.let { speech.substring(1, it) }
}
