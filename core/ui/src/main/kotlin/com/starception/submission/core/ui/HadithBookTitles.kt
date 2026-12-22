package com.starception.submission.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.designsystem.theme.QuranFonts

/** Book/category names carry identity: let the card grow instead of hiding them behind ellipses. */
@Composable
fun HadithBookTitles(
    nameEnglish: String,
    nameSecondary: String,
    secondaryIsArabic: Boolean,
    modifier: Modifier = Modifier,
    secondaryIsCaption: Boolean = false,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(nameEnglish, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            lineHeight = 20.sp)
        if (nameSecondary.isNotBlank()) {
            Text(nameSecondary, modifier = Modifier.fillMaxWidth(),
                style = if (secondaryIsCaption) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium.copy(
                    fontFamily = if (secondaryIsArabic) QuranFonts.PDMSSaleem else null, lineHeight = 23.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = if (secondaryIsCaption) TextAlign.Start else TextAlign.End)
        }
    }
}
