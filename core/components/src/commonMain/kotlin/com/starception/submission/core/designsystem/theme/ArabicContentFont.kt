package com.starception.submission.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily

/** A platform's selected Arabic content face, without changing Latin or translation typography. */
val LocalArabicContentFont = compositionLocalOf<FontFamily?> { null }

/** UTF-16 ranges shared by Compose spans and Android's native TextView spans. */
fun arabicContentRanges(text: CharSequence): List<IntRange> = buildList {
    var start = -1
    for (index in 0..text.length) {
        val arabic = index < text.length && (text[index] in '\u0600'..'\u06FF' ||
            text[index] in '\u0750'..'\u077F' || text[index] in '\u08A0'..'\u08FF' ||
            text[index] in '\uFB50'..'\uFDFF' || text[index] in '\uFE70'..'\uFEFC')
        if (arabic && start < 0) start = index
        if (!arabic && start >= 0) {
            add(start until index)
            start = -1
        }
    }
}

@Composable
fun arabicContentText(text: String): AnnotatedString {
    val family = LocalArabicContentFont.current
    return remember(text, family) {
        val result = AnnotatedString.Builder(text)
        if (family != null) {
            for (range in arabicContentRanges(text)) {
                result.addStyle(SpanStyle(fontFamily = family), range.first, range.last + 1)
            }
        }
        result.toAnnotatedString()
    }
}
