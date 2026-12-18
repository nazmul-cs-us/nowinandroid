package com.starception.submission.widget

import android.app.Application
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.core.testing.repository.TestUserDataRepository
import com.starception.submission.core.testing.repository.emptyUserData
import com.starception.submission.navigation.TopLevelDestination
import com.starception.submission.widget.samples.toolbars.ExpressiveToolbarAppWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.starception.submission.R

@OptIn(ExperimentalGlanceApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetAppShortcutsTest {
    @Test fun homeAndItsWidgetShortcutShareTheRequestedMosqueArtwork() {
        assertEquals(R.drawable.flaticon_mosque_15018020, TopLevelDestination.HOME.iconRes)
        assertEquals(R.drawable.family_icon_contacts, TopLevelDestination.FAMILY.iconRes)
        val context = ApplicationProvider.getApplicationContext<Application>()
        val image = android.graphics.BitmapFactory.decodeResource(context.resources, R.drawable.flaticon_mosque_15018020)
        assertEquals(512, image.width)
        assertEquals(512, image.height)
        assertEquals(0, android.graphics.Color.alpha(image.getPixel(0, 0)))
        assertTrue((0 until 512 step 16).any { x -> (0 until 512 step 16).any { y ->
            android.graphics.Color.alpha(image.getPixel(x, y)) > 200
        } })
        val notice = context.assets.open("licenses/flaticon_mosque_15018020.txt").bufferedReader().use { it.readText() }
        assertTrue(notice.contains("ARIF MIFTAHUL ANWAR"))
        assertTrue(notice.contains("https://www.flaticon.com/free-icon/mosque_15018020"))
    }
    @Test fun everyAppTabRoundTripsAndIsConsumedOnlyOnce() {
        assertEquals(listOf(TopLevelDestination.HOME, TopLevelDestination.BOOKMARKS,
            TopLevelDestination.COURSE, TopLevelDestination.FAMILY, TopLevelDestination.INTERESTS),
            WidgetNavigationBus.widgetAppTabs)
        for (tab in WidgetNavigationBus.widgetAppTabs) {
            val target = WidgetNavigationTarget.AppTab(tab)
            val intent = WidgetNavigationBus.put(Intent(), target)
            assertEquals(target, WidgetNavigationBus.consume(intent))
            assertNull(WidgetNavigationBus.consume(intent))
        }
    }

    @Test fun unsupportedAndForgedTabsCannotNavigate() {
        for (name in listOf("FOR_YOU", "SETTINGS", "", "../FAMILY")) {
            val intent = Intent().putExtra(WidgetNavigationBus.EXTRA_KIND, "app_tab").putExtra("widget_app_tab", name)
            assertNull(WidgetNavigationBus.consume(intent))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WidgetNavigationBus.put(Intent(), WidgetNavigationTarget.AppTab(TopLevelDestination.FOR_YOU))
        }
    }

    @Test fun existingReadingDestinationsRemainCompatible() {
        val targets = listOf(WidgetNavigationTarget.Surah(9, 2),
            WidgetNavigationTarget.Search, WidgetNavigationTarget.Settings,
            WidgetNavigationTarget.Hadith("bukhari.db", 12, "Sahih al-Bukhari"),
            WidgetNavigationTarget.Dua("Remembrance", "Original translation", 3))
        targets.forEach { assertEquals(it, WidgetNavigationBus.consume(WidgetNavigationBus.put(Intent(), it))) }
    }

    private class Preview : GlanceAppWidget() {
        override suspend fun provideGlance(context: android.content.Context, id: GlanceId) {
            provideContent {
                StarceptionWidgetTheme(WidgetThemeSource(TestUserDataRepository(), emptyUserData,
                    WidgetAppearanceSettings(backgroundType = WidgetBackgroundType.HOME_ARTWORK)),
                    drawRectangularBackground = false) {
                    ExpressiveToolbarAppWidget().WidgetContent()
                }
            }
        }
    }

    @Test fun fullSizeWidgetExposesFiveRealAppActionsAndNoSampleActions() {
        assertEquals(setOf("Home", "Saved", "Course", "Family", "Interests"), descriptions(350))
    }

    @Test fun compactWidgetRetainsTheHomeShortcut() {
        assertEquals(setOf("Home"), descriptions(100))
    }

    private fun descriptions(size: Int): Set<String> {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val views = runBlocking { withContext(Dispatchers.Default) {
            Preview().compose(context, AppWidgetId(-734), size = DpSize(size.dp, size.dp))
        } }
        val root = views.apply(context, FrameLayout(context))
        fun collect(view: View): Set<String> = setOfNotNull(view.contentDescription?.toString()?.takeIf(String::isNotBlank)) +
            if (view is ViewGroup) (0 until view.childCount).flatMap { collect(view.getChildAt(it)) }.toSet() else emptySet()
        return collect(root)
    }
}
