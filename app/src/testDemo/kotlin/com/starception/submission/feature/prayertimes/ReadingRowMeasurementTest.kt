package com.starception.submission.feature.prayertimes

import android.app.Application
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.google.android.material.R as MaterialR

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadingRowMeasurementTest {
    private fun row(): ReadingSwipeListLayout {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val context = ContextThemeWrapper(app, MaterialR.style.Theme_Material3Expressive_DayNight_NoActionBar)
        context.theme.applyStyle(R.style.ThemeOverlay_Starception_FurtherReading, true)
        return LayoutInflater.from(context).inflate(R.layout.home_further_reading_item, null) as ReadingSwipeListLayout
    }
    private fun measure(row: View) {
        row.measure(View.MeasureSpec.makeMeasureSpec((393 * row.resources.displayMetrics.density).toInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        row.layout(0, 0, row.measuredWidth, row.measuredHeight)
    }
    @Test fun shrinkingTranslatedTextDoesNotLeaveTheRevealTrayHeightBehind() {
        val row = row()
        val title = row.findViewById<TextView>(R.id.reading_title)
        title.maxLines = 7
        row.findViewById<View>(R.id.reading_excerpt).visibility = View.GONE
        title.text = "A long original passage about prayer and remembrance. ".repeat(40)
        measure(row)
        val before = row.measuredHeight
        title.text = "A short translated passage."
        measure(row)
        val card = row.findViewById<View>(R.id.reading_card)
        assertTrue(card.measuredHeight < before)
        assertEquals("Invisible reveal trays must not preserve the old row height", card.measuredHeight, row.measuredHeight)
    }
    @Test fun overflowDoesNotOccupyThePassageByDefault() {
        val row = row()
        measure(row)
        assertEquals(View.GONE, row.findViewById<View>(R.id.reading_end).visibility)
    }
}
