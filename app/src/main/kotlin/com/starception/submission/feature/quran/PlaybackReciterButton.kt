package com.starception.submission.feature.quran

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.starception.submission.settings.components.ReciterStorageSection

internal fun reciterChangeIntent(context: Context, surah: Int, autoPlay: Boolean): Intent {
    require(surah in 1..114)
    return Intent(context, QuranPlaybackService::class.java)
        .setAction(QuranPlaybackService.ACTION_CHANGE_RECITER)
        .putExtra(QuranPlaybackService.EXTRA_SURAH_NUMBER, surah)
        .putExtra(QuranPlaybackService.EXTRA_AUTO_PLAY, autoPlay)
}

/** The same chooser and explicit source switch on every in-app Surah playback surface. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackReciterButton(
    surahNumber: Int,
    autoPlay: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    contentColor: Color = LocalContentColor.current,
    onPreviewStart: () -> Unit = {},
    onSelectionChanged: () -> Unit = {},
) {
    if (surahNumber !in 1..114) return
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    var resumeAfterChange by rememberSaveable { mutableStateOf(false) }
    var requestedSurah by rememberSaveable { mutableStateOf(surahNumber) }
    val show = {
        requestedSurah = surahNumber
        resumeAfterChange = autoPlay
        open = true
    }
    if (compact) {
        IconButton(onClick = show, modifier = modifier.size(40.dp)) {
            Icon(Icons.Default.Headphones, contentDescription = "Change reciter",
                tint = contentColor, modifier = Modifier.size(20.dp))
        }
    } else {
        TextButton(onClick = show, modifier = modifier) {
            Icon(Icons.Default.Headphones, contentDescription = null, tint = contentColor,
                modifier = Modifier.size(16.dp))
            Text("Change reciter", color = contentColor, style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(start = 6.dp))
        }
    }
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Choose reciter", style = MaterialTheme.typography.titleLarge)
                Text(QuranData.surahs[requestedSurah - 1].nameEnglish,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp))
                ReciterStorageSection(initiallyExpanded = true, manageDownloads = false,
                    surahNumber = requestedSurah, onPreviewStart = onPreviewStart,
                    onReciterSelected = {
                        open = false
                        onSelectionChanged()
                        context.startService(reciterChangeIntent(context, requestedSurah, resumeAfterChange))
                    })
            }
        }
    }
}
