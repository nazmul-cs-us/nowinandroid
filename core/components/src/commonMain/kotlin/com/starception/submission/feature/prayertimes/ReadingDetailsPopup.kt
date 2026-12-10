package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.ui.Alignment
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.designsystem.component.NiaButton
import com.starception.submission.core.designsystem.theme.arabicContentText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

data class ReadingDetailContent(val text: String, val arabic: String? = null, val notes: String? = null)

/** An in-place reader: dismissing never changes feed navigation or scroll position. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingDetailsPopup(
    title: String,
    source: String,
    reference: String?,
    translationStatus: String?,
    content: ReadingDetailContent,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    loadContent: (suspend () -> ReadingDetailContent?)? = null,
) {
    var loading by remember(content) { mutableStateOf(loadContent != null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var dismissing by remember { mutableStateOf(false) }
    fun close(openReading: Boolean = false) {
        if (dismissing) return
        dismissing = true
        scope.launch {
            sheetState.hide()
            onDismiss()
            if (openReading) onOpen()
        }
    }
    val passage by produceState(content, content) {
        try {
            loadContent?.invoke()?.let { value = it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Keep the existing, attributed preview if the local source is unavailable.
        } finally { loading = false }
    }
    ModalBottomSheet(
        onDismissRequest = {
            if (!dismissing) {
                dismissing = true
                onDismiss()
            }
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
            .testTag("readingDetailsPopup"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("READING PREVIEW", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary, letterSpacing = 1.sp)
                IconButton(onClick = { close() }, enabled = !dismissing) {
                    Icon(Icons.Outlined.KeyboardArrowDown, "Close reading preview")
                }
            }
            Text(arabicContentText(title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(listOfNotNull(source, reference).filter(String::isNotBlank).joinToString(" · "),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            translationStatus?.takeIf(String::isNotBlank)?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    passage.arabic?.takeIf(String::isNotBlank)?.let {
                        Text(arabicContentText(it), Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall.copy(
                            lineHeight = 42.sp, textDirection = TextDirection.ContentOrRtl))
                    }
                    if (passage.text.isNotBlank()) Text(arabicContentText(passage.text),
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 28.sp))
                    passage.notes?.takeIf(String::isNotBlank)?.let {
                        Text(arabicContentText(it), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            NiaButton(onClick = { close(openReading = true) }, enabled = !dismissing, modifier = Modifier.fillMaxWidth()) {
                Text("Open full reading")
            }
        }
    }
}
