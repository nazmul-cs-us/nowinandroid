package com.starception.submission.widget

import android.app.Application
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class WidgetArtworkReferencesTest {
    @Test fun devotionalPreviewUsesTheExistingLayoutRatherThanADeletedScreenshot() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val spec = widgetPreviewSpecs.single { it.key == "prayer_devotional" }
        assertEquals(WidgetPreviewSource.HOST_LAYOUT, spec.source)
        assertEquals(R.layout.prayer_widget_preview_devotional, spec.previewLayout)
        assertNotNull(LayoutInflater.from(context).inflate(spec.previewLayout, FrameLayout(context), false))
        context.resources.getXml(R.xml.prayer_devotional_widget_info).use { xml ->
            while (xml.next() != org.xmlpull.v1.XmlPullParser.START_TAG) { /* find provider */ }
            assertEquals(spec.previewLayout, xml.getAttributeResourceValue(
                "http://schemas.android.com/apk/res/android", "previewLayout", 0))
        }
    }

    @Test fun prayerInsightPreviewInflatesUsingExistingArtwork() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        assertNotNull(LayoutInflater.from(context).inflate(
            R.layout.widget_preview_prayer_insight, FrameLayout(context), false))
    }
}
