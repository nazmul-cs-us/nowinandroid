package com.starception.submission.feature.quran

private const val DIVIDER_DASHES = "‐‑‒–—―−-"
private val dividerLine = Regex("(?m)^[ \\t\\u00a0]*(?:[_=─━*ـ$DIVIDER_DASHES][ \\t\\u00a0]*){3,}(?=\\r?$)")
private val inlineDashRun = Regex("[$DIVIDER_DASHES]{3,}")
private val inlineAsteriskRun = Regex("\\*(?:[ \\t]*\\*){2,}")
private const val NOTE_NUMBER = "[0-9০-৯٠-٩۰-۹]{1,3}"
private val noteMarker = Regex("\\[($NOTE_NUMBER)\\]")
private val noteDefinition = Regex("(?m)^[ \\t\\u00a0]*\\[($NOTE_NUMBER)\\](?=[ \\t\\u00a0]*\\S)")
private val horizontalWhitespace = Regex("[ \\t\\u00a0]+")
private val spaceBeforePunctuation = Regex(" +([,;!?।،；，])")
private val spaceAroundLineBreak = Regex(" *\\r?\\n *")
private val emptyLines = Regex("\\n{3,}")

/** Prepare only the text sent to the speech engine. */
fun normalizeTafsirSpeechText(text: String, language: String): String {
    var spoken = text.replace(dividerLine, "")
        .replace(inlineDashRun, " ")
        .replace(inlineAsteriskRun, "\n")
    val definitions = noteDefinition.findAll(spoken).groupingBy { it.groupValues[1] }.eachCount()
    if (definitions.isNotEmpty()) {
        // Remove a number only when it links a reference to an actual note in this passage.
        val markers = noteMarker.findAll(spoken).groupingBy { it.groupValues[1] }.eachCount()
        spoken = spoken.replace(noteMarker) {
            val number = it.groupValues[1]
            val definitionCount = definitions[number] ?: return@replace it.value
            if (markers.getValue(number) > definitionCount) "" else it.value
        }
    }
    if (spoken != text) {
        spoken = spoken.replace(horizontalWhitespace, " ")
            .replace(spaceBeforePunctuation, "$1")
            .replace(spaceAroundLineBreak, "\n")
            .replace(emptyLines, "\n\n")
            .trim()
    }
    return if (language.substringBefore('-').substringBefore('_').equals("bn", ignoreCase = true))
        expandBengaliSpeechHonorifics(spoken) else spoken
}

fun expandBengaliSpeechHonorifics(text: String): String = BengaliHonorificSpeech.expand(text)

private object BengaliHonorificSpeech {
    // Use the requested Arabic pronunciation in Bengali script for the companion honorific.
    private const val COMPANION = "রাদিয়াল্লাহু আনহু"
    private const val MERCY = "রহমাতুল্লাহি আলাইহি"
    private const val PROPHET = "সাল্লাল্লাহু আলাইহি ওয়া সাল্লাম"
    private const val PEACE = "আলাইহিস সালাম"

    private class Rule(bracketToken: String, embeddedToken: String, val spoken: String) {
        val bracketed = Regex("\\(\\s*(?:$bracketToken)\\s*\\)")
        // Prefix/suffix boundaries avoid replacing letters inside ordinary Bengali words.
        val embedded = Regex("(^|[\\s(\\[“‘,;])(?:$embeddedToken)(?=$|[\\s)\\]”’!?,;।-])")
    }
    private val rules = listOf(
        Rule("(?:রা\\s*[ঃ:.]+|র\\s*\\.)", "রা\\s*[ঃ:]+", COMPANION),
        Rule("(?:রহ|র)\\s*[ঃ:.]+", "(?:রহ|র)\\s*[ঃ:]+", MERCY),
        Rule("সা?\\s*[ঃ:.]+", "সা?\\s*[ঃ:]+", PROPHET),
        Rule("আ\\s*[ঃ:.]+", "আ\\s*[ঃ:]+", PEACE),
    )
    private val symbols = mapOf('ﷺ' to PROPHET, 'ؐ' to PROPHET, 'ؓ' to COMPANION, 'ؒ' to MERCY, 'ؑ' to PEACE)

    fun expand(text: String): String {
        var spoken = text
        for (rule in rules) {
            spoken = spoken.replace(rule.bracketed, " ${rule.spoken} ")
            spoken = spoken.replace(rule.embedded) { "${it.groupValues[1]}${rule.spoken} " }
        }
        for ((symbol, phrase) in symbols) spoken = spoken.replace(symbol.toString(), " $phrase ")
        if (spoken == text) return text
        return spoken.replace(Regex("[ \\t\\u00a0]+"), " ")
            .replace(Regex(" +([,;!?।)])"), "$1")
            .trim()
    }
}
