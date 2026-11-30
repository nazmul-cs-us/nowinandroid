package com.starception.submission.shared.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.images.resources.Res
import com.starception.submission.core.images.resources.lora_regular
import com.starception.submission.feature.quran.QuranData
import org.jetbrains.compose.resources.Font

internal enum class HomeReadingKind { Quran, Hadith, Dua }
internal fun homeReadingKind(target: DeenlyKnowledgeTarget): HomeReadingKind = when (target) {
    is DeenlyKnowledgeTarget.Surah -> HomeReadingKind.Quran
    is DeenlyKnowledgeTarget.FortressDua -> HomeReadingKind.Dua
    is DeenlyKnowledgeTarget.BukhariHadith, is DeenlyKnowledgeTarget.ShamayelBook -> HomeReadingKind.Hadith
}

internal fun homeReadingCitation(card: DeenlyKnowledgeCard): Pair<String, String?> = when (val target = card.target) {
    is DeenlyKnowledgeTarget.Surah -> if (card.sourceText.any { it in '\u0980'..'\u09ff' }) {
        val number = target.number.toString().map { digit -> '\u09e6' + (digit - '0') }.joinToString("")
        "কুরআন" to "সূরা $number"
    } else {
        "Quran" to "Surah ${target.number}"
    }
    is DeenlyKnowledgeTarget.FortressDua -> "Fortress of the Muslim" to card.reference.takeIf(String::isNotBlank)
    is DeenlyKnowledgeTarget.BukhariHadith -> "Sahih al-Bukhari" to null
    is DeenlyKnowledgeTarget.ShamayelBook -> "Shama'il At-Tirmidhi" to null
}

@Composable
internal fun HomeReadingRecommendations(
    cards: List<DeenlyKnowledgeCard>, preparing: Boolean,
    modifier: Modifier = Modifier, onOpen: (DeenlyKnowledgeCard) -> Unit,
) {
    if (cards.isEmpty() && !preparing) return
    val ink = MaterialTheme.colorScheme.onBackground
    val headline = HomeTypography.reflection.copy(fontFamily = FontFamily(Font(Res.font.lora_regular)),
        fontSize = 17.sp, lineHeight = 24.sp, letterSpacing = 0.sp)
    val body = HomeTypography.body.copy(fontSize = 14.sp, lineHeight = 21.sp)
    val density = LocalDensity.current
    val textHeight = with(density) { headline.lineHeight.toDp() * 2 + body.lineHeight.toDp() * 2 + 7.dp }
    val citationHeight = with(density) { 19.sp.toDp() }
    Column(modifier.fillMaxWidth().padding(top = 12.dp)) {
        HorizontalDivider(color = ink.copy(alpha = .16f))
        Text("Further reading", modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            style = HomeTypography.eyebrow, color = ink.copy(alpha = .72f))
        for (card in cards) {
            key(card.target) {
                val title = when (val target = card.target) {
                    is DeenlyKnowledgeTarget.Surah -> QuranData.surahs
                        .firstOrNull { it.number == target.number }?.let { "Surah ${it.nameEnglish}" } ?: "Surah ${target.number}"
                    is DeenlyKnowledgeTarget.FortressDua -> card.title.ifBlank { "Dua" }
                    else -> card.title.ifBlank { "Hadith" }
                }
                val (source, reference) = homeReadingCitation(card)
                val excerpt = remember(card.sourceText) { homeEvidencePreview(card.sourceText, maxCharacters = null) }
                Column(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(card) }.padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(citationHeight),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(source, modifier = Modifier.weight(1f), style = HomeTypography.caption, color = ink.copy(alpha = .70f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (reference != null) {
                            Text(reference, modifier = Modifier.weight(1f), style = HomeTypography.caption, color = ink.copy(alpha = .70f),
                                textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().height(textHeight),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(title, modifier = Modifier.weight(1f), style = headline, color = ink,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                                modifier = Modifier.padding(top = 2.dp).size(18.dp), tint = ink.copy(alpha = .47f))
                        }
                        Text(excerpt, modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                            style = body, color = ink.copy(alpha = .88f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
                HorizontalDivider(color = ink.copy(alpha = .12f))
            }
        }
        if (preparing && cards.isEmpty()) Text("Preparing recommendations…", modifier = Modifier.padding(vertical = 8.dp),
            style = HomeTypography.caption, color = ink.copy(alpha = .72f))
    }
}
