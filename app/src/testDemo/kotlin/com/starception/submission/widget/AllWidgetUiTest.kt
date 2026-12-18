package com.starception.submission.widget

import android.app.Application
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.R
import com.starception.submission.core.testing.repository.TestUserDataRepository
import com.starception.submission.core.testing.repository.emptyUserData
import com.starception.submission.navigation.TopLevelDestination
import com.starception.submission.widget.samples.collections.ImageTextListAppWidget
import com.starception.submission.widget.samples.collections.prayerChecklistWidgetLinks
import com.starception.submission.widget.samples.collections.prayerSettingsWidgetLinks
import com.starception.submission.widget.samples.collections.layout.ImageGridItemData
import com.starception.submission.widget.samples.toolbars.ExpressiveToolbarAppWidget
import com.starception.submission.widget.samples.toolbars.ToolBarAppWidget
import com.starception.submission.widget.samples.toolbars.SearchToolBarAppWidget
import com.starception.submission.widget.samples.text.LongTextAppWidget
import com.starception.submission.widget.samples.text.TextWithImageAppWidget
import com.starception.submission.widget.samples.text.layout.TextWithImageData
import com.starception.submission.widget.samples.text.layout.TextData
import com.starception.submission.widget.samples.text.layout.ImageData
import com.starception.submission.widget.samples.collections.WidgetContent as QuranGridContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalGlanceApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AllWidgetUiTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test fun missingQuranGridArtworkUsesTheLayoutFallbackWithoutAnObsoleteAssetGetter() = runBlocking {
        val repo = com.starception.submission.widget.samples.collections.data.FakeImageGridDataRepository
            .getImageGridDataRepo(AppWidgetId(-98_000))
        val items = repo.load(context)
        assertFalse(items.isEmpty())
        assertTrue(items.all { it.surahNumber in 1..114 && !it.title.isNullOrBlank() })
    }

    @Test fun mountainHeaderUsesLightLocationInkEvenInSavedLightMode() {
        assertTrue(WidgetAppearanceSettings(backgroundType = WidgetBackgroundType.HOME_ARTWORK,
            colorMode = WidgetColorMode.LIGHT).referenceHeaderUsesLightInk(false))
        assertFalse(WidgetAppearanceSettings(backgroundType = WidgetBackgroundType.DYNAMIC_COLOR)
            .referenceHeaderUsesLightInk(false))
        assertFalse(WidgetAppearanceSettings(showBackground = false).referenceHeaderUsesLightInk(true))
    }

    @Test fun allSeventeenProvidersUseLivePreviewsInsteadOfOldScreenshots() {
        assertEquals(17, widgetPreviewSpecs.size)
        assertEquals(17, widgetPreviewSpecs.map { it.receiverClassName }.toSet().size)
        assertTrue(widgetPreviewSpecs.all { it.source == WidgetPreviewSource.LIVE_GLANCE })
        assertTrue(widgetPreviewSpecs.first { it.key == "prayer_timeline" }.size.height > 500.dp)
    }

    @Test fun quranListUsesCanonicalChaptersAndRefreshCannotRandomlyEraseThem() {
        val prefs = context.getSharedPreferences("quran_prefs", 0)
        prefs.edit().putString("surah_progress_json", "unchanged-reading-progress").commit()
        val first = QuranWidgetListRepository.load(context)
        assertEquals(listOf(1, 2, 18, 36, 55, 67), first.map { it.surahNumber })
        repeat(4) {
            QuranWidgetListRepository.refresh(context)
            assertEquals(first.map { it.surahNumber }, QuranWidgetListRepository.data().value.map { it.surahNumber })
        }
        assertTrue(first.none { it.supportingText.contains("views") || it.trailingIconButtonContentDescription == "Like" })
        assertEquals("unchanged-reading-progress", prefs.getString("surah_progress_json", null))
    }

    @Test fun prayerChecklistIsReadOnlyAndDoesNotInventCompletionFromTime() {
        val marked = setOf("Fajr")
        val prayers = listOf(WidgetPrayer("Fajr", "5:30 AM", false, true), WidgetPrayer("Dhuhr", "12:15 PM", true, true))
        val rows = prayerChecklistWidgetLinks(prayers, marked)
        assertTrue(rows[0].detail.endsWith("Marked prayed"))
        assertTrue(rows[1].detail.endsWith("Open to review"))
        assertTrue(rows.all { it.target == WidgetNavigationTarget.AppTab(TopLevelDestination.HOME) })
        assertEquals(setOf("Fajr"), marked)
        assertTrue(prayerSettingsWidgetLinks.all { it.target == WidgetNavigationTarget.Settings })
        assertTrue(prayerSettingsWidgetLinks.none { it.detail == "ON" || it.detail == "OFF" })
    }

    private class Preview(private val kind: Int, private val appearance: WidgetBackgroundType) : GlanceAppWidget() {
        override suspend fun provideGlance(context: android.content.Context, id: GlanceId) {
            val chapters = QuranWidgetListRepository.load(context)
            provideContent {
                StarceptionWidgetTheme(WidgetThemeSource(TestUserDataRepository(), emptyUserData,
                    WidgetAppearanceSettings(backgroundType = appearance)), drawRectangularBackground = kind != 0) {
                    when (kind) {
                        0 -> ExpressiveToolbarAppWidget().WidgetContent()
                        1 -> ToolBarAppWidget().WidgetContent()
                        2 -> SearchToolBarAppWidget().WidgetContent()
                        3 -> LongTextAppWidget().LongTextAppWidgetContent(DailyReminder("fixture",
                            "A source-backed reminder in বাংলা and Arabic is preserved without rewriting its wording.",
                            "Preview", null, sourceName = "Example source", sourceDetail = "Full reference on its own line"))
                        4 -> TextWithImageAppWidget().WidgetContent(TextWithImageData(
                            TextData("fixture", "Prayer times", "Open the app to review", "Preview"),
                            ImageData(contentDescription = "Artwork")), {})
                        5 -> ImageTextListAppWidget().WidgetContent(chapters, {})
                        6 -> WidgetLinkList("Prayer checklist", R.drawable.flaticon_mosque_15018020,
                            prayerChecklistWidgetLinks(listOf(WidgetPrayer("Fajr", "5:30 AM", true, false)), emptySet()))
                        7 -> WidgetLinkList("Prayer settings", R.drawable.ic_app_top_bar_settings_24, prayerSettingsWidgetLinks)
                        8 -> QuranGridContent(chapters.take(4).map {
                            ImageGridItemData(it.key, it.supportingImageBitmap, null, it.title, it.supportingText, it.surahNumber)
                        }, {})
                    }
                }
            }
        }
    }

    @Test fun everySecondaryWidgetRendersReadableSelfContainedPreviewsInBothAppearances() {
        val output = java.io.File("build/outputs/widget-all-review").apply { mkdirs() }
        for (style in listOf(WidgetBackgroundType.DYNAMIC_COLOR, WidgetBackgroundType.HOME_ARTWORK)) {
            for (kind in 0..8) {
                val size = when (kind) { 0, 2, 3, 6 -> DpSize(162.dp, 222.dp); 1 -> DpSize(325.dp, 111.dp)
                    8 -> DpSize(325.dp, 334.dp); else -> DpSize(325.dp, 222.dp) }
                val views = runBlocking { withContext(Dispatchers.Default) {
                    Preview(kind, style).compose(context, AppWidgetId(-80_000 - kind), size = size)
                } }
                val root = views.apply(context, FrameLayout(context))
                val density = context.resources.displayMetrics.density
                root.measure(View.MeasureSpec.makeMeasureSpec((size.width.value * density).toInt(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec((size.height.value * density).toInt(), View.MeasureSpec.EXACTLY))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                fun descendants(view: View): List<View> = listOf(view) + if (view is ViewGroup)
                    (0 until view.childCount).flatMap { descendants(view.getChildAt(it)) } else emptyList()
                val children = descendants(root)
                assertFalse("No detached collection adapter in preview $kind", children.any { it is AdapterView<*> })
                val text = children.filterIsInstance<TextView>().joinToString(" ") { it.text.toString() }
                if (kind == 3) {
                    assertTrue(text.contains("বাংলা"))
                    assertTrue(text.contains("Example source"))
                    assertTrue(text.contains("Full reference on its own line"))
                    val body = children.filterIsInstance<TextView>().first { it.text.contains("বাংলা") }
                    val source = children.filterIsInstance<TextView>().first { it.text.toString() == "Example source" }
                    val reference = children.filterIsInstance<TextView>().first { it.text.toString() == "Full reference on its own line" }
                    fun top(view: View): Int = view.top + if (view.parent is View) top(view.parent as View) else 0
                    assertTrue("Reminder body must have visible height", body.height > 0)
                    assertTrue("Body cannot cover its citation", top(body) + body.height <= top(source))
                    assertTrue("Source and reference need separate visible lines", top(source) + source.height <= top(reference))
                    assertTrue("Citation must remain inside the card", top(reference) + reference.height <= root.height)
                }
                if (kind == 5 || kind == 8) {
                    val expected = if (kind == 5) listOf("Surah Al-Fatihah", "Surah Al-Baqarah") else
                        listOf("Surah Al-Fatihah", "Surah Al-Baqarah", "Surah Al-Kahf", "Surah Ya-Sin")
                    for (chapter in expected) {
                        val label = children.filterIsInstance<TextView>().firstOrNull { it.text.toString() == chapter }
                        assertNotNull("Chapter label must be present: $chapter", label)
                        fun top(view: View): Int = view.top + if (view.parent is View) top(view.parent as View) else 0
                        assertTrue("Chapter label must be visible, not hidden under its image: $chapter",
                            label!!.height > 0 && top(label) + label.height <= root.height)
                    }
                }
                for (placeholder in listOf("Search notes", "video note", "App name", "file upload", " views")) {
                    assertFalse("$kind contains $placeholder", text.contains(placeholder))
                }
                val bitmap = rasterise(context, views, size)
                assertNotNull("Preview $kind failed to draw", bitmap)
                java.io.File(output, "$kind-${style.name.lowercase()}.png").outputStream().use {
                    assertTrue(bitmap!!.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            }
        }
    }
}
