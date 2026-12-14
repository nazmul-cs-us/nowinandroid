package com.starception.submission.feature.quran

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.starception.submission.core.ui.FlaticonIcon
import com.starception.submission.core.ui.FlaticonIcons

/** Discovery groups, separate from each recording's riwayah and recitation style.
 * Based on https://recitid.ai/blog/top-20-quran-reciters (October 2026).
 */
enum class ReciterGroup(val label: String) {
    EGYPTIAN_LEGENDS("Egyptian legends"),
    HARAMAIN_IMAMS("Haramain imams"),
    CONTEMPORARY("Contemporary favourites"),
    NEW_WAVE("New wave"),
    MORE("More reciters"),
}

// The catalog uses several transliterations and offers multiple recordings per
// person. Match names rather than server/recording IDs, keeping every variant.
private val reciterGroupAliases = mapOf(
    ReciterGroup.EGYPTIAN_LEGENDS to listOf(
        "abdelbasset", "abdulbasit", "abdulbaset", "abdulbasset",
        "minshawi", "menshawi", "minchaoui", "menchaoui",
        "husary", "hussary", "hosary", "hossary",
        "mustafaismail", "mustaphaismail", "mustafaismael", "alialbanna", "alielbanna",
    ),
    ReciterGroup.HARAMAIN_IMAMS to listOf(
        "sudais", "sudays", "shuraim", "shuraym", "shoraim", "shoraym",
        "muaiqly", "muaiqli", "muayqly", "mueaqly", "maikli",
        "juhany", "juhani", "johany", "johani",
        "yasserdosari", "yasserdossari", "yasseraldosari", "yasseraldossari",
        "yassiraldosari", "yasseraldossary", "yasserdossary",
    ),
    ReciterGroup.CONTEMPORARY to listOf(
        "afasy", "afassi", "afasi", "saadalghamdi", "saadalghamdy", "saadalghamidi",
        "ahmedalajmi", "ahmadalajmi", "ahmedajmi", "ahmadalajami", "nasseralqatami", "nasseralqatamy",
        "hanialrifai", "haniarrifai", "hanirifai", "hanialrefai", "idrisabkar", "idreesabkar", "idrissabkar",
    ),
    ReciterGroup.NEW_WAVE to listOf(
        "faresabbad", "farisabbad", "faresabad", "raadalkurdi", "radalkurdi",
        "raadmuhammadalkurdi", "raadmohammedalkurdi", "raadmohamedalkurdi", "raadmohammadalkurdi",
        "khalifaaltunaiji", "khalifaaltunaijy", "khalifaaltunaji",
        "abdulrahmanalossi", "abdurrahmanalossi", "abdelrahmanalossi", "abderrahmanalossi",
        "abdulrahmanaloosi",
    ),
)

fun reciterGroup(name: String): ReciterGroup {
    val normalized = name.lowercase().filter(Char::isLetterOrDigit)
    return reciterGroupAliases.entries.firstOrNull { (_, aliases) ->
        aliases.any(normalized::contains)
    }?.key ?: ReciterGroup.MORE
}

/** Keep every category discoverable without crowding out the reciter list. */
@Composable
fun ReciterGroupFilters(selected: ReciterGroup?, onSelect: (ReciterGroup?) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 280.dp || LocalDensity.current.fontScale > 1.4f) 1 else 2
        Column(Modifier.fillMaxWidth().selectableGroup().testTag("reciter-category-filters"),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf<ReciterGroup?>(null) + ReciterGroup.entries).chunked(columns).forEach { groups ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    groups.forEach { group ->
                        ReciterCategoryChip(group, selected == group, { onSelect(group) }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReciterCategoryChip(group: ReciterGroup?, active: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val glyph = when (group) {
        null -> FlaticonIcons.HEADPHONES
        ReciterGroup.EGYPTIAN_LEGENDS -> FlaticonIcons.AWARD
        ReciterGroup.HARAMAIN_IMAMS -> FlaticonIcons.QURAN
        ReciterGroup.CONTEMPORARY -> FlaticonIcons.STAR
        ReciterGroup.NEW_WAVE -> FlaticonIcons.VOICE
        ReciterGroup.MORE -> FlaticonIcons.MORE
    }
    FilterChip(
        selected = active,
        onClick = onClick,
        label = { Text(group?.label ?: "All", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium) },
        leadingIcon = {
            FlaticonIcon(glyph = if (active) FlaticonIcons.CHECK else glyph, contentDescription = null,
                fontSize = with(LocalDensity.current) { 16.dp.toSp() },
                modifier = Modifier.size(18.dp).clearAndSetSemantics {})
        },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        border = BorderStroke(1.dp, if (active) Color.Transparent else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = 48.dp)
            .semantics { role = Role.RadioButton }
            .testTag("reciter-category-${group?.name ?: "ALL"}"),
    )
}
