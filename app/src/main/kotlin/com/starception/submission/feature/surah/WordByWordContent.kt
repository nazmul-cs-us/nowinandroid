package com.starception.submission.feature.surah

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.qurandatabase.QuranVerseWords
import com.starception.submission.core.qurandatabase.QuranWordByWordRepository
import kotlinx.coroutines.CancellationException

@Composable
internal fun WordByWordContent(surah: Int, ayah: Int, language: String, onBack: () -> Unit,
    source: QuranWordByWordRepository? = null) {
    val context = LocalContext.current
    val repository = source ?: remember(context) { QuranWordByWordRepository.getInstance(context) }
    var retry by remember(surah, ayah, language) { mutableIntStateOf(0) }
    var result by remember(surah, ayah, language) { mutableStateOf<QuranVerseWords?>(null) }
    var error by remember(surah, ayah, language) { mutableStateOf(false) }
    LaunchedEffect(surah, ayah, language, retry) {
        error = false
        try { result = repository.words(surah, ayah, language, refresh = retry > 0) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = true }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to ayah options") }
            Column {
                Text("Word-by-word meanings", style = MaterialTheme.typography.titleLarge)
                Text("Ayah $surah:$ayah", style = MaterialTheme.typography.labelLarge)
            }
        }
        when {
            result != null -> WordByWordGrid(result!!)
            error -> {
                Text("Word meanings couldn't be loaded. Connect to the internet to download this ayah; downloaded meanings work offline.")
                OutlinedButton(onClick = { retry++ }) { Text("Retry") }
            }
            else -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordByWordGrid(verse: QuranVerseWords) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("${verse.languageName.replaceFirstChar(Char::titlecase)} meanings · Quran.com",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            FlowRow(Modifier.fillMaxWidth().testTag("wordByWordGrid"),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                verse.words.forEach { word ->
                    SelectionContainer {
                        Column(Modifier.widthIn(min = 88.dp, max = 220.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
                            .padding(12.dp).testTag("word-${word.position}"),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(word.arabic, fontSize = 28.sp, lineHeight = 40.sp, textAlign = TextAlign.Center)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(word.meaning, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
        Text("Meanings are aligned to individual Arabic words, not a complete verse translation.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
