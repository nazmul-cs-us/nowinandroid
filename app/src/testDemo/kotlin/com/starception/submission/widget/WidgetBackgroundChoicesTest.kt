package com.starception.submission.widget

import android.app.Application
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.R
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetBackgroundChoicesTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    @Before fun clean() { context.getSharedPreferences("widget_appearance", 0).edit().clear().commit() }

    @Test fun largeSamsungCookieUsesDevicePixelsRatherThanUpscaling512Pixels() {
        assertEquals(1050 to 1050, widgetSurfacePixels(350f, 390f, 3f, rectangular = false))
        assertEquals(1050 to 1170, widgetSurfacePixels(350f, 390f, 3f, rectangular = true))
        assertEquals(1280 to 640, widgetSurfacePixels(1000f, 500f, 3f, rectangular = true))
        val image = WidgetSurfaceArtwork.render(context, WidgetBackgroundType.HOME_ARTWORK, false,
            1050, 1050, R.drawable.four_side_cookie_background)
        assertEquals(1050, image.width)
        assertEquals(android.graphics.Bitmap.DENSITY_NONE, image.density)
    }

    @Test fun homeArtworkHasACleanDarkEdgeWithoutTheGlassHighlight() {
        val image = WidgetSurfaceArtwork.render(context, WidgetBackgroundType.HOME_ARTWORK, false,
            1050, 1050, R.drawable.four_side_cookie_background)
        val y = image.height / 2
        val firstSolid = (0 until image.width / 2).first { Color.alpha(image.getPixel(it, y)) == 255 }
        val edge = image.getPixel(firstSolid, y)
        assertTrue("Home artwork must not inherit the pale glass rim", maxOf(Color.red(edge), Color.green(edge), Color.blue(edge)) < 120)
        assertEquals(0, Color.alpha(image.getPixel(0, 0)))
    }

    @Test fun legacyDefaultsAndOpacityContractAreNotChangedByAddingChoices() {
        assertEquals(WidgetBackgroundType.DYNAMIC_COLOR, WidgetAppearancePreferences.read(context).backgroundType)
        for (type in WidgetBackgroundType.entries) {
            val settings = WidgetAppearanceSettings(backgroundType = type)
            assertEquals(1f, settings.effectiveBackgroundAlpha(), 0f)
            assertEquals(0f, settings.copy(showBackground = false).effectiveBackgroundAlpha(), 0f)
        }
    }
    @Test fun newChoicesRoundTripWithoutReplacingSavedModeOpacityOrEnabledChoice() {
        for (type in listOf(WidgetBackgroundType.GLASS, WidgetBackgroundType.HOME_ARTWORK)) {
            val settings = WidgetAppearanceSettings(false, type, .35f, WidgetColorMode.DARK)
            WidgetAppearancePreferences.write(context, settings)
            assertEquals(settings, WidgetAppearancePreferences.read(context))
        }
    }
    @Test fun cookieSilhouetteIsTransparentOutsideAndKeepsItsCenter() {
        for (type in listOf(WidgetBackgroundType.GLASS, WidgetBackgroundType.HOME_ARTWORK)) {
            val image = WidgetSurfaceArtwork.render(context, type, false, 256, 256, R.drawable.four_side_cookie_background)
            assertEquals(0, Color.alpha(image.getPixel(0, 0)))
            assertTrue(Color.alpha(image.getPixel(128, 128)) > 240)
        }
    }
    @Test fun rectangularSurfacesAreBoundedAndSeparateLightFromDark() {
        val light = WidgetSurfaceArtwork.render(context, WidgetBackgroundType.GLASS, false, 512, 256)
        val dark = WidgetSurfaceArtwork.render(context, WidgetBackgroundType.GLASS, true, 512, 256)
        assertEquals(512, light.width); assertEquals(256, light.height)
        assertNotEquals(light.getPixel(256, 128), dark.getPixel(256, 128))
        assertEquals(0, Color.alpha(light.getPixel(0, 0)))
    }
    @Test fun artworkUsesLightForegroundRolesWithoutChangingTheSavedColorMode() {
        val settings = WidgetAppearanceSettings(backgroundType = WidgetBackgroundType.HOME_ARTWORK, colorMode = WidgetColorMode.LIGHT)
        assertTrue(settings.needsWallpaperContrast())
        assertEquals(WidgetColorMode.LIGHT, settings.colorMode)
        assertFalse(WidgetAppearanceSettings(backgroundType = WidgetBackgroundType.DYNAMIC_COLOR).needsWallpaperContrast())
        assertFalse(WidgetAppearanceSettings(backgroundType = WidgetBackgroundType.GLASS, backgroundOpacity = 0f).needsWallpaperContrast())
    }

    @Test fun artworkBodySupportsWhiteTextAtTheLowestEnabledPlateOpacity() {
        val a = WidgetAppearanceSettings(backgroundOpacity = 0f).effectiveBackgroundAlpha()
        val image = WidgetSurfaceArtwork.render(context, WidgetBackgroundType.HOME_ARTWORK, false, 512, 256, plateAlpha = a)
        for (y in 48 until 208 step 16) for (x in 48 until 464 step 16) {
            val pixel = androidx.core.graphics.ColorUtils.setAlphaComponent(image.getPixel(x, y), (a*255).toInt())
            val background = androidx.core.graphics.ColorUtils.compositeColors(pixel, Color.WHITE)
            assertTrue(androidx.core.graphics.ColorUtils.calculateContrast(Color.WHITE, background) >= 4.5)
        }
    }

    @Test fun artworkIsPresentInTheAssetBundleAndBackgroundRendersAreInspectable() {
        context.assets.open("composeResources/com.starception.submission.core.images.resources/drawable/home_cover_prayer_sunrise_lake.webp")
            .use { assertTrue("Use the genuine bundled Home artwork, not a placeholder", it.available() > 10_000) }
        val output = java.io.File("build/outputs/widget-background-choices").apply { mkdirs() }
        for (type in listOf(WidgetBackgroundType.GLASS, WidgetBackgroundType.HOME_ARTWORK)) {
            for (dark in listOf(false, true)) {
                val image = WidgetSurfaceArtwork.render(context, type, dark, 384, 384, R.drawable.four_side_cookie_background)
                java.io.File(output, "${type.name.lowercase()}-${if (dark) "dark" else "light"}-cookie.png").outputStream().use {
                    assertTrue(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                }
            }
        }
    }
}
