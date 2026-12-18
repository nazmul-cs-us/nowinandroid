package com.starception.submission.widget

import android.content.Context
import android.graphics.BitmapFactory
import com.starception.submission.R
import com.starception.submission.feature.quran.QuranData
import com.starception.submission.widget.samples.collections.layout.ImageTextListItemData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Offline chapter shortcuts. No invented view counts, random empty lists or photo downloads. */
internal object QuranWidgetListRepository {
    private val current = MutableStateFlow<List<ImageTextListItemData>>(emptyList())
    fun data(): StateFlow<List<ImageTextListItemData>> = current
    fun refresh(context: Context) { load(context) }
    fun load(context: Context): List<ImageTextListItemData> = listOf(1, 2, 18, 36, 55, 67).mapNotNull { number ->
        QuranData.surahs.firstOrNull { it.number == number }?.let { surah ->
            val file = runCatching {
                com.starception.submission.feature.quran.SurahArtworkResolver.from(context).resolveArtworkFile(number)
            }.getOrNull()
            val image = file?.let {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(it.absolutePath, bounds)
                val options = BitmapFactory.Options().apply {
                    inSampleSize = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > 384) inSampleSize *= 2
                }
                BitmapFactory.decodeFile(it.absolutePath, options)
            }
            ImageTextListItemData(number.toString(), "Surah ${surah.nameEnglish}",
                "Surah $number · ${surah.revelationType}", image,
                R.drawable.ic_reading_arrow_forward, "Read Surah ${surah.nameEnglish}", surahNumber = number)
        }
    }.also { current.value = it }
}
