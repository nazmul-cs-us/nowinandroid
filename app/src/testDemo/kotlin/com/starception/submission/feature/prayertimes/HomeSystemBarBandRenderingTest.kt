package com.starception.submission.feature.prayertimes

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.rules.TestName
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeSystemBarBandRenderingTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val name = TestName()
    private var captureNumber = 0
    private val reading = Color(0xFF32174B)
    private val canvas = Color(0xFF130B1C)

    private fun showTransparentHome(top: MutableState<Float>, foreground: MutableState<Boolean>) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(Modifier.requiredSize(120.dp, 240.dp).background(Brush.verticalGradient(
                    listOf(Color(0xFF3B5375), Color(0xFF243D4A))))
                    .homeSystemBarProtection({ 0f }, { 240f }, 24f, 24f, Color.Black,
                        alpha = { if (foreground.value) homeReaderGestureProtectionAlpha(false, false) else 0f })
                    .testTag("homeSurface")) {
                    if (foreground.value) Box(Modifier.padding(top = top.value.dp)) {
                        Box(Modifier.fillMaxSize().homeSystemBarContentClip(
                            surfaceTopInWindow = { top.value }, windowHeight = { 240f },
                            statusBarHeight = 24f, navigationBarHeight = 24f, dockClearancePx = 0,
                            remainingScrollPx = { 0 }, feedOpacity = { 0f }, background = canvas, enabled = { true },
                        ).background(reading))
                    }
                }
            }
        }
    }

    @Test fun actualNetworkAndGestureAreasShowTheUnpaintedBackdropNotABlackStrip() {
        val foreground = mutableStateOf(true)
        showTransparentHome(mutableStateOf(0f), foreground)
        val actual = capturePixels()
        assertEquals(reading.toArgb(), actual[60, 24].toArgb())
        assertEquals(reading.toArgb(), actual[60, 215].toArgb())
        compose.runOnIdle { foreground.value = false }
        val background = capturePixels()
        for (y in (0 until 24) + (216 until 240)) {
            assertEquals("System bar row $y must show the actual backdrop", background[60, y].toArgb(), actual[60, y].toArgb())
        }
    }

    @Test fun transparentProtectionFollowsBannerMovementWithoutMaskingTheFirstReading() {
        val top = mutableStateOf(0f)
        val foreground = mutableStateOf(true)
        showTransparentHome(top, foreground)
        compose.runOnIdle { top.value = 48f }
        val actual = capturePixels()
        assertEquals(reading.toArgb(), actual[60, 48].toArgb())
        assertEquals(reading.toArgb(), actual[60, 215].toArgb())
        compose.runOnIdle { foreground.value = false }
        val background = capturePixels()
        for (y in (0 until 48) + (216 until 240)) {
            assertEquals("Banner/bar row $y must not be repainted", background[60, y].toArgb(), actual[60, y].toArgb())
        }
    }

    private fun capturePixels(): androidx.compose.ui.graphics.PixelMap {
        compose.waitForIdle()
        val directory = File("build/outputs/home-system-bar-bands").apply { mkdirs() }
        val file = File(directory, "${name.methodName}-${captureNumber++}.png")
        // Use this project's native Robolectric renderer, not Android PixelCopy.
        // These transient captures are checked by exact pixel assertions below;
        // they are not stored screenshot baselines and never replace references.
        compose.onNodeWithTag("homeSurface").captureRoboImage(file.absolutePath,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return BitmapFactory.decodeFile(file.absolutePath).asImageBitmap().toPixelMap()
    }

    private fun show(top: MutableState<Float>, bottom: Float, opacity: Float = 1f) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(Modifier.requiredSize(120.dp, 240.dp).background(Color(0xFFEDDAF5))) {
                    Box(Modifier.padding(top = top.value.dp, bottom = bottom.dp)) {
                        Box(Modifier.fillMaxSize().background(reading).homeSystemBarProtection(
                            surfaceTopInWindow = { top.value }, windowHeight = { 240f },
                            statusBarHeight = 24f, navigationBarHeight = 24f,
                            color = canvas, alpha = { opacity },
                        ).testTag("homeSurface"))
                    }
                }
            }
        }
    }

    @Test fun bannerAndAlreadyConsumedBottomInsetDoNotCreateAnyContentBands() {
        show(mutableStateOf(48f), bottom = 24f)
        val pixels = capturePixels()
        for (y in 0 until pixels.height) assertEquals("Row $y", reading.toArgb(), pixels[60, y].toArgb())
    }

    @Test fun bannerDoesNotMaskTheFirstReadingButTheActualGestureAreaStaysProtected() {
        show(mutableStateOf(48f), bottom = 0f)
        val pixels = capturePixels()
        assertEquals(reading.toArgb(), pixels[60, 1].toArgb())
        assertEquals(reading.toArgb(), pixels[60, 23].toArgb())
        assertEquals(reading.toArgb(), pixels[60, pixels.height - 25].toArgb())
        assertEquals(canvas.toArgb(), pixels[60, pixels.height - 1].toArgb())
    }

    @Test fun dismissingAndShowingABannerMovesProtectionWithoutLeavingAnExtraStrip() {
        val top = mutableStateOf(0f)
        show(top, bottom = 24f)
        var pixels = capturePixels()
        assertEquals(canvas.toArgb(), pixels[60, 1].toArgb())
        compose.runOnIdle { top.value = 48f }
        pixels = capturePixels()
        assertEquals(reading.toArgb(), pixels[60, 1].toArgb())
        assertEquals(reading.toArgb(), pixels[60, pixels.height - 1].toArgb())
        compose.runOnIdle { top.value = 0f }
        pixels = capturePixels()
        assertEquals(canvas.toArgb(), pixels[60, 1].toArgb())
    }

    @Test fun theOpeningArtworkStillHasNoOpaqueBarOverlay() {
        show(mutableStateOf(0f), bottom = 0f, opacity = 0f)
        val pixels = capturePixels()
        assertEquals(reading.toArgb(), pixels[60, 1].toArgb())
        assertEquals(reading.toArgb(), pixels[60, pixels.height - 1].toArgb())
    }
}
