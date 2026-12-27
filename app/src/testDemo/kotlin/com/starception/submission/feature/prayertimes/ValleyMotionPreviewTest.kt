package com.starception.submission.feature.prayertimes

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.core.view.drawToBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.starception.submission.prayer.model.DayPrayerTimes
import com.starception.submission.prayer.model.Location
import com.starception.submission.prayer.model.PrayerTimeOffsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp-xxhdpi", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
class ValleyMotionPreviewTest {
    @get:Rule val compose = createComposeRule()


    @Test fun views() {
        val camera = HaramPanorama()
        lateinit var root: android.view.View
        val hour = mutableFloatStateOf(10f)
        compose.setContent {
            root = LocalView.current
            Box(Modifier.fillMaxWidth().height(500.dp).haramPinch(camera)) {
                PrayerValley(valleySky(hour.floatValue.toInt() * 3600), moving = false, pagePosition = 3f, panorama = camera)
            }
        }
        for ((i, turn) in listOf(0f, 0f, .91f, .1f, .28f, 0f).withIndex()) {
            camera.pan(turn - camera.turns)
            hour.floatValue = if (i == 5) 22f else 10f
            if (i == 1) compose.onRoot().performTouchInput {
                down(0, Offset(450f, 1150f))
                down(1, Offset(690f, 1150f))
                updatePointerTo(0, Offset(210f, 1150f))
                updatePointerTo(1, Offset(930f, 1150f))
                move()
                up(1)
                up(0)
            }
            compose.waitForIdle()
            val image = compose.runOnIdle { root.drawToBitmap() }
            File("/tmp/sill-$i.png").outputStream().use {
                image.compress(Bitmap.CompressFormat.PNG,100,it)
            }
        }
    }
}
