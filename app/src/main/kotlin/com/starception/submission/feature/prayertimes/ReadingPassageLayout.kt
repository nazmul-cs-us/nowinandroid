package com.starception.submission.feature.prayertimes

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import androidx.appcompat.widget.AppCompatTextView

/** Full-width passage: overflow lives in the citation header, never over the text. */
internal class ReadingPassageLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs)

/** Keep native text measurement, selection, font spans and accessibility in sync. */
internal class ReadingPassageTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : AppCompatTextView(context, attrs)
