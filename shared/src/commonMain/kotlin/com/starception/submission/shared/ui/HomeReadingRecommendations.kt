package com.starception.submission.shared.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import com.starception.submission.shared.content.SharedContentStore
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.feature.prayertimes.FurtherReadingKind
import com.starception.submission.feature.prayertimes.FurtherReadingListItem
import com.starception.submission.feature.prayertimes.ReadingDetailContent
import com.starception.submission.feature.prayertimes.HadithReadingPreview
import com.starception.submission.feature.prayertimes.ReadingLoadingPlaceholder
import com.starception.submission.feature.prayertimes.hadithReadingPreview
import com.starception.submission.feature.prayertimes.readingCardEnter
import com.starception.submission.feature.prayertimes.readingPlaceholderExit
import com.starception.submission.feature.quran.QuranData
import com.starception.submission.shared.ml.DeenlyKnowledgeRuntime
import kotlinx.datetime.LocalDate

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
    day: LocalDate,
    cards: List<DeenlyKnowledgeCard>, preparing: Boolean,
    page: Int = 0,
    isScrolling: () -> Boolean = { false },
    showModelDownload: Boolean = false,
    desktopColumns: Int? = null,
    modifier: Modifier = Modifier,
    onReadingExpandedChange: (Boolean) -> Unit = {},
    onOpen: (DeenlyKnowledgeCard) -> Unit,
) {
    val desktop = desktopColumns != null
    val columns = desktopColumns ?: 1
    val grid = columns > 1
    val passageStyle = if (desktop) MaterialTheme.typography.bodyLarge.copy(
        fontSize = 18.sp, lineHeight = 26.sp,
    ) else MaterialTheme.typography.bodyMedium
    var dismissed by remember(day) { mutableStateOf(HomePageReflections.dismissedReadings(day)) }
    val visibleCards = remember(cards, dismissed) { cards.filterNot { it.target in dismissed } }
    val initialTargets = remember(day, page) { visibleCards.mapTo(mutableSetOf()) { it.target } }
    if (visibleCards.isEmpty() && !preparing && !showModelDownload) return
    val quranLanguage = remember { SharedContentStore() }.quranTranslationLanguage().ifBlank { "ar" }
    val ink = MaterialTheme.colorScheme.onBackground
    var expandedReading by remember(page) { mutableStateOf<DeenlyKnowledgeTarget?>(null) }
    var previewedReading by remember(page) { mutableStateOf<DeenlyKnowledgeTarget?>(null) }
    androidx.compose.runtime.LaunchedEffect(expandedReading, previewedReading) {
        onReadingExpandedChange(expandedReading != null || previewedReading != null)
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onReadingExpandedChange(false) } }
    Column(modifier.fillMaxWidth().padding(top = if (grid) 0.dp else 12.dp)) {
        if (grid) {
            Text("Further reading", modifier = Modifier.padding(bottom = 12.dp),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = ink)
        } else {
            HorizontalDivider(color = ink.copy(alpha = .16f))
            Text("Further reading", modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
                style = HomeTypography.eyebrow, color = ink.copy(alpha = .72f))
        }
        if (showModelDownload) {
            val progress by DeenlyKnowledgeRuntime.downloadProgress.collectAsState()
            if (grid) {
                OutlinedCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    Row(
                        Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("On-device AI model · 940 MB", style = MaterialTheme.typography.titleMedium)
                            Text("Get suggestions from your library. Your reading stays on this device.",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val fraction = progress
                        if (fraction == null) {
                            Button(onClick = DeenlyKnowledgeRuntime::startModelDownload) { Text("Download") }
                        } else {
                            Text("Downloading… ${(fraction * 100).toInt()}%")
                        }
                    }
                    progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
                }
            } else OutlinedCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                MissingModelDownloadCard(
                    downloading = progress != null,
                    downloadFraction = progress ?: 0f,
                    onDownload = DeenlyKnowledgeRuntime::startModelDownload,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        ReadingRows(columns, visibleCards.size) { cell ->
        visibleCards.forEachIndexed { index, card ->
            key(day, page, card.target) {
                val visibility = remember {
                    MutableTransitionState(card.target in initialTargets).apply { targetState = true }
                }
                val title = when (val target = card.target) {
                    is DeenlyKnowledgeTarget.Surah -> QuranData.surahs
                        .firstOrNull { it.number == target.number }?.let { "Surah ${it.nameEnglish}" } ?: "Surah ${target.number}"
                    is DeenlyKnowledgeTarget.FortressDua -> card.title.ifBlank { "Dua" }
                    else -> card.title.ifBlank { "Hadith" }
                }
                var readingVisible by remember { mutableStateOf(false) }
                val passage = rememberFurtherReadingQuranPassage(card, quranLanguage, readingVisible, isScrolling)
                val (source, reference) = if (passage != null && card.target is DeenlyKnowledgeTarget.Surah) {
                    val raw = "${card.target.number}:${passage.ayahRange}"
                    val localized = if (passage.languageCode == "bn") raw.map { char ->
                        if (char in '0'..'9') '\u09e6' + (char - '0') else char
                    }.joinToString("") else raw
                    (if (passage.languageCode == "bn") "কুরআন" else "Quran") to localized
                } else homeReadingCitation(card)
                val hadithRecord = when (val target = card.target) {
                    is DeenlyKnowledgeTarget.BukhariHadith -> target.hadithId
                    is DeenlyKnowledgeTarget.ShamayelBook -> card.reference
                        .substringBefore(" · ").removePrefix("Local record ").toIntOrNull()
                    else -> null
                }
                val excerpt = passage?.text ?: remember(card.sourceText) { homeEvidencePreview(card.sourceText, maxCharacters = null) }
                val kind = homeReadingKind(card.target)
                val readingPreview = if (kind == HomeReadingKind.Hadith) hadithReadingPreview(title, excerpt)
                    else HadithReadingPreview(title, excerpt)
                val inlinePassage = remember(excerpt, kind) {
                    excerpt?.takeIf { kind == HomeReadingKind.Hadith && it.isNotBlank() }
                        ?.replace(Regex("\\s+"), " ")?.trim()
                }
                AnimatedVisibility(
                    visibleState = visibility,
                    enter = readingCardEnter,
                    modifier = cell,
                ) {
                    FurtherReadingListItem(
                        onPreviewVisibleChange = { open ->
                            if (open) previewedReading = card.target else if (previewedReading == card.target) previewedReading = null
                        },
                        title = readingPreview.title,
                        source = source,
                        details = hadithRecord?.let { "Record #$it" } ?: if (grid) {
                            reference?.removePrefix("$source · ")
                        } else reference,
                        translationStatus = "English".takeIf { passage?.languageCode == "en" && quranLanguage != "en" },
                        excerpt = readingPreview.excerpt,
                        copyExcerpt = excerpt,
                        inlinePassage = inlinePassage,
                        compactPreview = grid,
                        headlineStyle = when {
                            !desktop -> MaterialTheme.typography.bodyLarge
                            inlinePassage != null -> passageStyle
                            else -> MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, lineHeight = 28.sp)
                        },
                        captionStyle = if (desktop) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
                        bodyStyle = passageStyle,
                        paragraphTextAlign = if (grid) null else androidx.compose.ui.text.style.TextAlign.Justify,
                        previewContent = ReadingDetailContent(card.sourceText),
                        kind = when (kind) {
                            HomeReadingKind.Quran -> FurtherReadingKind.Quran
                            HomeReadingKind.Hadith -> FurtherReadingKind.Hadith
                            HomeReadingKind.Dua -> FurtherReadingKind.Dua
                        },
                        modifier = Modifier.padding(bottom = if (grid || index == visibleCards.lastIndex) 0.dp else 12.dp)
                            .onGloballyPositioned { readingVisible = it.boundsInWindow().height > 0f },
                        first = index == 0,
                        last = index == visibleCards.lastIndex,
                        expanded = expandedReading == card.target,
                        onExpandedChange = { open ->
                            if (open) expandedReading = card.target
                            else if (expandedReading == card.target) expandedReading = null
                        },
                        onDelete = {
                            if (expandedReading == card.target) expandedReading = null
                            dismissed = HomePageReflections.dismissReading(day, card.target)
                        },
                        onOpen = { onOpen(card) },
                    )
                }
            }
        }
        }
        AnimatedVisibility(visible = preparing, enter = readingCardEnter, exit = readingPlaceholderExit) {
            ReadingLoadingPlaceholder(
                label = if (visibleCards.isEmpty()) "Preparing readings…" else "Finding more readings…",
                labelStyle = HomeTypography.caption,
                isScrolling = isScrolling,
                modifier = Modifier.fillMaxWidth().padding(top = if (visibleCards.isEmpty()) 0.dp else 12.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadingRows(columns: Int, count: Int, content: @Composable (Modifier) -> Unit) {
    if (columns == 1) {
        Column(Modifier.fillMaxWidth()) { content(Modifier) }
        return
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        maxItemsInEachRow = columns,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        content(Modifier.weight(1f)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)))
        repeat((columns - count % columns) % columns) { Spacer(Modifier.weight(1f)) }
    }
}
