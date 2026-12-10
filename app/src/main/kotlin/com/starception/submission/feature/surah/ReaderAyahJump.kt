package com.starception.submission.feature.surah

import com.starception.submission.core.qurandatabase.Ayah

/** Index in the outer reader, never an ayah index applied to a Mushaf pager. */
internal fun readerAyahJumpIndex(ayahs: List<Ayah>, targetAyah: Int, mushaf: Boolean, showBismillah: Boolean): Int? {
    val offset = ayahs.indexOfFirst { it.numberInSurah == targetAyah }
    if (offset < 0) return null
    return if (mushaf) 1 else 1 + (if (showBismillah) 1 else 0) + offset
}
