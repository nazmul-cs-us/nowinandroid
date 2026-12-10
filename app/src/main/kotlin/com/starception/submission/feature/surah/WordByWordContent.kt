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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.qurandatabase.QuranVerseWords
import com.starception.submission.core.qurandatabase.QuranWordByWordRepository
import kotlinx.coroutines.CancellationException

@Composable
internal fun WordByWordContent(surah: Int, ayah: Int, language: String, onBack: () -> Unit,
    source: QuranWordByWordRepository? = null, arabicStyle: TextStyle = TextStyle.Default) {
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
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to ayah options") }
            Column(Modifier.weight(1f)) {
                Text("Word-by-word meanings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Ayah $surah:$ayah" + (result?.let { " · ${it.words.size} words" } ?: ""),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        when {
            result != null -> WordByWordGrid(result!!, arabicStyle)
            error -> {
                Text("Word meanings couldn't be loaded. Connect to the internet to download this ayah; downloaded meanings work offline.")
                OutlinedButton(onClick = { retry++ }) { Text("Retry") }
            }
            else -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable
internal fun WordByWordGrid(verse: QuranVerseWords, arabicStyle: TextStyle = TextStyle.Default) {
    val selectedFont = com.starception.submission.core.designsystem.theme.rememberArabicFontSelection().value
    val wordStyle = arabicStyle.copy(fontFamily = arabicStyle.fontFamily
        ?: com.starception.submission.core.designsystem.theme.QuranFonts.familyFor(selectedFont))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("${verse.languageName.replaceFirstChar(Char::titlecase)} meanings · Quran.com",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            BoxWithConstraints(Modifier.fillMaxWidth().testTag("wordByWordGrid")) {
                val minimumWidth = 100.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                val columns = (maxWidth / minimumWidth).toInt().coerceIn(1, 4)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    verse.words.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { word ->
                                SelectionContainer(Modifier.weight(1f).fillMaxHeight()) {
                                    Column(Modifier.fillMaxSize()
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
                                        .padding(horizontal = 8.dp, vertical = 10.dp).testTag("word-${word.position}"),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                                        Text(word.arabic, style = wordStyle.copy(fontSize = 28.sp, lineHeight = 42.sp),
                                            textAlign = TextAlign.Center)
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(word.meaning, style = MaterialTheme.typography.bodySmall,
                                                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        Text("Individual word meanings · not a full ayah translation",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
