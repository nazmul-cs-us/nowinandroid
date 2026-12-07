package com.starception.submission.feature.prayertimes

import java.text.BreakIterator
import java.util.Locale

/** Show a complete, short source sentence, never an invented summary or a cut-off condition. */
internal fun homeEngravingTeaching(candidate: NowNudgeKnowledgeCandidate?): String? {
    val source = candidate?.nudge?.supportingText?.takeIf(String::isNotBlank) ?: return null
    val body = if (candidate.target is NowNudgeKnowledgeTarget.Hadith) {
        candidate.hadithExcerpt?.let { verifiedHomeHadithExcerpt(source, it) }
            ?: homeHadithTeachingPreview(source)
    } else source
    val text = body?.replace(Regex("\\s+"), " ")?.trim()?.trim('"', '“', '”', '\'') ?: return null
    val sentences = BreakIterator.getSentenceInstance(Locale.ROOT).apply { setText(text) }
    val end = sentences.next().takeUnless { it == BreakIterator.DONE } ?: return null
    return text.substring(0, end).trim().takeIf {
        var parentheses = 0
        var balanced = true
        for (character in it) {
            if (character == '(') parentheses++
            if (character == ')') parentheses--
            if (parentheses < 0) balanced = false
        }
        it.length in 6..72 && it.firstOrNull(Char::isLetter)?.isLowerCase() != true &&
            balanced && parentheses == 0 && it.lastOrNull() in listOf('.', '!', '?', '؟', '।', '۔')
    }
}
