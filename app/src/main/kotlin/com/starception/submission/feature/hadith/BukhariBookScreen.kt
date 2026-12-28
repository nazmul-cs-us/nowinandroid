/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.feature.hadith

import com.starception.submission.core.model.data.BukhariSearchReference
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.designsystem.component.NiaButton
import com.starception.submission.core.designsystem.component.NiaTopicTag
import com.starception.submission.core.designsystem.icon.topicIconResFor
import com.starception.submission.core.hadithdatabase.HadithDatabase
import com.starception.submission.core.hadithdatabase.HadithEntity
import com.starception.submission.core.model.data.BukhariBooks
import com.starception.submission.core.model.data.HadithCollection
import com.starception.submission.core.model.data.HadithCollectionBook
import com.starception.submission.core.model.data.HadithCollections
import com.starception.submission.core.model.data.ShamayelBooks
import com.starception.submission.core.ui.FlaticonIcon
import com.starception.submission.core.ui.FlaticonIcons
import com.starception.submission.core.ui.FlaticonPlayIcon
import com.starception.submission.core.ui.FlaticonSearchIcon
import com.starception.submission.download.MissingContentCard
import com.starception.submission.voice.SherpaOnnxTtsEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val BUKHARI_DATABASE = "sahih_bukhari.db"
private const val BUKHARI_DOWNLOAD_CATEGORY = "hadith_sahih_bukhari"
private const val SHAMAYEL_DATABASE = "shamayele_tirmidhi_complete.db"
private const val SHAMAYEL_DOWNLOAD_CATEGORY = "hadith_shamayele_tirmidhi"

private data class HadithBookCollectionConfig(
    val title: String,
    val databaseFile: String,
    val downloadCategory: String,
    val totalBooks: Int,
    val iconTopicName: String,
    val secondaryIsArabic: Boolean,
)

private val bukhariConfig = HadithBookCollectionConfig(
    title = "Sahih Bukhari",
    databaseFile = BUKHARI_DATABASE,
    downloadCategory = BUKHARI_DOWNLOAD_CATEGORY,
    totalBooks = 97,
    iconTopicName = "Sahih Bukhari",
    secondaryIsArabic = true,
)

private val shamayelConfig = HadithBookCollectionConfig(
    title = "Shamai'l At-Tirmidhi",
    databaseFile = SHAMAYEL_DATABASE,
    downloadCategory = SHAMAYEL_DOWNLOAD_CATEGORY,
    totalBooks = 56,
    iconTopicName = "Shamai'l At-Tirmidhi",
    secondaryIsArabic = false,
)

private sealed interface HadithBookLoadState {
    data object Loading : HadithBookLoadState
    data object MissingDatabase : HadithBookLoadState
    data class Loaded(val hadiths: List<HadithEntity>) : HadithBookLoadState
    data class Error(val message: String) : HadithBookLoadState
}

@Composable
fun BukhariBookScreen(
    bookId: Int,
    onBackClick: () -> Unit,
    onHadithClick: (Int) -> Unit,
    onPlayAllClick: () -> Unit,
) {
    val book = remember(bookId) { BukhariBooks.find(bookId) }
    HadithBookScreen(
        book = book,
        config = bukhariConfig,
        onBackClick = onBackClick,
        onHadithClick = onHadithClick,
        onPlayAllClick = onPlayAllClick,
    )
}

@Composable
fun ShamayelBookScreen(
    bookId: Int,
    onBackClick: () -> Unit,
    onHadithClick: (Int) -> Unit,
    onPlayAllClick: () -> Unit,
) {
    val book = remember(bookId) { ShamayelBooks.find(bookId) }
    HadithBookScreen(
        book = book,
        config = shamayelConfig,
        onBackClick = onBackClick,
        onHadithClick = onHadithClick,
        onPlayAllClick = onPlayAllClick,
    )
}

/**
 * Book browser for any registry collection — the model-driven form of
 * [BukhariBookScreen]/[ShamayelBookScreen]. Books and their ranges come from
 * [HadithCollections], so every collection browses identically.
 */
@Composable
fun HadithCollectionBookScreen(
    databaseFile: String,
    bookId: Int,
    onBackClick: () -> Unit,
    onHadithClick: (Int) -> Unit,
    onPlayAllClick: () -> Unit,
) {
    val collection = remember(databaseFile) { HadithCollections.byDatabaseFile(databaseFile) }
    val book = remember(databaseFile, bookId) {
        collection?.books?.firstOrNull { it.id == bookId }
    }
    val config = remember(databaseFile) { collection?.let(::hadithBookCollectionConfig) }
    if (collection == null || config == null) {
        // Unknown collection file: keep the same treatment as an unknown book.
        HadithBookScreen(
            book = null,
            config = hadithBookCollectionConfig(
                HadithCollection(
                    name = databaseFile,
                    nameArabic = "",
                    author = "",
                    databaseFile = databaseFile,
                    downloadCategory = HadithCollections.downloadCategoryFor(databaseFile),
                    hadithCount = 0,
                    books = emptyList(),
                ),
            ),
            onBackClick = onBackClick,
            onHadithClick = onHadithClick,
            onPlayAllClick = onPlayAllClick,
        )
    } else {
        HadithBookScreen(
            book = book,
            config = config,
            onBackClick = onBackClick,
            onHadithClick = onHadithClick,
            onPlayAllClick = onPlayAllClick,
        )
    }
}

/** Builds the browsing config for a registry collection; books' secondary names decide the font. */
private fun hadithBookCollectionConfig(collection: HadithCollection) = HadithBookCollectionConfig(
    title = collection.name,
    databaseFile = collection.databaseFile,
    downloadCategory = collection.downloadCategory,
    totalBooks = collection.books.size,
    iconTopicName = collection.name,
    secondaryIsArabic = collection.books.firstOrNull()
        ?.nameSecondary.orEmpty().firstOrNull()?.let { it in '\u0600'..'\u06FF' } ?: true,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HadithBookScreen(
    book: HadithCollectionBook?,
    config: HadithBookCollectionConfig,
    onBackClick: () -> Unit,
    onHadithClick: (Int) -> Unit,
    onPlayAllClick: () -> Unit,
) {
    val context = LocalContext.current
    val downloadManager = remember {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            SherpaOnnxTtsEntryPoint::class.java,
        ).assetDownloadManager()
    }
    var reloadTrigger by remember { mutableIntStateOf(0) }
    val selectedArabicFont by rememberHadithArabicFont(context)
    val arabicFontFamily = remember(selectedArabicFont) {
        hadithArabicFontFamily(selectedArabicFont)
    }
    val loadState by produceState<HadithBookLoadState>(
        initialValue = HadithBookLoadState.Loading,
        key1 = book,
        key2 = reloadTrigger,
    ) {
        value = if (book == null) {
            HadithBookLoadState.Error("This ${config.title} book could not be found.")
        } else if (!withContext(Dispatchers.IO) {
                HadithDatabase.isDatabaseAvailable(context, config.databaseFile)
            }
        ) {
            HadithBookLoadState.MissingDatabase
        } else {
            try {
                val hadiths = withContext(Dispatchers.IO) {
                    HadithDatabase.getInstance(context, config.databaseFile)
                        .hadithDao()
                        .getHadithsInRange(book.firstHadithId, book.lastHadithId)
                }
                if (hadiths.isEmpty()) {
                    // A legacy empty Room copy can survive an older placeholder asset.
                    // Treat it as missing content so the download card repairs the source.
                    withContext(Dispatchers.IO) {
                        HadithDatabase.clearInstance(context, config.databaseFile)
                    }
                    HadithBookLoadState.MissingDatabase
                } else {
                    HadithBookLoadState.Loaded(hadiths)
                }
            } catch (error: Exception) {
                HadithBookLoadState.Error(error.message ?: "Unable to open ${config.title}.")
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(config.title) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        FlaticonIcon(
                            glyph = FlaticonIcons.ARROW_BACK,
                            contentDescription = "Back",
                            fontSize = 24.sp,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        when (val state = loadState) {
            HadithBookLoadState.Loading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            HadithBookLoadState.MissingDatabase -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MissingContentCard(
                        resourceName = "${config.title} Hadith Collection",
                        category = config.downloadCategory,
                        description = "Download the reader database to browse and play this book.",
                        downloadManager = downloadManager,
                        onDownloadComplete = {
                            // A deleted source can leave an open Room handle behind. Close it and
                            // remove Room's managed copy so the next load opens the new CDN file.
                            HadithDatabase.clearInstance(context, config.databaseFile)
                            reloadTrigger++
                        },
                    )
                }
            }

            is HadithBookLoadState.Error -> {
                HadithBookMessage(
                    title = "Unable to load this book",
                    message = state.message,
                    iconTopicName = config.iconTopicName,
                    modifier = Modifier.padding(innerPadding),
                )
            }

            is HadithBookLoadState.Loaded -> {
                if (book != null) {
                    HadithBookList(
                        book = book,
                        config = config,
                        hadiths = state.hadiths,
                        onHadithClick = onHadithClick,
                        onPlayAllClick = onPlayAllClick,
                        arabicFontFamily = arabicFontFamily,
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }
}

@Composable
private fun HadithBookList(
    book: HadithCollectionBook,
    config: HadithBookCollectionConfig,
    hadiths: List<HadithEntity>,
    onHadithClick: (Int) -> Unit,
    onPlayAllClick: () -> Unit,
    arabicFontFamily: FontFamily,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filteredHadiths = remember(hadiths, query, config.databaseFile) {
        val normalizedQuery = query.trim()
        if (normalizedQuery.isBlank()) {
            hadiths
        } else if (config.databaseFile == BUKHARI_DATABASE && BukhariSearchReference.matchesQuery(normalizedQuery)) {
            hadiths.filter { BukhariSearchReference.verifies(it.id, it.textArabic) }
        } else {
            hadiths.filter { hadith ->
                hadith.id.toString() == normalizedQuery ||
                    hadith.textPlain.orEmpty().contains(normalizedQuery, ignoreCase = true) ||
                    hadith.textArabic.contains(normalizedQuery)
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        item(key = "book-header") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(
                    topStart = 32.dp,
                    topEnd = 32.dp,
                    bottomEnd = 32.dp,
                    bottomStart = 12.dp,
                ),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(52.dp),
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomEnd = 18.dp,
                                bottomStart = 6.dp,
                            ),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(
                                        checkNotNull(topicIconResFor(config.iconTopicName)),
                                    ),
                                    contentDescription = "${config.title} book",
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "BOOK ${book.id.toString().padStart(2, '0')} OF ${config.totalBooks}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = book.nameEnglish,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 26.sp,
                            )
                        }
                    }
                    Text(
                        text = book.nameSecondary,
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = if (config.secondaryIsArabic) arabicFontFamily else null,
                            lineHeight = 30.sp,
                        ),
                        textAlign = TextAlign.End,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NiaTopicTag(
                            followed = false,
                            onClick = {},
                        ) {
                            Text(
                                text = "${book.hadithCount} HADITHS · ${book.firstHadithId}–${book.lastHadithId}",
                                maxLines = 1,
                            )
                        }
                        NiaButton(
                            onClick = onPlayAllClick,
                        ) {
                            FlaticonPlayIcon(
                                contentDescription = null,
                                iconSize = 20.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Play all")
                        }
                    }
                }
            }
        }

        item(key = "hadith-search") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    leadingIcon = {
                        FlaticonSearchIcon(contentDescription = null)
                    },
                    placeholder = { Text("Search hadiths") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                )
            }
        }

        item(key = "hadith-count") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (query.isBlank()) "Hadiths" else "Search results",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                NiaTopicTag(
                    followed = true,
                    onClick = {},
                ) {
                    Text(
                        text = if (query.isBlank()) {
                            "${hadiths.size} HADITHS"
                        } else {
                            "${filteredHadiths.size}/${hadiths.size}"
                        },
                        maxLines = 1,
                    )
                }
            }
        }

        if (filteredHadiths.isEmpty()) {
            item(key = "no-hadith-results") {
                Text(
                    text = "No hadiths match your search.",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(filteredHadiths, key = HadithEntity::id) { hadith ->
                HadithBookHadithCard(
                    hadith = hadith,
                    isBukhari = config.databaseFile == BUKHARI_DATABASE,
                    onClick = { onHadithClick(hadith.id) },
                    arabicFontFamily = arabicFontFamily,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        item(key = "bottom-space") { Spacer(Modifier.size(20.dp)) }
    }
}

@Composable
private fun HadithBookHadithCard(
    hadith: HadithEntity,
    isBukhari: Boolean,
    onClick: () -> Unit,
    arabicFontFamily: FontFamily,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressedScale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        label = "Hadith book card press",
    )
    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressedScale
                scaleY = pressedScale
            },
        shape = RoundedCornerShape(
            topStart = 22.dp,
            topEnd = 22.dp,
            bottomEnd = 22.dp,
            bottomStart = 8.dp,
        ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        interactionSource = interactionSource,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NiaTopicTag(
                followed = false,
                onClick = onClick,
                text = {
                    Text(
                        if (isBukhari && BukhariSearchReference.verifies(hadith.id, hadith.textArabic)) {
                            BukhariSearchReference.citation
                        } else "LOCAL RECORD ${hadith.id}",
                    )
                },
            )
            hadith.textPlain?.takeIf(String::isNotBlank)?.let { english ->
                Text(
                    text = english.replace(Regex("\\s+"), " ").trim(),
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = hadith.textArabic.replace(Regex("\\s+"), " ").trim(),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = arabicFontFamily,
                    lineHeight = 27.sp,
                ),
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HadithBookMessage(
    title: String,
    message: String,
    iconTopicName: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(
                checkNotNull(topicIconResFor(iconTopicName)),
            ),
            contentDescription = null,
            modifier = Modifier.size(64.dp),
        )
        Text(
            text = title,
            modifier = Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
