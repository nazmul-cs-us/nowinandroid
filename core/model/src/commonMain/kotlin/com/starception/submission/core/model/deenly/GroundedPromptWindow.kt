package com.starception.submission.core.model.deenly

/** Select a contiguous, unchanged source window; never concatenate invented evidence. */
fun groundedPromptWindow(source: String, question: String?, situation: String?, limit: Int = 600): String {
    require(limit >= 80)
    if (source.length <= limit) return source
    fun words(value: String) = value.lowercase().splitToSequence(' ', '\n', '\t', '.', ',', ':', ';', '?', '!')
        .map { it.trim { c -> !c.isLetterOrDigit() } }.filter { it.length >= 3 }.toSet()
    val stop = setOf("the", "and", "that", "this", "from", "which", "what", "with", "for", "are", "was", "were",
        "source", "passage", "text", "exact", "words", "main", "brief", "phrase", "central", "teaching", "reported",
        "action", "complete", "thought", "omit", "narrator", "chain", "introduction", "compiler", "commentary",
        "home", "tile", "local", "date", "time", "day", "use", "original", "verified", "wording", "notes")
    val terms = words("${question.orEmpty()} ${situation.orEmpty()}") - stop
    val starts = mutableListOf(0)
    source.forEachIndexed { i, c ->
        if (c in ".!?\n" && i + 1 < source.length) starts += i + 1
    }
    // Include later content even when an imported source has no sentence punctuation.
    for (i in limit / 2 until source.length step limit / 2) starts += i
    val ordered = starts.distinct().sorted()
    val sampled = if (ordered.size <= 256) ordered else List(256) { ordered[it * (ordered.size - 1) / 255] }
    return (sampled + (source.length - limit)).distinct().mapNotNull { rawStart ->
        var start = rawStart
        while (start < source.length && (source[start].isWhitespace() ||
                (start > 0 && !source[start-1].isWhitespace() && source[start-1] !in ".!?\n"))) start++
        if (source.length - start < minOf(80, limit / 2)) return@mapNotNull null
        var end = minOf(source.length, start + limit)
        if (end < source.length) {
            val boundary = source.lastIndexOf(' ', end - 1)
            if (boundary >= start + limit / 2) end = boundary
        }
        val window = source.substring(start, end).trim()
        val tokens = words(window)
        val overlap = terms.count { it in tokens }
        val teaching = tokens.count { it in setOf("whoever", "forgiveness", "mercy", "remember", "recite", "pray", "said", "reward") }
        val chain = tokens.count { it in setOf("narrated", "narrators", "isnad", "chain") }
        Triple(window, overlap * 20 + teaching - chain * 2, start)
    }.maxWithOrNull(compareBy<Triple<String, Int, Int>> { it.second }.thenBy { -it.third })?.first ?: source.take(limit)
}
