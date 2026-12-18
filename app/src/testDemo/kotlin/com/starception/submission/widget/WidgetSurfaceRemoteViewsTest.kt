package com.starception.submission.widget

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.glance.text.Text
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalGlanceApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetSurfaceRemoteViewsTest {
    private class Plate(private val illustrated: Boolean) : GlanceAppWidget() {
        override suspend fun provideGlance(context: Context, id: GlanceId) {
            val image = if (illustrated) ImageProvider(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)) else null
            provideContent { GlanceTheme {
                CompositionLocalProvider(LocalWidgetPlateImage provides image,
                    LocalWidgetAppearance provides WidgetAppearanceSettings(backgroundType = WidgetBackgroundType.GLASS)) {
                    WidgetScaffold { Text("Prayer widget") }
                }
            } }
        }
    }
    @Test fun imageBackgroundKeepsExactlyOneLauncherBackgroundMarker() { verify(true) }
    @Test fun legacyBackgroundKeepsTheOriginalScaffoldMarker() { verify(false) }
    private fun verify(illustrated: Boolean) {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val views = runBlocking { withContext(Dispatchers.Default) {
            Plate(illustrated).compose(context = context, id = AppWidgetId(-456), size = DpSize(200.dp, 120.dp))
        } }
        val root = views.apply(context, FrameLayout(context))
        fun count(view: View): Int = (if (view.id == android.R.id.background) 1 else 0) +
            if (view is ViewGroup) (0 until view.childCount).sumOf { count(view.getChildAt(it)) } else 0
        assertEquals(1, count(root))
    }
}
