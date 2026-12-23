package com.starception.submission.feature.prayertimes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.offset as offsetConstraints
import androidx.compose.ui.unit.sp
import com.starception.submission.R
import com.starception.submission.feature.prayertimes.ReadingLoadingPlaceholder
import com.starception.submission.feature.quran.QuranData
import com.starception.submission.core.images.resources.Res
import com.starception.submission.core.images.resources.lora_regular
import com.starception.submission.core.designsystem.theme.LocalDarkTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

/** The feed and its transition render the same scene and carry the same page identity. */
internal data class HomeArtworkCard(
    val page: Int,
    val label: String,
    val subtitle: String,
    val background: DrawableResource,
    val foreground: DrawableResource? = null,
)

internal data class HomeFeedPage(
    val eyebrow: String,
    val prompt: String,
    val railPages: List<Int>,
    val featuredPage: Int,
)

internal fun homeFeedPage(page: Int): HomeFeedPage = when (page) {
    1 -> HomeFeedPage("TODAY'S SALAH", "What will you carry into your next prayer?", listOf(2, 3, 4), 0)
    2 -> HomeFeedPage("DAILY REFLECTION", "What will you take from today’s reading?", listOf(0, 1, 3), 4)
    3 -> HomeFeedPage("QIBLA", "Take a moment to turn toward Makkah.", listOf(2, 0, 4), 1)
    4 -> HomeFeedPage("FOR THIS MOMENT", "What would help you right now?", listOf(0, 1, 3), 2)
    else -> HomeFeedPage("PRAYER REFLECTION", "What intention will you carry into your next prayer?", listOf(2, 1, 3), 4)
}

internal fun homeRecommendationSlot(page: Int, kind: KnowledgeSourceKind): Int =
    5 + page * KnowledgeSourceKind.entries.size + kind.ordinal

internal val prayerNowHadithSlot = homeRecommendationSlot(0, KnowledgeSourceKind.HADITH)

internal fun homeRecommendationKinds(page: Int): List<KnowledgeSourceKind> = when (page) {
    0, 1 -> listOf(KnowledgeSourceKind.HADITH, KnowledgeSourceKind.SURAH, KnowledgeSourceKind.DUA)
    3 -> listOf(KnowledgeSourceKind.DUA, KnowledgeSourceKind.SURAH, KnowledgeSourceKind.HADITH)
    else -> KnowledgeSourceKind.entries
}

internal fun homeFeaturedRecommendationKind(page: Int, routine: HomeInterestRoutine? = null): KnowledgeSourceKind = when {
    routine != null && page in setOf(0, 4) -> KnowledgeSourceKind.DUA
    page == 2 || page == 3 -> KnowledgeSourceKind.HADITH
    else -> homeRecommendationKinds(page).first()
}

internal fun isHomeFeaturedRecommendation(slot: Int): Boolean =
    (0..4).any { homeRecommendationSlot(it, homeFeaturedRecommendationKind(it)) == slot } ||
        listOf(0, 4).any { homeRecommendationSlot(it, KnowledgeSourceKind.DUA) == slot }

@Composable
internal fun HomeReadingRecommendations(
    day: String,
    page: Int,
    candidates: Map<Int, NowNudgeKnowledgeCandidate>,
    additionalRecommendations: List<NowNudgeKnowledgeCandidate>,
    readingSurahNumber: Int,
    translationLanguage: String,
    preparing: Boolean,
    loadingMore: Boolean,
    isScrolling: () -> Boolean,
    cardOutset: Dp,
    modifier: Modifier = Modifier,
    featuredSourceId: String? = null,
    modelAvailable: Boolean = false,
    showModelDownload: Boolean = false,
    onModelDownloadComplete: () -> Unit = {},
    bookmarkStore: HomeReadingBookmarks? = null,
    onReadingExpandedChange: (Boolean) -> Unit = {},
    onOpen: (NowNudgeKnowledgeCandidate) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { HomePageRecommendationStore(context) }
    val savedIdsFlow: Flow<Set<String>?> = remember(bookmarkStore) { bookmarkStore?.savedIds ?: flowOf(emptySet()) }
    val savedIds by savedIdsFlow.collectAsStateWithLifecycle(initialValue = null)
    var dismissed by remember(store, day) { mutableStateOf(store.dismissedReadings(day)) }
    val recommendations = (homeRecommendationKinds(page).mapNotNull { kind ->
        candidates[homeRecommendationSlot(page, kind)]
            ?.takeIf { kind != KnowledgeSourceKind.SURAH || homeReflectionMatchesReading(page, readingSurahNumber, it.target) }
    } + additionalRecommendations).distinctBy(NowNudgeKnowledgeCandidate::sourceId)
        .distinctBy(::homeReadingDedupeKey)
        .filterNot { it.sourceId == featuredSourceId || it.sourceId in dismissed }
    val initialSources = remember(page) { recommendations.mapTo(mutableSetOf()) { it.sourceId } }
    var expandedReading by remember(page) { mutableStateOf<String?>(null) }
    var previewedReading by remember(page) { mutableStateOf<String?>(null) }
    LaunchedEffect(expandedReading, previewedReading) {
        onReadingExpandedChange(expandedReading != null || previewedReading != null)
    }
    DisposableEffect(Unit) { onDispose { onReadingExpandedChange(false) } }
    val ink = MaterialTheme.colorScheme.onBackground
    val showPlaceholder = loadingMore || (preparing && recommendations.isEmpty())
    val placeholder = remember { MutableTransitionState(false) }
    placeholder.targetState = showPlaceholder
    // Keep this parent mounted even when empty. One height animation moves the footer
    // through loading, results and empty states without stacking independent expansions.
    Box(
        modifier.expandHomeCardWidth(cardOutset).fillMaxWidth()
            .animateContentSize(tween(360, easing = FastOutSlowInEasing))
            .padding(horizontal = cardOutset),
    ) {
        if (recommendations.isEmpty() && !showPlaceholder && placeholder.isIdle && !showModelDownload) return@Box
        Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            HorizontalDivider(color = ink.copy(alpha = .16f))
            Text(
                "Further reading",
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                style = HomeTypography.eyebrow,
                color = ink.copy(alpha = .72f),
            )
            if (showModelDownload) {
                com.starception.submission.download.MissingAiModelCards(
                    tasks = setOf(com.starception.submission.ml.DeenlyKnowledgeTask.KNOWLEDGE),
                    onDownloadComplete = onModelDownloadComplete,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Column(Modifier.expandHomeCardWidth(cardOutset).fillMaxWidth()) {
            recommendations.forEachIndexed { index, candidate ->
                key(page, candidate.sourceId) {
                    val visibility = remember {
                        MutableTransitionState(candidate.sourceId in initialSources).apply { targetState = true }
                    }
                    AnimatedVisibility(
                        visibleState = visibility,
                        enter = fadeIn(tween(220)),
                    ) {
                        HomeReadingRecommendation(
                            candidate, translationLanguage, isScrolling, modelAvailable,
                            first = index == 0,
                            last = index == recommendations.lastIndex,
                            expanded = expandedReading == candidate.sourceId,
                            onPreviewVisibleChange = { visible ->
                                if (visible) previewedReading = candidate.sourceId
                                else if (previewedReading == candidate.sourceId) previewedReading = null
                            },
                            onExpandedChange = { open ->
                                if (open) expandedReading = candidate.sourceId
                                else if (expandedReading == candidate.sourceId) expandedReading = null
                            },
                             onDelete = {
                                if (expandedReading == candidate.sourceId) expandedReading = null
                                dismissed = store.dismissReading(day, candidate.sourceId)
                             },
                             bookmarkStore = bookmarkStore,
                             savedIds = savedIds,
                            onOpen = onOpen,
                        )
                    }
                }
            }
            }
            AnimatedVisibility(
                visibleState = placeholder,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(100)),
            ) {
                ReadingLoadingPlaceholder(
                    label = stringResource(
                        if (recommendations.isEmpty()) R.string.further_reading_preparing else R.string.further_reading_loading_more,
                    ),
                    labelStyle = HomeTypography.caption,
                    isScrolling = isScrolling,
                    modifier = Modifier.expandHomeCardWidth(cardOutset).fillMaxWidth()
                        .padding(top = if (recommendations.isEmpty()) 0.dp else 12.dp),
                )
            }
        }
    }
}

/** Extend card surfaces into the gutters while keeping the surrounding text column in place. */
internal fun Modifier.expandHomeCardWidth(outset: Dp): Modifier = layout { measurable, constraints ->
    val inset = outset.roundToPx()
    val card = measurable.measure(constraints.offsetConstraints(horizontal = 2 * inset))
    layout(card.width - 2 * inset, card.height) {
        card.placeRelative(-inset, 0)
    }
}

@Composable
private fun HomeReadingRecommendation(
    candidate: NowNudgeKnowledgeCandidate,
    translationLanguage: String,
    isScrolling: () -> Boolean,
    modelAvailable: Boolean,
    first: Boolean,
    last: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onPreviewVisibleChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
    bookmarkStore: HomeReadingBookmarks?,
    savedIds: Set<String>?,
    onOpen: (NowNudgeKnowledgeCandidate) -> Unit,
) {
    var readingVisible by remember { mutableStateOf(false) }
    val previewContext = LocalContext.current.applicationContext
    var bookmarkId by remember(candidate.target) { mutableStateOf<String?>(null) }
    var resolvingBookmark by remember(candidate.target) { mutableStateOf(true) }
    var saving by remember(candidate.target) { mutableStateOf(false) }
    val saveScope = rememberCoroutineScope()
    LaunchedEffect(bookmarkStore, candidate.target) {
        resolvingBookmark = true
        try { bookmarkId = bookmarkStore?.existingId(candidate) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { bookmarkId = null }
        finally { resolvingBookmark = false }
    }
    val saved = bookmarkId != null && bookmarkId in savedIds.orEmpty()
    val (title, source, reference) = when (val target = candidate.target) {
        is NowNudgeKnowledgeTarget.QuranAyah -> Triple(
            QuranData.surahs.firstOrNull { it.number == target.surahNumber }
                ?.let { "Surah ${it.nameEnglish}" } ?: "Surah ${target.surahNumber}",
            "Quran", "${target.surahNumber}:${target.ayahNumber}",
        )
        is NowNudgeKnowledgeTarget.Hadith -> Triple(
            candidate.hadithChapter(target) ?: candidate.nudge.label.takeIf {
                candidate.modelGenerated && it.isNotBlank()
            } ?: "Hadith", target.collectionName, "Record #${target.hadithNumber}",
        )
        is NowNudgeKnowledgeTarget.FortressDua -> Triple(
            target.dua.chapterTitle.ifBlank { "Dua" }, "Fortress of the Muslim", "Dua ${target.dua.position}",
        )
    }
    val quranPassage = rememberFurtherReadingQuranPassage(candidate.target, translationLanguage, readingVisible, isScrolling)
    val translation by rememberHomePassageTranslation(
        candidate.target.takeUnless { it is NowNudgeKnowledgeTarget.QuranAyah }, translationLanguage, readingVisible, isScrolling, loadWhenVisible = true,
        modelAvailable = modelAvailable,
    )
    val gist = candidate.nudge.label.takeIf {
        translationLanguage != "en" && candidate.modelGenerated &&
            it.isNotBlank() && !it.equals(title, ignoreCase = true)
    }
    val localizedExcerpt = quranPassage?.text ?: translation?.let { it.verifiedExcerpt?.normalizePreviewSpacing()
        ?: homePreviewText(candidate.target, it.text, translationLanguage) }
    val excerpt = localizedExcerpt ?: if (candidate.target is NowNudgeKnowledgeTarget.Hadith) {
        candidate.homeHadithExcerpt()
    } else gist ?: candidate.nudge.supportingText?.let(::homeEvidencePreview)
    val bengaliQuran = candidate.target is NowNudgeKnowledgeTarget.QuranAyah && quranPassage?.languageCode == "bn"
    val translationStatus = when {
        quranPassage != null && quranPassage.languageCode != translationLanguage.ifBlank { "ar" } -> "English"
        localizedExcerpt != null && translation?.machineTranslated == true -> "Machine translated"
        localizedExcerpt == null && translationLanguage != "en" && !excerpt.isNullOrBlank() -> "English"
        else -> null
    }
    val status = listOfNotNull(translationStatus, "AI-ranked".takeIf { candidate.modelRanked })
        .joinToString(" · ").takeIf(String::isNotBlank)
    val citation = if (bengaliQuran) "কুরআন" else source
    val passageReference = (candidate.target as? NowNudgeKnowledgeTarget.QuranAyah)?.let { target ->
        quranPassage?.let { "${target.surahNumber}:${it.ayahRange}" }
    } ?: reference
    val referenceText = if (bengaliQuran) passageReference?.toBengaliReferenceDigits() else passageReference
    val readingPreview = if (candidate.target is NowNudgeKnowledgeTarget.Hadith) {
        hadithReadingPreview(title, excerpt)
    } else HadithReadingPreview(title, excerpt)
    MaterialFurtherReadingListItem(
        title = readingPreview.title,
        onPreviewVisibleChange = onPreviewVisibleChange,
        source = citation,
        itemType = stringResource(
            when (candidate.target) {
                is NowNudgeKnowledgeTarget.QuranAyah -> R.string.home_option_quran
                is NowNudgeKnowledgeTarget.Hadith -> R.string.home_option_hadith
                is NowNudgeKnowledgeTarget.FortressDua -> R.string.further_reading_type_dua
            },
        ),
        details = referenceText,
        translationStatus = status,
        excerpt = readingPreview.excerpt,
        copyExcerpt = excerpt,
        inlinePassage = excerpt?.takeIf { candidate.target is NowNudgeKnowledgeTarget.Hadith }
            ?.normalizePreviewSpacing()?.takeIf(String::isNotEmpty),
        modifier = Modifier.padding(bottom = if (last) 0.dp else 12.dp)
            .onVisibilityChanged(minDurationMs = 180, minFractionVisible = .2f) { readingVisible = it },
        first = first,
        last = last,
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        onDelete = onDelete,
         onOpen = { onOpen(candidate) },
         saved = saved,
         saveEnabled = !resolvingBookmark && !saving && savedIds != null,
         onSave = bookmarkStore?.let { bookmarks -> {
             if (!saving) {
                 saving = true
                 val next = !saved
                 saveScope.launch {
                     try {
                         bookmarkId = bookmarks.setSaved(candidate, next)
                         android.widget.Toast.makeText(previewContext,
                             if (next) "Added to Saved" else "Removed from Saved", android.widget.Toast.LENGTH_SHORT).show()
                     } catch (cancelled: CancellationException) { throw cancelled }
                     catch (_: Exception) {
                         android.widget.Toast.makeText(previewContext, "Could not update Saved. Please try again.",
                             android.widget.Toast.LENGTH_SHORT).show()
                     } finally { saving = false }
                 }
             }
         } },
        previewEnabled = candidate.target !is NowNudgeKnowledgeTarget.QuranAyah,
        previewContent = ReadingDetailContent(translation?.text ?: candidate.nudge.supportingText ?: excerpt.orEmpty()),
        loadPreviewContent = {
            withContext(Dispatchers.IO) {
                when (val target = candidate.target) {
                    is NowNudgeKnowledgeTarget.Hadith -> {
                        val record = com.starception.submission.core.hadithdatabase.HadithRepository
                            .getInstance(previewContext).getHadith(target.databaseFile, target.hadithNumber)
                        record?.let {
                            ReadingDetailContent(
                                translation?.text ?: (if (translationLanguage == "bn") it.bengaliText else null)
                                    ?: it.englishText ?: it.textPlain.orEmpty(),
                                arabic = it.textArabic,
                            )
                        }
                    }
                    is NowNudgeKnowledgeTarget.FortressDua -> ReadingDetailContent(
                        translation?.text ?: target.dua.translation.orEmpty(), target.dua.arabic,
                        listOfNotNull(target.dua.context, target.dua.instruction, target.dua.note,
                            target.dua.postContext, target.dua.description).filter(String::isNotBlank).joinToString("\n\n"),
                    )
                    else -> null
                }
            }
        },
    )
}

/** Compare source bodies, not generated headings; retain distinct content kinds. */
internal fun homeReadingDedupeKey(candidate: NowNudgeKnowledgeCandidate): String {
    val kind = when (candidate.target) {
        is NowNudgeKnowledgeTarget.Hadith -> "hadith"
        is NowNudgeKnowledgeTarget.QuranAyah -> "quran"
        is NowNudgeKnowledgeTarget.FortressDua -> "dua"
    }
    val source = candidate.nudge.supportingText.orEmpty()
    val body = if (candidate.target is NowNudgeKnowledgeTarget.Hadith) homeHadithTeachingPreview(source) ?: homeHadithBody(source) else source
    val normalized = body.lowercase().replace(Regex("\\s+"), " ").trim()
    return "$kind:${normalized.ifBlank { candidate.sourceId }}"
}

/** Retain one model turn per page/day across Home navigation within this process. */
internal class HomePageGenerationState {
    val generated = mutableStateMapOf<Int, NowNudgeKnowledgeCandidate>()
    val additionalRecommendations = mutableStateMapOf<Int, List<NowNudgeKnowledgeCandidate>>()
    val attemptedAdditionalSources = mutableMapOf<Int, MutableSet<String>>()
    val resolvedSlots = mutableStateMapOf<Int, Boolean>()
    val staleSlots = mutableStateMapOf<Int, Boolean>()
    val visibleReadings: Map<Int, NowNudgeKnowledgeCandidate> get() = generated.filterKeys { staleSlots[it] != true }
    val attemptedHeadings = mutableMapOf<Int, MutableSet<String>>()
    val rerankAttempted = mutableStateMapOf<Int, Boolean>()
    val attempted = mutableStateMapOf<Int, Boolean>()
    val attempts = mutableStateMapOf<Int, Int>()
    val retryAfter = mutableStateMapOf<Int, Long>()

    fun needsGeneration(page: Int): Boolean = attempted[page] != true && (attempts[page] ?: 0) < 2

    fun needsSource(slot: Int): Boolean = resolvedSlots[slot] != true && needsGeneration(slot)
}

internal data class HomePresentationWindow(val day: String, val session: String) {
    fun refresh(day: String, session: String, readingOpen: Boolean): HomePresentationWindow =
        if (readingOpen) this else HomePresentationWindow(day, session)
}

internal object HomePageGenerationCache {
    private var day: String? = null
    private var context: String? = null
    private var state = HomePageGenerationState()

    fun forDay(requestedDay: String, contextKey: String = "default"): HomePageGenerationState {
        if (day != requestedDay || context != contextKey) {
            day = requestedDay
            context = contextKey
            state = HomePageGenerationState()
        }
        return state
    }
}

@Composable
private fun homeArtworkCards(): List<HomeArtworkCard> {
    return listOf(
        HomeArtworkCard(2, "Today's reading", "Quran for today",
            homeCoverArtwork(2, false)),
        HomeArtworkCard(1, "Today's salah", "Prayer & hadith",
            homeCoverArtwork(1, false)),
        HomeArtworkCard(3, "Qibla", "Direction to Makkah",
            homeCoverArtwork(3, false)),
        HomeArtworkCard(4, "Suggested reading", "For this moment",
            homeCoverArtwork(4, false)),
    )
}

@Composable
internal fun HomeArtworkScene(card: HomeArtworkCard, modifier: Modifier = Modifier, copyAlpha: Float = 1f) {
    val dark = LocalDarkTheme.current
    val bitmap = com.starception.submission.core.images.currentHomeArtworkBitmap(card.page)
    Box(modifier) {
        Image(
            painter = if (bitmap != null) remember(bitmap) { androidx.compose.ui.graphics.painter.BitmapPainter(bitmap) }
                else painterResource(card.background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        card.foreground?.let { foreground ->
            Image(
                painter = painterResource(foreground),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.matchParentSize().padding(6.dp),
            )
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            listOf(
                if (dark) Color.Black.copy(alpha = .12f) else Color.White.copy(alpha = .16f),
                Color.Transparent,
                Color.Black.copy(alpha = if (dark) .78f else .70f),
            ),
        )))
        if (copyAlpha > 0f) {
            Column(Modifier.align(Alignment.BottomStart).padding(16.dp)
                .graphicsLayer { alpha = copyAlpha }) {
                Text(card.label, color = Color.White, style = HomeTypography.section,
                    fontWeight = FontWeight.SemiBold)
                Text(card.subtitle, color = Color.White.copy(alpha = .85f),
                    style = HomeTypography.caption)
            }
        }
    }
}

/** Secondary artwork cards open the existing insight reader and its real content. */
@Composable
internal fun HomeArtworkRail(
    focusedPage: Int = 0,
    useNightArtwork: Boolean = false,
    bottomClearance: Dp = 0.dp,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {},
    onSelect: (HomeArtworkCard, Rect) -> Unit,
) {
    val prayerNow = HomeArtworkCard(
        0, "Prayer now", "Your next prayer",
        homeCoverArtwork(0, useNightArtwork),
    )
    val cards = homeArtworkCards() + prayerNow
    FluidHomeReveal(
        title = stringResource(R.string.home_explore_title),
        subtitle = stringResource(R.string.home_explore_subtitle),
        modifier = modifier,
        bottomClearance = bottomClearance,
        expanded = expanded,
        onExpandedChange = onExpandedChange,
    ) { enabled, collapse ->
        AnimatedContent(
            targetState = focusedPage.coerceIn(0, 4),
            transitionSpec = {
                (fadeIn(tween(260, delayMillis = 140)) togetherWith fadeOut(tween(140)))
                    .using(SizeTransform { _, _ -> tween(400, easing = FastOutSlowInEasing) })
            },
            label = "homeExploreDestinations",
        ) { page ->
            val feed = homeFeedPage(page)
            val destinations = (feed.railPages + feed.featuredPage).map { destination -> cards.first { it.page == destination } }
            BoxWithConstraints {
                val columns = if (maxWidth < 280.dp || LocalDensity.current.fontScale > 1.5f) 1 else 2
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    destinations.chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { card ->
                                ArtworkCard(card, Modifier.weight(1f), 128.dp, enabled = enabled && page == focusedPage,
                                    onSelect = { selected, bounds ->
                                        collapse()
                                        onSelect(selected, bounds)
                                    })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeReflectionPrompt(
    focusedPage: Int = 0,
    scrollPosition: Float = focusedPage.toFloat(),
    onDarkCover: Boolean = false,
    exploreExpanded: Boolean = false,
    onExploreToggle: () -> Unit = {},
    exploreContent: @Composable () -> Unit = {},
    generatedInsights: Map<Int, NowNudgeKnowledgeCandidate> = emptyMap(),
    readingSurahNumber: Int = 0,
    modifier: Modifier = Modifier,
    translationLanguage: String = "en",
    isScrolling: () -> Boolean = { false },
    swipePosition: (() -> Float)? = null,
    modelAvailable: Boolean = false,
    onSwipePage: (Int) -> Unit = {},
    onCoverHeightMeasured: (Int) -> Unit = {},
    onClick: () -> Unit,
) {
    val direction = LocalLayoutDirection.current
    val swipePage by rememberUpdatedState(onSwipePage)
    val selectedPage by rememberUpdatedState(focusedPage)
    val currentSwipePosition by rememberUpdatedState(swipePosition ?: { scrollPosition })
    val textPosition by rememberHomeTextPosition { currentSwipePosition() }
    val dailyReadingExcerpt =
        rememberHomeDailyReadingExcerpt(readingSurahNumber, translationLanguage, isScrolling)
    var dragDistance by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val dragThreshold = with(density) { 32.dp.toPx() }
    val flickThreshold = with(density) { 500.dp.toPx() }
    val minimumFlickDistance = with(density) { 6.dp.toPx() }
    val dragState = rememberDraggableState { dragDistance += it }
    val ink = if (onDarkCover) Color.White else MaterialTheme.colorScheme.onBackground
    val haptics = LocalHapticFeedback.current
    val arrowProgress by animateFloatAsState(
        targetValue = if (exploreExpanded) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (exploreExpanded) PrayerScheduleExpandDurationMillis else PrayerScheduleCollapseDurationMillis,
            easing = PrayerScheduleEasing,
        ),
        label = "homeExploreDividerArrow",
    )
    val heights = remember { mutableStateMapOf<Int, Int>() }
    val contentHeight = homeReflectionBodyHeight(textPosition, heights)
    val envelopeHeight = heights.values.maxOrNull()
    val bottomPadding = 16.dp
    val sectionSpacing = 2.dp
    var measuredHeaderHeight by remember { mutableStateOf<Int?>(null) }
    SideEffect {
        val header = measuredHeaderHeight
        if (header != null && envelopeHeight != null) onCoverHeightMeasured(
            header + envelopeHeight + with(density) { bottomPadding.roundToPx() + sectionSpacing.roundToPx() },
        )
    }
    Column(
        modifier = modifier.fillMaxWidth().padding(bottom = bottomPadding).testTag("homeReflectionSwipeArea")
            .draggable(state = dragState, orientation = Orientation.Horizontal, enabled = !exploreExpanded,
                onDragStarted = { dragDistance = 0f },
                onDragStopped = { velocity ->
                    homeReflectionSwipeTarget(selectedPage, dragDistance, dragThreshold,
                        direction == LayoutDirection.Rtl, velocity, flickThreshold, minimumFlickDistance)?.let(swipePage)
                    dragDistance = 0f
                }),
        // The arrow is tucked just below the cover's page marks. Give the
        // following reflection the same clear space below the arrow.
        verticalArrangement = Arrangement.spacedBy(sectionSpacing),
    ) {
        Box(Modifier.fillMaxWidth().onSizeChanged { measuredHeaderHeight = it.height }) {
            Box(Modifier.fillMaxWidth().padding(top = 16.dp)) { HomeSectionDivider(ink) }
            // The panel starts at the divider's center, directly beneath its arrow.
            // As it grows it replaces the line rather than appearing below the reflection.
            Box(Modifier.fillMaxWidth().padding(top = 16.dp)) { exploreContent() }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onExploreToggle()
                },
                modifier = Modifier.align(Alignment.TopCenter).offset(y = (-8).dp)
                    .testTag("homeExploreDividerToggle"),
            ) {
                Box(
                    Modifier.width(40.dp).height(40.dp)
                        .background(Color(0xFF1B1E2A), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.ExpandMore,
                        contentDescription = stringResource(
                            if (exploreExpanded) R.string.home_options_collapse else R.string.home_options_expand,
                        ),
                        tint = Color.White,
                        modifier = Modifier.graphicsLayer { rotationZ = 180f * arrowProgress },
                    )
                }
            }
        }
        // Fit the visible content independently from the stable cover budget above.
        val heightModifier = if (contentHeight != null) {
            Modifier.height(with(density) { contentHeight.toDp() })
        } else Modifier
        Box(Modifier.fillMaxWidth().then(heightModifier).clipToBounds()) {
            repeat(5) { page ->
                key(page) {
                    val feed = homeFeedPage(page)
                    val generatedCandidate = generatedInsights[page]?.takeIf {
                        homeReflectionMatchesReading(page, readingSurahNumber, it.target)
                    }
                    var reflectionVisible by remember { mutableStateOf(false) }
                    val localized by rememberHomePassageTranslation(
                        generatedCandidate?.target, translationLanguage, reflectionVisible && page == focusedPage, isScrolling,
                        modelAvailable = modelAvailable,
                    )
                    Column(
                        Modifier.fillMaxWidth()
                            .onVisibilityChanged(minDurationMs = 180, minFractionVisible = .2f) { reflectionVisible = it }
                            .wrapContentHeight(align = Alignment.Top, unbounded = true)
                            .onSizeChanged { if (heights[page] != it.height) heights[page] = it.height }
                            .graphicsLayer {
                                val offset = homeSwipePageOffset(textPosition, page)
                                alpha = homeSwipeTextOpacity(offset)
                            }
                            .then(if (page == focusedPage) Modifier.clickable(onClick = onClick)
                                else Modifier.clearAndSetSemantics { }),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(feed.eyebrow, style = HomeTypography.eyebrow,
                            color = ink.copy(alpha = .72f))
                        Text(homeReflectionHeading(feed.prompt,
                            generatedCandidate.takeUnless { page == 2 && dailyReadingExcerpt != null }),
                            style = HomeTypography.reflection, color = ink,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val dailyReading = dailyReadingExcerpt.takeIf { page == 2 }
                        val passage = generatedCandidate?.nudge?.supportingText?.takeIf {
                            it.isNotBlank() && (page != 2 || dailyReadingExcerpt == null)
                        }?.let { sourceText ->
                            val localizedExcerpt = localized?.let {
                                it.verifiedExcerpt?.normalizePreviewSpacing()
                                    ?: homePreviewText(generatedCandidate.target, it.text, translationLanguage)
                            }
                            val fallbackToEnglish = translationLanguage != "en" && localizedExcerpt == null
                            val hadith = generatedCandidate.target is NowNudgeKnowledgeTarget.Hadith
                            val sourcePreview = localizedExcerpt ?: if (hadith) {
                                generatedCandidate.homeHadithExcerpt()
                            } else homeEvidencePreview(sourceText)
                            val verse = sourcePreview?.takeIf { hadith }?.let { trailingVerseReference.find(it) }
                            val preview = sourcePreview?.let { text ->
                                if (hadith) text.substring(0, verse?.range?.first ?: text.length)
                                    .trim().trim('"', '“', '”').trim()
                                else text
                            }?.takeIf(String::isNotBlank)
                             val citation = homeReflectionSourceLabel(generatedCandidate)?.let { source ->
                                val reference = listOfNotNull(source, verse?.value?.trim()).joinToString(" · ")
                                val localizedReference = homeTranslationReference(
                                    generatedCandidate.target, reference, if (fallbackToEnglish) "en" else translationLanguage,
                                )
                                when {
                                    fallbackToEnglish && preview != null -> "$localizedReference · English"
                                    localized?.machineTranslated == true -> "$localizedReference · Machine translation · May contain errors"
                                     else -> localizedReference
                                 }
                             }?.let { citation ->
                                 val assistance = if (generatedCandidate.modelRanked) "AI-ranked"
                                     else if (generatedCandidate.modelGenerated) "AI-assisted heading" else null
                                 listOfNotNull(citation, assistance).joinToString(" · ")
                             }
                            preview to citation
                        }
                        if (dailyReading != null || passage != null) {
                            val reading = dailyReading
                            val evidence = passage
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (reading != null) {
                                     Text(com.starception.submission.core.designsystem.theme.arabicContentText(reading.text),
                                         modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Justify,
                                        style = HomeTypography.body, color = ink.copy(alpha = .88f),
                                        maxLines = 7, overflow = TextOverflow.Ellipsis)
                                    Text(reading.citation, style = HomeTypography.caption, color = ink.copy(alpha = .76f))
                                }
                                if (evidence != null) Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    val (preview, citation) = evidence
                                    if (preview != null) {
                                         Text(
                                             com.starception.submission.core.designsystem.theme.arabicContentText(preview),
                                             modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Justify,
                                            style = HomeTypography.body, color = ink.copy(alpha = .88f),
                                            maxLines = 3, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (citation != null) {
                                        Text(citation, style = HomeTypography.caption, color = ink.copy(alpha = .76f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A short verified passage belongs on Home; the full source opens on tap. */
internal fun homeEvidencePreview(sourceText: String): String =
    sourceText.replace(Regex("\\s+"), " ").trim().let { text ->
        val quotedTeaching = Regex("(?i)\\bsaid:\\s*").findAll(text).lastOrNull()
            ?.let { text.substring(it.range.last + 1) }
            ?.trim(' ', '\'', '"', '“', '”', '‘', '’')
            ?.takeIf(String::isNotBlank)
            ?: text
        quotedTeaching
    }

internal fun homePreviewText(target: NowNudgeKnowledgeTarget, text: String, language: String): String? =
    if (target is NowNudgeKnowledgeTarget.Hadith) {
        val excerpt = if (language == "bn") homeHadithBengaliPreview(text) else homeHadithTeachingPreview(text)
        excerpt?.normalizePreviewSpacing()
    } else homeEvidencePreview(text)

private fun NowNudgeKnowledgeCandidate.homeHadithExcerpt(): String? =
    (hadithExcerpt ?: nudge.supportingText?.let(::homeHadithTeachingPreview))?.normalizePreviewSpacing()

private fun String.normalizePreviewSpacing(): String = replace(Regex("\\s+"), " ").trim()

private val trailingVerseReference = Regex("""\s+(?:(?:তা[-– ]?হা|[ṬT]a[-– ]?Ha)\s+)?\p{Nd}{1,3}:\p{Nd}{1,3}[.।]?\s*$""")

internal fun homeReflectionMatchesReading(page: Int, surahNumber: Int, target: NowNudgeKnowledgeTarget): Boolean =
    page != 2 || (target as? NowNudgeKnowledgeTarget.QuranAyah)?.surahNumber == surahNumber

internal fun homeReflectionHeading(fallback: String, candidate: NowNudgeKnowledgeCandidate?): String =
    when (val target = candidate?.target) {
        is NowNudgeKnowledgeTarget.Hadith -> candidate.hadithChapter(target) ?: fallback
        else -> candidate?.interestRoutine?.title
            ?: candidate?.takeIf { it.modelGenerated }?.nudge?.label?.takeIf(String::isNotBlank) ?: fallback
    }

private fun NowNudgeKnowledgeCandidate.hadithChapter(target: NowNudgeKnowledgeTarget.Hadith): String? =
    topic.trim().takeIf { it.isNotEmpty() && !it.equals(target.collectionName, ignoreCase = true) }

internal fun homeReflectionSourceLabel(candidate: NowNudgeKnowledgeCandidate): String? {
    val hadith = candidate.target as? NowNudgeKnowledgeTarget.Hadith ?: return candidate.nudge.sourceLabel
    return listOfNotNull(hadith.collectionName, candidate.hadithChapter(hadith)).joinToString(" · ")
}

internal fun homeReflectionSwipeTarget(page: Int, distance: Float, threshold: Float, rtl: Boolean,
    velocity: Float = 0f, velocityThreshold: Float = Float.POSITIVE_INFINITY, minimumFlickDistance: Float = 0f): Int? {
    if (!distance.isFinite() || distance == 0f) return null
    val movement = when {
        abs(distance) >= threshold -> distance
        velocity.isFinite() && abs(velocity) >= velocityThreshold && abs(distance) >= minimumFlickDistance -> velocity
        else -> return null
    }
    val step = if ((movement < 0f) != rtl) 1 else -1
    return (page.coerceIn(0, 4) + step + 5) % 5
}

/** Give measured reflection/citation text its space before assigning the decorative cover height. */
internal fun homeRestingCoverHeight(viewport: Float, preferred: Float, reflection: Float, spacing: Float): Float {
    if (viewport <= 0f) return preferred
    return minOf(preferred, (viewport - reflection - spacing).coerceAtLeast(minOf(240f, preferred)))
}

@Composable
private fun HomeSectionDivider(ink: Color) {
    Box(
        Modifier.fillMaxWidth().height(1.dp).background(
            Brush.horizontalGradient(
                0f to ink.copy(alpha = 0f),
                .08f to ink.copy(alpha = .12f),
                .5f to ink.copy(alpha = .28f),
                .92f to ink.copy(alpha = .12f),
                1f to ink.copy(alpha = 0f),
            ),
        ),
    )
}

@Composable
private fun ArtworkCard(
    card: HomeArtworkCard,
    modifier: Modifier,
    height: androidx.compose.ui.unit.Dp,
    onSelect: (HomeArtworkCard, Rect) -> Unit,
    enabled: Boolean,
) {
    val shape = RoundedCornerShape(18.dp)
    val ink = androidx.compose.material3.LocalContentColor.current
    var bounds by remember { mutableStateOf(Rect.Zero) }
    Column(
        modifier = modifier
            .testTag("homeArtworkCard-${card.page}")
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button) { if (bounds.width > 0f) onSelect(card, bounds) }
            .semantics { contentDescription = "${card.label}. ${card.subtitle}" }
            .padding(8.dp),
    ) {
        HomeArtworkScene(card, copyAlpha = 0f,
            modifier = Modifier.fillMaxWidth().height(height)
                .onGloballyPositioned { bounds = it.boundsInWindow() }
                .clip(RoundedCornerShape(12.dp)))
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 4.dp)) {
            Text(card.label, color = ink, style = HomeTypography.cardTitle)
            Text(card.subtitle, color = ink.copy(alpha = .78f), style = HomeTypography.caption)
        }
    }
}
