/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.feature.prayertimes

// Aliased: this file already works in java.time, and the shared rule speaks
// kotlinx. Only the conversion at the call site crosses between them.
// The prayer sky artwork moved to :core:images so iOS renders the same skies.
// It loads through Compose Resources rather than R.drawable, hence the alias:
// the other painterResource above still serves the ground and foreground layers.

import com.starception.submission.core.components.InsightSearchStatus
import com.starception.submission.core.model.deenly.InsightSearchProgress
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.starception.submission.core.designsystem.component.contentSizedInsightExtent
import com.starception.submission.core.designsystem.component.InsightTextBlock
import com.starception.submission.core.designsystem.component.insightTextHeight
import com.starception.submission.core.designsystem.component.LocalInsightReaderChromeProgress
import com.starception.submission.core.designsystem.component.insightChromeVisibility
import com.starception.submission.core.designsystem.component.rememberInsightReaderChrome
import com.starception.submission.core.designsystem.component.insightReaderChromeProgress
import com.starception.submission.prayer.model.prayerHadithContext
import com.starception.submission.core.designsystem.component.rememberSmoothCompassHeading
import com.starception.submission.core.designsystem.component.InsightMotion
import com.starception.submission.core.designsystem.component.insightReadingEdges

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.starception.submission.core.designsystem.component.formatInsightHadithText
import com.starception.submission.core.designsystem.component.InsightContentLayout
import com.starception.submission.core.designsystem.component.InsightResizeHandle
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionStatus
import com.google.accompanist.permissions.rememberPermissionState
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.starception.submission.R
import com.starception.submission.core.designsystem.theme.LocalDarkTheme
import com.starception.submission.core.designsystem.theme.QuranFonts
import com.starception.submission.core.duadatabase.Dua
import com.starception.submission.core.images.resources.insight_prayer_background
import com.starception.submission.core.images.resources.insight_prayer_foreground
import com.starception.submission.core.images.resources.prayer_now_insight_day
import com.starception.submission.core.images.resources.prayer_now_insight_night
import com.starception.submission.core.images.resources.insight_qibla_background
import com.starception.submission.core.images.resources.insight_qibla_foreground_v2
import com.starception.submission.core.images.resources.insight_quran_background
import com.starception.submission.core.images.resources.insight_quran_foreground_v2
import com.starception.submission.core.images.resources.insight_suggestion
import com.starception.submission.core.images.resources.prayer_now_mountains_day
import com.starception.submission.core.images.resources.prayer_now_mountains_night
import com.starception.submission.core.images.resources.prayer_now_mosque_day
import com.starception.submission.core.images.resources.prayer_now_mosque_lights
import com.starception.submission.core.images.resources.prayer_now_mosque_night
import com.starception.submission.core.qurandatabase.Ayah
import com.starception.submission.core.qurandatabase.removeBismillahIfNeeded
import com.starception.submission.core.qurandatabase.AyahNoteEntity
import com.starception.submission.core.qurandatabase.QuranDatabase
import com.starception.submission.core.qurandatabase.QuranRepository
import com.starception.submission.core.qurandatabase.QuranTranslationRepository
import com.starception.submission.core.ui.FlaticonIcon
import com.starception.submission.core.ui.FlaticonIcons
import com.starception.submission.download.AudioDownloadHelper
import com.starception.submission.download.AssetRepository
import com.starception.submission.feature.prayertimes.components.CompassProgressIndicator
import com.starception.submission.feature.prayertimes.components.GlobePopupScreen
import com.starception.submission.feature.prayertimes.components.rememberParallaxTilt
import com.starception.submission.feature.prayertimes.celestial.PrayerSkyCelestialLayer
import com.starception.submission.feature.prayertimes.utils.calculateQiblaDirection
import com.starception.submission.feature.prayertimes.weather.AnimatedPrayerWeatherIcon
import com.starception.submission.feature.prayertimes.weather.CurrentWeather
import com.starception.submission.feature.prayertimes.weather.CurrentWeatherRepository
import com.starception.submission.feature.prayertimes.weather.PrayerWeatherInsight
import com.starception.submission.feature.prayertimes.weather.PrayerWeatherThresholds
import com.starception.submission.feature.prayertimes.weather.PrayerWeatherVisual
import com.starception.submission.feature.prayertimes.weather.getUpcomingPrayerForecastTarget
import com.starception.submission.feature.prayertimes.weather.prayerWeatherThresholdLevel
import com.starception.submission.feature.prayertimes.weather.prayerWeatherVisuals
import com.starception.submission.feature.prayertimes.weather.primaryPrayerWeatherVisual
import com.starception.submission.feature.quran.QuranData
import com.starception.submission.feature.quran.QuranPlayerViewModel
import com.starception.submission.feature.quran.Surah
import com.starception.submission.feature.quran.dailyReading
import com.starception.submission.islamic.qibla.presentation.component.QiblaGlobeView
import com.starception.submission.prayer.model.DayPrayerTimes
import com.starception.submission.prayer.model.PrayerTimeOffsets
import com.starception.submission.prayer.service.EnhancedLocationService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.DrawableResource
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import android.view.accessibility.AccessibilityManager as AndroidAccessibilityManager
import androidx.compose.ui.graphics.lerp as lerpColor
import com.starception.submission.core.images.resources.Res as ImageRes
import com.starception.submission.ui.VoiceNudgeSparkles
import com.starception.submission.ui.AppActionButton
import com.starception.submission.ui.AppActionSurround
import com.starception.submission.ui.HeaderActionIcon
import com.starception.submission.ui.HomeHeaderGreeting
import kotlinx.datetime.LocalDate as KotlinLocalDate
import org.jetbrains.compose.resources.painterResource as composePainterResource

private val HomeReferenceInk = Color(0xFF0A0808)
private val HomeReferenceCard = Color(0xFFFFFDF7)
private val HomeReferenceSlate = Color(0xFF5D6574)
private val HomeReferenceBlue = Color(0xFF4F779D)
private val HomeReferenceRust = Color(0xFF99593C)
private val HomeReferenceGold = Color(0xFFD8AB59)

data class DailyReadingPlaybackState(
    val surahIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val error: String? = null,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
)

private data class PrayerUndoState(
    val prayerName: String,
)

@Composable
private fun referenceHeroBrush(accentColor: Color): Brush {
    val scheme = MaterialTheme.colorScheme
    return if (LocalDarkTheme.current) {
        Brush.linearGradient(
            colors = listOf(
                scheme.background,
                scheme.surfaceContainer,
                accentColor.copy(alpha = 0.18f).compositeOver(scheme.surfaceContainer),
            ),
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                scheme.surfaceContainerLowest,
                accentColor.copy(alpha = 0.08f).compositeOver(scheme.surfaceContainerLow),
                accentColor.copy(alpha = 0.18f).compositeOver(scheme.surfaceContainer),
            ),
        )
    }
}

@Composable
private fun predictionHeroBrush(): Brush {
    val scheme = MaterialTheme.colorScheme
    return Brush.linearGradient(
        colors = if (LocalDarkTheme.current) {
            listOf(
                scheme.surfaceContainerLow,
                scheme.surfaceContainerHigh,
                scheme.primary.copy(alpha = 0.2f).compositeOver(scheme.surfaceContainerHigh),
            )
        } else {
            listOf(
                scheme.surfaceContainerLowest,
                scheme.primary.copy(alpha = 0.08f).compositeOver(scheme.surfaceContainerLow),
                scheme.primary.copy(alpha = 0.18f).compositeOver(scheme.surfaceContainer),
            )
        },
    )
}

/**
 * Hilt entry point to access AudioDownloadHelper from non-Hilt composables.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AudioDownloadHelperEntryPoint {
    fun audioDownloadHelper(): AudioDownloadHelper
    fun assetRepository(): AssetRepository
}

/**
 * Request activity detection permissions
 */
private fun requestActivityPermissions(context: Context) {
    try {
        if (context is ComponentActivity) {
            val permissions = mutableListOf<String>()

            // Check location permissions
            val hasLocationFine = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

            val hasLocationCoarse = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasLocationFine) {
                permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            if (!hasLocationCoarse) {
                permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }

            // Check activity recognition permission
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val hasActivityRecognition = androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACTIVITY_RECOGNITION,
                ) == PackageManager.PERMISSION_GRANTED

                if (!hasActivityRecognition) {
                    permissions.add(Manifest.permission.ACTIVITY_RECOGNITION)
                }
            }

            // Request missing permissions
            if (permissions.isNotEmpty()) {
                ActivityCompat.requestPermissions(
                    context,
                    permissions.toTypedArray(),
                    1001, // REQUEST_CODE for activity permissions
                )
            }
        }
    } catch (e: Exception) {
        android.util.Log.e("SwipeableBigTiles", "Error requesting permissions", e)
    }
}

/**
 * Get Arabic calendar information for the current date
 */
private fun getArabicCalendarInfo(): String {
    val today = LocalDate.now()

    // Convert Gregorian to Hijri using Umm al-Qura algorithm
    val hijriDate = convertToHijri(today)

    // Get Islamic month names
    val islamicMonths = arrayOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الثاني", "جمادى الأولى", "جمادى الثانية",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )

    val day = hijriDate.first
    val month = islamicMonths[hijriDate.second - 1]
    val year = hijriDate.third

    return "$day $month, $year AH"
}

/**
 * Convert Gregorian date to Hijri date using Umm al-Qura algorithm
 * Returns Triple(day, month, year) in Hijri calendar
 */
private fun convertToHijri(gregorianDate: LocalDate): Triple<Int, Int, Int> {
    val year = gregorianDate.year
    val month = gregorianDate.monthValue
    val day = gregorianDate.dayOfMonth

    // Umm al-Qura algorithm constants
    val epoch = 227015 // Hijri epoch in days since 1 Jan 1 CE
    val cycleLength = 10631 // Length of 30-year cycle in days

    // Convert Gregorian date to days since epoch
    val gregorianDays = gregorianDate.toEpochDay() + epoch

    // Calculate 30-year cycles
    val cycles = gregorianDays / cycleLength
    var remainingDays = gregorianDays % cycleLength

    // Calculate year within cycle
    var hijriYear = cycles * 30 + 1

    // Month lengths in 30-year cycle (1=30 days, 0=29 days)
    val monthLengths = intArrayOf(
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 1
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 2
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 3
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 4
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 5
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 6
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 7
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 8
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 9
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 10
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 11
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 12
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 13
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 14
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 15
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 16
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 17
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 18
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 19
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 20
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 21
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 22
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 23
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 24
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 25
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 26
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 27
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 28
        1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, // Year 29
        1, 0, 1, 0, 1, 0, 1, 0, 1, 0, 1, 0, // Year 30
    )

    // Find the year and month
    var hijriMonth = 1
    var hijriDay = 1

    for (yearIndex in 0 until 30) {
        val yearDays = monthLengths.sliceArray(yearIndex * 12 until (yearIndex + 1) * 12).sum() + 354
        if (remainingDays < yearDays) {
            hijriYear += yearIndex
            break
        }
        remainingDays -= yearDays
    }

    // Find the month within the year
    for (monthIndex in 0 until 12) {
        val monthDays = monthLengths[((hijriYear - 1) % 30 * 12 + monthIndex).toInt()] + 29
        if (remainingDays < monthDays) {
            hijriMonth = monthIndex + 1
            hijriDay = (remainingDays + 1).toInt()
            break
        }
        remainingDays -= monthDays
    }

    return Triple(hijriDay, hijriMonth, hijriYear.toInt())
}

@Composable
fun Modifier.geminiGradientEdge(
    borderWidth: Dp = 2.0.dp,
    topStart: Dp = 16.dp,
    topEnd: Dp = 16.dp,
    bottomStart: Dp = 16.dp,
    bottomEnd: Dp = 16.dp,
    gradientColors: List<Color> = listOf(
        Color(0xFFFF6B6B), // Red
        Color(0xFFFFD93D), // Yellow
        Color(0xFF6BCF7F), // Green
        Color(0xFF4D96FF), // Blue
        Color(0xFFB565D8), // Violet
    ),
): Modifier {
    val infiniteTransition = rememberInfiniteTransition(label = "aiGlow")

    // Slower, more premium animation (4 seconds)
    val shinePosition by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shinePosition",
    )

    // Subtle pulsing effect for premium feel
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    return this
        .drawWithContent {
            drawContent()
        }
        .drawBehind {
            val cornerRadius = 32.dp.toPx()

            // Draw subtle base glow around entire border (ambient light)
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = gradientColors.map { it.copy(alpha = 0.15f * pulseAlpha) },
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                ),
                topLeft = Offset(-4.dp.toPx(), -4.dp.toPx()),
                size = Size(size.width + 8.dp.toPx(), size.height + 8.dp.toPx()),
                cornerRadius = CornerRadius(cornerRadius + 4.dp.toPx()),
                blendMode = BlendMode.Screen,
            )

            // Calculate traveling light position
            val perimeter = 2 * (size.width + size.height)
            val travelProgress = shinePosition * perimeter

            // Determine position and color based on progress
            val (x, y, colorIndex) = when {
                travelProgress <= size.width -> {
                    // Top edge
                    Triple(travelProgress, 0f, 0)
                }
                travelProgress <= size.width + size.height -> {
                    // Right edge
                    Triple(size.width, travelProgress - size.width, 1)
                }
                travelProgress <= 2 * size.width + size.height -> {
                    // Bottom edge
                    Triple(size.width - (travelProgress - size.width - size.height), size.height, 2)
                }
                else -> {
                    // Left edge
                    Triple(0f, size.height - (travelProgress - 2 * size.width - size.height), 3)
                }
            }

            // Get current gradient color with smooth transitions
            val currentColor = gradientColors[colorIndex % gradientColors.size]
            val nextColor = gradientColors[(colorIndex + 1) % gradientColors.size]

            // Draw main traveling glow with blur effect (larger radius for diffusion)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.9f * pulseAlpha),
                        currentColor.copy(alpha = 0.8f * pulseAlpha),
                        currentColor.copy(alpha = 0.5f * pulseAlpha),
                        nextColor.copy(alpha = 0.3f * pulseAlpha),
                        Color.Transparent,
                    ),
                    radius = 100f,
                ),
                radius = 100f,
                center = Offset(x, y),
                blendMode = BlendMode.Screen,
            )

            // Draw secondary softer glow (the "bleeding" effect)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        currentColor.copy(alpha = 0.4f * pulseAlpha),
                        currentColor.copy(alpha = 0.2f * pulseAlpha),
                        Color.Transparent,
                    ),
                    radius = 150f,
                ),
                radius = 150f,
                center = Offset(x, y),
                blendMode = BlendMode.Screen,
            )
        }
    // NOTE: Removed graphicsLayer shadow (shadowElevation = 4dp) as it caused visual artifacts
    // during navigation transitions. The Surface/ElevatedCard already provides elevation shadow.
}

// Compact glow for small UI elements (badges, buttons)
@Composable
fun Modifier.compactGlow(
    glowColors: List<Color> = listOf(
        Color(0xFFFF6B6B), // Red
        Color(0xFFFFD93D), // Yellow
        Color(0xFF6BCF7F), // Green
        Color(0xFF4D96FF), // Blue
        Color(0xFFB565D8), // Violet
    ),
): Modifier {
    val infiniteTransition = rememberInfiniteTransition(label = "compactGlow")

    val shimmerPosition by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer",
    )

    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    return this.drawWithContent {
        // Draw content first
        drawContent()

        // Calculate glow color
        val colorCount = glowColors.size
        val currentIndex = (shimmerPosition * colorCount).toInt() % colorCount
        val nextIndex = (currentIndex + 1) % colorCount
        val fraction = (shimmerPosition * colorCount) - currentIndex
        val currentColor = glowColors[currentIndex]
        val nextColor = glowColors[nextIndex]

        val glowColor = Color(
            red = currentColor.red + (nextColor.red - currentColor.red) * fraction,
            green = currentColor.green + (nextColor.green - currentColor.green) * fraction,
            blue = currentColor.blue + (nextColor.blue - currentColor.blue) * fraction,
            alpha = pulseAlpha,
        )

        // Tight, precise glow that follows the shape
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    glowColor.copy(alpha = 0.15f * pulseAlpha),
                    Color.Transparent,
                ),
                center = center,
                radius = size.minDimension * 0.4f, // Smaller radius for precision
            ),
        )
    }
}

@Composable
fun Modifier.aiTextGlow(
    glowColors: List<Color> = listOf(
        Color(0xFFFF6B6B), // Red
        Color(0xFFFFD93D), // Yellow
        Color(0xFF6BCF7F), // Green
        Color(0xFF4D96FF), // Blue
        Color(0xFFB565D8), // Violet
    ),
): Modifier {
    val infiniteTransition = rememberInfiniteTransition(label = "textGlow")

    // Slower shimmer animation (3 seconds)
    val shimmerPosition by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer",
    )

    // Subtle pulsing
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    return this.drawBehind {
        // Calculate color index based on shimmer position
        val colorCount = glowColors.size
        val currentIndex = (shimmerPosition * colorCount).toInt() % colorCount
        val nextIndex = (currentIndex + 1) % colorCount
        val fraction = (shimmerPosition * colorCount) - currentIndex

        // Interpolate between current and next color
        val currentColor = glowColors[currentIndex]
        val nextColor = glowColors[nextIndex]

        val glowColor = Color(
            red = currentColor.red + (nextColor.red - currentColor.red) * fraction,
            green = currentColor.green + (nextColor.green - currentColor.green) * fraction,
            blue = currentColor.blue + (nextColor.blue - currentColor.blue) * fraction,
            alpha = 0.6f * pulseAlpha,
        )

        // Draw soft glow behind text
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    glowColor.copy(alpha = 0.4f * pulseAlpha),
                    glowColor.copy(alpha = 0.2f * pulseAlpha),
                    Color.Transparent,
                ),
                center = Offset(size.width / 2, size.height / 2),
                radius = size.maxDimension * 0.8f,
            ),
            topLeft = Offset(-8.dp.toPx(), -8.dp.toPx()),
            size = Size(size.width + 16.dp.toPx(), size.height + 16.dp.toPx()),
            cornerRadius = CornerRadius(12.dp.toPx()),
            blendMode = BlendMode.Screen,
        )
    }
}

@Composable
fun Modifier.sunshineAura(
    topStart: Dp = 20.dp,
    topEnd: Dp = 20.dp,
    bottomStart: Dp = 20.dp,
    bottomEnd: Dp = 20.dp,
    auraColors: List<Color> = listOf(
        MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.surface,
        MaterialTheme.colorScheme.surfaceVariant,
    ),
): Modifier {
    val infiniteTransition = rememberInfiniteTransition(label = "sunshineAura")

    val primaryGlow by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(5000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "primaryGlow",
    )

    val secondaryPulse by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "secondaryPulse",
    )

    val divineShimmer by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2 * kotlin.math.PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "divineShimmer",
    )

    return this.drawBehind {
        // Convert custom corner radii to pixels
        val topStartPx = topStart.toPx()
        val topEndPx = topEnd.toPx()
        val bottomStartPx = bottomStart.toPx()
        val bottomEndPx = bottomEnd.toPx()

        // Divine aura with theme-aware colors
        val auralayers = listOf(
            Triple(16.dp.toPx(), primaryGlow * 1.1f, auraColors.getOrElse(0) { auraColors.first() }), // Inner
            Triple(26.dp.toPx(), primaryGlow * 0.9f, auraColors.getOrElse(1) { auraColors.first() }), // Mid
            Triple(36.dp.toPx(), primaryGlow * 0.7f, auraColors.getOrElse(2) { auraColors.first() }), // Light
            Triple(46.dp.toPx(), secondaryPulse * 0.5f, auraColors.getOrElse(3) { auraColors.first() }), // Outer
        )

        // Draw each aura layer
        auralayers.forEachIndexed { index, (glowSize, intensity, baseColor) ->
            val shimmerBoost = kotlin.math.sin(divineShimmer + index * 1.5f) * 0.15f + 0.85f
            val finalAlpha = intensity * shimmerBoost

            if (finalAlpha > 0.05f) {
                // Create more sophisticated gradient
                val gradientColors = listOf(
                    baseColor.copy(alpha = finalAlpha * 0.9f),
                    baseColor.copy(alpha = finalAlpha * 0.6f),
                    baseColor.copy(alpha = finalAlpha * 0.3f),
                    baseColor.copy(alpha = finalAlpha * 0.1f),
                    Color.Transparent,
                )

                // Create custom rounded rect path with asymmetric corners
                val glowRect = androidx.compose.ui.geometry.Rect(
                    offset = Offset(-glowSize / 2, -glowSize / 2),
                    size = androidx.compose.ui.geometry.Size(
                        width = size.width + glowSize,
                        height = size.height + glowSize,
                    ),
                )

                val glowPath = androidx.compose.ui.graphics.Path().apply {
                    addRoundRect(
                        roundRect = androidx.compose.ui.geometry.RoundRect(
                            rect = glowRect,
                            topLeft = androidx.compose.ui.geometry.CornerRadius(
                                x = topStartPx + glowSize / 8,
                                y = topStartPx + glowSize / 8,
                            ),
                            topRight = androidx.compose.ui.geometry.CornerRadius(
                                x = topEndPx + glowSize / 8,
                                y = topEndPx + glowSize / 8,
                            ),
                            bottomLeft = androidx.compose.ui.geometry.CornerRadius(
                                x = bottomStartPx + glowSize / 8,
                                y = bottomStartPx + glowSize / 8,
                            ),
                            bottomRight = androidx.compose.ui.geometry.CornerRadius(
                                x = bottomEndPx + glowSize / 8,
                                y = bottomEndPx + glowSize / 8,
                            ),
                        ),
                    )
                }

                drawPath(
                    path = glowPath,
                    brush = Brush.radialGradient(
                        colors = gradientColors,
                        center = Offset(size.width / 2, size.height / 2),
                        radius = glowSize + (kotlin.math.sin(divineShimmer * 0.7f + index) * 8.dp.toPx()),
                    ),
                )
            }
        }

        // Divine highlights with celestial sparkles (more visible)
        val sparklePhase = kotlin.math.sin(divineShimmer * 1.3f) * 0.5f + 0.5f
        val highlightAlpha = primaryGlow * sparklePhase * 0.45f

        if (highlightAlpha > 0.05f) {
            val highlightSize = 6.dp.toPx()
            val highlightRect = androidx.compose.ui.geometry.Rect(
                offset = Offset(-highlightSize, -highlightSize),
                size = androidx.compose.ui.geometry.Size(
                    width = size.width + highlightSize * 2,
                    height = size.height + highlightSize * 2,
                ),
            )

            val highlightPath = androidx.compose.ui.graphics.Path().apply {
                addRoundRect(
                    roundRect = androidx.compose.ui.geometry.RoundRect(
                        rect = highlightRect,
                        topLeft = androidx.compose.ui.geometry.CornerRadius(
                            x = topStartPx + highlightSize,
                            y = topStartPx + highlightSize,
                        ),
                        topRight = androidx.compose.ui.geometry.CornerRadius(
                            x = topEndPx + highlightSize,
                            y = topEndPx + highlightSize,
                        ),
                        bottomLeft = androidx.compose.ui.geometry.CornerRadius(
                            x = bottomStartPx + highlightSize,
                            y = bottomStartPx + highlightSize,
                        ),
                        bottomRight = androidx.compose.ui.geometry.CornerRadius(
                            x = bottomEndPx + highlightSize,
                            y = bottomEndPx + highlightSize,
                        ),
                    ),
                )
            }

            drawPath(
                path = highlightPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        auraColors.getOrElse(0) { auraColors.first() }.copy(alpha = highlightAlpha * 0.8f),
                        auraColors.getOrElse(1) { auraColors.first() }.copy(alpha = highlightAlpha * 0.5f),
                        auraColors.getOrElse(2) { auraColors.first() }.copy(alpha = highlightAlpha * 0.3f),
                        Color.Transparent,
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                ),
            )
        }
    }
}

@Composable
fun SparklingStars(
    sparkleAnimation: Float,
    color: Color,
    containerSize: Dp,
) {
    // Create 4 star shapes around the icon
    val sparklePositions = listOf(
        Pair(-0.35f, -0.35f), // Top-left
        Pair(0.35f, -0.35f), // Top-right
        Pair(-0.35f, 0.35f), // Bottom-left
        Pair(0.35f, 0.35f), // Bottom-right
    )

    sparklePositions.forEachIndexed { index, (offsetX, offsetY) ->
        // Stagger the sparkle timing for each star
        val staggeredAlpha = ((sparkleAnimation + index * 0.25f) % 1f).coerceIn(0f, 1f)
        val sparkleAlpha = if (staggeredAlpha < 0.5f) staggeredAlpha * 2f else (1f - staggeredAlpha) * 2f
        val sparkleScale = 0.3f + sparkleAlpha * 0.7f

        Canvas(
            modifier = Modifier
                .offset(
                    x = (containerSize.value * offsetX).dp,
                    y = (containerSize.value * offsetY).dp,
                )
                .size(6.dp)
                .graphicsLayer {
                    scaleX = sparkleScale
                    scaleY = sparkleScale
                    alpha = sparkleAlpha * 0.9f
                    rotationZ = sparkleAnimation * 360f + index * 45f
                },
        ) {
            // Draw a 4-pointed star shape
            val centerX = size.width / 2
            val centerY = size.height / 2
            val outerRadius = size.width / 2
            val innerRadius = outerRadius * 0.4f

            val starPath = androidx.compose.ui.graphics.Path().apply {
                // Create 4-pointed star
                moveTo(centerX, centerY - outerRadius) // Top point
                lineTo(centerX + innerRadius * 0.3f, centerY - innerRadius * 0.3f)
                lineTo(centerX + outerRadius, centerY) // Right point
                lineTo(centerX + innerRadius * 0.3f, centerY + innerRadius * 0.3f)
                lineTo(centerX, centerY + outerRadius) // Bottom point
                lineTo(centerX - innerRadius * 0.3f, centerY + innerRadius * 0.3f)
                lineTo(centerX - outerRadius, centerY) // Left point
                lineTo(centerX - innerRadius * 0.3f, centerY - innerRadius * 0.3f)
                close()
            }

            drawPath(
                path = starPath,
                color = color.copy(alpha = sparkleAlpha * 0.8f),
            )
        }
    }
}

@Composable
fun SmartIndicator(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "aiWorking")

    // Different animations based on the type of AI work
    val (iconAnimation, backgroundAnimation) = when (label) {
        "Smart Prediction" -> {
            // Gentle pulsing to show prediction processing
            val pulse by infiniteTransition.animateFloat(
                initialValue = 0.8f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1500),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "predictionPulse",
            )
            val bgPulse by infiniteTransition.animateFloat(
                initialValue = 0.1f,
                targetValue = 0.2f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1500),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "predictionBgPulse",
            )
            Pair(pulse, bgPulse)
        }
        "AI Content" -> {
            // Sparkling effect - slower, more elegant fade
            val sparkle1 by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(3500),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "contentSparkle1",
            )
            val bgPulse by infiniteTransition.animateFloat(
                initialValue = 0.1f,
                targetValue = 0.18f,
                animationSpec = infiniteRepeatable(
                    animation = tween(3500),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "contentBgPulse",
            )
            Pair(sparkle1, bgPulse)
        }
        else -> { // Smart Analytics
            // Sparkling effect - slower, more elegant twinkling stars
            val sparkle by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(3000),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "analyticsSparkle",
            )
            val bgPulse by infiniteTransition.animateFloat(
                initialValue = 0.1f,
                targetValue = 0.16f,
                animationSpec = infiniteRepeatable(
                    animation = tween(3000),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "analysisBgPulse",
            )
            Pair(sparkle, bgPulse)
        }
    }

    Row(
        modifier = modifier
            .background(
                color = color.copy(alpha = backgroundAnimation),
                shape = RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Animated icon showing AI is working
        Box(
            modifier = Modifier
                .size(20.dp)
                .background(
                    color = color.copy(alpha = 0.15f),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            // Main icon
            Icon(
                imageVector = icon,
                contentDescription = "$label - AI Working",
                tint = color,
                modifier = Modifier
                    .size(12.dp)
                    .graphicsLayer {
                        when (label) {
                            "Smart Prediction" -> {
                                scaleX = iconAnimation
                                scaleY = iconAnimation
                                alpha = iconAnimation
                            }
                            "AI Content", "Smart Analytics" -> {
                                // Keep main icon stable for sparkling effects
                                alpha = 1f
                            }
                        }
                    },
            )

            // Sparkling effects for AI Content and Smart Analytics
            if (label == "AI Content" || label == "Smart Analytics") {
                SparklingStars(
                    sparkleAnimation = iconAnimation,
                    color = color,
                    containerSize = 20.dp,
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
            ),
            color = color,
        )
    }
}

/** Insight cards in the Home carousel, and therefore page dots in its indicator. */
private const val INSIGHT_PAGE_COUNT = 5

/**
 * Air between two page dots. Carried by each dot's hit target rather than by the
 * Row's arrangement, so the spacing stays even as the active dot widens.
 */
private val INSIGHT_INDICATOR_GAP = 10.dp

/** Key in `insight_carousel_preferences` holding the chosen indicator style name. */
private const val INSIGHT_INDICATOR_STYLE_KEY = "insight_indicator_style"
private const val INSIGHT_EXPANDED_PAGE_KEY = "insight_expanded_logical_page"
private const val INSIGHT_CONTENT_HEIGHT_VERSION_KEY = "insight_content_height_version"
/**
 * Width : height of a resting insight card, from the reference design at
 * 250x288dp. The carousel sizes cards from the height it is given, so the shape
 * holds on viewports that cannot afford the reference height.
 */
private const val INSIGHT_CARD_ASPECT_RATIO = 250f / 288f

/** Content-sized automatic reading height; corner grips remain fully free-form. */
private fun preferredInsightExpansionExtent(
    logicalPage: Int,
    restingHeight: Dp,
    maximumHeight: Dp,
    measuredHeight: Dp?,
    isLoading: Boolean = false,
): Float {
    return contentSizedInsightExtent(logicalPage, restingHeight, maximumHeight, measuredHeight, isLoading)
}

/** Full-height readers scroll their passages internally; text length cannot set the shell minimum. */
internal fun expandedReaderMinimumStageHeight(
    immersiveHome: Boolean,
    measuredHeight: Dp?,
    minimumHeight: Dp,
): Dp = if (immersiveHome) minimumHeight else measuredHeight ?: minimumHeight

private data class PrayerSkyPalette(
    val top: Color,
    val horizon: Color,
    val strength: Float,
    val sceneDarkness: Float,
    val lightX: Float,
    val lightY: Float,
)

private data class PrayerSkyKeyframe(
    val minuteOfDay: Float,
    val palette: PrayerSkyPalette,
)

/**
 * Resolves the insight artwork's sky treatment from the calculated prayer
 * boundaries. This keeps the carousel visually in step with the user's local
 * salah day instead of relying on fixed clock-hour assumptions.
 */
internal fun insightArtworkTime(time: LocalTime): LocalTime = time.withSecond(0).withNano(0)

internal fun shouldAnimateInsightScene(focused: Boolean, expanded: Boolean, fullBleed: Boolean): Boolean =
    focused && !expanded && !fullBleed

private fun prayerSkyPalette(
    currentTime: LocalTime,
    prayerTimes: DayPrayerTimes?,
): PrayerSkyPalette {
    fun LocalTime.minuteOfDay(): Float = toSecondOfDay() / 60f

    val midnight = PrayerSkyPalette(
        top = Color(0xFF06142F),
        horizon = Color(0xFF263F68),
        strength = 0.32f,
        sceneDarkness = 0.18f,
        lightX = 0.78f,
        lightY = 0.18f,
    )
    val fajr = PrayerSkyPalette(
        top = Color(0xFF344B7D),
        horizon = Color(0xFFE48672),
        strength = 0.43f,
        sceneDarkness = 0.08f,
        lightX = 0.12f,
        lightY = 0.64f,
    )
    val sunrise = PrayerSkyPalette(
        top = Color(0xFF63A7D5),
        horizon = Color(0xFFFFCC82),
        strength = 0.44f,
        sceneDarkness = 0f,
        lightX = 0.20f,
        lightY = 0.45f,
    )
    val midday = PrayerSkyPalette(
        top = Color(0xFF318CCB),
        horizon = Color(0xFFB8E5F4),
        strength = 0.42f,
        sceneDarkness = 0f,
        lightX = 0.52f,
        lightY = 0.12f,
    )
    val afternoon = PrayerSkyPalette(
        top = Color(0xFF4C86B8),
        horizon = Color(0xFFF0BE76),
        strength = 0.40f,
        sceneDarkness = 0.01f,
        lightX = 0.72f,
        lightY = 0.28f,
    )
    val sunset = PrayerSkyPalette(
        top = Color(0xFF603D7A),
        horizon = Color(0xFFF26C4E),
        strength = 0.49f,
        sceneDarkness = 0.06f,
        lightX = 0.88f,
        lightY = 0.62f,
    )
    val isha = PrayerSkyPalette(
        top = Color(0xFF0D1D42),
        horizon = Color(0xFF3A557D),
        strength = 0.34f,
        sceneDarkness = 0.16f,
        lightX = 0.76f,
        lightY = 0.20f,
    )

    val keyframes = listOf(
        PrayerSkyKeyframe(0f, midnight),
        PrayerSkyKeyframe(prayerTimes?.fajr?.minuteOfDay() ?: 300f, fajr),
        PrayerSkyKeyframe(prayerTimes?.sunrise?.minuteOfDay() ?: 390f, sunrise),
        PrayerSkyKeyframe(prayerTimes?.dhuhr?.minuteOfDay() ?: 720f, midday),
        PrayerSkyKeyframe(prayerTimes?.asr?.minuteOfDay() ?: 930f, afternoon),
        PrayerSkyKeyframe(prayerTimes?.maghrib?.minuteOfDay() ?: 1_080f, sunset),
        PrayerSkyKeyframe(prayerTimes?.isha?.minuteOfDay() ?: 1_200f, isha),
        PrayerSkyKeyframe(1_440f, midnight),
    ).sortedBy(PrayerSkyKeyframe::minuteOfDay)

    val nowMinute = currentTime.minuteOfDay()
    val (start, end) = keyframes.zipWithNext().firstOrNull { (left, right) ->
        nowMinute >= left.minuteOfDay && nowMinute <= right.minuteOfDay
    } ?: (keyframes[keyframes.lastIndex - 1] to keyframes.last())
    val duration = (end.minuteOfDay - start.minuteOfDay).coerceAtLeast(1f)
    val linearFraction = ((nowMinute - start.minuteOfDay) / duration).coerceIn(0f, 1f)
    // Smoothstep removes visible speed changes as the clock crosses a prayer boundary.
    val fraction = linearFraction * linearFraction * (3f - (2f * linearFraction))

    return PrayerSkyPalette(
        top = lerpColor(start.palette.top, end.palette.top, fraction),
        horizon = lerpColor(start.palette.horizon, end.palette.horizon, fraction),
        strength = lerp(start.palette.strength, end.palette.strength, fraction),
        sceneDarkness = lerp(start.palette.sceneDarkness, end.palette.sceneDarkness, fraction),
        lightX = lerp(start.palette.lightX, end.palette.lightX, fraction),
        lightY = lerp(start.palette.lightY, end.palette.lightY, fraction),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeableBigTiles(
    prayerTimes: DayPrayerTimes?,
    currentTime: LocalTime,
    locationService: EnhancedLocationService,
    getNextPrayer: () -> Pair<String, LocalTime>?,
    getCurrentPrayer: () -> Pair<String, LocalTime>?,
    getPrayerStatus: (String) -> String,
    getPrayerTimeDisplay: (String) -> String,
    getTimeUntilNextPrayer: () -> String,
    getCurrentDate: () -> String,
    getSmartTitle: () -> String,
    getSmartContent: () -> String,
    getSmartFooter: () -> String,
    getTimeSinceCurrentPrayer: () -> String,
    getPrayerProgress: () -> Pair<Int, Int>,
    getDailyStatsTitle: () -> String,
    getDailyStatsMessage: () -> String,
    getPrayed: () -> Int = { 0 },
    prayedPrayers: Set<String> = emptySet(),
    onTogglePrayer: (String) -> Unit = {},
    dailyReadingPlayback: DailyReadingPlaybackState = DailyReadingPlaybackState(),
    onDailyReadingPlayPause: (surahIndex: Int) -> Unit = {},
    onDailyReadingRetry: () -> Unit = {},
    getCurrentActivity: () -> String,
    onCompassClick: () -> Unit,
    timeOffsets: PrayerTimeOffsets = PrayerTimeOffsets(),
    isLandscape: Boolean = false,
    portraitStripHeight: Dp = 288.dp,
    portraitExpandedStripHeight: Dp? = null,
    compactForExpandedPrayers: Boolean = false,
    onSurahClick: (Int) -> Unit = {},
    onSurahClickWithAyah: (surahNumber: Int, ayahNumber: Int) -> Unit = { _, _ -> },
    onFortressDuaClick: (Dua) -> Unit = {},
    onBukhariBookPlayClick: (Int) -> Unit = {},
    onShamayelBookPlayClick: (Int) -> Unit = {},
    onBukhariFeelingBlessedClick: () -> Unit = {},
    onShamayelFeelingBlessedClick: () -> Unit = {},
    fortressDuasByChapter: Map<Int, List<Dua>> = emptyMap(),
    goToMosqueDurationMinutes: (String) -> Int = { 20 },
    isInteractionBlocked: Boolean = false,
    weatherThresholds: PrayerWeatherThresholds = PrayerWeatherThresholds(),
    modelKnowledgeCandidate: NowNudgeKnowledgeCandidate? = null,
    isModelKnowledgeLoading: Boolean = false,
    modelKnowledgeSearchFailed: Boolean = false,
    modelKnowledgeProgress: InsightSearchProgress = InsightSearchProgress(),
    onModelKnowledgeClick: (NowNudgeKnowledgeCandidate) -> Unit = {},
    onModelKnowledgeDownloadComplete: () -> Unit = {},
    onExpandedPageChange: ((Int?) -> Unit)? = null,
    onExpansionProgressChange: (Float) -> Unit = {},
    onImmersiveModeChange: (Boolean) -> Unit = {},
    onReaderChromeHiddenChange: (Boolean) -> Unit = {},
    onHeaderHeightChange: (Dp) -> Unit = {},
    collapseExpandedTileRequest: Int = 0,
    immersiveHome: Boolean = false,
    edgeToEdgeArtwork: Boolean = false,
    pageRequest: Pair<Int, Int>? = null,
    onReaderBoundsChange: (Rect) -> Unit = {},
) {
    val insightPageCount = INSIGHT_PAGE_COUNT
    // Artwork selection is independent of the portrait-only immersive layout.
    val useHomeArtwork = immersiveHome || isLandscape
    val middleLoopStart = insightPageCount
    val view = LocalView.current
    val context = LocalContext.current
    val carouselPreferences = remember(context) {
        context.getSharedPreferences("insight_carousel_preferences", Context.MODE_PRIVATE)
    }
    val persistedExpandedPage = remember {
        if (!immersiveHome && carouselPreferences.getInt(INSIGHT_CONTENT_HEIGHT_VERSION_KEY, 0) >= 2) {
            carouselPreferences.getInt(INSIGHT_EXPANDED_PAGE_KEY, -1)
                .takeIf { it in 0 until insightPageCount }
        } else {
            carouselPreferences.edit()
                .putInt(INSIGHT_CONTENT_HEIGHT_VERSION_KEY, 2)
                .remove(INSIGHT_EXPANDED_PAGE_KEY)
                .apply()
            null
        }
    }
    val pagerState = rememberPagerState(
        initialPage = middleLoopStart + (persistedExpandedPage ?: 0),
        pageCount = { insightPageCount * 3 },
    )
    val lifecycleOwner = LocalLifecycleOwner.current
    val detectedActivity by com.starception.submission.util.ActivityTracker.currentActivity
        .collectAsStateWithLifecycle()
    val isDrivingMode = detectedActivity.equals("Driving", ignoreCase = true)
    val carouselScope = rememberCoroutineScope()
    var showGlobePopup by rememberSaveable { mutableStateOf(false) }
    var showAutoSwipeSettings by remember { mutableStateOf(false) }
    var autoSwipeEnabled by remember {
        mutableStateOf(carouselPreferences.getBoolean("auto_swipe_enabled", true))
    }
    var autoSwipeDurationSeconds by remember {
        mutableIntStateOf(carouselPreferences.getInt("auto_swipe_duration_seconds", 30).coerceIn(6, 30))
    }
    var indicatorStyle by remember {
        // Stored by name so reordering the enum can't silently repoint the setting.
        val stored = carouselPreferences.getString(INSIGHT_INDICATOR_STYLE_KEY, null)
        mutableStateOf(
            InsightIndicatorStyle.entries.firstOrNull { it.name == stored }
                ?: InsightIndicatorStyle.Capsules,
        )
    }
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val touchExplorationEnabled = remember(context) {
        (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AndroidAccessibilityManager)
            ?.isTouchExplorationEnabled == true
    }
    val systemAnimationsEnabled = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
    }
    var isUserTouching by remember { mutableStateOf(false) }
    var isResizeDragging by remember { mutableStateOf(false) }
    var isAutomaticallySized by remember { mutableStateOf(true) }
    val compactHeightHints = remember { mutableStateMapOf<Int, Dp>() }
    val expandedHeightHints = remember { mutableStateMapOf<Int, Dp>() }
    val stageHeightHints = remember { mutableStateMapOf<Int, Dp>() }
    var isSalahHadithLoading by remember { mutableStateOf(true) }
    var interactionEpoch by remember { mutableIntStateOf(0) }
    var isAutoAdvancing by remember { mutableStateOf(false) }
    // The immersive home must always land on its artwork cover. Restoring an
    // old expanded page hides that cover and reopens the legacy reader at launch.
    var expandedLogicalPage by if (immersiveHome) {
        remember { mutableStateOf<Int?>(null) }
    } else {
        rememberSaveable { mutableStateOf(persistedExpandedPage) }
    }
    com.starception.submission.settings.components.AppGuideRecordVisit(
        com.starception.submission.settings.components.GuideSection.READING, expandedLogicalPage == 2)
    var expansionExtent by if (immersiveHome) {
        remember { mutableFloatStateOf(0f) }
    } else {
        rememberSaveable { mutableFloatStateOf(if (persistedExpandedPage != null) 0.35f else 0f) }
    }
    LaunchedEffect(collapseExpandedTileRequest) {
        // The host hands the enlarged tile's space to another section (for
        // example, the full prayer schedule): fold the tile back down.
        if (collapseExpandedTileRequest > 0 && expandedLogicalPage != null) {
            isAutomaticallySized = true
            expansionExtent = 0f
            expandedLogicalPage = null
            interactionEpoch++
        }
    }
    LaunchedEffect(expandedLogicalPage) {
        onExpandedPageChange?.invoke(expandedLogicalPage)
        carouselPreferences.edit().apply {
            if (immersiveHome) remove(INSIGHT_EXPANDED_PAGE_KEY)
            else expandedLogicalPage?.let { putInt(INSIGHT_EXPANDED_PAGE_KEY, it) }
                ?: remove(INSIGHT_EXPANDED_PAGE_KEY)
        }.apply()
    }
    var pendingPrayerUndo by remember { mutableStateOf<PrayerUndoState?>(null) }
    val autoAdvanceProgress = remember { Animatable(0f) }
    val pagerFlingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = PagerSnapDistance.atMost(1),
        snapAnimationSpec = spring(
            dampingRatio = 0.88f,
            stiffness = 420f,
        ),
        snapPositionalThreshold = 0.24f,
    )
    var lastSettledPage by remember { mutableIntStateOf(0) }
    LaunchedEffect(pagerState.settledPage) {
        val settledLogicalPage = pagerState.settledPage % insightPageCount
        if (settledLogicalPage != lastSettledPage && !isAutoAdvancing) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        lastSettledPage = settledLogicalPage

        // Keep one complete copy of the carousel available on either side.
        // The duplicate pages make the first and last cards connect naturally;
        // recentering on identical content is visually imperceptible.
        when {
            pagerState.settledPage < middleLoopStart -> {
                pagerState.scrollToPage(pagerState.settledPage + insightPageCount)
            }

            pagerState.settledPage >= middleLoopStart + insightPageCount -> {
                pagerState.scrollToPage(pagerState.settledPage - insightPageCount)
            }
        }
    }

    val currentPrayer = getCurrentPrayer()
    val nextPrayer = getNextPrayer() ?: currentPrayer
    val nextPrayerName = nextPrayer?.first?.let(::getPrayerDisplayName).orEmpty()
    // Today's Salah follows the obligatory-prayer window, not the helper's
    // narrow 30-minute alert window (and never treats Sunrise as a prayer).
    val currentPrayerLookupName = prayerTimes
        ?.getActualPrayers(currentTime)
        ?.firstOrNull { it.isCurrently }
        ?.name
        ?: currentPrayer?.first
        ?: nextPrayer?.first
        ?: "Prayer"
    val currentPrayerDisplayName = getPrayerDisplayName(currentPrayerLookupName)
    val nextPrayerTime = nextPrayer?.first?.let(getPrayerTimeDisplay).orEmpty()
    val prayerTitle = if (nextPrayer == null) {
        "Finding your next prayer"
    } else if (nextPrayerTime.isNotBlank()) {
        "Your next prayer is $nextPrayerName at $nextPrayerTime"
    } else {
        "Your next prayer is $nextPrayerName"
    }
    val prayerPrediction = remember(
        prayerTimes,
        currentTime,
        timeOffsets,
        goToMosqueDurationMinutes,
    ) {
        SmartContentUtils.getNotificationSyncContent(
            prayerTimes = prayerTimes,
            currentTime = currentTime,
            timeOffsets = timeOffsets,
            goToMosqueDurationMinutes = goToMosqueDurationMinutes,
        )
    }
    // A new four-second tween every clock second never settled, repainting the
    // entire reader continuously. Scene lighting only needs minute resolution.
    val artworkTime = insightArtworkTime(currentTime)
    val livePrayerSkyPalette = remember(artworkTime, prayerTimes) {
        prayerSkyPalette(currentTime = artworkTime, prayerTimes = prayerTimes)
    }
    val forecastTarget = remember(prayerTimes, timeOffsets, currentTime) {
        prayerTimes?.let {
            getUpcomingPrayerForecastTarget(
                prayerTimes = it,
                timeOffsets = timeOffsets,
                now = java.time.LocalDateTime.of(LocalDate.now(), currentTime),
            )
        }
    }
    val prayerWeatherInsight by produceState<PrayerWeatherInsight?>(
        null,
        prayerTimes?.location?.latitude,
        prayerTimes?.location?.longitude,
        forecastTarget,
        weatherThresholds,
    ) {
        value = if (prayerTimes != null && forecastTarget != null) {
            CurrentWeatherRepository.getPrayerInsight(
                latitude = prayerTimes.location.latitude,
                longitude = prayerTimes.location.longitude,
                prayerName = getPrayerDisplayName(forecastTarget.prayerName, forecastTarget.date),
                prayerDate = forecastTarget.date,
                prayerTime = forecastTarget.time,
                thresholds = weatherThresholds,
            )
        } else {
            null
        }
    }
    val (_, totalPrayers) = getPrayerProgress()
    val prayedCount = getPrayed().coerceIn(0, totalPrayers)
    val prayerRecap = remember(prayedPrayers, currentTime, prayerTimes) {
        val prayerStartTimes = prayerTimes?.let { times ->
            mapOf(
                "Fajr" to times.fajr,
                "Dhuhr" to times.dhuhr,
                "Asr" to times.asr,
                "Maghrib" to times.maghrib,
                "Isha" to times.isha,
            )
        }.orEmpty()
        listOf(
            "Fajr" to "F",
            "Dhuhr" to "D",
            "Asr" to "A",
            "Maghrib" to "M",
            "Isha" to "I",
        ).map { (name, initial) ->
            PrayerRecapIndicator(
                name = name,
                initial = initial,
                isPrayed = name in prayedPrayers,
                isAvailable = prayerStartTimes[name]?.let { prayerTime ->
                    !currentTime.isBefore(prayerTime)
                } ?: false,
            )
        }
    }
    val prayersRemaining = (totalPrayers - prayedCount).coerceAtLeast(0)
    val nextUnmarkedPrayer = prayerRecap.firstOrNull { !it.isPrayed }?.name
    val today = LocalDate.now()
    val prayerReadings = remember(context.applicationContext) { PreparedInsightReadings.prayer(context) }
    val prayerReadingKey = "$today|$currentPrayerLookupName|${com.starception.submission.ml.DeenlyKnowledgeModel(context).isKnowledgeModelAvailable()}"
    LaunchedEffect(prayerReadingKey) {
        prayerReadings.warm(prayerReadingKey) { variation ->
            PrayerHadithRecommendationRepository.load(context.applicationContext, currentPrayerLookupName, today, variation)
        }
    }
    // The Friday/day-of-year rule lives in shared code so iOS suggests the same
    // surah on the same day; this only converts java.time to kotlinx.
    val dailySurah = remember(today) {
        dailyReading(KotlinLocalDate(today.year, today.monthValue, today.dayOfMonth))
    }
    val aiRecommendation = remember(today, currentTime.hour, fortressDuasByChapter) {
        buildContextualInsightRecommendation(
            date = today,
            time = currentTime,
            fortressDuasByChapter = fortressDuasByChapter,
        )
    }
    val displayedAiRecommendation = remember(
        isDrivingMode,
        today,
        currentTime.hour,
        aiRecommendation,
    ) {
        if (isDrivingMode) {
            buildDrivingInsightRecommendation(date = today, time = currentTime)
        } else {
            aiRecommendation
        }
    }
    val qiblaBearing = remember(prayerTimes?.location) {
        prayerTimes?.location?.let { location ->
            calculateQiblaDirection(location.latitude, location.longitude).roundToInt()
        }
    }
    val focusedLogicalPage = pagerState.settledPage % insightPageCount
    val liveQiblaHeading = rememberLiveCompassHeading(
        enabled = (focusedLogicalPage == 0 || focusedLogicalPage == 3) &&
            isResumed && !showGlobePopup,
        latitude = prayerTimes?.location?.latitude,
        longitude = prayerTimes?.location?.longitude,
    )
    val dailySurahIsActive = dailyReadingPlayback.surahIndex == dailySurah.number - 1
    val readingKeepsFocus = focusedLogicalPage == 2 && dailySurahIsActive &&
        (dailyReadingPlayback.isPlaying || dailyReadingPlayback.isDownloading || dailyReadingPlayback.isLoading)
    val autoAdvanceEnabled = !immersiveHome && autoSwipeEnabled && isResumed && systemAnimationsEnabled && !touchExplorationEnabled &&
        !isUserTouching && (!pagerState.isScrollInProgress || isAutoAdvancing) && !isInteractionBlocked &&
        !showGlobePopup && !showAutoSwipeSettings && pendingPrayerUndo == null && !readingKeepsFocus &&
        expandedLogicalPage == null

    BackHandler(enabled = expandedLogicalPage != null) {
        isAutomaticallySized = true
        expansionExtent = 0f
        expandedLogicalPage = null
        interactionEpoch++
    }

    LaunchedEffect(pendingPrayerUndo) {
        if (pendingPrayerUndo != null) {
            delay(4_000)
            pendingPrayerUndo = null
        }
    }

    LaunchedEffect(pagerState.settledPage, interactionEpoch, autoAdvanceEnabled) {
        autoAdvanceProgress.snapTo(0f)
        if (!autoAdvanceEnabled) return@LaunchedEffect
        autoAdvanceProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = autoSwipeDurationSeconds * 1_000, easing = LinearEasing),
        )
        isAutoAdvancing = true
        try {
            pagerState.animateScrollToPage(
                page = pagerState.settledPage + 1,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = 420f,
                ),
            )
        } finally {
            isAutoAdvancing = false
        }
    }
    val compact = compactForExpandedPrayers && !isLandscape
    val compactTransition = updateTransition(
        targetState = compact,
        label = "insightCompactTransition",
    )
    val compactProgress by compactTransition.animateFloat(
        transitionSpec = {
            tween(durationMillis = 520, easing = FastOutSlowInEasing)
        },
        label = "insightCompactProgress",
    ) { isCompact ->
        if (isCompact) 1f else 0f
    }
    // The host derives the normal portrait height from the real window height,
    // so the content below the carousel is not pushed under floating navigation
    // on shorter/taller phone profiles. The expanded-prayer state remains 170dp.
    val stripHeight = (
        portraitStripHeight.value +
            ((170f - portraitStripHeight.value) * compactProgress)
        ).dp
    val expandedStripHeight = portraitExpandedStripHeight
        ?: maxOf(portraitStripHeight + 92.dp, 348.dp)
    // Keep the carousel frame stable as pages auto-advance. Page-specific footer
    // measurements made the whole Home layout breathe on every page change.
    val contentAwareStripHeight = stripHeight
    val animatedContentAwareStripHeight by animateDpAsState(
        targetValue = contentAwareStripHeight,
        // Critically damped: an underdamped spring overshot and rebounded the
        // strip height on every expanded-tile retarget.
        animationSpec = spring(dampingRatio = 1f, stiffness = 350f),
        label = "insightContentAwareRestingHeight",
    )
    val density = LocalDensity.current
    val expansionRangePx = with(density) {
        (expandedStripHeight - contentAwareStripHeight).coerceAtLeast(1.dp).toPx()
    }
    fun setExpansionExtent(newExtent: Float) {
        if (isLandscape) return
        val clamped = newExtent.coerceIn(0f, 1f)
        expansionExtent = clamped
        when {
            clamped > 0f && expandedLogicalPage == null -> {
                expandedLogicalPage = pagerState.settledPage % insightPageCount
            }
            clamped == 0f && expandedLogicalPage != null -> expandedLogicalPage = null
        }
    }
    fun resizeFromPointerDelta(deltaY: Float): Float {
        val oldExtent = expansionExtent
        setExpansionExtent(oldExtent - (deltaY / expansionRangePx))
        return -(expansionExtent - oldExtent) * expansionRangePx
    }
    /** Opens (or keeps open) a tile at its content-preferred height, never below the visible-expansion floor. */
    fun expandInsightToPreferred(logicalPage: Int) {
        isAutomaticallySized = true
        if (expandedLogicalPage == null) {
            expandedLogicalPage = logicalPage
        }
        setExpansionExtent(
            preferredInsightExpansionExtent(
                logicalPage,
                contentAwareStripHeight,
                expandedStripHeight,
                expandedHeightHints[logicalPage],
                isLoading = (logicalPage == 4 && isModelKnowledgeLoading) ||
                    (logicalPage == 1 && isSalahHadithLoading),
            ),
        )
    }
    fun openImmersiveCard(logicalPage: Int) {
        expandInsightToPreferred(logicalPage)
        isAutomaticallySized = false
        setExpansionExtent(1f)
    }
    LaunchedEffect(pageRequest) {
        pageRequest?.let { (page, _) ->
            if (page in 0 until insightPageCount) {
                // The tapped feed card supplies the travel animation. Select its
                // real reader immediately underneath so a different carousel
                // page cannot flash between the handoff and expansion.
                if (immersiveHome) pagerState.scrollToPage(middleLoopStart + page)
                else pagerState.animateScrollToPage(middleLoopStart + page)
                if (immersiveHome) openImmersiveCard(page)
            }
        }
    }
    // Expanded mode remains a carousel. Once a swipe settles, transfer the
    // expanded identity to the newly focused logical page so another long press
    // collapses that card and accessibility reports the correct state.
    LaunchedEffect(pagerState.settledPage, expandedLogicalPage) {
        if (expandedLogicalPage != null) {
            val settledLogicalPage = pagerState.settledPage % insightPageCount
            if (expandedLogicalPage != settledLogicalPage) {
                expandedLogicalPage = settledLogicalPage
            }
        }
    }
    // Coalesce width-dependent text measurements and asynchronous content updates.
    // Only the settled page may choose a size; corner-grip sizes remain untouched.
    val focusedSizingPage = pagerState.settledPage % insightPageCount
    val focusedHeightHint = expandedHeightHints[focusedSizingPage]
    LaunchedEffect(
        focusedSizingPage, focusedHeightHint, expandedLogicalPage, isModelKnowledgeLoading, isSalahHadithLoading,
        contentAwareStripHeight, expandedStripHeight, isAutomaticallySized,
        isResizeDragging, pagerState.isScrollInProgress,
    ) {
        if (expandedLogicalPage == null || !isAutomaticallySized ||
            isResizeDragging || pagerState.isScrollInProgress) return@LaunchedEffect
        delay(120L)
        val target = preferredInsightExpansionExtent(
            focusedSizingPage, contentAwareStripHeight, expandedStripHeight, focusedHeightHint,
            isLoading = (focusedSizingPage == 4 && isModelKnowledgeLoading) ||
                (focusedSizingPage == 1 && isSalahHadithLoading),
        )
        if (kotlin.math.abs(target - expansionExtent) * expansionRangePx > with(density) { 8.dp.toPx() }) {
            expansionExtent = target
        }
    }
    val animatedExpansionProgress by animateFloatAsState(
        targetValue = if (isLandscape) 0f else expansionExtent,
        animationSpec = if (isResizeDragging) {
            snap()
        } else {
            // A bounded ease gives the frame, artwork and corner radius one
            // predictable settling time. Direct resizing still follows the finger.
            tween(durationMillis = InsightMotion.ExpansionMillis, easing = FastOutSlowInEasing)
        },
        label = "insightExpansionProgress",
    )
    // Keep interpolated layout dimensions within their measured bounds.
    val expansionProgress = animatedExpansionProgress.coerceIn(0f, 1f)
    // Resizing changes the viewport, not the open reader's presentation. Keep
    // its content and close action until the grip actually collapses the tile.
    val readerPresentationProgress = if (immersiveHome && expandedLogicalPage != null) {
        1f
    } else {
        expansionProgress
    }
    LaunchedEffect(expansionProgress) {
        onExpansionProgressChange(expansionProgress)
    }
    // Keep the surrounding chrome in place while the card travels to its final
    // bounds. Hide it only after the expansion has visually completed; on close,
    // bring it back as the card reaches its resting size.
    var isImmersive by remember { mutableStateOf(false) }
    LaunchedEffect(isLandscape, expansionExtent, expansionProgress) {
        when {
            isLandscape -> isImmersive = false
            expansionExtent >= 0.995f && expansionProgress >= 0.98f -> isImmersive = true
            expansionExtent < 0.995f && expansionProgress <= 0.12f -> isImmersive = false
        }
    }
    LaunchedEffect(isImmersive) {
        onImmersiveModeChange(isImmersive)
    }
    val animatedStripHeight = (
        animatedContentAwareStripHeight.value +
            ((expandedStripHeight.value - animatedContentAwareStripHeight.value) * expansionProgress)
        ).dp.coerceIn(1.dp, expandedStripHeight.coerceAtLeast(1.dp))
    val headerFontSize = (20f - (4f * compactProgress)).sp
    val headerLineHeight = (24f - (4f * compactProgress)).sp
    val headerBottomPadding = (10f - (4f * compactProgress)).dp
    LaunchedEffect(immersiveHome) {
        if (immersiveHome) onHeaderHeightChange(0.dp)
    }

    Column(
        modifier = if (isLandscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
    ) {
        AnimatedVisibility(
            visible = !isImmersive && !immersiveHome,
            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(220)),
            modifier = Modifier.onSizeChanged {
                onHeaderHeightChange(with(density) { it.height.toDp() })
            },
        ) { Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (immersiveHome) 24.dp else 0.dp)
                .padding(bottom = headerBottomPadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (immersiveHome) "For you" else "Insights",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = headerFontSize,
                    lineHeight = headerLineHeight,
                    letterSpacing = (-0.25).sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                InsightPageIndicator(
                    style = indicatorStyle,
                    pageCount = insightPageCount,
                    currentIndex = pagerState.currentPage % insightPageCount,
                    progress = autoAdvanceProgress.value,
                    onSelect = { index ->
                        interactionEpoch++
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        val wasExpanded = expandedLogicalPage != null
                        expansionExtent = 0f
                        expandedLogicalPage = null
                        carouselScope.launch {
                            if (wasExpanded) delay(180)
                            val currentLogical = pagerState.currentPage % insightPageCount
                            pagerState.animateScrollToPage(
                                pagerState.currentPage + (index - currentLogical),
                            )
                        }
                    },
                    onLongPress = {
                        interactionEpoch++
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        showAutoSwipeSettings = true
                    },
                )
            }
        } }

        val stripModifier = if (isLandscape) {
            Modifier
                .fillMaxWidth()
                .weight(1f)
        } else {
            Modifier
                .fillMaxWidth()
                .height(animatedStripHeight)
        }

        var stripTopInWindowPx by remember { mutableFloatStateOf(0f) }
        var focusedActionTopInWindowPx by remember(pagerState.settledPage) {
            mutableFloatStateOf(Float.NaN)
        }
        var focusedReaderChromeHidden by remember(pagerState.settledPage, expandedLogicalPage) {
            mutableStateOf(false)
        }
        LaunchedEffect(focusedReaderChromeHidden, expandedLogicalPage) {
            onReaderChromeHiddenChange(expandedLogicalPage != null && focusedReaderChromeHidden)
        }
        BoxWithConstraints(modifier = stripModifier.onGloballyPositioned {
            stripTopInWindowPx = it.positionInWindow().y
            onReaderBoundsChange(it.boundsInWindow())
        }) {
            // Keep reader actions stationary while the pages beneath them swipe.
            val hostedHeaderActions = remember { mutableStateMapOf<Int, ExpandedHeaderAction>() }
            val normalCardWidth = if (immersiveHome && edgeToEdgeArtwork) {
                maxWidth
            } else if (immersiveHome) {
                maxWidth * 0.88f
            } else if (isLandscape) {
                // The split-screen home layout is already narrow enough to signal
                // that this is a carousel through its indicator. A portrait-style
                // peek here exposed half of the next card and clipped its copy at
                // the prayer-column boundary, so give the focused insight the full
                // left-column canvas in landscape.
                maxWidth
            } else {
                // Proportions follow the measured height. Clamping width and
                // height against independent constants made the same card render
                // portrait (0.87) on a 455x1015dp Pixel and landscape (1.12) on a
                // 384x832dp handset, because each viewport hit the opposite end of
                // its own clamp. Deriving width from height also covers the
                // sync-compression case portraitCardScale used to handle by hand.
                (stripHeight * INSIGHT_CARD_ASPECT_RATIO)
                    .coerceAtMost(maxWidth * 0.64f)
                    .coerceAtLeast(140.dp)
            }
            val compactCardWidth = if (isLandscape) {
                normalCardWidth
            } else {
                (maxWidth * 0.38f).coerceIn(138.dp, 152.dp)
            }
            val restingCardWidth = (
                normalCardWidth.value +
                    ((compactCardWidth.value - normalCardWidth.value) * compactProgress)
                ).dp
            // Width follows the mode, not content height. Otherwise a shorter
            // passage narrows the reader, rewraps the text and grows it again.
            val widthExpansion by animateFloatAsState(
                targetValue = if (expandedLogicalPage != null) 1f else 0f,
                animationSpec = tween(InsightMotion.ExpansionMillis, easing = FastOutSlowInEasing),
                label = "insightReadingWidth",
            )
            val synchronizedWidthExpansion = if (immersiveHome) expansionProgress else widthExpansion
            val cardWidth = (
                restingCardWidth.value +
                    ((maxWidth.value - restingCardWidth.value) * synchronizedWidthExpansion)
                ).dp
            val restingPageSpacing = if (isLandscape) 10.dp else (14f - (4f * compactProgress)).dp
            val pageSpacing = (restingPageSpacing.value * (1f - synchronizedWidthExpansion)).dp
            val endContentPadding = if (isLandscape) {
                0.dp
            } else if (immersiveHome && edgeToEdgeArtwork) {
                0.dp
            } else {
                (18f * (1f - synchronizedWidthExpansion)).dp
            }

            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(cardWidth),
                pageSpacing = pageSpacing,
                contentPadding = PaddingValues(end = endContentPadding),
                // One page of runway either side. At 0 the card entering the peek
                // slot composed exactly as it became visible, which showed up as a
                // pop partway through the drag.
                // Expanded payloads are substantially heavier than the compact
                // artwork. Keeping offscreen pages alive here instantiated
                // multiple readers, the radar, and the recommendation panel at
                // once, which starved the expanded animation and grew memory.
                beyondViewportPageCount = if (expandedLogicalPage == null) 1 else 0,
                flingBehavior = pagerFlingBehavior,
                userScrollEnabled = true,
                modifier = Modifier
                    .fillMaxSize()
                    .semantics {
                        stateDescription = when {
                            expansionExtent <= 0f -> "Collapsed"
                            isImmersive -> "Fully expanded"
                            else -> "${(expansionExtent * 100).roundToInt()} percent expanded"
                        }
                        customActions = buildList {
                            if (expansionExtent < 1f) {
                                add(
                                    CustomAccessibilityAction("Expand insight") {
                                        expandInsightToPreferred(focusedLogicalPage)
                                        true
                                    },
                                )
                            }
                            if (expansionExtent > 0f) {
                                add(
                                    CustomAccessibilityAction("Collapse insight") {
                                        isAutomaticallySized = true
                                        setExpansionExtent(0f)
                                        true
                                    },
                                )
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val touching = event.changes.any { it.pressed }
                                if (touching != isUserTouching) {
                                    isUserTouching = touching
                                    if (!touching) interactionEpoch++
                                }
                            }
                        }
                    },
            ) { page ->
                    val logicalPage = page % insightPageCount
                    val reportHeaderAction = remember(logicalPage, immersiveHome, edgeToEdgeArtwork, expandedLogicalPage != null) {
                        if (immersiveHome && edgeToEdgeArtwork && expandedLogicalPage != null) {
                            { action: ExpandedHeaderAction? ->
                                if (action == null) hostedHeaderActions.remove(logicalPage)
                                else hostedHeaderActions[logicalPage] = action
                                Unit
                            }
                        } else null
                    }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // The scroll offset is read inside the layer block, not in
                        // composition: currentPageOffsetFraction changes every frame
                        // of a drag, and reading it above would re-run this whole
                        // card — background image, texts, compass — at frame rate.
                        // Here it only re-runs the draw phase.
                        .graphicsLayer {
                            val pageOffset = kotlin.math.abs(
                                (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction,
                            ).coerceIn(0f, 1f)
                            val focus = 1f - pageOffset
                            val restingScale = lerp(0.97f, 1f, focus)
                            val expansionModeActive = expandedLogicalPage != null
                            val cardScale = if (expansionModeActive) {
                                lerp(restingScale, 1f, expansionProgress)
                            } else {
                                restingScale
                            }
                            scaleX = cardScale
                            scaleY = cardScale
                            val restingAlpha = lerp(0.9f, 1f, focus)
                            alpha = if (expansionModeActive) {
                                lerp(restingAlpha, 1f, expansionProgress)
                            } else {
                                restingAlpha
                            }
                        },
                ) {
                    val isFocused = page == pagerState.settledPage && !pagerState.isScrollInProgress
                    val reportActionTop: ((Float) -> Unit)? = if (isFocused) {
                        { top -> focusedActionTopInWindowPx = top }
                    } else null
                    val reportChromeHidden: ((Boolean) -> Unit)? = if (isFocused) {
                        { hidden -> focusedReaderChromeHidden = hidden }
                    } else null
                    // Expanded mode is a carousel mode, not a property of only the
                    // settled page. Keeping incoming pages expanded prevents their
                    // compact artwork flashing while a swipe is still settling.
                    val isExpandedCard = expandedLogicalPage != null
                    val presentationExpanded = isExpandedCard
                    val renderExpandedPayload = presentationExpanded &&
                        (page == pagerState.settledPage || page == pagerState.currentPage)
                    val onCardLongPress: (() -> Unit)? = when {
                        !isFocused -> null
                        logicalPage == 0 -> {
                            {
                                interactionEpoch++
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                if (!isLandscape) {
                                    if (isExpandedCard) {
                                        isAutomaticallySized = true
                                        setExpansionExtent(0f)
                                    } else {
                                        expandInsightToPreferred(logicalPage)
                                    }
                                }
                            }
                        }
                        !isLandscape -> {
                            {
                                interactionEpoch++
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    if (isExpandedCard) {
                                        isAutomaticallySized = true
                                        setExpansionExtent(0f)
                                    } else {
                                        expandInsightToPreferred(logicalPage)
                                    }
                            }
                        }
                        else -> null
                    }
                    when (logicalPage) {
                        0 -> PrayerPosterInsightCard(
                            useHomeArtwork = useHomeArtwork,
                            isNight = prayerTimes?.let { times ->
                                currentTime.isBefore(times.sunrise) ||
                                    !currentTime.isBefore(times.maghrib)
                            } ?: (currentTime.hour < 6 || currentTime.hour >= 18),
                            epochSeconds = System.currentTimeMillis() / 1_000.0,
                            latitude = prayerTimes?.location?.latitude,
                            longitude = prayerTimes?.location?.longitude,
                            label = "Prayer now",
                            title = prayerPrediction?.title ?: prayerTitle,
                            supportingText = prayerPrediction?.content
                                ?: getTimeUntilNextPrayer().takeIf { it.isNotBlank() },
                            statusText = prayerPrediction?.nextPrayerInfo
                                .orEmpty()
                                .let { nextPrayerInfo ->
                                    nextPrayerInfo.takeIf { it.isNotBlank() }
                                        ?: listOf(nextPrayerName, nextPrayerTime)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · ")
                                            .takeIf { it.isNotBlank() }
                                },
                            statusMetaText = prayerWeatherInsight?.summary,
                            weatherThresholds = weatherThresholds,
                            compactProgress = compactProgress,
                            expansionProgress = if (immersiveHome || expandedLogicalPage != null) readerPresentationProgress else 0f,
                            isExpanded = presentationExpanded,
                            fluidFullBleed = immersiveHome && edgeToEdgeArtwork,
                            lightHomeArtwork = immersiveHome && !LocalDarkTheme.current,
                            onLongPress = onCardLongPress,
                            longPressLabel = if (isExpandedCard) {
                                "Collapse Prayer Now"
                            } else {
                                "Enlarge Prayer Now"
                            },
                            isFocused = isFocused,
                            onHeaderActionTopInWindowPx = reportActionTop,
                            onHeaderActionContent = reportHeaderAction,
                            onReaderChromeHidden = reportChromeHidden,
                            backgroundPageOffset = {
                                (pagerState.currentPage - page) +
                                    pagerState.currentPageOffsetFraction
                            },
                            timelineProgress = prayerWindowProgress(prayerTimes, currentTime),
                            expandedLeadingContent = if (renderExpandedPayload && immersiveHome && edgeToEdgeArtwork) {
                                {
                                    ExpandedPrayerNowStage(
                                        prayerTimes = prayerTimes,
                                        currentTime = currentTime,
                                        today = today,
                                        displayName = ::getPrayerDisplayName,
                                        displayTime = getPrayerTimeDisplay,
                                        timelineProgress = prayerWindowProgress(prayerTimes, currentTime),
                                    )
                                }
                            } else null,
                            directionalHintBearing = qiblaBearing,
                            deviceHeadingDegrees = liveQiblaHeading,
                            actionLabel = null,
                            actionIcon = Icons.Default.Navigation,
                            actionDescription = "Open prayer compass",
                            onCompactContentHeightChange = { measured ->
                                compactHeightHints[0] = measured
                                // Redundant writes here restarted the auto-resize
                                // effect on every animation frame while collapsed.
                                val expandedHint = measured + 76.dp
                                expandedHeightHints[0] = expandedHint
                            },
                            onClick = {
                                interactionEpoch++
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                if (immersiveHome && !isExpandedCard) openImmersiveCard(logicalPage)
                                else onCompassClick()
                            },
                        )

                        1 -> InsightPreviewCard(
                            useEditorialExpandedLayout = true,
                            label = "Today's salah",
                            title = when {
                                prayedCount == totalPrayers -> "All prayers complete"
                                prayedCount == 1 -> "1 prayer complete"
                                else -> "$prayedCount prayers complete"
                            },
                            supportingText = when {
                                prayersRemaining == 0 -> "All five marked for today"
                                prayersRemaining == 1 && nextUnmarkedPrayer != null ->
                                    "$nextUnmarkedPrayer remains today"
                                nextUnmarkedPrayer != null ->
                                    "$prayersRemaining remain · $nextUnmarkedPrayer is next"
                                else -> "$prayersRemaining prayers remain today"
                            },
                            backgroundPainterRes = if (useHomeArtwork) homeCoverArtwork(1, false)
                                else ImageRes.drawable.insight_prayer_background,
                            backgroundBitmap = if (useHomeArtwork) com.starception.submission.core.images.currentHomeArtworkBitmap(1) else null,
                            foregroundPainterRes = if (useHomeArtwork) null
                                else ImageRes.drawable.insight_prayer_foreground,
                            foregroundBaseScale = 0.84f,
                            foregroundOffsetFraction = Offset(0f, 0.08f),
                            skyTintTop = livePrayerSkyPalette.top,
                            skyTintHorizon = livePrayerSkyPalette.horizon,
                            skyTintStrength = livePrayerSkyPalette.strength * 0.58f,
                            sceneDarkness = livePrayerSkyPalette.sceneDarkness * 0.72f,
                            compactProgress = compactProgress,
                            expansionProgress = if (immersiveHome || expandedLogicalPage != null) readerPresentationProgress else 0f,
                            isExpanded = presentationExpanded,
                            fluidFullBleed = immersiveHome && edgeToEdgeArtwork,
                            lightHomeArtwork = immersiveHome && !LocalDarkTheme.current,
                            onLongPress = onCardLongPress,
                            onCompactContentHeightChange = { measured ->
                                compactHeightHints[1] = measured
                            },
                            onClick = {
                                if (immersiveHome && !isExpandedCard) openImmersiveCard(logicalPage)
                            },
                            isFocused = isFocused,
                            onHeaderActionTopInWindowPx = reportActionTop,
                            onHeaderActionContent = reportHeaderAction,
                            onReaderChromeHidden = reportChromeHidden,
                            backgroundPageOffset = {
                                (pagerState.currentPage - page) +
                                    pagerState.currentPageOffsetFraction
                            },
                            prayerRecap = prayerRecap,
                            onPrayerToggle = { prayerName ->
                                prayerRecap.firstOrNull { it.name == prayerName }?.let { prayer ->
                                    if (prayer.isAvailable || prayer.isPrayed) {
                                        interactionEpoch++
                                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                        onTogglePrayer(prayerName)
                                        pendingPrayerUndo = if (prayer.isAvailable) {
                                            PrayerUndoState(prayerName)
                                        } else {
                                            null
                                        }
                                    }
                                }
                            },
                            undoPrayerName = pendingPrayerUndo?.prayerName,
                            onPrayerUndo = {
                                pendingPrayerUndo?.let { undo ->
                                    val prayer = prayerRecap.firstOrNull { it.name == undo.prayerName }
                                    if (prayer?.isAvailable == true) {
                                        interactionEpoch++
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onTogglePrayer(undo.prayerName)
                                    }
                                    pendingPrayerUndo = null
                                }
                            },
                             expandedLeadingContent = if (renderExpandedPayload) {
                                 {
                                     SalahHadithExpandedStage(
                                         onLoadingChanged = { isSalahHadithLoading = it },
                                         prayerName = currentPrayerLookupName,
                                         date = today,
                                         refreshKey = isResumed,
                                         displayPrayerName = currentPrayerDisplayName,
                                         compactProgress = compactProgress,
                                         onPreferredHeightChange = { measured ->
                                             // Remeasure both shorter and longer passages; the
                                             // parent coalesces width changes before resizing.
                                             stageHeightHints[1] = measured
                                         },
                                     )
                                 }
                             } else {
                                 null
                             },
                            expandedContentHorizontalBleed = 10.dp,
                            // The Hadith body has its own scroll container. Its full
                            // measured text height must not enlarge the outer stage
                            // beyond the visible reader and slide its heading under
                            // the fixed tile controls.
                            minimumExpandedContentHeight = expandedReaderMinimumStageHeight(
                                immersiveHome, stageHeightHints[1], 180.dp,
                            ),
                            onPreferredHeightChange = { measuredHeight: Dp ->
                                expandedHeightHints[1] = measuredHeight
                            },
                            disableCardGesturesWhenExpanded = true,
                        )

                        2 -> InsightPreviewCard(
                            minimumExpandedContentHeight = expandedReaderMinimumStageHeight(
                                immersiveHome, stageHeightHints[2], 240.dp,
                            ),
                            onPreferredHeightChange = { measuredHeight: Dp ->
                                expandedHeightHints[2] = measuredHeight
                            },
                            useEditorialExpandedLayout = true,
                            label = if (isDrivingMode) "Driving · Listen" else "Today's reading",
                            title = if (presentationExpanded) {
                                ""
                            } else if (isDrivingMode) {
                                "Listen to ${dailySurah.nameEnglish}"
                            } else {
                                dailySurah.nameEnglish
                            },
                            supportingText = if (presentationExpanded) {
                                null
                            } else if (isDrivingMode) {
                                "Hands-free Quran playback"
                            } else {
                                dailySurah.nameArabic
                            },
                            footerText = if (presentationExpanded) {
                                // The expanded reader already identifies the Surah in
                                // its heading. Give its ayah translations this space.
                                null
                            } else if (isDrivingMode) {
                                "Surah ${dailySurah.number} · Keep your eyes on the road"
                            } else {
                                "Surah ${dailySurah.number} · ${dailySurah.revelationType}"
                            },
                            backgroundPainterRes = if (useHomeArtwork) homeCoverArtwork(2, false)
                                else ImageRes.drawable.insight_quran_background,
                            backgroundBitmap = if (useHomeArtwork) com.starception.submission.core.images.currentHomeArtworkBitmap(2) else null,
                            foregroundPainterRes = if (useHomeArtwork) null
                                else ImageRes.drawable.insight_quran_foreground_v2,
                            // Let more of the reading scene breathe around the Quran.
                            foregroundBaseScale = 0.74f,
                            foregroundOffsetFraction = Offset(0f, 0.09f),
                            // Defocus the artwork behind the flowing passage;
                            // text and controls live outside the blurred layers.
                            expandedArtworkBlurRadius = 6.dp,
                            skyTintTop = livePrayerSkyPalette.top,
                            skyTintHorizon = livePrayerSkyPalette.horizon,
                            skyTintStrength = livePrayerSkyPalette.strength * 0.46f,
                            sceneDarkness = livePrayerSkyPalette.sceneDarkness * 0.64f,
                            compactProgress = compactProgress,
                            expansionProgress = if (immersiveHome || expandedLogicalPage != null) readerPresentationProgress else 0f,
                            isExpanded = presentationExpanded,
                            fluidFullBleed = immersiveHome && edgeToEdgeArtwork,
                            lightHomeArtwork = immersiveHome && !LocalDarkTheme.current,
                            onLongPress = onCardLongPress,
                            onCompactContentHeightChange = { measured ->
                                compactHeightHints[2] = measured
                            },
                            isFocused = isFocused,
                            onHeaderActionTopInWindowPx = reportActionTop,
                            onHeaderActionContent = reportHeaderAction,
                            onReaderChromeHidden = reportChromeHidden,
                            backgroundPageOffset = {
                                (pagerState.currentPage - page) +
                                    pagerState.currentPageOffsetFraction
                            },
                            readingSurahIndex = dailySurah.number - 1,
                            readingPlayback = dailyReadingPlayback,
                            preferAudioAction = isDrivingMode,
                            onReadingPlayPause = {
                                interactionEpoch++
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onDailyReadingPlayPause(dailySurah.number - 1)
                            },
                            onReadingRetry = {
                                interactionEpoch++
                                onDailyReadingRetry()
                            },
                            actionLabel = if (isDrivingMode) "Listen" else "Read",
                            actionDescription = if (isDrivingMode) {
                                "Listen to ${dailySurah.nameEnglish}"
                            } else {
                                "Open ${dailySurah.nameEnglish}"
                            },
                            onClick = {
                                interactionEpoch++
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                if (immersiveHome && !isExpandedCard) {
                                    openImmersiveCard(logicalPage)
                                } else if (isDrivingMode) {
                                    onDailyReadingPlayPause(dailySurah.number - 1)
                                } else {
                                    onSurahClick(dailySurah.number)
                                }
                            },
                             expandedLeadingContent = if (renderExpandedPayload) {
                                 {
                                 EditorialQuranReadingStage(
                                    surah = dailySurah,
                                    onOpenSurah = { onSurahClick(dailySurah.number) },
                                    onPreferredHeightChange = { stageHeightHints[2] = it },
                                    playback = dailyReadingPlayback,
                                    compactProgress = compactProgress,
                                )
                                 }
                             } else {
                                 null
                             },
                            expandedContentHorizontalBleed = 10.dp,
                        )

                        3 -> InsightPreviewCard(
                            useEditorialExpandedLayout = true,
                            label = "Qibla",
                            // Expanded mode carries its full hierarchy inside the
                            // live instrument. Repeating the bearing and action
                            // below it made the card look like two stacked widgets.
                            title = if (presentationExpanded) {
                                ""
                            } else {
                                qiblaBearing?.let { "$it° toward Makkah" }
                                    ?: "Direction to Makkah"
                            },
                            supportingText = if (presentationExpanded) {
                                null
                            } else {
                                qiblaBearing?.let(::qiblaCardinalDirection)
                            },
                            footerText = if (presentationExpanded) {
                                null
                            } else {
                                "Open the live compass and 3D globe"
                            },
                            backgroundPainterRes = if (useHomeArtwork) homeCoverArtwork(3, false)
                                else ImageRes.drawable.insight_qibla_background,
                            backgroundBitmap = if (useHomeArtwork) com.starception.submission.core.images.currentHomeArtworkBitmap(3) else null,
                            // The compact scene uses the antique compass as its
                            // subject. Expanded mode supplies a live direction
                            // instrument, so retaining both creates two competing
                            // compasses in the same focal area.
                            foregroundPainterRes = if (useHomeArtwork || isExpandedCard) {
                                null
                            } else {
                                ImageRes.drawable.insight_qibla_foreground_v2
                            },
                            foregroundFadeOnExpand = immersiveHome,
                            // Keep the compass present without dominating the Qibla scene.
                            foregroundBaseScale = 0.75f,
                            foregroundOffsetFraction = Offset(0.025f, 0.11f),
                            skyTintTop = livePrayerSkyPalette.top,
                            skyTintHorizon = livePrayerSkyPalette.horizon,
                            skyTintStrength = livePrayerSkyPalette.strength *
                                if (isExpandedCard) 0.28f else 0.54f,
                            sceneDarkness = livePrayerSkyPalette.sceneDarkness *
                                if (isExpandedCard) 0.24f else 0.68f,
                            compactProgress = compactProgress,
                            expansionProgress = if (immersiveHome || expandedLogicalPage != null) readerPresentationProgress else 0f,
                            isExpanded = presentationExpanded,
                            fluidFullBleed = immersiveHome && edgeToEdgeArtwork,
                            lightHomeArtwork = immersiveHome && !LocalDarkTheme.current,
                            onLongPress = onCardLongPress,
                            onCompactContentHeightChange = { measured ->
                                compactHeightHints[3] = measured
                            },
                            isFocused = isFocused,
                            onHeaderActionTopInWindowPx = reportActionTop,
                            onHeaderActionContent = reportHeaderAction,
                            onReaderChromeHidden = reportChromeHidden,
                            backgroundPageOffset = {
                                (pagerState.currentPage - page) +
                                    pagerState.currentPageOffsetFraction
                            },
                            // Keep a compact compass action beside the close
                            // control so the close glyph can emerge from it.
                            directionalHintBearing = if (presentationExpanded) null else qiblaBearing,
                            deviceHeadingDegrees = if (presentationExpanded) null else liveQiblaHeading,
                            actionIcon = Icons.Default.Navigation,
                            actionDescription = "Open Qibla compass",
                            onClick = {
                                interactionEpoch++
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                if (immersiveHome && !isExpandedCard) openImmersiveCard(logicalPage)
                                else showGlobePopup = true
                            },
                             expandedLeadingContent = if (renderExpandedPayload) {
                                 {
                                 QiblaBearingExpandedStage(
                                    bearing = qiblaBearing,
                                    heading = liveQiblaHeading,
                                    compactProgress = compactProgress,
                                )
                                 }
                             } else {
                                 null
                             },
                            expandedContentHorizontalBleed = 10.dp,
                            minimumExpandedContentHeight = 320.dp,
                            onPreferredHeightChange = { measuredHeight: Dp ->
                                expandedHeightHints[3] = measuredHeight
                            },
                        )

                        else -> {
                            val groundedNudge = modelKnowledgeCandidate?.nudge
                                ?.takeIf { presentationExpanded }
                            InsightPreviewCard(
                            useEditorialExpandedLayout = true,
                            label = if (isDrivingMode) "Driving · Listen" else "AI suggested",
                            // The expanded source panel replaces the compact
                            // recommendation summary. Rendering both caused the
                            // "Feeling blessed" summary to collide with the panel.
                            title = if (presentationExpanded) {
                                ""
                            } else {
                                displayedAiRecommendation.title
                            },
                            supportingText = if (!presentationExpanded && groundedNudge == null) {
                                displayedAiRecommendation.supportingText
                            } else {
                                null
                            },
                            footerText = if (presentationExpanded) {
                                null
                            } else if (groundedNudge == null) {
                                displayedAiRecommendation.footerText
                            } else {
                                "Tap to open the verified source"
                            },
                            backgroundPainterRes = if (useHomeArtwork) homeCoverArtwork(4, false)
                                else ImageRes.drawable.insight_suggestion,
                            backgroundBitmap = if (useHomeArtwork) com.starception.submission.core.images.currentHomeArtworkBitmap(4) else null,
                            backgroundBaseScale = if (useHomeArtwork) 1f else 1.28f,
                            backgroundHorizontalBias = if (useHomeArtwork) 0f else 0.13f,
                            skyTintTop = livePrayerSkyPalette.top,
                            skyTintHorizon = livePrayerSkyPalette.horizon,
                            skyTintStrength = livePrayerSkyPalette.strength * 0.50f,
                            sceneDarkness = livePrayerSkyPalette.sceneDarkness * 0.70f,
                            compactProgress = compactProgress,
                            expansionProgress = if (immersiveHome || expandedLogicalPage != null) readerPresentationProgress else 0f,
                            isExpanded = presentationExpanded,
                            fluidFullBleed = immersiveHome && edgeToEdgeArtwork,
                            lightHomeArtwork = immersiveHome && !LocalDarkTheme.current,
                            onLongPress = onCardLongPress,
                            onCompactContentHeightChange = { measured ->
                                compactHeightHints[4] = measured
                            },
                            isFocused = isFocused,
                            onHeaderActionTopInWindowPx = reportActionTop,
                            onHeaderActionContent = reportHeaderAction,
                            onReaderChromeHidden = reportChromeHidden,
                            backgroundPageOffset = {
                                (pagerState.currentPage - page) +
                                    pagerState.currentPageOffsetFraction
                            },
                            actionLabel = if (groundedNudge != null) {
                                "Open source"
                            } else when (displayedAiRecommendation.target) {
                                is ContextualRecommendationTarget.Surah -> "Read"
                                is ContextualRecommendationTarget.FortressDua -> "Open dua"
                                is ContextualRecommendationTarget.Bukhari -> "Play book"
                                is ContextualRecommendationTarget.Shamayel -> "Play book"
                                ContextualRecommendationTarget.BukhariCollection -> "Feeling blessed"
                                ContextualRecommendationTarget.ShamayelCollection -> "Feeling blessed"
                            },
                            actionDescription = if (groundedNudge != null) {
                                "Open verified source"
                            } else {
                                displayedAiRecommendation.actionDescription
                            },
                             expandedLeadingContent = if (renderExpandedPayload) {
                                 {
                                     RecommendationExpandedStage(
                                         candidate = modelKnowledgeCandidate,
                                         onPreferredHeightChange = { stageHeightHints[4] = it },
                                         loading = isModelKnowledgeLoading,
                                         searchProgress = modelKnowledgeProgress,
                                         searchFailed = modelKnowledgeSearchFailed,
                                         compactProgress = compactProgress,
                                         onModelDownloadComplete = onModelKnowledgeDownloadComplete,
                                     )
                                 }
                             } else {
                                 null
                             },
                            expandedContentHorizontalBleed = 10.dp,
                            minimumExpandedContentHeight = expandedReaderMinimumStageHeight(
                                immersiveHome, stageHeightHints[4], 180.dp,
                            ),
                            onPreferredHeightChange = { measuredHeight: Dp ->
                                expandedHeightHints[4] = measuredHeight
                            },
                            disableCardGesturesWhenExpanded = true,
                            onClick = {
                                interactionEpoch++
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                if (immersiveHome && !isExpandedCard) {
                                    openImmersiveCard(logicalPage)
                                } else if (isExpandedCard && modelKnowledgeCandidate != null) {
                                    onModelKnowledgeClick(modelKnowledgeCandidate)
                                } else when (val target = displayedAiRecommendation.target) {
                                    is ContextualRecommendationTarget.Surah -> {
                                        onSurahClick(target.number)
                                    }

                                    is ContextualRecommendationTarget.FortressDua -> {
                                        onFortressDuaClick(target.dua)
                                    }

                                    is ContextualRecommendationTarget.Bukhari -> {
                                        onBukhariBookPlayClick(target.book.id)
                                    }

                                    is ContextualRecommendationTarget.Shamayel -> {
                                        onShamayelBookPlayClick(target.book.id)
                                    }

                                    ContextualRecommendationTarget.BukhariCollection -> {
                                        onBukhariFeelingBlessedClick()
                                    }

                                    ContextualRecommendationTarget.ShamayelCollection -> {
                                        onShamayelFeelingBlessedClick()
                                    }
                                }
                            },
                        )
                        }
                    }
                }
            }

            if (!isLandscape && !pagerState.isScrollInProgress) {
                // Keep the handle overlay within the focused card's bounds.
                val focusedCardCornerExtent = (
                    26f -
                        (8f * compactProgress) +
                        (6f * (if (expandedLogicalPage != null) expansionProgress else 0f))
                    ).dp
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .width(cardWidth)
                        .fillMaxHeight()
                        .clip(ContinuousCornerShape(focusedCardCornerExtent))
                        .zIndex(3f),
                ) {
                    InsightResizeHandle(
                        expansionExtent = expansionExtent,
                        onDragStart = {
                            isResizeDragging = true
                            isAutomaticallySized = false
                            interactionEpoch++
                        },
                        // Move the bottom edge with the finger, in either direction.
                        onDrag = { deltaY -> resizeFromPointerDelta(-deltaY) },
                        onDragEnd = {
                            isResizeDragging = false
                            interactionEpoch++
                        },
                        onExpand = {
                            expandInsightToPreferred(focusedLogicalPage)
                        },
                        onCollapse = {
                            isAutomaticallySized = true
                            setExpansionExtent(0f)
                        },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }

            if (immersiveHome && !isImmersive) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 16.dp)
                        .zIndex(4f)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = .28f))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(insightPageCount) { index ->
                        val selected = pagerState.currentPage % insightPageCount == index
                        Box(
                            Modifier
                                .size(width = 28.dp, height = 24.dp)
                                .clickable {
                                    interactionEpoch++
                                    carouselScope.launch {
                                        pagerState.animateScrollToPage(middleLoopStart + index)
                                    }
                                }
                                .semantics { contentDescription = "Show insight ${index + 1}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier
                                .size(width = if (selected) 16.dp else 5.dp, height = 5.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = if (selected) 1f else .55f)))
                        }
                    }
                }
            }

            val closeMorphProgress = insightActionSeparationProgress(readerPresentationProgress)
            if (closeMorphProgress > 0f && (isImmersive || immersiveHome)) {
                val safeControlTopInset = immersiveInsightControlTopInset(stripTopInWindowPx)
                val controlTopInset = if (focusedReaderChromeHidden) {
                    // The header row scrolls off-screen with the passage. Keep
                    // the remaining close action inside the safe status-bar inset.
                    safeControlTopInset
                } else if (focusedActionTopInWindowPx.isFinite()) {
                    with(density) {
                        calculateFocusedInsightControlTopInset(
                            (focusedActionTopInWindowPx - stripTopInWindowPx).toDp(),
                            safeControlTopInset,
                        )
                    }
                } else {
                    safeControlTopInset
                }
                val sourceIcon = when (pagerState.currentPage % insightPageCount) {
                    0, 3 -> Icons.Default.Navigation
                    2 -> Icons.Default.PlayArrow
                    else -> Icons.Default.ChevronRight
                }
                AppActionSurround(
                    onDarkArtwork = true,
                    paired = !focusedReaderChromeHidden,
                    separationFraction = closeMorphProgress,
                    separationFractionProvider = {
                        closeMorphProgress * expandedHeaderSwipeProgress(pagerState.currentPageOffsetFraction)
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 12.dp, top = controlTopInset)
                        .size(width = if (focusedReaderChromeHidden) 48.dp else 96.dp, height = 48.dp)
                        .zIndex(4f),
                )
                if (!focusedReaderChromeHidden) {
                    hostedHeaderActions[pagerState.currentPage % insightPageCount]?.let { primaryAction ->
                        Box(Modifier.align(Alignment.TopEnd)
                            .padding(end = 60.dp, top = controlTopInset)
                            .size(48.dp).zIndex(5f)) {
                            primaryAction()
                        }
                    }
                }
                AppActionButton(
                    onClick = {
                        interactionEpoch++
                        setExpansionExtent(0f)
                    },
                    showSurround = false,
                    enabled = !pagerState.isScrollInProgress,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(start = 12.dp, end = 12.dp, top = controlTopInset, bottom = 12.dp)
                        // Start over the action immediately to the left, then
                        // travel one control slot into the close position.
                        .graphicsLayer {
                            val swipeMorph = if (focusedReaderChromeHidden) 1f else
                                expandedHeaderSwipeProgress(pagerState.currentPageOffsetFraction)
                            translationX = -48.dp.toPx() * (1f - closeMorphProgress * swipeMorph)
                            alpha = (closeMorphProgress * 3f).coerceIn(0f, 1f)
                        }
                        .zIndex(4f),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.semantics { contentDescription = "Collapse insight" },
                    ) {
                        Icon(
                            imageVector = sourceIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer {
                                    alpha = (1f - closeMorphProgress * 2f).coerceIn(0f, 1f)
                                    rotationZ = -30f * closeMorphProgress
                                },
                        )
                        HeaderActionIcon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = null,
                            tint = Color.White,
                            morphProgress = { expandedHeaderSwipeProgress(pagerState.currentPageOffsetFraction) },
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer {
                                    alpha = (closeMorphProgress * 2f - 0.3f).coerceIn(0f, 1f)
                                    rotationZ = 30f * (1f - closeMorphProgress)
                                },
                        )
                    }
                }
            }
        }
    }

    if (showAutoSwipeSettings) {
        ModalBottomSheet(
            onDismissRequest = { showAutoSwipeSettings = false },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // The indicator options push the sheet past a half-expanded
                    // ModalBottomSheet, and the last one was unreachable without this.
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Insight carousel",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Choose whether the cards move automatically and how long each insight stays visible.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Auto-swipe",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (autoSwipeEnabled) "On" else "Off",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoSwipeEnabled,
                            onCheckedChange = { enabled ->
                                autoSwipeEnabled = enabled
                                interactionEpoch++
                                carouselPreferences.edit()
                                    .putBoolean("auto_swipe_enabled", enabled)
                                    .apply()
                            },
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Time per insight",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "$autoSwipeDurationSeconds seconds",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (autoSwipeEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Slider(
                        value = autoSwipeDurationSeconds.toFloat(),
                        onValueChange = { value ->
                            autoSwipeDurationSeconds = value.roundToInt().coerceIn(6, 30)
                            interactionEpoch++
                        },
                        onValueChangeFinished = {
                            carouselPreferences.edit()
                                .putInt("auto_swipe_duration_seconds", autoSwipeDurationSeconds)
                                .apply()
                        },
                        enabled = autoSwipeEnabled,
                        valueRange = 6f..30f,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("6s", style = MaterialTheme.typography.labelSmall)
                        Text("30s", style = MaterialTheme.typography.labelSmall)
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Page indicator",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Each option is drawn live, on the real page position.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    InsightIndicatorStyle.entries.forEach { option ->
                        val isCurrent = option == indicatorStyle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    indicatorStyle = option
                                    interactionEpoch++
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    carouselPreferences.edit()
                                        .putString(INSIGHT_INDICATOR_STYLE_KEY, option.name)
                                        .apply()
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                                // Selection is the primary colour plus this rule —
                                // the sheet stays borderless, with no chip around
                                // the choice.
                                Box(
                                    modifier = Modifier
                                        .padding(top = 3.dp)
                                        .width(if (isCurrent) 22.dp else 0.dp)
                                        .height(2.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                            }
                            // The preview is the real indicator, on the real page,
                            // so what is chosen is exactly what was seen.
                            InsightPageIndicator(
                                style = option,
                                pageCount = insightPageCount,
                                currentIndex = pagerState.currentPage % insightPageCount,
                                progress = autoAdvanceProgress.value,
                                onSelect = {
                                    indicatorStyle = option
                                    carouselPreferences.edit()
                                        .putString(INSIGHT_INDICATOR_STYLE_KEY, option.name)
                                        .apply()
                                },
                                onLongPress = {},
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGlobePopup) {
        prayerTimes?.location?.let { locationData ->
            GlobePopupScreen(
                userLatitude = locationData.latitude,
                userLongitude = locationData.longitude,
                onDismiss = { showGlobePopup = false },
            )
        }
    }
}

internal data class PrayerRecapIndicator(
    val name: String,
    val initial: String,
    val isPrayed: Boolean,
    val isAvailable: Boolean,
)

/**
 * A continuous-corner rectangle similar to the softly squared silhouette in
 * the reference. Its Bezier handles stay flatter near each edge than a normal
 * quarter-circle, avoiding the pinched look of [RoundedCornerShape].
 */
private data class ContinuousCornerShape(
    val cornerExtent: Dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val extent = with(density) { cornerExtent.toPx() }
            .coerceIn(0f, minOf(size.width, size.height) / 2f)
        if (extent == 0f) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        }

        // 0.32 keeps the curve close to the outer corner for longer than the
        // 0.448 circular control point, producing a calm iOS-style squircle.
        val innerControl = extent * 0.32f
        val width = size.width
        val height = size.height
        val path = Path().apply {
            moveTo(extent, 0f)
            lineTo(width - extent, 0f)
            cubicTo(
                width - innerControl,
                0f,
                width,
                innerControl,
                width,
                extent,
            )
            lineTo(width, height - extent)
            cubicTo(
                width,
                height - innerControl,
                width - innerControl,
                height,
                width - extent,
                height,
            )
            lineTo(extent, height)
            cubicTo(
                innerControl,
                height,
                0f,
                height - innerControl,
                0f,
                height - extent,
            )
            lineTo(0f, extent)
            cubicTo(
                0f,
                innerControl,
                innerControl,
                0f,
                extent,
                0f,
            )
            close()
        }
        return Outline.Generic(path)
    }
}

/** Converts threshold warnings into a compact, value-first forecast line. */
internal fun formatPrayerForecastMetrics(summary: String?): String? {
    val conditions = summary
        ?.split('·')
        ?.map(String::trim)
        ?.filter(String::isNotBlank)
        .orEmpty()
    if (conditions.isEmpty()) return null

    fun percentage(condition: String): String? = condition
        .split(' ')
        .firstOrNull { token -> token.trimEnd(',', '.').endsWith('%') }
        ?.trimEnd(',', '.')

    val temperature = conditions
        .asSequence()
        .flatMap { it.split(' ').asSequence() }
        .firstOrNull { '°' in it }
        ?.trimEnd(',', '.')
    val humidity = conditions
        .firstOrNull { it.contains("humidity", ignoreCase = true) }
        ?.let(::percentage)
        ?.let { "$it RH" }
    val rain = conditions
        .firstOrNull { it.contains("rain", ignoreCase = true) }
        ?.let(::percentage)
        ?.let { "$it rain" }

    return listOfNotNull(temperature, humidity, rain)
        .distinct()
        .joinToString(" · ")
        .takeIf(String::isNotBlank)
}

/**
 * Returns the single most actionable forecast value for space-constrained cards.
 * The animated icon supplies the condition, so repeating "rain" or "RH" here
 * would spend width without adding meaning.
 */
internal fun formatPrimaryPrayerForecastMetric(summary: String?): String? {
    val visual = primaryPrayerWeatherVisual(summary) ?: return null
    return formatPrayerForecastMetric(summary, visual)
}

/** Formats the compact value paired with one rotating forecast visual. */
internal fun formatPrayerForecastMetric(
    summary: String?,
    visual: PrayerWeatherVisual,
): String? {
    val conditions = summary
        ?.split('·')
        ?.map(String::trim)
        ?.filter(String::isNotBlank)
        .orEmpty()
    if (conditions.isEmpty()) return null

    fun percentage(condition: String): String? = condition
        .split(' ')
        .firstOrNull { token -> token.trimEnd(',', '.').endsWith('%') }
        ?.trimEnd(',', '.')

    return when (visual) {
        PrayerWeatherVisual.Rain ->
            conditions
                .firstOrNull { it.contains("rain", ignoreCase = true) }
                ?.let(::percentage)
        PrayerWeatherVisual.Heat ->
            conditions
                .asSequence()
                .flatMap { it.split(' ').asSequence() }
                .firstOrNull { '°' in it }
                ?.trimEnd(',', '.')
        PrayerWeatherVisual.Humidity ->
            conditions
                .firstOrNull { it.contains("humidity", ignoreCase = true) }
                ?.let(::percentage)
    }
}

internal const val PRAYER_POSTER_ARTWORK_SCALE = 1.018f

internal fun boundedArtworkParallax(requestedPx: Float, extentPx: Float, scale: Float, insetPx: Float): Float {
    val coveredShift = ((extentPx * (scale - 1f) / 2f) - insetPx).coerceAtLeast(0f)
    return requestedPx.coerceIn(-coveredShift, coveredShift)
}

@Composable
private fun PrayerPosterInsightCard(
    isNight: Boolean,
    epochSeconds: Double,
    latitude: Double?,
    longitude: Double?,
    label: String,
    title: String,
    supportingText: String?,
    statusText: String?,
    statusMetaText: String?,
    weatherThresholds: PrayerWeatherThresholds,
    compactProgress: Float,
    expansionProgress: Float,
    isExpanded: Boolean,
    fluidFullBleed: Boolean = false,
    useHomeArtwork: Boolean = fluidFullBleed,
    lightHomeArtwork: Boolean = false,
    onLongPress: (() -> Unit)?,
    longPressLabel: String,
    isFocused: Boolean,
    onHeaderActionTopInWindowPx: ((Float) -> Unit)? = null,
    onHeaderActionContent: ((ExpandedHeaderAction?) -> Unit)? = null,
    onReaderChromeHidden: ((Boolean) -> Unit)? = null,
    backgroundPageOffset: () -> Float,
    timelineProgress: Float?,
    directionalHintBearing: Int?,
    deviceHeadingDegrees: Float?,
    actionLabel: String?,
    actionIcon: ImageVector? = null,
    actionDescription: String,
    onClick: () -> Unit,
    onCompactContentHeightChange: (Dp) -> Unit = {},
    expandedLeadingContent: (@Composable () -> Unit)? = null,
    expandedContentHorizontalBleed: Dp = 0.dp,
    // A nested scrollable payload owns touch while enlarged; otherwise the
    // card's long-press detector flashes before the scroll takes control.
    disableCardGesturesWhenExpanded: Boolean = false,
) {
    val context = LocalContext.current
    val forceSunForTesting = remember {
        android.provider.Settings.Global.getInt(
            context.contentResolver,
            "deenly_force_prayer_sun",
            0,
        ) == 1
    }
    val effectiveIsNight = isNight && !forceSunForTesting
    val expandedSchedule = isExpanded && fluidFullBleed
    InsightPreviewCard(
            useEditorialExpandedLayout = expandedSchedule,
            label = label,
            title = if (expandedSchedule) "" else title,
            supportingText = supportingText.takeUnless { expandedSchedule },
            statusText = statusText.takeUnless { expandedSchedule },
            statusMetaText = statusMetaText.takeUnless { expandedSchedule },
            weatherThresholds = weatherThresholds,
            backgroundPainterRes = if (useHomeArtwork) {
                homeCoverArtwork(0, effectiveIsNight)
            } else if (effectiveIsNight) {
                ImageRes.drawable.prayer_now_insight_night
            } else {
                ImageRes.drawable.prayer_now_insight_day
            },
            animateWater = !useHomeArtwork && !effectiveIsNight,
            backgroundBitmap = if (useHomeArtwork) com.starception.submission.core.images.currentHomeArtworkBitmap(0) else null,
            // The artwork drifts up to 4dp vertically. Keep a little overscan
            // even in portrait so the light Surface cannot peek through at top.
            backgroundBaseScale = PRAYER_POSTER_ARTWORK_SCALE,
            // The portrait photograph already includes its window lighting;
            // sky effects belong to the illustrated landscape scene.
            backgroundLayer = if (!useHomeArtwork && latitude != null && longitude != null) {
                {
                    PrayerSkyCelestialLayer(
                        epochSeconds = epochSeconds,
                        latitude = latitude,
                        longitude = longitude,
                        isNight = effectiveIsNight,
                        replayKey = isFocused,
                        forceSunForTesting = forceSunForTesting,
                    )
                }
            } else {
                null
            },
                             wallpaperTintAlpha = 0.045f,
                             expandedBlurStartFraction = 0.54f,
                             disableExpandedArtworkBlur = true,
                             compactProgress = compactProgress,
            expansionProgress = expansionProgress,
            isExpanded = isExpanded,
            fluidFullBleed = fluidFullBleed,
            lightHomeArtwork = lightHomeArtwork,
            onLongPress = onLongPress,
            longPressLabel = longPressLabel,
            isFocused = isFocused,
            onHeaderActionTopInWindowPx = onHeaderActionTopInWindowPx,
            onHeaderActionContent = onHeaderActionContent,
            onReaderChromeHidden = onReaderChromeHidden,
            backgroundPageOffset = backgroundPageOffset,
            timelineProgress = timelineProgress.takeUnless { expandedSchedule },
            directionalHintBearing = directionalHintBearing,
            deviceHeadingDegrees = deviceHeadingDegrees,
            actionLabel = actionLabel,
            actionIcon = actionIcon,
            actionDescription = actionDescription,
            onClick = onClick,
            onCompactContentHeightChange = onCompactContentHeightChange,
            expandedLeadingContent = expandedLeadingContent,
            expandedContentHorizontalBleed = expandedContentHorizontalBleed,
            disableCardGesturesWhenExpanded = disableCardGesturesWhenExpanded || expandedSchedule,
        )
}

@Composable
private fun immersiveInsightControlTopInset(topInWindowPx: Float): Dp {
    val safeTop = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val stripTop = with(LocalDensity.current) { topInWindowPx.toDp() }
    return calculateImmersiveInsightControlInset(safeTop, stripTop)
}

internal fun calculateImmersiveInsightControlInset(safeTop: Dp, stripTop: Dp): Dp =
    (maxOf(24.dp, safeTop) - stripTop + 12.dp).coerceAtLeast(12.dp)

internal fun calculateFocusedInsightControlTopInset(focusedDelta: Dp, safeControlInset: Dp): Dp =
    maxOf(focusedDelta, safeControlInset)

// Use the tile's existing animated progress in both layers. A second animation
// would lag behind drag resizing and leave the engraved wells off-center.
private fun insightActionPlacementProgress(expansion: Float): Float =
    ((expansion - 0.35f) / 0.29f).coerceIn(0f, 1f)

private fun insightActionSeparationProgress(expansion: Float): Float =
    ((expansion - 0.64f) / 0.34f).coerceIn(0f, 1f)

@Composable
internal fun InsightPreviewCard(
    label: String,
    title: String,
    backgroundPainterRes: DrawableResource? = null,
    backgroundBitmap: ImageBitmap? = null,
    backgroundOverlayBitmap: ImageBitmap? = null,
    backgroundBaseScale: Float = 1.065f,
    backgroundLayer: (@Composable () -> Unit)? = null,
    backgroundHorizontalBias: Float = 0f,
    wallpaperTintAlpha: Float = 0.13f,
    animateWater: Boolean = false,
    groundPainterRes: DrawableResource? = null,
    groundFadeStartFraction: Float = 0.68f,
    foregroundPainterRes: DrawableResource? = null,
    foregroundFadeOnExpand: Boolean = false,
    foregroundOverlayPainterRes: DrawableResource? = null,
    foregroundBaseScale: Float = 1f,
    foregroundOffsetFraction: Offset = Offset.Zero,
    foregroundContentScale: ContentScale = ContentScale.Crop,
    foregroundSceneDarkness: Float = 0f,
    skyTintTop: Color? = null,
    skyTintHorizon: Color? = null,
    skyTintStrength: Float = 0f,
    sceneDarkness: Float = 0f,
    // Null blurs the complete expanded artwork. A fraction keeps the upper
    // scene sharp and clips a stronger blur to the lower reading region.
    expandedBlurStartFraction: Float? = null,
    disableExpandedArtworkBlur: Boolean = false,
    expandedArtworkBlurRadius: Dp = 1.8.dp,
    compactProgress: Float,
    expansionProgress: Float = 0f,
    isExpanded: Boolean = false,
    fluidFullBleed: Boolean = false,
    lightHomeArtwork: Boolean = false,
    useEditorialExpandedLayout: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    longPressLabel: String? = null,
    fullDayEffect: Boolean = false,
    isFocused: Boolean = false,
    onHeaderActionTopInWindowPx: ((Float) -> Unit)? = null,
    onReaderChromeHidden: ((Boolean) -> Unit)? = null,
    onHeaderActionContent: ((ExpandedHeaderAction?) -> Unit)? = null,
    backgroundPageOffset: () -> Float = { 0f },
    supportingText: String? = null,
    statusText: String? = null,
    statusMetaText: String? = null,
    weatherThresholds: PrayerWeatherThresholds = PrayerWeatherThresholds(),
    footerText: String? = null,
    timelineProgress: Float? = null,
    prayerRecap: List<PrayerRecapIndicator> = emptyList(),
    onPrayerToggle: ((String) -> Unit)? = null,
    undoPrayerName: String? = null,
    onPrayerUndo: (() -> Unit)? = null,
    readingSurahIndex: Int? = null,
    readingPlayback: DailyReadingPlaybackState = DailyReadingPlaybackState(),
    onReadingPlayPause: (() -> Unit)? = null,
    onReadingRetry: (() -> Unit)? = null,
    preferAudioAction: Boolean = false,
    directionalHintBearing: Int? = null,
    deviceHeadingDegrees: Float? = null,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    actionDescription: String? = null,
    onClick: (() -> Unit)? = null,
    onCompactContentHeightChange: (Dp) -> Unit = {},
    // Editorial content joined to the bottom stack only while enlarged.
    expandedLeadingContent: (@Composable () -> Unit)? = null,
    minimumExpandedContentHeight: Dp = 240.dp,
    onPreferredHeightChange: (Dp) -> Unit = {},
    // Expanded editorial panels may reclaim part of the metadata footer's
    // horizontal inset without changing the footer alignment itself.
    expandedContentHorizontalBleed: Dp = 0.dp,
    // A nested scrollable payload owns touch while enlarged; otherwise the
    // card's long-press detector flashes before the scroll takes control.
    disableCardGesturesWhenExpanded: Boolean = false,
) {
    val editorialExpanded = isExpanded && useEditorialExpandedLayout
    val engravedHomeHeader = isExpanded && fluidFullBleed
    val homeNavigationHidden by com.starception.submission.ui.InsightImmersiveBus.immersive
        .collectAsStateWithLifecycle()
    val navigationTopInWindowPx by com.starception.submission.ui.InsightImmersiveBus.navigationTopInWindowPx
        .collectAsStateWithLifecycle()
    var cardBottomInWindowPx by remember { mutableFloatStateOf(Float.NaN) }
    val contentBottomInset = expandedInsightContentBottomInset(
        fullBleed = engravedHomeHeader,
        navigationHidden = homeNavigationHidden,
        systemBottomInset = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding(),
        cardBottomInWindowPx = cardBottomInWindowPx,
        navigationTopInWindowPx = navigationTopInWindowPx,
        density = LocalDensity.current.density,
    )
    val readerChrome = rememberInsightReaderChrome(editorialExpanded)
    val chromeProgress = insightReaderChromeProgress(readerChrome, editorialExpanded)
    LaunchedEffect(editorialExpanded, readerChrome.hidden, isFocused) {
        onReaderChromeHidden?.invoke(editorialExpanded && readerChrome.hidden)
    }
    val density = LocalDensity.current
    var cardTopInWindowPx by remember { mutableFloatStateOf(0f) }
    var headerRowHeight by remember { mutableStateOf(0.dp) }
    var suppressClickUntilMs by remember { mutableLongStateOf(0L) }
    val cardInteractionSource = remember { MutableInteractionSource() }
    val cardIndication = LocalIndication.current
    val hasPrayerContext = !supportingText.isNullOrBlank() ||
        !statusText.isNullOrBlank() ||
        !statusMetaText.isNullOrBlank() ||
        !footerText.isNullOrBlank() ||
        prayerRecap.isNotEmpty()
    val cornerExtent = if (fluidFullBleed) {
        0.dp
    } else {
        (26f - (8f * compactProgress) + (6f * expansionProgress)).dp
    }
    val shape = ContinuousCornerShape(cornerExtent)
    val shadowElevation = if (fluidFullBleed) {
        0.dp
    } else {
        (6f - (2f * compactProgress) + (4f * expansionProgress)).dp
    }
    val rawDirectionalRotation = directionalHintBearing?.let { bearing ->
        deviceHeadingDegrees?.let { normalizeDegrees(bearing - it) }
    }
    val directionalRotation by rememberSmoothCompassHeading(rawDirectionalRotation)
    val animatedDirectionalRotation = directionalRotation ?: directionalHintBearing?.toFloat() ?: 0f
    val animatedSkyTop by animateColorAsState(
        targetValue = skyTintTop ?: Color.Transparent,
        animationSpec = tween(durationMillis = 4_000, easing = FastOutSlowInEasing),
        label = "prayerSkyTop",
    )
    val animatedSkyHorizon by animateColorAsState(
        targetValue = skyTintHorizon ?: Color.Transparent,
        animationSpec = tween(durationMillis = 4_000, easing = FastOutSlowInEasing),
        label = "prayerSkyHorizon",
    )
    val animatedSkyStrength by animateFloatAsState(
        targetValue = skyTintStrength,
        animationSpec = tween(durationMillis = 4_000, easing = FastOutSlowInEasing),
        label = "prayerSkyStrength",
    )
    val animatedSceneDarkness by animateFloatAsState(
        targetValue = sceneDarkness,
        animationSpec = tween(durationMillis = 4_000, easing = FastOutSlowInEasing),
        label = "insightSceneDarkness",
    )
    val animatedForegroundSceneDarkness by animateFloatAsState(
        targetValue = foregroundSceneDarkness,
        animationSpec = tween(durationMillis = 2_400, easing = FastOutSlowInEasing),
        label = "insightForegroundSceneDarkness",
    )
    var revealBottomContent by remember { mutableStateOf(false) }
    LaunchedEffect(isFocused) {
        revealBottomContent = false
        if (isFocused) {
            delay(90)
            revealBottomContent = true
        }
    }
    val bottomContentReveal by animateFloatAsState(
        targetValue = if (revealBottomContent) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (revealBottomContent) 420 else 150,
            easing = FastOutSlowInEasing,
        ),
        label = "insightBottomContentReveal",
    )
    // The card size uses a spring and can jump on its first measured frame.
    // Expanded editorial content gets a separate tween: it is composed at
    // alpha 0, waits one frame for layout, then enters smoothly. Remembering
    // by isExpanded gives collapse an immediate layer-free state.
    val expandedContentEntrance = remember(isExpanded) {
        Animatable(if (isExpanded) 0f else 1f)
    }
    LaunchedEffect(isExpanded, expandedContentEntrance) {
        if (isExpanded) {
            delay(InsightMotion.EntranceDelayMillis)
            expandedContentEntrance.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = InsightMotion.EntranceMillis,
                    easing = FastOutSlowInEasing,
                ),
            )
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                cardTopInWindowPx = it.positionInWindow().y
                cardBottomInWindowPx = cardTopInWindowPx + it.size.height
            }
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.08f),
                spotColor = Color.Black.copy(alpha = 0.12f),
            )
            // The clickable indication belongs inside the same squircle as the
            // image. Without this clip, a long press reveals a rectangular
            // ripple around the rounded card.
            .clip(shape)
            .then(
                when {
                    onLongPress != null && !(isExpanded && disableCardGesturesWhenExpanded) ->
                        Modifier.combinedClickable(
                        interactionSource = cardInteractionSource,
                        indication = if (isExpanded) null else cardIndication,
                        onClick = {
                            if (SystemClock.uptimeMillis() >= suppressClickUntilMs) {
                                onClick?.invoke()
                            }
                        },
                        onLongClickLabel = longPressLabel ?: if (isExpanded) {
                            "Collapse insight"
                        } else {
                            "Expand insight"
                        },
                        onLongClick = {
                            // Expanding changes the card's measured bounds while
                            // the pointer is still held. Guard the release so the
                            // newly measured clickable cannot interpret it as a
                            // separate tap and launch the card action as well.
                            suppressClickUntilMs = SystemClock.uptimeMillis() + 900L
                            onLongPress()
                        },
                    )

                    onClick != null -> Modifier.clickable(onClick = onClick)
                    else -> Modifier
                },
            ),
        shape = shape,
        color = if (lightHomeArtwork) Color(0xFFFEFDFF) else Color(0xFF635A56),
        tonalElevation = 0.dp,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val cardMaxWidth = maxWidth
            val tagInset = if (editorialExpanded) 10.dp else
                (11f - (5f * compactProgress) + (3f * expansionProgress)).dp
            val actionPlacement = if (fluidFullBleed) insightActionPlacementProgress(expansionProgress) else 0f
            val sharedActionSurround = fluidFullBleed && insightActionSeparationProgress(expansionProgress) > 0f
            val actionMorphProgress = {
                if (sharedActionSurround) expandedHeaderSwipeProgress(backgroundPageOffset()) else 1f
            }
            val headerActionsSettled by remember(backgroundPageOffset, sharedActionSurround) {
                derivedStateOf { !sharedActionSurround || abs(backgroundPageOffset()) < .001f }
            }
            val tagTopInset = if (fluidFullBleed) {
                val expandedInset = immersiveInsightControlTopInset(cardTopInWindowPx)
                lerp(tagInset.value, expandedInset.value, actionPlacement).dp
            } else {
                tagInset
            }
            val labelFontSize = if (editorialExpanded) 12.sp else
                (11f - (3f * compactProgress) + expansionProgress).sp
            // Enlarged cards prioritize their Surah/Hadith payload over the
            // repeated metadata footer. Keep the resting card unchanged, but
            // make the expanded footer denser and wider so it wraps less.
            val titleFontSize = (17f - (5f * compactProgress) + expansionProgress).sp
            val titleLineHeight = (22f - (8f * compactProgress)).sp
            val defaultHorizontalPadding = (
                22f - (10f * compactProgress) - (4f * expansionProgress)
                ).dp
            val titleHorizontalPadding = if (editorialExpanded) {
                22.dp
            } else if (hasPrayerContext && maxWidth < 240.dp) {
                // A half-width insight card cannot afford desktop-like 22dp side
                // insets. Preserve the original footer composition while giving
                // the prayer countdown enough room to remain complete.
                minOf(defaultHorizontalPadding, 14.dp)
            } else {
                defaultHorizontalPadding
            }
            val titleBottomPadding = (16f - (7f * compactProgress) - (4f * expansionProgress)).dp
            val contentSpacing = if (editorialExpanded) {
                14.dp
            } else {
                (7f - (4f * compactProgress) - (2f * expansionProgress)).dp
            }
            val supportingFontSize = (13f - (3f * compactProgress)).sp
            val supportingLineHeight = (17f - (4f * compactProgress) - expansionProgress).sp
            val footerFontSize = if (editorialExpanded) 14.sp else
                (12f - (3f * compactProgress) - expansionProgress).sp
            val footerLineHeight = if (editorialExpanded) 20.sp else
                (16f - (4f * compactProgress) - (2f * expansionProgress)).sp
            val recapIndicatorSize = (24f - (7f * compactProgress)).dp
            val recapFontSize = (11f - (3f * compactProgress)).sp
            // Keep the editorial payload sharp while gently defocusing the busy
            // artwork behind it when the card becomes a reading surface.
            val expandedArtworkBlur = if (
                isExpanded && !fluidFullBleed && expandedBlurStartFraction == null && !disableExpandedArtworkBlur
            ) {
                expandedArtworkBlurRadius
            } else {
                0.dp
            }
            val requestedHeroAccent = MaterialTheme.colorScheme.primaryContainer
            val heroAccent = if (requestedHeroAccent.luminance() >= 0.35f) {
                requestedHeroAccent
            } else {
                // Custom and monochrome themes can supply a near-black accent.
                // This content always sits over a dark photographic scrim, so
                // fall back locally instead of sacrificing legibility.
                Color.White
            }
            // MaterialTheme's dynamic scheme is derived from the user's wallpaper on
            // Android 12+. Tint the meaningful card artwork with that palette instead of
            // trying to read the wallpaper bitmap (which Android 14+ intentionally blocks).
            // The brush is remembered, so carousel motion changes only a layer alpha and
            // does not recreate or decode an image while the pager is moving.
            val wallpaperPrimary = MaterialTheme.colorScheme.primary
            val wallpaperSecondary = MaterialTheme.colorScheme.secondary
            val wallpaperTertiary = MaterialTheme.colorScheme.tertiary
            val wallpaperTintBrush = remember(
                wallpaperPrimary,
                wallpaperSecondary,
                wallpaperTertiary,
            ) {
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to wallpaperPrimary,
                        0.52f to wallpaperSecondary,
                        1f to wallpaperTertiary,
                    ),
                )
            }
            // The immersive cover supplies its own artwork. Continuously drifting
            // the full-screen cards underneath it keeps both the UI and render
            // threads awake even when the user is simply reading the cover.
            val animateScene = shouldAnimateInsightScene(isFocused, isExpanded, fluidFullBleed)
            val ambientMotion = if (animateScene) {
                rememberInfiniteTransition(label = "heroBackgroundMotion")
                    .animateFloat(
                        initialValue = -1f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(
                                durationMillis = 12_000,
                                easing = FastOutSlowInEasing,
                            ),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "heroBackgroundDrift",
                    )
            } else {
                rememberUpdatedState(0f)
            }
            val focusedMotionStrength by animateFloatAsState(
                targetValue = if (isFocused) 1f else 0f,
                animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                label = "heroBackgroundFocus",
            )
            val sceneEffectTransition = if (
                animateScene && (backgroundOverlayBitmap != null || animateWater)
            ) rememberInfiniteTransition(label = "prayerSceneEffects") else null
            val mosqueLightPulse = if (sceneEffectTransition != null && backgroundOverlayBitmap != null) {
                sceneEffectTransition.animateFloat(
                    initialValue = 0.12f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 3_200, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "mosqueLightPulse",
                )
            } else {
                rememberUpdatedState(1f)
            }
            val waterPhase = if (sceneEffectTransition != null && animateWater) {
                sceneEffectTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 5_200, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "waterFlow",
                )
            } else {
                rememberUpdatedState(0f)
            }

            if (backgroundBitmap != null) {
                Image(
                    bitmap = backgroundBitmap,
                    contentDescription = null,
                    // Downloaded images may be square, portrait or landscape.
                    // Fill the tile by cropping, never by stretching either axis.
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(expandedArtworkBlur)
                        .graphicsLayer {
                            // The rendered scene follows the same counter-scroll depth
                            // as the painter-backed tiles so Prayer Now does not feel
                            // static while swiping past it.
                            val pageOffset = backgroundPageOffset().coerceIn(-1f, 1f)
                            val restingMotion = ambientMotion.value * focusedMotionStrength
                            val imageScale = backgroundBaseScale + (restingMotion * 0.006f)
                            val requestedTranslationX =
                                (backgroundHorizontalBias * size.width) - pageOffset * 18.dp.toPx()
                            val maxCoveredHorizontalShift = (
                                (size.width * (imageScale - 1f) / 2f) - 1.dp.toPx()
                                ).coerceAtLeast(0f)
                            scaleX = imageScale
                            scaleY = imageScale
                            translationX = requestedTranslationX.coerceIn(
                                -maxCoveredHorizontalShift,
                                maxCoveredHorizontalShift,
                            )
                            translationY = restingMotion * 4.dp.toPx()
                        },
                )
                if (backgroundOverlayBitmap != null) {
                    Image(
                        bitmap = backgroundOverlayBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(expandedArtworkBlur)
                            .graphicsLayer {
                                val pageOffset = backgroundPageOffset().coerceIn(-1f, 1f)
                                val restingMotion = ambientMotion.value * focusedMotionStrength
                                val imageScale = backgroundBaseScale + (restingMotion * 0.006f)
                                val requestedTranslationX =
                                    (backgroundHorizontalBias * size.width) - pageOffset * 18.dp.toPx()
                                val maxCoveredHorizontalShift = (
                                    (size.width * (imageScale - 1f) / 2f) - 1.dp.toPx()
                                    ).coerceAtLeast(0f)
                                scaleX = imageScale
                                scaleY = imageScale
                                translationX = requestedTranslationX.coerceIn(
                                    -maxCoveredHorizontalShift,
                                    maxCoveredHorizontalShift,
                                )
                                translationY = boundedArtworkParallax(
                                    restingMotion * 4.dp.toPx(), size.height, imageScale, 1.dp.toPx(),
                                )
                                alpha = mosqueLightPulse.value
                            },
                    )
                }
            } else if (backgroundPainterRes != null) {
                Crossfade(
                    targetState = backgroundPainterRes,
                    animationSpec = tween(durationMillis = 2_400, easing = FastOutSlowInEasing),
                    label = "prayerSkyCrossfade",
                    modifier = Modifier.fillMaxSize(),
                ) { resolvedBackgroundRes ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(expandedArtworkBlur)
                            .graphicsLayer {
                                // A single decoded still stays on the GPU. Moving it opposite
                                // the pager creates depth without competing with the swipe for
                                // animated-image decoding or causing a loop-boundary jump.
                                val pageOffset = backgroundPageOffset().coerceIn(-1f, 1f)
                                val restingMotion = ambientMotion.value * focusedMotionStrength
                                val imageScale = backgroundBaseScale + (restingMotion * 0.006f)
                                val requestedTranslationX =
                                    (backgroundHorizontalBias * size.width) - pageOffset * 18.dp.toPx()
                                val maxCoveredHorizontalShift = (
                                    (size.width * (imageScale - 1f) / 2f) - 1.dp.toPx()
                                    ).coerceAtLeast(0f)
                                scaleX = imageScale
                                scaleY = imageScale
                                translationX = requestedTranslationX.coerceIn(
                                    -maxCoveredHorizontalShift,
                                    maxCoveredHorizontalShift,
                                )
                                translationY = boundedArtworkParallax(
                                    restingMotion * 4.dp.toPx(), size.height, imageScale, 1.dp.toPx(),
                                )
                            },
                    ) {
                        Image(
                            painter = composePainterResource(resolvedBackgroundRes),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            if (isExpanded && !fluidFullBleed && expandedBlurStartFraction != null && !disableExpandedArtworkBlur) {
                val partialBlurModifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val pageOffset = backgroundPageOffset().coerceIn(-1f, 1f)
                        val restingMotion = ambientMotion.value * focusedMotionStrength
                        val imageScale = backgroundBaseScale + (restingMotion * 0.006f)
                        val requestedTranslationX =
                            (backgroundHorizontalBias * size.width) - pageOffset * 18.dp.toPx()
                        val maxCoveredHorizontalShift = (
                            (size.width * (imageScale - 1f) / 2f) - 1.dp.toPx()
                            ).coerceAtLeast(0f)
                        scaleX = imageScale
                        scaleY = imageScale
                        translationX = requestedTranslationX.coerceIn(
                            -maxCoveredHorizontalShift,
                            maxCoveredHorizontalShift,
                        )
                        translationY = restingMotion * 4.dp.toPx()
                    }
                    .blur(5.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                    .drawWithContent {
                        clipRect(top = size.height * expandedBlurStartFraction) {
                            this@drawWithContent.drawContent()
                        }
                    }
                when {
                    backgroundBitmap != null -> Image(
                        bitmap = backgroundBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = partialBlurModifier,
                    )

                    backgroundPainterRes != null -> Image(
                        painter = composePainterResource(backgroundPainterRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = partialBlurModifier,
                    )
                }
            }

            if (animatedSceneDarkness > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = animatedSceneDarkness)),
                )
            }

            if (animatedSkyStrength > 0f) {
                // Concentrate the time-of-day treatment in the sky and horizon;
                // fading before the lower content keeps the mosque lighting and
                // text scrim natural. Every insight supplies the same local-time
                // palette at a strength suited to its artwork.
                val skyBrush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to animatedSkyTop.copy(alpha = animatedSkyStrength),
                        0.42f to animatedSkyHorizon.copy(
                            alpha = animatedSkyStrength * 0.82f,
                        ),
                        0.68f to Color.Transparent,
                    ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (fullDayEffect && animatedSceneDarkness < 0.08f) {
                                Modifier.drawBehind {
                                    drawRect(
                                        brush = skyBrush,
                                        blendMode = BlendMode.Screen,
                                    )
                                }
                            } else {
                                Modifier.background(skyBrush)
                            },
                        ),
                )
            }

            if (fullDayEffect) {
                // The source photograph is intentionally warm and moody. During
                // daylight, lift the architecture as well as recoloring the sky so
                // the card reads as daytime instead of a blue-tinted evening shot.
                val daylight = (1f - (animatedSceneDarkness / 0.18f).coerceIn(0f, 1f))
                val daylightLift = daylight * animatedSkyStrength * 0.18f
                if (daylightLift > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = daylightLift)),
                    )
                }
            }

            // The celestial bodies are light sources: drawing them above the
            // time-of-day washes keeps the sun's crepuscular wedge vivid against
            // the sky instead of being flattened by the daylight lift.
            backgroundLayer?.let { celestialLayer ->
                Box(Modifier.fillMaxSize().graphicsLayer {
                    // Match the artwork's crop-space zoom and parallax so the
                    // celestial anchor and skyline never drift apart.
                    val pageOffset = backgroundPageOffset().coerceIn(-1f, 1f)
                    val restingMotion = ambientMotion.value * focusedMotionStrength
                    val imageScale = backgroundBaseScale + restingMotion * .006f
                    val requestedTranslationX = backgroundHorizontalBias * size.width - pageOffset * 18.dp.toPx()
                    val coveredShift = ((size.width * (imageScale - 1f) / 2f) - 1.dp.toPx()).coerceAtLeast(0f)
                    scaleX = imageScale
                    scaleY = imageScale
                    translationX = requestedTranslationX.coerceIn(-coveredShift, coveredShift)
                    translationY = boundedArtworkParallax(
                        restingMotion * 4.dp.toPx(), size.height, imageScale, 1.dp.toPx(),
                    )
                }) { celestialLayer() }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val restingLight = ((ambientMotion.value + 1f) * 0.5f) * focusedMotionStrength
                        alpha = (wallpaperTintAlpha + (restingLight * 0.03f)).coerceIn(0f, 1f)
                    }
                    .background(wallpaperTintBrush),
            )

            if (animateScene && animateWater && (backgroundBitmap != null || backgroundPainterRes != null)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            clipRect(top = size.height * 0.77f) {
                                this@drawWithContent.drawContent()
                            }
                        },
                ) {
                    val waterImageModifier = Modifier
                        .fillMaxSize()
                        .blur(
                            if (isExpanded && expandedBlurStartFraction != null && !disableExpandedArtworkBlur) {
                                5.dp
                            } else {
                                expandedArtworkBlur
                            },
                        )
                        .graphicsLayer {
                            val phase = waterPhase.value * (Math.PI * 2.0).toFloat()
                            val pageOffset = backgroundPageOffset().coerceIn(-1f, 1f)
                            val restingMotion = ambientMotion.value * focusedMotionStrength
                            val imageScale = backgroundBaseScale + (restingMotion * 0.006f)
                            val requestedTranslationX =
                                (backgroundHorizontalBias * size.width) - pageOffset * 18.dp.toPx()
                            val maxCoveredHorizontalShift = (
                                (size.width * (imageScale - 1f) / 2f) - 1.dp.toPx()
                                ).coerceAtLeast(0f)
                            scaleX = imageScale + 0.006f
                            scaleY = imageScale + 0.002f
                            translationX = requestedTranslationX.coerceIn(
                                -maxCoveredHorizontalShift,
                                maxCoveredHorizontalShift,
                            ) + sin(phase) * 2.5.dp.toPx()
                            translationY = restingMotion * 4.dp.toPx() +
                                kotlin.math.cos(phase * 1.35f) * 1.25.dp.toPx()
                            alpha = 0.32f
                        }
                    if (backgroundBitmap != null) {
                        Image(
                            bitmap = backgroundBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = waterImageModifier,
                        )
                    } else if (backgroundPainterRes != null) {
                        Image(
                            painter = composePainterResource(backgroundPainterRes),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = waterImageModifier,
                        )
                    }
                }
            }

            groundPainterRes?.let { groundRes ->
                Crossfade(
                    targetState = groundRes,
                    animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                    label = "insightGroundCrossfade",
                    modifier = Modifier.fillMaxSize(),
                ) { resolvedGroundRes ->
                    Image(
                        painter = composePainterResource(resolvedGroundRes),
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        alignment = Alignment.BottomCenter,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(expandedArtworkBlur)
                            .graphicsLayer {
                                val pageOffset = backgroundPageOffset().coerceIn(-1f, 1f)
                                translationX = -pageOffset * 3.dp.toPx()
                                compositingStrategy = CompositingStrategy.Offscreen
                            }
                            .drawWithContent {
                                drawContent()
                                // The generated courtyard contains more distant
                                // floor than the card needs. Mask its upper area so
                                // it remains a floor beneath the architecture instead
                                // of becoming a wall-like backdrop behind the mosque.
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0f to Color.Transparent,
                                            groundFadeStartFraction to Color.Transparent,
                                            (groundFadeStartFraction + 0.07f)
                                                .coerceAtMost(1f) to Color.White,
                                            1f to Color.White,
                                        ),
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    )
                }
            }

            foregroundPainterRes?.let { foregroundRes ->
                Crossfade(
                    targetState = foregroundRes,
                    animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                    label = "insightForegroundCrossfade",
                    modifier = Modifier.fillMaxSize(),
                ) { resolvedForegroundRes ->
                    Image(
                        painter = composePainterResource(resolvedForegroundRes),
                        contentDescription = null,
                        contentScale = foregroundContentScale,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(expandedArtworkBlur)
                            .graphicsLayer {
                                if (foregroundFadeOnExpand) alpha = 1f - expansionProgress
                                // The subject remains materially stable while the
                                // independently controlled environment breathes.
                                // A smaller movement preserves depth without making
                                // the object appear to float over its background.
                                val pageOffset = backgroundPageOffset().coerceIn(-1f, 1f)
                                val restingMotion = ambientMotion.value * focusedMotionStrength
                                val foregroundScale = (1.025f * foregroundBaseScale) +
                                    (restingMotion * 0.002f)
                                scaleX = foregroundScale
                                scaleY = foregroundScale
                                translationX = (-pageOffset * 6.dp.toPx()) +
                                    (restingMotion * 1.5.dp.toPx()) +
                                    (size.width * foregroundOffsetFraction.x)
                                translationY = (restingMotion * 1.dp.toPx()) +
                                    (size.height * foregroundOffsetFraction.y)
                            },
                    )
                }
            }

            foregroundOverlayPainterRes?.let { overlayRes ->
                Image(
                    painter = composePainterResource(overlayRes),
                    contentDescription = null,
                    contentScale = foregroundContentScale,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pageOffset = backgroundPageOffset().coerceIn(-1f, 1f)
                            val restingMotion = ambientMotion.value * focusedMotionStrength
                            scaleX = 1.025f + (restingMotion * 0.002f)
                            scaleY = 1.025f + (restingMotion * 0.002f)
                            translationX = (-pageOffset * 6.dp.toPx()) +
                                (restingMotion * 1.5.dp.toPx())
                            translationY = restingMotion * 1.dp.toPx()
                        },
                )
            }

            if (animatedForegroundSceneDarkness > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = animatedForegroundSceneDarkness)),
                )
            }

            if (lightHomeArtwork && !isExpanded) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                    0f to Color.White.copy(alpha = .42f),
                    .44f to Color.White.copy(alpha = .08f),
                    1f to Color.Transparent,
                )))
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Transparent,
                                (if (hasPrayerContext) 0.32f else 0.50f) to Color.Transparent,
                                (if (hasPrayerContext) 0.56f else 0.72f) to
                                    Color(0xFF241D19).copy(alpha = 0.12f),
                                1f to Color(0xFF241D19).copy(
                                    alpha = if (isExpanded) {
                                        if (hasPrayerContext) 0.86f else 0.74f
                                    } else if (hasPrayerContext) {
                                        0.78f
                                    } else {
                                        0.66f
                                    },
                                ),
                            ),
                        ),
                    ),
            )

            if (isExpanded) {
                // Reading needs stronger contrast across the whole passage, not
                // just the lower gradient. Keep the closed Home cover untouched.
                Box(Modifier.fillMaxSize().background(Color.Black.copy(
                    alpha = if (readingSurahIndex != null) .68f else .50f,
                )))
            }

            val isReadingHeader = readingSurahIndex != null && onReadingPlayPause != null
            val useCompactReadingHeader = isReadingHeader &&
                (compactProgress >= 0.08f || maxWidth < 240.dp)
            val displayLabel = if (useCompactReadingHeader) {
                if (preferAudioAction) "Listen" else "Reading"
            } else {
                label
            }
            val showHeaderActions = compactProgress < 0.5f &&
                (onClick != null || onReadingPlayPause != null || directionalHintBearing != null || onPrayerUndo != null)

            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .graphicsLayer {
                        if (onHeaderActionContent != null) {
                            alpha = expandedHeaderLabelVisibility(backgroundPageOffset())
                        }
                    }
                    .onSizeChanged { headerRowHeight = with(density) { it.height.toDp() } }
                    .padding(
                        start = tagInset,
                        end = if (fluidFullBleed) lerp(tagInset.value, 12f, actionPlacement).dp else tagInset,
                        top = tagTopInset,
                        bottom = if (editorialExpanded && isReadingHeader) 0.dp else tagInset,
                    )
                    .padding(end = when {
                        fluidFullBleed -> (48f * actionPlacement).dp // Make room before the close action splits off.
                        editorialExpanded -> 52.dp
                        else -> 0.dp
                    }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // This tag sits in the top strip, above where the scrim gradient
                // starts, so it floats on the raw photo. Theme on-surface colors
                // have no surface to sit on there; match the header actions to
                // the right instead — dark scrim pill, white label.
                Surface(
                    onClick = if (editorialExpanded && readerChrome.hidden) {
                        readerChrome::showControls
                    } else {
                        onClick ?: {}
                    },
                    shape = CircleShape,
                    // All expanded Home headings start at the same inset. Keep
                    // the pill only for the compact label or Show controls.
                    color = if (engravedHomeHeader && !readerChrome.hidden) {
                        Color.Transparent
                    } else {
                        Color.Black.copy(alpha = if (editorialExpanded) 0.52f else 0.34f)
                    },
                    shadowElevation = 0.dp,
                    // TextButton, which this replaced, applied these minimums and
                    // this content padding. Keep them so the pill holds its old
                    // size and stays aligned with the 40dp actions to the right.
                    modifier = Modifier.defaultMinSize(minWidth = 58.dp, minHeight = 40.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        if (engravedHomeHeader && !readerChrome.hidden) {
                            // Keep expanded insight headings consistent with the Home greeting.
                            HomeHeaderGreeting(
                                text = displayLabel,
                                color = Color.White,
                                onDarkArtwork = true,
                            )
                        } else {
                            Text(
                                text = if (editorialExpanded && readerChrome.hidden) "Show controls" else displayLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = labelFontSize,
                                    letterSpacing = 0.sp,
                                ),
                                color = Color.White,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (showHeaderActions) {
                    Spacer(modifier = Modifier.weight(1f))
                    Row(
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = 1f - chromeProgress
                                translationY = -12.dp.toPx() * chromeProgress
                            }
                            .onGloballyPositioned { coordinates ->
                                onHeaderActionTopInWindowPx?.invoke(coordinates.positionInWindow().y)
                            },
                        horizontalArrangement = Arrangement.spacedBy(if (isReadingHeader) 4.dp else 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (undoPrayerName != null && onPrayerUndo != null) {
                            Surface(
                                onClick = onPrayerUndo,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                shadowElevation = 0.dp,
                                modifier = Modifier.semantics {
                                    liveRegion = LiveRegionMode.Polite
                                    contentDescription = "$undoPrayerName changed. Undo"
                                },
                            ) {
                                Text(
                                    text = "Undo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                )
                            }
                        }

                        val readerAction: ExpandedHeaderAction = {
                        if (readingSurahIndex != null && onReadingPlayPause != null) {
                            val isCurrentReading = readingPlayback.surahIndex == readingSurahIndex
                            AppActionButton(
                                onClick = if (readingPlayback.error != null) {
                                    onReadingRetry ?: onReadingPlayPause
                                } else {
                                    onReadingPlayPause
                                },
                                showSurround = !sharedActionSurround,
                                enabled = headerActionsSettled,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    when {
                                        readingPlayback.isDownloading && isCurrentReading -> {
                                            CircularProgressIndicator(
                                                progress = { readingPlayback.downloadProgress.coerceIn(0.02f, 1f) },
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }

                                        readingPlayback.isLoading && isCurrentReading -> {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }

                                        readingPlayback.error != null && isCurrentReading -> {
                                            HeaderActionIcon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = "Retry daily Surah audio",
                                                tint = Color.White,
                                                morphProgress = actionMorphProgress,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }

                                        readingPlayback.isPlaying && isCurrentReading -> {
                                            HeaderActionIcon(
                                                imageVector = Icons.Default.Pause,
                                                contentDescription = "Pause daily Surah",
                                                tint = Color.White,
                                                morphProgress = actionMorphProgress,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }

                                        else -> {
                                            HeaderActionIcon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "Listen to daily Surah",
                                                tint = Color.White,
                                                morphProgress = actionMorphProgress,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (directionalHintBearing != null) {
                            AppActionButton(
                                onClick = onClick ?: {},
                                showSurround = !sharedActionSurround,
                                enabled = headerActionsSettled,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    HeaderActionIcon(
                                        imageVector = Icons.Default.Navigation,
                                        contentDescription = if (deviceHeadingDegrees != null) {
                                            "Live Qibla direction"
                                        } else {
                                            "Bearing $directionalHintBearing degrees from north"
                                        },
                                        tint = Color.White,
                                        morphProgress = actionMorphProgress,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .rotate(animatedDirectionalRotation),
                                    )
                                }
                            }
                            // The reading card itself is the standard "Read" target. Keeping
                            // a second text button here crowded the header and wrapped during
                            // pull-to-sync, so reading exposes only its distinct Play action.
                        } else if (onClick != null && !isReadingHeader) {
                            AppActionButton(
                                onClick = onClick,
                                showSurround = !sharedActionSurround,
                                enabled = headerActionsSettled,
                            ) {
                                HeaderActionIcon(
                                    imageVector = actionIcon ?: Icons.Default.ChevronRight,
                                    contentDescription = actionDescription ?: actionLabel ?: label,
                                    tint = Color.White,
                                    morphProgress = actionMorphProgress,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        }
                        val latestReaderAction by rememberUpdatedState(readerAction)
                        val hostedAction = remember { movableContentOf { latestReaderAction() } }
                        DisposableEffect(onHeaderActionContent, hostedAction) {
                            onHeaderActionContent?.invoke(hostedAction)
                            onDispose { onHeaderActionContent?.invoke(null) }
                        }
                        if (onHeaderActionContent != null) {
                            Spacer(Modifier.size(48.dp))
                        } else {
                            readerAction()
                        }
                    }
                }
            }

            val stageContent: @Composable () -> Unit = {
                if (isExpanded && expandedLeadingContent != null) {
                    Box(
                        modifier = Modifier
                            .requiredWidth(
                                cardMaxWidth - (titleHorizontalPadding * 2) +
                                    (if (editorialExpanded) 0.dp else expandedContentHorizontalBleed * 2),
                            )
                            .fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Editorial content sits directly over the artwork. Keep the
                        // same inset as its metadata rather than nesting another card.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (editorialExpanded) Modifier else Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.Black.copy(alpha = 0.14f))
                                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
                                        .padding(1.dp),
                                ),
                        ) {
                            expandedLeadingContent()
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.fillMaxSize())
                }
            }
            val metadataContent: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            if (!isExpanded) {
                                onCompactContentHeightChange(
                                    with(density) { size.height.toDp() },
                                )
                            }
                        },
                    verticalArrangement = Arrangement.spacedBy(contentSpacing),
                ) {
                if (prayerRecap.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        prayerRecap.forEach { prayer ->
                            Box(
                                modifier = Modifier
                                    // Each item is exactly the circle's width; the Row's
                                    // SpaceBetween then distributes the five circles with
                                    // EQUAL gaps, flush-left (F) to flush-right (Isha), so
                                    // F lines up with the "X prayers complete" text below.
                                    // The prayer name label overflows this width centered
                                    // (wrapContentWidth below) so it never shifts spacing.
                                    // Size tracks recapIndicatorSize so it shrinks with the
                                    // card instead of overflowing like the old fixed slots.
                                    .width(recapIndicatorSize)
                                    .height(42.dp)
                                    .semantics {
                                        contentDescription = when {
                                            prayer.isPrayed ->
                                                "${prayer.name} completed. Tap to unmark"
                                            prayer.isAvailable ->
                                                "${prayer.name} not completed. Tap to mark"
                                            else ->
                                                "${prayer.name} prayer time has not arrived"
                                        }
                                        selected = prayer.isPrayed
                                    }
                                    .then(
                                        if (
                                            onPrayerToggle != null &&
                                            (prayer.isAvailable || prayer.isPrayed)
                                        ) {
                                            Modifier.clickable { onPrayerToggle(prayer.name) }
                                        } else {
                                            Modifier
                                        },
                                    ),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Column(
                                    modifier = Modifier.wrapContentWidth(unbounded = true),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(recapIndicatorSize)
                                            .background(
                                                color = when {
                                                    prayer.isPrayed -> MaterialTheme.colorScheme.primary
                                                    prayer.isAvailable -> Color.Black.copy(alpha = 0.28f)
                                                    else -> Color.Black.copy(alpha = 0.14f)
                                                },
                                                shape = CircleShape,
                                            )
                                            .border(
                                                width = 1.dp,
                                                color = when {
                                                    prayer.isPrayed ->
                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                                                    prayer.isAvailable -> Color.White.copy(alpha = 0.48f)
                                                    else -> Color.White.copy(alpha = 0.24f)
                                                },
                                                shape = CircleShape,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (prayer.isPrayed) "✓" else prayer.initial,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = recapFontSize,
                                                lineHeight = recapFontSize,
                                                platformStyle = PlatformTextStyle(
                                                    includeFontPadding = false,
                                                ),
                                            ),
                                            color = when {
                                                prayer.isPrayed -> MaterialTheme.colorScheme.onPrimary
                                                prayer.isAvailable -> Color.White.copy(alpha = 0.78f)
                                                else -> Color.White.copy(alpha = 0.38f)
                                            },
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                    }
                                    Text(
                                        text = prayer.name,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = (8.5f - (1.5f * compactProgress)).sp,
                                            lineHeight = (9.5f - compactProgress).sp,
                                            letterSpacing = 0.sp,
                                            platformStyle = PlatformTextStyle(
                                                includeFontPadding = false,
                                            ),
                                        ),
                                        color = Color.White.copy(
                                            alpha = if (prayer.isAvailable || prayer.isPrayed) {
                                                0.72f
                                            } else {
                                                0.40f
                                            },
                                        ),
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                title.takeIf { it.isNotBlank() }?.let { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = titleFontSize,
                            lineHeight = titleLineHeight,
                            letterSpacing = (-0.2).sp,
                        ),
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                        maxLines = if (editorialExpanded) Int.MAX_VALUE else if (hasPrayerContext) 2 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                supportingText?.takeIf { it.isNotBlank() }?.let { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = supportingFontSize,
                            lineHeight = supportingLineHeight,
                            letterSpacing = 0.sp,
                        ),
                        color = Color.White.copy(alpha = 0.88f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = if (editorialExpanded) Int.MAX_VALUE else if (isExpanded) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                timelineProgress?.let { progress ->
                    // Material 3 Expressive linear indicator: rounded caps on both the
                    // active segment and the track, separated by gapSize, with the stop
                    // indicator at the end. Previously a hand-rolled track and fill —
                    // square-ended, no gap — which predates gapSize landing in Material3.
                    // The home-screen widget draws the same shape from primitives, since
                    // RemoteViews cannot host this component.
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = heroAccent.copy(alpha = 0.92f),
                        trackColor = Color.White.copy(alpha = 0.22f),
                        strokeCap = StrokeCap.Round,
                        gapSize = 4.dp,
                    )
                }

                statusText?.takeIf { it.isNotBlank() }?.let { text ->
                    val statusDetail = text
                        .substringAfter('•', text)
                        .removePrefix("Next")
                        .trimStart(' ', '·', '•')
                    val nextPrayerName = statusDetail.substringBefore(" in ").trim()
                    val nextPrayerCountdown = statusDetail
                        .substringAfter(" in ", missingDelimiterValue = "")
                        .trim()
                    val forecastVisuals = prayerWeatherVisuals(statusMetaText)
                    var forecastVisualIndex by remember(statusMetaText) {
                        mutableIntStateOf(0)
                    }
                    LaunchedEffect(forecastVisuals) {
                        forecastVisualIndex = 0
                        if (forecastVisuals.size > 1) {
                            while (true) {
                                delay(4_500L)
                                forecastVisualIndex =
                                    (forecastVisualIndex + 1) % forecastVisuals.size
                            }
                        }
                    }
                    val forecastVisual = forecastVisuals.getOrNull(forecastVisualIndex)
                    val forecastLevel = forecastVisual?.let { visual ->
                        prayerWeatherThresholdLevel(
                            summary = statusMetaText,
                            thresholds = weatherThresholds,
                            visual = visual,
                        )
                    }
                    val displayedForecastMetrics = forecastVisual?.let { visual ->
                        formatPrayerForecastMetric(statusMetaText, visual)
                    }
                    val forecastPresentation = if (
                        forecastVisual != null &&
                        forecastLevel != null &&
                        displayedForecastMetrics != null
                    ) {
                        Triple(forecastVisual, forecastLevel, displayedForecastMetrics)
                    } else {
                        null
                    }
                    // A card sized for a short viewport leaves the metric column
                    // about 39dp, and "55%" behind a 16dp icon needs 44dp, so the
                    // value alone was clipping to "5...". Shift a little of the
                    // row to the metric and trim its icon at that size.
                    val narrowFooter = cardMaxWidth < 200.dp
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column(
                            // The forecast metric ("33°C", "60%") must fit next to
                            // its weather icon without ellipsizing; give the metric
                            // column a larger share of a short footer than the raw
                            // half-width intuition suggests.
                            modifier = Modifier.weight(if (narrowFooter) 1.30f else 1.40f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Next Prayer",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = (11f - compactProgress).sp,
                                    lineHeight = (13f - compactProgress).sp,
                                    letterSpacing = 0.7.sp,
                                ),
                                color = heroAccent,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(
                                        SpanStyle(
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    ) {
                                        append(nextPrayerName)
                                    }
                                    if (nextPrayerCountdown.isNotBlank()) {
                                        withStyle(
                                            SpanStyle(
                                                color = Color.White.copy(alpha = 0.82f),
                                                fontWeight = FontWeight.Medium,
                                            ),
                                        ) {
                                            append(" in ")
                                        }
                                        withStyle(
                                            SpanStyle(
                                                color = heroAccent,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                        ) {
                                            append(nextPrayerCountdown)
                                        }
                                    }
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = if (cardMaxWidth < 240.dp) {
                                        13.25.sp
                                    } else {
                                        (15.5f - (2.5f * compactProgress)).sp
                                    },
                                    lineHeight = (19f - (2f * compactProgress)).sp,
                                    letterSpacing = 0.sp,
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (forecastPresentation != null) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height((footerLineHeight.value + 9f).dp)
                                    .background(
                                        brush = Brush.verticalGradient(
                                            0f to Color.Transparent,
                                            0.22f to Color.White.copy(alpha = 0.10f),
                                            0.5f to Color.White.copy(alpha = 0.38f),
                                            0.78f to Color.White.copy(alpha = 0.10f),
                                            1f to Color.Transparent,
                                        ),
                                        shape = RoundedCornerShape(50),
                                    ),
                            )
                            Column(
                                modifier = Modifier.weight(if (narrowFooter) 0.70f else 0.60f),
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = "Forecast",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = (9.5f - (0.5f * compactProgress)).sp,
                                        lineHeight = (12f - compactProgress).sp,
                                        letterSpacing = 0.3.sp,
                                    ),
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                                AnimatedContent(
                                    targetState = forecastPresentation,
                                    transitionSpec = {
                                        // Use the same compact fade-and-scale morph as the
                                        // prayer-tile notification/weather icon.
                                        (
                                            fadeIn(tween(220)) + scaleIn(
                                                initialScale = 0.72f,
                                                animationSpec = tween(
                                                    260,
                                                    easing = FastOutSlowInEasing,
                                                ),
                                            )
                                            ) togetherWith
                                            (
                                                fadeOut(tween(150)) + scaleOut(
                                                    targetScale = 0.78f,
                                                    animationSpec = tween(190),
                                                )
                                                )
                                    },
                                    contentAlignment = Alignment.CenterEnd,
                                    // A stable slot prevents the next-prayer column
                                    // from moving as values of different widths fade.
                                    modifier = Modifier.fillMaxWidth(),
                                    label = "prayerNowForecastMorph",
                                ) { (visual, level, metric) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(
                                            space = 2.dp,
                                            alignment = Alignment.End,
                                        ),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AnimatedPrayerWeatherIcon(
                                            visual = visual,
                                            level = level,
                                            preferFlat = true,
                                            animationSpeed = 1f,
                                            paletteColorOverride = heroAccent,
                                            // Humidity's authored flat artwork uses dark
                                            // source layers. A hue-only filter preserves
                                            // that darkness and loses the glyph against
                                            // Prayer Now's night scrim; thermometer/rain
                                            // retain their authored shading normally.
                                            useSolidTint = visual == PrayerWeatherVisual.Humidity,
                                            // On the compact card the metric needs every
                                            // point of width it can get to show "33°C"
                                            // instead of "3…".
                                            modifier = Modifier.size(if (narrowFooter) 15.dp else 20.dp),
                                        )
                                        Text(
                                            text = metric,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = (12.5f - compactProgress).sp,
                                                lineHeight = (14f - compactProgress).sp,
                                                letterSpacing = 0.sp,
                                            ),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                footerText
                    ?.takeIf {
                        it.isNotBlank() &&
                            // The recap explanation is optional context. Reclaim its
                            // line while pull-to-sync compacts Today's Salah, keeping
                            // the prayer indicators and remaining-count legible.
                            !(prayerRecap.isNotEmpty() && compactProgress >= 0.08f)
                    }
                    ?.let { text ->
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = footerFontSize,
                                lineHeight = footerLineHeight,
                                letterSpacing = 0.sp,
                            ),
                            color = Color.White.copy(alpha = 0.78f),
                            fontWeight = FontWeight.Medium,
                            maxLines = if (editorialExpanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (editorialExpanded) {
                InsightContentLayout(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (expandedContentEntrance.value < 0.999f) {
                                Modifier.graphicsLayer {
                                    val reveal = expandedContentEntrance.value.coerceIn(0f, 1f)
                                    alpha = reveal
                                    translationY = (1f - reveal) * InsightMotion.EntranceOffset.toPx()
                                }
                            } else Modifier,
                        )
                        .padding(
                            start = titleHorizontalPadding,
                            end = titleHorizontalPadding,
                            // The label/action row follows the status-bar inset.
                            // Anchor the reader below that actual row as well as
                            // its normal editorial offset on every screen size.
                            top = if (isReadingHeader) {
                                val controlsBottom = maxOf(headerRowHeight, tagTopInset + 40.dp)
                                lerp((controlsBottom + 12.dp).value,
                                    (tagTopInset + 48.dp).value, chromeProgress).dp
                            } else {
                                maxOf(if (prayerRecap.isNotEmpty()) 88.dp else 64.dp,
                                    tagTopInset + 56.dp) - 16.dp * chromeProgress
                            },
                            bottom = if (engravedHomeHeader) contentBottomInset else
                                (24f - 16f * chromeProgress).dp,
                        ),
                    spacing = 12.dp,
                    minimumStageHeight = minimumExpandedContentHeight,
                    onPreferredHeightChange = { height ->
                        onPreferredHeightChange(height + 88.dp)
                    },
                    readerChrome = readerChrome,
                    chromeProgress = chromeProgress,
                    stage = stageContent,
                    metadata = metadataContent,
                )
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxSize()
                        // A scrolling descendant inside a persistent alpha layer
                        // flickers on Samsung's hardware renderer. Keep the layer
                        // only for the independent entrance tween, then remove it
                        // at 100% so scrolling remains layer-free.
                        .then(
                            if (isExpanded) {
                                if (expandedContentEntrance.value < 0.999f) {
                                    Modifier.graphicsLayer {
                                        val reveal = expandedContentEntrance.value.coerceIn(0f, 1f)
                                        alpha = reveal
                                        translationY = (1f - reveal) * 10.dp.toPx()
                                    }
                                } else {
                                    Modifier
                                }
                            } else {
                                Modifier.graphicsLayer {
                                    alpha = bottomContentReveal
                                    translationY = (1f - bottomContentReveal) * 12.dp.toPx()
                                }
                            },
                        )
                        .padding(
                            start = titleHorizontalPadding,
                            end = titleHorizontalPadding,
                            // The visual grip is small; keep only compact breathing
                            // room while its larger touch target overlays the corner.
                            bottom = if (engravedHomeHeader) contentBottomInset else titleBottomPadding + 8.dp,
                        )
                        // A measured header zone keeps every expanded payload out
                        // of the top controls. The weighted middle absorbs banner
                        // compression; the metadata below retains natural height.
                        .padding(top = tagInset + if (isExpanded) 50.dp else 44.dp),
                    verticalArrangement = Arrangement.spacedBy(contentSpacing),
                ) {
                    Box(Modifier.weight(1f), propagateMinConstraints = true) {
                        stageContent()
                    }
                    metadataContent()
                }
            }
        }
    }
}

internal fun expandedInsightContentBottomInset(
    fullBleed: Boolean,
    navigationHidden: Boolean,
    systemBottomInset: Dp,
    cardBottomInWindowPx: Float = Float.NaN,
    navigationTopInWindowPx: Float? = null,
    density: Float = 1f,
): Dp = if (fullBleed) {
    if (!navigationHidden && cardBottomInWindowPx.isFinite() &&
        navigationTopInWindowPx != null && navigationTopInWindowPx.isFinite() && density > 0f
    ) {
        ((cardBottomInWindowPx - navigationTopInWindowPx).coerceAtLeast(0f) / density).dp + 12.dp
    } else {
        systemBottomInset + if (navigationHidden) 12.dp else 76.dp
    }
} else {
    0.dp
}

private fun Int.toArabicIndic(): String = toString().map { c ->
    when (c) {
        '0' -> '٠'
        '1' -> '١'
        '2' -> '٢'
        '3' -> '٣'
        '4' -> '٤'
        '5' -> '٥'
        '6' -> '٦'
        '7' -> '٧'
        '8' -> '٨'
        '9' -> '٩'
        else -> c
    }
}.joinToString("")

/**
 * The Quran tile's enlarged reading stage: the daily surah's opening ayahs
 * rendered in the reader's selected mushaf font, revealing line by line above
 * the card's title. Only ever composed while the tile is enlarged.
 */
@Composable
private fun QuranReadingExpandedStage(
    surah: Surah,
    playback: DailyReadingPlaybackState,
) {
    val context = LocalContext.current
    val arabicFontFamily = remember(context) {
        val selectedFont = context
            .getSharedPreferences("quran_prefs", Context.MODE_PRIVATE)
            .getString("arabic_font", "indopak_script")
            ?: "pdms_saleem"
        when (selectedFont) {
            "noor_e_hidayat" -> QuranFonts.NoorEHidayat
            "thabit" -> QuranFonts.Thabit
            "uthmani_script" -> QuranFonts.UthmanicScript
            "indopak_script" -> QuranFonts.IndoPakScript
            else -> QuranFonts.PDMSSaleem
        }
    }
    val repository = remember(context) { QuranRepository(context) }
    var openingAyahs by remember(surah.number) { mutableStateOf<List<Ayah>>(emptyList()) }
    LaunchedEffect(surah.number) {
        openingAyahs = runCatching {
            val resolved = repository.getSurahByNumber(surah.number)
                ?: return@runCatching emptyList()
            repository.getAyahsBySurahOnce(resolved.id).take(3)
        }.getOrDefault(emptyList())
    }
    val isThisSurahPlaying = playback.isPlaying && playback.surahIndex == surah.number - 1

    // Keep a paused reading static; the decorative glow only runs with playback.
    val bismillahGlow = if (isThisSurahPlaying) {
        val glow by rememberInfiniteTransition(label = "quranStageGlow")
        .animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "quranStageGlowPhase",
        )
        glow
    } else .35f

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (surah.number != 1 && surah.number != 9) {
            Text(
                text = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = arabicFontFamily,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    letterSpacing = 0.sp,
                ),
                color = Color.White.copy(alpha = 0.78f + (0.22f * bismillahGlow)),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        openingAyahs.forEachIndexed { index, ayah ->
            val entrance = remember { Animatable(0f) }
            LaunchedEffect(ayah.id) {
                delay(160L + (index * 150L))
                entrance.animateTo(
                    1f,
                    tween(durationMillis = 480, easing = FastOutSlowInEasing),
                )
            }
            Text(
                text = ayah.text.trim(),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = arabicFontFamily,
                    fontSize = 17.sp,
                    lineHeight = 30.sp,
                    letterSpacing = 0.sp,
                ),
                color = Color.White.copy(alpha = 0.95f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = entrance.value
                        translationY = (1f - entrance.value) * 16.dp.toPx()
                    },
            )
        }
        if (openingAyahs.isEmpty()) {
            // The database read is one short hop; park the space so the title
            // does not shift when the ayahs land.
            Spacer(modifier = Modifier.height(76.dp))
        }
        if (isThisSurahPlaying) {
            NowPlayingEqualizerRow()
        } else {
            Text(
                text = "Tap to keep reading ${surah.nameEnglish}",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.4.sp),
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NowPlayingEqualizerRow() {
    val phase by rememberInfiniteTransition(label = "quranStageEqualizer")
        .animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 620, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "quranStageEqualizerPhase",
        )
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.graphicsLayer { alpha = 0.96f },
    ) {
        repeat(3) { bar ->
            val offset = (bar * 0.33f) + (phase * 0.33f)
            val wave = 0.5f + (0.5f * kotlin.math.sin((offset * 2f * Math.PI).toFloat()))
            Box(
                modifier = Modifier
                    .size(width = 3.dp, height = (5f + (6f * wave)).dp)
                    .background(color = HomeReferenceGold, shape = RoundedCornerShape(2.dp)),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "Now playing",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.4.sp),
            color = HomeReferenceGold.copy(alpha = 0.92f),
            maxLines = 1,
        )
    }
}

/**
 * The Prayer Now tile's enlarged stage: a live countdown ring that fills with
 * the same window progress the card's linear indicator tracks, floating over
 * the poster scene. Only composed while the tile is enlarged.
 */
@Composable
private fun PrayerNowExpandedStage(
    prayerName: String,
    countdownText: String,
    windowProgress: Float,
) {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(windowProgress) {
        delay(240)
        sweep.animateTo(
            windowProgress.coerceIn(0.02f, 1f),
            tween(durationMillis = 760, easing = FastOutSlowInEasing),
        )
    }
    val pulsePhase by rememberInfiniteTransition(label = "prayerStagePulse")
        .animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "prayerStagePulsePhase",
        )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(96.dp)) {
                val stroke = 5.dp.toPx()
                val inset = stroke / 2 + 1.dp.toPx()
                val arcSize = Size(size.width - (inset * 2), size.height - (inset * 2))
                val topLeft = Offset(inset, inset)
                drawArc(
                    color = Color.White.copy(alpha = 0.20f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        0f to HomeReferenceGold.copy(alpha = 0.55f),
                        0.5f to HomeReferenceGold,
                        1f to Color.White.copy(alpha = 0.9f),
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * sweep.value,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                // A glowing dot rides the progress head.
                val angle = Math.toRadians((sweep.value * 360f - 90f).toDouble())
                val radius = arcSize.minDimension / 2
                val center = Offset(
                    x = size.width / 2 + (radius * Math.cos(angle)).toFloat(),
                    y = size.height / 2 + (radius * Math.sin(angle)).toFloat(),
                )
                drawCircle(
                    color = Color.White.copy(alpha = (0.30f + (0.14f * pulsePhase))),
                    radius = 7.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    color = HomeReferenceGold,
                    radius = 3.dp.toPx() * (1f + (0.18f * pulsePhase)),
                    center = center,
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = "NEXT PRAYER",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        letterSpacing = 1.4.sp,
                    ),
                    color = Color.White.copy(alpha = 0.66f),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = prayerName,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        lineHeight = 21.sp,
                        letterSpacing = 0.sp,
                    ),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                if (countdownText.isNotBlank()) {
                    Text(
                        text = countdownText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            letterSpacing = 0.sp,
                        ),
                        color = HomeReferenceGold.copy(alpha = 0.95f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * The Qibla tile's enlarged stage: a bearing dial whose needle sweeps to the
 * Qibla direction once the tile is enlarged, with a live indicator when the
 * device compass is feeding it. Only composed while the tile is enlarged.
 */
@Composable
private fun QiblaExpandedStage(
    bearing: Int?,
    deviceHeading: Float?,
) {
    val resolvedBearing = bearing ?: return
    val needle = remember { Animatable(0f) }
    LaunchedEffect(resolvedBearing) {
        delay(260)
        needle.animateTo(
            resolvedBearing.toFloat(),
            tween(durationMillis = 900, easing = FastOutSlowInEasing),
        )
    }
    val livePulse by rememberInfiniteTransition(label = "qiblaStagePulse")
        .animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "qiblaStagePulsePhase",
        )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(118.dp)) {
                val radius = size.minDimension / 2
                val center = Offset(size.width / 2, size.height / 2)
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                // Twenty-four ticks; the cardinal points are longer and brighter.
                repeat(24) { tick ->
                    val angle = Math.toRadians((tick * 15f - 90f).toDouble())
                    val cardinal = tick % 6 == 0
                    val inner = radius - (if (cardinal) 12.dp.toPx() else 7.dp.toPx())
                    val outer = radius - 3.dp.toPx()
                    drawLine(
                        color = Color.White.copy(alpha = if (cardinal) 0.62f else 0.30f),
                        start = Offset(
                            x = center.x + (inner * Math.cos(angle)).toFloat(),
                            y = center.y + (inner * Math.sin(angle)).toFloat(),
                        ),
                        end = Offset(
                            x = center.x + (outer * Math.cos(angle)).toFloat(),
                            y = center.y + (outer * Math.sin(angle)).toFloat(),
                        ),
                        strokeWidth = (if (cardinal) 2.dp else 1.dp).toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                // The north pip anchors the dial.
                drawCircle(
                    color = HomeReferenceGold,
                    radius = 2.5.dp.toPx(),
                    center = Offset(center.x, center.y - radius + 14.dp.toPx()),
                )
                // The needle sweeps in from north to the Qibla bearing and
                // holds there, breathing while the compass is live.
                val needleAngle = Math.toRadians((needle.value - 90f).toDouble())
                val needleLength = radius - 16.dp.toPx()
                val tip = Offset(
                    x = center.x + (needleLength * Math.cos(needleAngle)).toFloat(),
                    y = center.y + (needleLength * Math.sin(needleAngle)).toFloat(),
                )
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.White.copy(alpha = 0.0f), Color.White),
                        start = center,
                        end = tip,
                    ),
                    start = center,
                    end = tip,
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                if (deviceHeading != null) {
                    drawCircle(
                        color = HomeReferenceGold.copy(alpha = 0.28f + (0.20f * livePulse)),
                        radius = (4f + (2.5f * livePulse)).dp.toPx(),
                        center = tip,
                    )
                }
                drawCircle(
                    color = HomeReferenceGold,
                    radius = 3.dp.toPx(),
                    center = tip,
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.9f),
                    radius = 2.dp.toPx(),
                    center = center,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$resolvedBearing°",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 21.sp,
                    lineHeight = 24.sp,
                    letterSpacing = 0.sp,
                ),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = qiblaCardinalDirection(resolvedBearing),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    letterSpacing = 0.sp,
                ),
                color = HomeReferenceGold.copy(alpha = 0.95f),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .background(
                        color = HomeReferenceGold.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
            if (deviceHeading != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.graphicsLayer { alpha = 0.8f + (0.2f * livePulse) },
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .background(
                                color = HomeReferenceGold,
                                shape = CircleShape,
                            )
                            .graphicsLayer {
                                scaleX = 1f + (0.35f * livePulse)
                                scaleY = 1f + (0.35f * livePulse)
                            },
                    )
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            letterSpacing = 1.1.sp,
                        ),
                        color = HomeReferenceGold.copy(alpha = 0.9f),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** A continuous, source-backed Surah reader embedded in the expanded insight. */
@Composable
private fun EditorialQuranReadingStage(
    surah: Surah,
    onOpenSurah: () -> Unit,
    playback: DailyReadingPlaybackState,
    compactProgress: Float,
    onPreferredHeightChange: (Dp) -> Unit = {},
) {
    val context = LocalContext.current
    val quranPrefs = remember(context) {
        context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE)
    }
    var quranPreferenceVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(quranPrefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (
                key == "quran_translation" || key == "show_translation" ||
                key == "arabic_font" || key == "arabic_font_size" || key == "show_tajweed" ||
                key == "text_alignment"
            ) {
                quranPreferenceVersion++
            }
        }
        quranPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { quranPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val translationCode = quranPrefs.getString("quran_translation", "en") ?: "en"
    val showTranslation = quranPrefs.getBoolean("show_translation", true)
    val showTajweed = quranPrefs.getBoolean("show_tajweed", false)
    val selectedArabicFont = quranPrefs.getString("arabic_font", "indopak_script") ?: "indopak_script"
    val textAlignment = quranPrefs.getString("text_alignment", "start") ?: "start"
    val preferredArabicFontSize = quranPrefs.getFloat("arabic_font_size", 41f).coerceIn(14f, 80f)
    val useIndoPakEdition = selectedArabicFont == "indopak_script" || selectedArabicFont == "pdms_saleem"
    val assetRepository = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            AudioDownloadHelperEntryPoint::class.java,
        ).assetRepository()
    }
    val repository = remember(context, assetRepository) {
        QuranRepository(context, assetRepository)
    }
    val tajweedRepository = remember(context, assetRepository) {
        com.starception.submission.feature.surah.tajweed.TajweedRepository(
            context.applicationContext,
            assetRepository,
        )
    }
    val arabicFontFamily = remember(context, quranPreferenceVersion) {
        when (selectedArabicFont) {
            "noor_e_hidayat" -> QuranFonts.NoorEHidayat
            "thabit" -> QuranFonts.Thabit
            "uthmani_script" -> QuranFonts.UthmanicScript
            "indopak_script" -> QuranFonts.IndoPakScript
            else -> QuranFonts.PDMSSaleem
        }
    }
    var sourceAyahs by remember(surah.number) { mutableStateOf<List<Ayah>>(emptyList()) }
    var ayahs by remember(surah.number) { mutableStateOf<List<Ayah>>(emptyList()) }
    var isLoadingAyahs by remember(surah.number) { mutableStateOf(true) }
    var translations by remember(surah.number) { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var tajweedAnnotations by remember(surah.number) {
        mutableStateOf<Map<Int, List<com.starception.submission.feature.surah.tajweed.TajweedAnnotation>>>(emptyMap())
    }
    LaunchedEffect(surah.number, showTajweed) {
        tajweedAnnotations = if (showTajweed) {
            runCatching { tajweedRepository.getAnnotationsForSurah(surah.number) }
                .getOrDefault(emptyMap())
        } else {
            emptyMap()
        }
    }
    LaunchedEffect(surah.number, translationCode, showTranslation, useIndoPakEdition) {
        isLoadingAyahs = true
        suspend fun openingAyahs(source: QuranRepository): List<Ayah> {
            val resolved = source.getSurahByNumber(surah.number) ?: return emptyList()
            return source.getAyahsBySurahOnce(resolved.id)
        }
        ayahs = runCatching { openingAyahs(repository) }.getOrDefault(emptyList())
        if (ayahs.isEmpty()) {
            // Self-heal an empty Room copy created before quran.db finished
            // downloading. The CDN source remains untouched; only Room's
            // managed copy is recreated.
            QuranDatabase.clearInstance(context)
            val freshRepository = QuranRepository(context, assetRepository)
            ayahs = runCatching { openingAyahs(freshRepository) }.getOrDefault(emptyList())
        }
        // Source databases may prepend the opening Bismillah to verse 1. It is
        // recited separately except in Al-Fatihah, and is absent in At-Tawbah.
        sourceAyahs = ayahs.map { ayah ->
            ayah.copy(text = removeBismillahIfNeeded(ayah.text, surah.number, ayah.numberInSurah))
        }
        val indoPakTexts = if (useIndoPakEdition) {
            withContext(Dispatchers.IO) {
                runCatching {
                    com.starception.submission.core.qurandatabase.IndoPakTextRepository
                        .getInstance(context).getSurahTexts(surah.number)
                }.getOrDefault(emptyMap())
            }
        } else {
            emptyMap()
        }
        ayahs = sourceAyahs.map { ayah ->
            val matchingText = indoPakTexts[ayah.numberInSurah] ?: return@map ayah
            ayah.copy(text = removeBismillahIfNeeded(matchingText, surah.number, ayah.numberInSurah))
        }
        translations = if (translationCode.isNotBlank() && translationCode != "ar") {
            runCatching {
                val translationRepository = QuranTranslationRepository(
                    context,
                    translationCode,
                    assetRepository,
                )
                // Translation databases can use different Surah IDs. Resolve the
                // selected database's Surah first, matching the details screen.
                val translatedSurah = translationRepository.getSurahByNumber(surah.number)
                translatedSurah
                    ?.let { translationRepository.getAyahsBySurahOnce(it.id) }
                    .orEmpty()
                    .associate { it.numberInSurah to it.text.trim() }
            }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }
        isLoadingAyahs = false
    }
    val editionTajweedAnnotations = remember(sourceAyahs, ayahs, tajweedAnnotations) {
        if (sourceAyahs == ayahs) tajweedAnnotations else {
            sourceAyahs.zip(ayahs).mapNotNull { (source, displayed) ->
                val rules = tajweedAnnotations[source.numberInSurah] ?: return@mapNotNull null
                source.numberInSurah to if (source.text == displayed.text) rules else {
                    com.starception.submission.feature.surah.tajweed.TajweedEditionMapper.remap(
                        sourceText = source.text,
                        targetText = displayed.text,
                        annotations = rules,
                    )
                }
            }.toMap()
        }
    }

    val isPlaying = playback.isPlaying && playback.surahIndex == surah.number - 1
    val compression = compactProgress.coerceIn(0f, 1f)
    var arabicFontScale by rememberTodayReadingZoom(quranPrefs)
    val applyPinchZoom: (Float) -> Unit = { zoomChange ->
        arabicFontScale = (arabicFontScale * zoomChange).coerceIn(0.75f, 3f)
    }
    // Keep translations paired with their verse. Arabic-only reading flows in
    // bounded passages so even long Surahs retain lazy text layout.
    val passages = remember(ayahs, translations) {
        ayahs.chunked(if (showTranslation && translations.values.any(String::isNotBlank)) 1 else 12)
    }
    val readingShadow = androidx.compose.ui.graphics.Shadow(
        color = Color.Black.copy(alpha = 0.8f),
        offset = Offset(0f, 2f),
        blurRadius = 6f,
    )
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val typesetFontSize = com.starception.submission.feature.surah.mushafReadingFontSize(preferredArabicFontSize * arabicFontScale)
        val arabicVerseStyle = MaterialTheme.typography.bodyMedium.copy(
            fontFamily = arabicFontFamily,
            fontSize = typesetFontSize.sp,
            // IndoPak and Uthmani diacritics extend beyond the glyph body.
            lineHeight = (typesetFontSize * 1.55f).sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.sp,
            textDirection = TextDirection.Rtl,
            shadow = readingShadow,
        )
        val blocks = passages.flatMap { passage ->
            val translation = translations[passage.first().numberInSurah]?.takeIf { showTranslation && it.isNotBlank() }
            listOfNotNull(
                InsightTextBlock(
                    passage.joinToString("  ") { "${it.text.trim()} ${it.numberInSurah.toArabicIndic()}" },
                    arabicVerseStyle,
                    16.dp,
                ),
                translation?.let {
                    InsightTextBlock(it, insightReadingTranslationStyle(compression), 8.dp)
                },
            )
        }
        val naturalHeight = insightTextHeight(blocks, maxWidth.coerceAtLeast(100.dp)) + 64.dp
        LaunchedEffect(naturalHeight, ayahs.isEmpty()) {
            if (ayahs.isNotEmpty()) onPreferredHeightChange(naturalHeight)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 0.dp, vertical = (4f - (2f * compression)).dp),
            verticalArrangement = Arrangement.spacedBy((6f - (2f * compression)).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.insightChromeVisibility(LocalInsightReaderChromeProgress.current)) {
                Row(
                    // The tile shell already supplies the shared horizontal
                    // margins used by Salah, Qibla and the other expanded tiles.
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                        Text(
                            text = surah.nameEnglish,
                            modifier = Modifier.weight(1f),
                            style = HomeTypography.section,
                            color = Color.White,
                            maxLines = 1,
                        )
                    Text(
                        text = when {
                            isPlaying -> "PLAYING"
                            isLoadingAyahs -> "LOADING"
                            ayahs.isEmpty() -> "TEXT UNAVAILABLE"
                            else -> "${surah.number} · ${ayahs.size} AYAT"
                        },
                        style = HomeTypography.eyebrow,
                        color = HomeReferenceGold.copy(alpha = 0.94f),
                        maxLines = 1,
                    )
                }
            }
            if (ayahs.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f)
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF0B1827).copy(alpha = .82f))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (isLoadingAyahs) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = HomeReferenceGold,
                                strokeWidth = 2.dp,
                            )
                        }
                        Text(
                            text = if (isLoadingAyahs) "Preparing today’s passage…" else "Quran text is unavailable",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        if (!isLoadingAyahs) {
                            Text(
                                text = "Open the Surah page to get the text.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = .72f),
                                textAlign = TextAlign.Center,
                            )
                            androidx.compose.material3.TextButton(onClick = onOpenSurah) {
                                Text("Open Surah", color = HomeReferenceGold)
                            }
                        }
                    }
                }
            } else TodayQuranMushaf(
                ayahs = ayahs,
                translations = translations,
                arabicFont = selectedArabicFont,
                arabicFontSize = preferredArabicFontSize * arabicFontScale,
                showTranslation = showTranslation,
                showTajweed = showTajweed,
                tajweedAnnotations = editionTajweedAnnotations,
                textAlignment = textAlignment,
                translationCode = translationCode,
                onOpenSurah = onOpenSurah,
                modifier = Modifier.fillMaxWidth().weight(1f),
                onPinchZoom = applyPinchZoom,
            )
        }
    }
}

/** Detect only two-finger scale changes; leave one-finger drags to the LazyColumn. */
private fun Modifier.detectPinchZoom(
    key: Any,
    onZoom: (Float) -> Unit,
): Modifier = pointerInput(key) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var previousSpan = 0f
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pointers = event.changes.filter { it.pressed }
            if (pointers.size >= 2) {
                val first = pointers[0].position
                val second = pointers[1].position
                val dx = second.x - first.x
                val dy = second.y - first.y
                val span = sqrt(dx * dx + dy * dy)
                if (previousSpan > 0f && span > 0f) onZoom(span / previousSpan)
                previousSpan = span
                pointers.forEach { it.consume() }
            } else {
                previousSpan = 0f
            }
        } while (event.changes.any { it.pressed })
    }
}

@Composable
private fun insightReadingTranslationStyle(compactProgress: Float): TextStyle {
    val compression = compactProgress.coerceIn(0f, 1f)
    return MaterialTheme.typography.bodyMedium.copy(
        fontSize = (16f - 1.5f * compression).sp,
        lineHeight = (24f - 2.5f * compression).sp,
        letterSpacing = 0.sp,
    )
}

/** Shared prose metrics for the expanded Hadith, translation and suggestion readers. */
@Composable
private fun insightReaderBodyStyle(compactProgress: Float): TextStyle =
    com.starception.submission.core.designsystem.component.insightReadingBodyStyle(compactProgress)

@Composable
private fun SalahHadithSectionLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            lineHeight = 16.sp,
            letterSpacing = 1.2.sp,
        ),
        color = HomeReferenceGold.copy(alpha = 0.94f),
        fontWeight = FontWeight.Bold,
    )
}

/** A sourced hadith selected for the next prayer, shown only in enlarged Salah. */
@Composable
private fun SalahHadithExpandedStage(
    prayerName: String,
    date: LocalDate,
    refreshKey: Boolean,
    displayPrayerName: String,
    compactProgress: Float,
    onPreferredHeightChange: (Dp) -> Unit,
    onLoadingChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val hadithContext = prayerHadithContext(prayerName, KotlinLocalDate(date.year, date.monthValue, date.dayOfMonth))
    val model = remember(context) { com.starception.submission.ml.DeenlyKnowledgeModel(context) }
    val modelAvailable = model.isKnowledgeModelAvailable()
    val readings = remember(context.applicationContext) { PreparedInsightReadings.prayer(context) }
    val readingKey = "$date|$prayerName|$modelAvailable"
    var recommendation by remember(readingKey) { mutableStateOf(readings.peek(readingKey)) }
    var downloadRevision by remember { mutableIntStateOf(0) }
    var loading by remember(prayerName, date) { mutableStateOf(true) }
    var searchProgress by remember(prayerName, date) { mutableStateOf(InsightSearchProgress()) }
    var searchFailed by remember(prayerName, date) { mutableStateOf(false) }
    LaunchedEffect(prayerName, date, modelAvailable, refreshKey, downloadRevision) {
        if (!refreshKey) return@LaunchedEffect
        loading = true
        searchFailed = false
        try {
            recommendation = readings.get(readingKey) { variation ->
                PrayerHadithRecommendationRepository.load(context.applicationContext, prayerName, date, variation)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            searchFailed = true
        } finally {
            loading = false
        }
    }
    val translatedReading = rememberHomeHadithTranslation(recommendation?.source)
    val body = formatInsightHadithText(translatedReading?.text ?: recommendation?.source?.text ?: when {
        loading -> "Selecting a Hadith for this prayer…"
        searchFailed -> "Unable to read your Hadith collections. Reopen this tile to try again."
        hadithContext.isFriday -> "No matching Friday narration was found in your available collections."
        else -> "No matching narration was found in your available collections."
    })
    val source = recommendation?.source?.reference.orEmpty()
    val selection = if (recommendation?.selectedByModel == true) "Model selected" else "Search match"
    val compression = compactProgress.coerceIn(0f, 1f)
    // Manual scrolling keeps reading under user control and participates in
    // the resize-to-reader nested-scroll handoff.
    val hadithScrollState = rememberScrollState()

    val selectingHadith = loading && recommendation == null
    LaunchedEffect(selectingHadith) { onLoadingChanged(selectingHadith) }
    if (selectingHadith) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(hadithScrollState)
                    .onSizeChanged { size ->
                        // Include the heading and search status once. The tile
                        // shell measures its recap/footer and outer chrome.
                        onPreferredHeightChange(with(density) { size.height.toDp() })
                    }
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(Modifier.fillMaxWidth().insightChromeVisibility(LocalInsightReaderChromeProgress.current)) {
                    SalahHadithSectionLabel(hadithContext.heading(displayPrayerName))
                }
                InsightSearchStatus(searchProgress)
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        // Deliberately static: animating this subtree recreated/cross-faded the
        // vertical scroll content when it was touched, which looked like a
        // flash. Only the text and scroll offset change now.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    // The tile shell supplies the shared 22dp content margins.
                    // Keep heading, reading and source on those same edges.
                    top = (8f - (2f * compression)).dp,
                    bottom = (7f - (2f * compression)).dp,
                ),
            verticalArrangement = Arrangement.spacedBy((5f - (2f * compression)).dp),
        ) {
            Box(Modifier.fillMaxWidth().insightChromeVisibility(LocalInsightReaderChromeProgress.current)) {
                SalahHadithSectionLabel(hadithContext.heading(displayPrayerName))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        // No overscroll/stretch effect: hitting either edge
                        // must not flash or scale the Hadith panel.
                        .verticalScroll(
                            state = hadithScrollState,
                            overscrollEffect = null,
                        )
                        .padding(top = 8.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.Top,
                ) {
                    if (!loading && !searchFailed && recommendation == null) {
                        Column(Modifier.fillMaxWidth().onSizeChanged { size ->
                            onPreferredHeightChange(with(density) { size.height.toDp() } + 80.dp)
                        }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(text = body, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                            MissingPrayerHadithContent(onDownloadComplete = { downloadRevision++ })
                        }
                    } else Text(
                        text = body,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Justify,
                        style = insightReaderBodyStyle(compression),
                        color = Color.White.copy(alpha = 0.98f),
                        fontWeight = FontWeight.Medium,
                        onTextLayout = { result ->
                            val bodyHeight = with(density) { result.size.height.toDp() }
                            onPreferredHeightChange(
                                bodyHeight + 112.dp + (if (source.isNotBlank()) 64.dp else 0.dp),
                            )
                        },
                    )
                    translatedReading?.notice?.let { notice ->
                        Text(notice, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                    }
                    if (compression < 0.50f && source.isNotBlank()) {
                        FlowingSourceDisclosure(source, selection)
                    }
                }
            }
        }
    }
}

@Composable
private fun QiblaBearingExpandedStage(
    bearing: Int?,
    heading: Float?,
    compactProgress: Float,
) {
    val view = LocalView.current
    val compression = compactProgress.coerceIn(0f, 1f)
    val smoothHeading by rememberSmoothCompassHeading(heading)
    val animatedHeading = smoothHeading ?: 0f
    // Every moving element derives from one heading. Independent springs made
    // the rose and destination briefly disagree while both chased sensor data.
    val relativeTurn = if (bearing != null && heading != null) {
        shortestAngleDelta(animatedHeading, bearing.toFloat())
    } else {
        null
    }
    val animatedTurn = relativeTurn ?: 0f
    val alignmentThreshold = 6f
    val isAligned = relativeTurn != null && kotlin.math.abs(relativeTurn) < alignmentThreshold
    // Keep the expanded payload static. The radar animation was read from
    // composition and ran for every composed pager page, causing a continuous
    // recomposition/allocation stream while any insight was expanded.
    val livePulse = 0.5f
    val radarSweep = 0f
    LaunchedEffect(isAligned) {
        if (isAligned) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        }
    }
    val turnDegrees = relativeTurn?.let { kotlin.math.abs(it).roundToInt() }
    val turnInstruction = when {
        relativeTurn == null -> "Finding your direction"
        isAligned -> "You are facing the Qibla"
        relativeTurn > 0f -> "Turn $turnDegrees° right"
        else -> "Turn $turnDegrees° left"
    }
    val directionSummary = bearing?.let { qiblaCardinalDirection(it) }
        ?.substringBefore(" from your location")
    // The compass is an instrument surface, not a themed content card. A fixed
    // space palette prevents light/brand themes from washing the radar purple,
    // beige, or another container color.
    val qiblaSurface = Color(0xFF07121D)
    val qiblaForeground = Color.White
    val qiblaAccent = Color(0xFF10B981)
    val qiblaShadow = Color.Black
    val density = LocalDensity.current
    val radarWidth = (286f - (34f * compression)).dp
    val radarHeight = (174f - (22f * compression)).dp
    val radarRadiusXPx = with(density) {
        ((122f - (17f * compression)).dp).toPx()
    }
    val radarRadiusYPx = with(density) {
        ((53f - (11f * compression)).dp).toPx()
    }
    val radarCenterOffsetYPx = with(density) { 11.dp.toPx() }
    val glassBackdrop = rememberLayerBackdrop {
        drawRect(qiblaSurface)
        drawContent()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "Direction to Makkah",
                    style = MaterialTheme.typography.titleSmall,
                    color = qiblaForeground,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = listOfNotNull(
                        bearing?.let { "$it°" },
                        directionSummary,
                    ).joinToString("  ·  ").ifBlank { "Using your location" },
                    style = MaterialTheme.typography.labelSmall,
                    color = qiblaForeground.copy(alpha = 0.60f),
                )
            }
            if (heading != null) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .drawBackdrop(
                            backdrop = glassBackdrop,
                            shape = { CircleShape },
                            effects = {
                                vibrancy()
                                lens(
                                    with(density) { 8.dp.toPx() },
                                    with(density) { 14.dp.toPx() },
                                )
                            },
                        )
                        .background(qiblaForeground.copy(alpha = 0.045f))
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .graphicsLayer {
                                scaleX = 1f + (0.35f * livePulse)
                                scaleY = 1f + (0.35f * livePulse)
                            }
                            .background(qiblaAccent, CircleShape),
                    )
                    Text(
                        text = if (isAligned) "Aligned" else "Live",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                        ),
                        color = qiblaForeground.copy(alpha = 0.88f),
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 8.dp)
                .width(radarWidth)
                .height(radarHeight),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics {
                        contentDescription = if (isAligned) {
                            "Aligned with Qibla"
                        } else {
                            "Qibla compass, ${relativeTurn?.roundToInt() ?: 0} degrees to turn"
                        }
                    },
            ) {
                val destinationAccent = qiblaAccent
                val radarCenter = Offset(center.x, center.y + 11.dp.toPx())
                val radiusX = (size.width / 2f) - 21.dp.toPx()
                val radiusY = (size.height / 2f) - 34.dp.toPx()
                val radarTopLeft = Offset(
                    radarCenter.x - radiusX,
                    radarCenter.y - radiusY,
                )
                val radarSize = Size(radiusX * 2f, radiusY * 2f)

                repeat(2) { index ->
                    val expansion = (8f + (index * 8f)).dp.toPx()
                    drawArc(
                        color = qiblaForeground.copy(alpha = if (index == 0) 0.08f else 0.04f),
                        startAngle = 198f,
                        sweepAngle = 144f,
                        useCenter = false,
                        topLeft = Offset(
                            radarCenter.x - radiusX - expansion,
                            radarCenter.y - radiusY - (expansion * 0.28f),
                        ),
                        size = Size(
                            (radiusX + expansion) * 2f,
                            (radiusY + (expansion * 0.28f)) * 2f,
                        ),
                        style = Stroke(width = 0.8.dp.toPx()),
                    )
                }
                drawOval(
                    color = qiblaShadow.copy(alpha = 0.28f),
                    topLeft = radarTopLeft + Offset(0f, 7.dp.toPx()),
                    size = radarSize,
                )
                drawOval(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            qiblaSurface.copy(alpha = 0.64f),
                            qiblaSurface.copy(alpha = 0.88f),
                        ),
                        startY = radarTopLeft.y,
                        endY = radarTopLeft.y + radarSize.height,
                    ),
                    topLeft = radarTopLeft,
                    size = radarSize,
                )
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            destinationAccent.copy(alpha = if (isAligned) 0.15f else 0.06f),
                            Color.Transparent,
                        ),
                        center = radarCenter,
                        radius = radiusX,
                    ),
                    topLeft = radarTopLeft,
                    size = radarSize,
                )
                drawArc(
                    color = qiblaForeground.copy(alpha = 0.20f),
                    startAngle = 202f,
                    sweepAngle = 136f,
                    useCenter = false,
                    topLeft = radarTopLeft,
                    size = radarSize,
                    style = Stroke(width = 0.8.dp.toPx()),
                )
                listOf(1f, 0.62f, 0.30f).forEachIndexed { index, scale ->
                    drawOval(
                        color = qiblaForeground.copy(alpha = if (index == 0) 0.22f else 0.10f),
                        topLeft = Offset(
                            radarCenter.x - (radiusX * scale),
                            radarCenter.y - (radiusY * scale),
                        ),
                        size = Size(radiusX * 2f * scale, radiusY * 2f * scale),
                        style = Stroke(width = if (index == 0) 1.2.dp.toPx() else 0.8.dp.toPx()),
                    )
                }
                val headingCone = Path().apply {
                    moveTo(radarCenter.x, radarCenter.y - (radiusY * 0.72f))
                    lineTo(radarCenter.x - 13.dp.toPx(), radarCenter.y + 5.dp.toPx())
                    quadraticTo(
                        radarCenter.x,
                        radarCenter.y + 10.dp.toPx(),
                        radarCenter.x + 13.dp.toPx(),
                        radarCenter.y + 5.dp.toPx(),
                    )
                    close()
                }
                drawPath(
                    path = headingCone,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            qiblaForeground.copy(alpha = 0.13f),
                            qiblaForeground.copy(alpha = 0.01f),
                        ),
                        startY = radarCenter.y - radiusY,
                        endY = radarCenter.y + 10.dp.toPx(),
                    ),
                )
                repeat(4) { index ->
                    val angle = Math.toRadians((index * 90f - animatedHeading).toDouble())
                    drawLine(
                        color = qiblaForeground.copy(alpha = 0.07f),
                        start = radarCenter,
                        end = Offset(
                            radarCenter.x + cos(angle).toFloat() * radiusX,
                            radarCenter.y + sin(angle).toFloat() * radiusY,
                        ),
                        strokeWidth = 0.7.dp.toPx(),
                    )
                }
                drawArc(
                    color = qiblaForeground.copy(alpha = 0.035f),
                    startAngle = radarSweep,
                    sweepAngle = 42f,
                    useCenter = true,
                    topLeft = radarTopLeft,
                    size = radarSize,
                )
                if (relativeTurn != null) {
                    drawArc(
                        color = destinationAccent.copy(
                            alpha = if (isAligned) 0.92f else 0.58f,
                        ),
                        startAngle = -90f,
                        sweepAngle = if (isAligned) 360f else animatedTurn.coerceIn(-180f, 180f),
                        useCenter = false,
                        topLeft = radarTopLeft,
                        size = radarSize,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                repeat(48) { index ->
                    val angle = Math.toRadians((index * 7.5f - animatedHeading - 90f).toDouble())
                    val major = index % 6 == 0
                    val x = cos(angle).toFloat()
                    val y = sin(angle).toFloat()
                    val outer = Offset(
                        radarCenter.x + x * radiusX,
                        radarCenter.y + y * radiusY,
                    )
                    val innerScale = if (major) 0.90f else 0.95f
                    val inner = Offset(
                        radarCenter.x + x * radiusX * innerScale,
                        radarCenter.y + y * radiusY * innerScale,
                    )
                    drawLine(
                        color = qiblaForeground.copy(alpha = if (major) 0.68f else 0.28f),
                        start = inner,
                        end = outer,
                        strokeWidth = if (major) 1.4.dp.toPx() else 0.7.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                // A quieter inner bezel rotates against the compass rose. The
                // opposed movement adds mechanical depth without adding labels
                // that compete with the primary cardinal ring.
                repeat(30) { index ->
                    val angle = Math.toRadians(
                        (index * 12f + (animatedHeading * 0.42f) - 90f).toDouble(),
                    )
                    val x = cos(angle).toFloat()
                    val y = sin(angle).toFloat()
                    val outer = Offset(
                        radarCenter.x + (x * radiusX * 0.70f),
                        radarCenter.y + (y * radiusY * 0.67f),
                    )
                    val inner = Offset(
                        radarCenter.x + (x * radiusX * 0.65f),
                        radarCenter.y + (y * radiusY * 0.62f),
                    )
                    drawLine(
                        color = if (index % 5 == 0) {
                            destinationAccent.copy(alpha = 0.32f)
                        } else {
                            qiblaForeground.copy(alpha = 0.11f)
                        },
                        start = inner,
                        end = outer,
                        strokeWidth = if (index % 5 == 0) 1.dp.toPx() else 0.55.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                val qiblaAngle = Math.toRadians((animatedTurn - 90f).toDouble())
                val qiblaBase = Offset(
                    x = radarCenter.x + cos(qiblaAngle).toFloat() * radiusX * 0.64f,
                    y = radarCenter.y + sin(qiblaAngle).toFloat() * radiusY * 0.64f,
                )
                val routeDelta = qiblaBase - radarCenter
                val perspectiveScale = radiusY / radiusX
                // Build the needle in compass-plane coordinates, then flatten
                // its lateral axis by the same perspective used by the radar.
                val routeNormal = Offset(
                    x = -sin(qiblaAngle).toFloat(),
                    y = cos(qiblaAngle).toFloat() * perspectiveScale,
                )
                val counterTip = Offset(
                    x = radarCenter.x - (routeDelta.x * 0.62f),
                    y = radarCenter.y - (routeDelta.y * 0.62f),
                )
                val handShadowOffset = 1.5.dp.toPx() * perspectiveScale
                val handShadow = Path().apply {
                    moveTo(
                        radarCenter.x + (routeNormal.x * 7.dp.toPx()),
                        radarCenter.y + (routeNormal.y * 7.dp.toPx()) + handShadowOffset,
                    )
                    lineTo(qiblaBase.x, qiblaBase.y + handShadowOffset)
                    lineTo(
                        radarCenter.x - (routeNormal.x * 7.dp.toPx()),
                        radarCenter.y - (routeNormal.y * 7.dp.toPx()) + handShadowOffset,
                    )
                    lineTo(counterTip.x, counterTip.y + handShadowOffset)
                    close()
                }
                drawPath(
                    path = handShadow,
                    color = qiblaShadow.copy(alpha = 0.34f),
                )
                val qiblaLeftFacet = Path().apply {
                    moveTo(radarCenter.x, radarCenter.y)
                    lineTo(
                        radarCenter.x + (routeNormal.x * 5.5.dp.toPx()),
                        radarCenter.y + (routeNormal.y * 5.5.dp.toPx()),
                    )
                    lineTo(qiblaBase.x, qiblaBase.y)
                    close()
                }
                drawPath(
                    path = qiblaLeftFacet,
                    color = destinationAccent,
                )
                val qiblaRightFacet = Path().apply {
                    moveTo(radarCenter.x, radarCenter.y)
                    lineTo(qiblaBase.x, qiblaBase.y)
                    lineTo(
                        radarCenter.x - (routeNormal.x * 5.5.dp.toPx()),
                        radarCenter.y - (routeNormal.y * 5.5.dp.toPx()),
                    )
                    close()
                }
                drawPath(
                    path = qiblaRightFacet,
                    color = destinationAccent.copy(alpha = 0.68f),
                )
                val counterLeftFacet = Path().apply {
                    moveTo(radarCenter.x, radarCenter.y)
                    lineTo(
                        radarCenter.x + (routeNormal.x * 5.5.dp.toPx()),
                        radarCenter.y + (routeNormal.y * 5.5.dp.toPx()),
                    )
                    lineTo(counterTip.x, counterTip.y)
                    close()
                }
                drawPath(
                    path = counterLeftFacet,
                    color = qiblaForeground.copy(alpha = 0.92f),
                )
                val counterRightFacet = Path().apply {
                    moveTo(radarCenter.x, radarCenter.y)
                    lineTo(counterTip.x, counterTip.y)
                    lineTo(
                        radarCenter.x - (routeNormal.x * 5.5.dp.toPx()),
                        radarCenter.y - (routeNormal.y * 5.5.dp.toPx()),
                    )
                    close()
                }
                drawPath(
                    path = counterRightFacet,
                    color = qiblaForeground.copy(alpha = 0.56f),
                )
                drawCircle(
                    color = destinationAccent.copy(alpha = 0.12f + (0.08f * livePulse)),
                    radius = 12.dp.toPx(),
                    center = qiblaBase,
                )
                drawCircle(color = qiblaSurface, radius = 2.2.dp.toPx(), center = radarCenter)

                val headingMarker = Path().apply {
                    moveTo(radarCenter.x, radarTopLeft.y - 7.dp.toPx())
                    lineTo(radarCenter.x - 4.dp.toPx(), radarTopLeft.y - 13.dp.toPx())
                    lineTo(radarCenter.x + 4.dp.toPx(), radarTopLeft.y - 13.dp.toPx())
                    close()
                }
                drawPath(
                    path = headingMarker,
                    color = qiblaAccent,
                )
            }

            // Keep glyphs in their own cached layers. Drawing text directly
            // into Canvas at changing fractional coordinates made it shimmer
            // as Android re-rasterized each glyph on every sensor frame.
            listOf("N", "E", "S", "W").forEachIndexed { index, label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        lineHeight = 10.sp,
                    ),
                    color = if (label == "N") {
                        qiblaAccent
                    } else {
                        qiblaForeground.copy(alpha = 0.62f)
                    },
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.graphicsLayer {
                        val angle = Math.toRadians(
                            (index * 90f - animatedHeading - 90f).toDouble(),
                        )
                        translationX = cos(angle).toFloat() * radarRadiusXPx * 0.79f
                        translationY = radarCenterOffsetYPx +
                            (sin(angle).toFloat() * radarRadiusYPx * 0.76f)
                    },
                )
            }
            if (relativeTurn != null) {
                Text(
                    text = "KAABA",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        lineHeight = 10.sp,
                        letterSpacing = 1.1.sp,
                    ),
                    color = qiblaAccent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.graphicsLayer {
                        val angle = Math.toRadians((animatedTurn - 90f).toDouble())
                        translationX = cos(angle).toFloat() * radarRadiusXPx * 0.64f
                        translationY = radarCenterOffsetYPx +
                            (sin(angle).toFloat() * radarRadiusYPx * 0.64f) -
                            with(density) { 41.dp.toPx() }
                    },
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = turnInstruction,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isAligned) qiblaAccent else qiblaForeground,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = heading?.let { "Phone heading ${animatedHeading.roundToInt()}°" }
                        ?: "Open the compass for live guidance",
                    style = MaterialTheme.typography.labelSmall,
                    color = qiblaForeground.copy(alpha = 0.56f),
                    maxLines = 1,
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .drawBackdrop(
                        backdrop = glassBackdrop,
                        shape = { CircleShape },
                        effects = {
                            vibrancy()
                            lens(
                                with(density) { 8.dp.toPx() },
                                with(density) { 14.dp.toPx() },
                            )
                        },
                    )
                    .background(qiblaForeground.copy(alpha = 0.045f))
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "3D globe",
                    style = MaterialTheme.typography.labelSmall,
                    color = qiblaForeground.copy(alpha = 0.84f),
                    fontWeight = FontWeight.Medium,
                )
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Open live Qibla globe",
                    tint = qiblaForeground.copy(alpha = 0.76f),
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun RecommendationExpandedStage(
    candidate: NowNudgeKnowledgeCandidate?,
    loading: Boolean,
    searchProgress: InsightSearchProgress,
    searchFailed: Boolean,
    compactProgress: Float,
    onModelDownloadComplete: () -> Unit = {},
    onPreferredHeightChange: (Dp) -> Unit = {},
) {
    val density = LocalDensity.current
    val translatedReading = rememberHomeSuggestionTranslation(candidate)
    val compression = compactProgress.coerceIn(0f, 1f)
    val aiScrollState = rememberScrollState()
    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        // A static state switch avoids recreating and cross-fading the scroll
        // subtree when the user touches it.
        if (loading && candidate == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                InsightSearchStatus(
                    searchProgress,
                    Modifier.fillMaxWidth().verticalScroll(aiScrollState).onSizeChanged { size ->
                        // The shell already adds header/footer space. Report only
                        // the status content, not a placeholder reading allowance.
                        onPreferredHeightChange(with(density) { size.height.toDp() })
                    },
                )
            }
        } else if (candidate == null) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .insightReadingEdges(
                        canScrollBackward = { aiScrollState.canScrollBackward },
                        canScrollForward = { aiScrollState.canScrollForward },
                    )
                    .verticalScroll(aiScrollState)
                    .onSizeChanged { onPreferredHeightChange(with(density) { it.height.toDp() } + 100.dp) },
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = if (searchFailed) "Couldn’t prepare a reading" else "No reading is ready yet",
                    style = insightReaderBodyStyle(compression), color = Color.White,
                )
                Text(
                    text = if (searchFailed) {
                        "Something went wrong while preparing your suggestion. Try again."
                    } else {
                        "No readable passage was found in the sources checked. Download a Quran translation or Hadith collection, then try again."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = .8f),
                )
                if (!searchFailed && searchProgress.total > 0) {
                    Text("${searchProgress.completed} of ${searchProgress.total} source checks completed · No passage selected",
                        style = MaterialTheme.typography.labelMedium, color = HomeReferenceGold)
                }
                androidx.compose.material3.TextButton(onClick = onModelDownloadComplete) { Text("Try again") }
                MissingKnowledgeSourcesContent(onDownloadComplete = onModelDownloadComplete)
            }
        } else {
                val nudge = candidate.nudge
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "✦",
                            style = MaterialTheme.typography.titleLarge,
                            color = HomeReferenceGold,
                        )
                        Text(
                            text = "GROUNDED SUGGESTION",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                letterSpacing = 1.1.sp,
                            ),
                            color = Color.White.copy(alpha = 0.64f),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                // Edge stretch was remeasuring this small
                                // overflow range, which looked like a flicker.
                                // Keep the viewport geometry fixed.
                                .insightReadingEdges(
                                    canScrollBackward = { aiScrollState.canScrollBackward },
                                    canScrollForward = { aiScrollState.canScrollForward },
                                )
                                .verticalScroll(
                                    state = aiScrollState,
                                    overscrollEffect = null,
                                )
                                .padding(vertical = 20.dp)
                                .onSizeChanged { onPreferredHeightChange(with(density) { it.height.toDp() } + 140.dp) },
                            verticalArrangement = Arrangement.Top,
                        ) {
                            Text(
                                text = formatInsightHadithText(translatedReading?.text ?: nudge.supportingText?.takeIf(String::isNotBlank) ?: nudge.label),
                                modifier = Modifier.fillMaxWidth(),
                                style = insightReaderBodyStyle(compression),
                                color = Color.White,
                                fontWeight = FontWeight.Medium,
                            )

                            translatedReading?.notice?.let { notice ->
                                Text(notice, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                            }
                        }
                        if (aiScrollState.maxValue > 0) {
                            LinearProgressIndicator(
                                progress = {
                                    if (aiScrollState.maxValue == 0) {
                                        1f
                                    } else {
                                        aiScrollState.value.toFloat() / aiScrollState.maxValue
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp),
                                color = HomeReferenceGold.copy(alpha = 0.90f),
                                trackColor = Color.White.copy(alpha = 0.18f),
                                strokeCap = StrokeCap.Round,
                            )
                        }
                    }
                    run {
                        val groundedNudge = nudge
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = "VERIFIED SOURCE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 14.sp,
                                    letterSpacing = 1.1.sp,
                                ),
                                color = HomeReferenceGold.copy(alpha = 0.88f),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                            Text(
                                text = groundedNudge.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = (11.5f - compression).sp,
                                    lineHeight = (14f - compression).sp,
                                ),
                                color = Color.White.copy(alpha = 0.92f),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            groundedNudge.sourceLabel
                                ?.takeIf(String::isNotBlank)
                                ?.let { sourceLabel ->
                                    Text(
                                        text = sourceLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp,
                                        ),
                                        color = Color.White.copy(alpha = 0.66f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                        }
                    }
                }
        }
    }
}

/**
 * How far the clock has travelled between the last prayer and the next, 0..1.
 *
 * Internal rather than private because the home-screen widget draws the same bar, and
 * a second copy of this arithmetic would be free to drift out of step with the tile.
 */
internal fun prayerWindowProgress(
    prayerTimes: DayPrayerTimes?,
    currentTime: LocalTime,
): Float? {
    val times = prayerTimes?.let {
        listOf(it.fajr, it.sunrise, it.dhuhr, it.asr, it.maghrib, it.isha)
    } ?: return null
    val nowMinute = currentTime.hour * 60 + currentTime.minute
    val scheduleMinutes = times
        .map { it.hour * 60 + it.minute }
        .sorted()
    val previous = scheduleMinutes.lastOrNull { it <= nowMinute }
        ?: scheduleMinutes.last() - (24 * 60)
    val next = scheduleMinutes.firstOrNull { it > nowMinute }
        ?: scheduleMinutes.first() + (24 * 60)
    if (next <= previous) return null
    return ((nowMinute - previous).toFloat() / (next - previous).toFloat())
        .coerceIn(0f, 1f)
}

private fun qiblaCardinalDirection(bearing: Int): String {
    val directions = listOf(
        "North",
        "Northeast",
        "East",
        "Southeast",
        "South",
        "Southwest",
        "West",
        "Northwest",
    )
    val normalized = ((bearing % 360) + 360) % 360
    val index = ((normalized + 22.5) / 45.0).toInt() % directions.size
    return "${directions[index]} from your location"
}

private fun normalizeDegrees(value: Float): Float = ((value % 360f) + 360f) % 360f

private fun shortestAngleDelta(from: Float, to: Float): Float =
    normalizeDegrees(to - from + 180f) - 180f

/** Reads a smoothed true-north heading only while the Qibla preview is visible. */
@Composable
private fun rememberLiveCompassHeading(
    enabled: Boolean,
    latitude: Double?,
    longitude: Double?,
): Float? {
    val context = LocalContext.current
    var heading by remember { mutableStateOf<Float?>(null) }
    val magneticDeclination = remember(latitude, longitude) {
        if (latitude != null && longitude != null) {
            GeomagneticField(
                latitude.toFloat(),
                longitude.toFloat(),
                0f,
                System.currentTimeMillis(),
            ).declination
        } else {
            0f
        }
    }

    DisposableEffect(context, enabled, magneticDeclination) {
        if (!enabled) {
            return@DisposableEffect onDispose { }
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        if (sensorManager == null) {
            return@DisposableEffect onDispose { }
        }

        val orientationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ORIENTATION)
        val rotationVectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var hasGravity = false
        var hasGeomagnetic = false
        var lastPublishedHeading = heading
        var lastUpdateAt = 0L

        fun publishHeading(rawMagneticHeading: Float) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastUpdateAt < 32L) return

            val correctedHeading = normalizeDegrees(rawMagneticHeading + magneticDeclination)
            val previous = lastPublishedHeading
            val nextHeading = if (previous == null) {
                correctedHeading
            } else {
                val delta = shortestAngleDelta(previous, correctedHeading)
                val filterStrength = when {
                    kotlin.math.abs(delta) > 45f -> 0.46f
                    kotlin.math.abs(delta) > 12f -> 0.32f
                    kotlin.math.abs(delta) > 3f -> 0.20f
                    else -> 0.10f
                }
                normalizeDegrees(previous + (delta * filterStrength))
            }
            if (previous == null || kotlin.math.abs(shortestAngleDelta(previous, nextHeading)) >= 0.08f) {
                lastPublishedHeading = nextHeading
                heading = nextHeading
            }
            lastUpdateAt = now
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ORIENTATION -> publishHeading(event.values[0])

                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        SensorManager.getOrientation(rotationMatrix, orientation)
                        publishHeading(Math.toDegrees(orientation[0].toDouble()).toFloat())
                    }

                    Sensor.TYPE_ACCELEROMETER -> {
                        event.values.copyInto(gravity, endIndex = 3)
                        hasGravity = true
                    }

                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        event.values.copyInto(geomagnetic, endIndex = 3)
                        hasGeomagnetic = true
                    }
                }

                if (orientationSensor == null && rotationVectorSensor == null && hasGravity && hasGeomagnetic &&
                    SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)
                ) {
                    SensorManager.getOrientation(rotationMatrix, orientation)
                    publishHeading(Math.toDegrees(orientation[0].toDouble()).toFloat())
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        when {
            // Prefer the fused rotation vector. TYPE_ORIENTATION is deprecated
            // and visibly noisier on modern Samsung devices.
            rotationVectorSensor != null -> sensorManager.registerListener(
                listener,
                rotationVectorSensor,
                SensorManager.SENSOR_DELAY_GAME,
            )

            orientationSensor != null -> sensorManager.registerListener(
                listener,
                orientationSensor,
                SensorManager.SENSOR_DELAY_UI,
            )

            else -> {
                accelerometer?.let {
                    sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
                }
                magnetometer?.let {
                    sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
                }
            }
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    return heading
}

@Suppress("UNUSED_PARAMETER")
@Composable
private fun FullWidthSwipeableBigTiles(
    prayerTimes: DayPrayerTimes?,
    currentTime: LocalTime,
    locationService: EnhancedLocationService,
    getNextPrayer: () -> Pair<String, LocalTime>?,
    getCurrentPrayer: () -> Pair<String, LocalTime>?,
    getPrayerStatus: (String) -> String,
    getPrayerTimeDisplay: (String) -> String,
    getTimeUntilNextPrayer: () -> String,
    getCurrentDate: () -> String,
    getSmartTitle: () -> String,
    getSmartContent: () -> String,
    getSmartFooter: () -> String,
    getTimeSinceCurrentPrayer: () -> String,
    getPrayerProgress: () -> Pair<Int, Int>,
    getDailyStatsTitle: () -> String,
    getDailyStatsMessage: () -> String,
    getPrayed: () -> Int = { 0 },
    getCurrentActivity: () -> String,
    onCompassClick: () -> Unit,
    timeOffsets: PrayerTimeOffsets = PrayerTimeOffsets(),
    isLandscape: Boolean = false,
    onSurahClick: (Int) -> Unit = {},
    onSurahClickWithAyah: (surahNumber: Int, ayahNumber: Int) -> Unit = { _, _ -> },
    goToMosqueDurationMinutes: (String) -> Int = { 20 },
) {
    val pagerState = rememberPagerState(pageCount = { 4 })
    val currentTile by remember { derivedStateOf { pagerState.currentPage } }
    val settledTile by remember { derivedStateOf { pagerState.settledPage } }
    val globeLive by remember {
        derivedStateOf { settledTile == 3 && !pagerState.isScrollInProgress }
    }
    val coroutineScope = rememberCoroutineScope()
    val view = LocalView.current
    val context = LocalContext.current
    val isDarkTheme = LocalDarkTheme.current
    val overlayDensity = LocalDensity.current
    var showGlobePopup by rememberSaveable { mutableStateOf(false) }
    var carouselHostInRoot by remember { mutableStateOf(Offset.Zero) }
    var globeOverlayRect by remember { mutableStateOf<Rect?>(null) }
    var hasActivityPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACTIVITY_RECOGNITION,
                ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val activityPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasActivityPermission = granted
    }

    LaunchedEffect(settledTile) {
        val smartTileFocused = settledTile == 1
        com.starception.submission.util.ActivityTracker.setSmartActivityTileInFocus(smartTileFocused)
        if (smartTileFocused) {
            if (!hasActivityPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                activityPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            }
            com.starception.submission.util.ActivityTracker.initialize(
                context,
                startDetectionNow = true,
            )
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            com.starception.submission.util.ActivityTracker.setSmartActivityTileInFocus(false)
        }
    }

    val cardShape = RoundedCornerShape(32.dp)
    Box(
        modifier = (if (isLandscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .onGloballyPositioned { carouselHostInRoot = it.positionInRoot() },
    ) {
        Column(
            modifier = if (isLandscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val pagerModifier = if (isLandscape) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(253.dp)
            }

            HorizontalPager(
                state = pagerState,
                modifier = pagerModifier,
                contentPadding = PaddingValues(vertical = 4.dp),
                pageSpacing = 12.dp,
                beyondViewportPageCount = 1,
            ) { page ->
                var itemInRoot by remember(page) { mutableStateOf(Offset.Zero) }
                var itemSize by remember(page) {
                    mutableStateOf(androidx.compose.ui.unit.IntSize(0, 0))
                }
                val pageDistance by remember {
                    derivedStateOf {
                        kotlin.math.abs(
                            (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction,
                        ).coerceIn(0f, 1f)
                    }
                }

                LaunchedEffect(
                    page,
                    settledTile,
                    pagerState.isScrollInProgress,
                    itemInRoot,
                    itemSize,
                    carouselHostInRoot,
                ) {
                    if (
                        page == 3 &&
                        settledTile == page &&
                        !pagerState.isScrollInProgress &&
                        itemSize.width > 0 &&
                        itemSize.height > 0
                    ) {
                        val localItem = itemInRoot - carouselHostInRoot
                        globeOverlayRect = Rect(
                            left = localItem.x,
                            top = localItem.y,
                            right = localItem.x + itemSize.width,
                            bottom = localItem.y + itemSize.height,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val focus = 1f - pageDistance
                            scaleX = lerp(0.985f, 1f, focus)
                            scaleY = lerp(0.985f, 1f, focus)
                            alpha = lerp(0.86f, 1f, focus)
                        }
                        .shadow(3.dp, cardShape, clip = false)
                        .clip(cardShape)
                        .onGloballyPositioned { coordinates ->
                            if (page == 3) {
                                itemInRoot = coordinates.positionInRoot()
                                itemSize = coordinates.size
                            }
                        }
                        .background(
                            if (page == 3 && globeLive) {
                                Color.Transparent
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                        ),
                ) {
                    when (page) {
                        0 -> NextPrayerTile(
                            prayerTimes = prayerTimes,
                            currentTime = currentTime,
                            locationService = locationService,
                            getNextPrayer = getNextPrayer,
                            getCurrentPrayer = getCurrentPrayer,
                            getPrayerStatus = getPrayerStatus,
                            getPrayerTimeDisplay = getPrayerTimeDisplay,
                            getTimeUntilNextPrayer = getTimeUntilNextPrayer,
                            getTimeSinceCurrentPrayer = getTimeSinceCurrentPrayer,
                            onCompassClick = onCompassClick,
                            timeOffsets = timeOffsets,
                            isLandscape = isLandscape,
                            isCarouselScrolling = pagerState.isScrollInProgress,
                            isActiveTile = settledTile == 0,
                            goToMosqueDurationMinutes = goToMosqueDurationMinutes,
                        )

                        1 -> SmartInfoTile(
                            getSmartTitle = getSmartTitle,
                            getSmartContent = getSmartContent,
                            getCurrentDate = getCurrentDate,
                            getSmartFooter = getSmartFooter,
                            getCurrentActivity = getCurrentActivity,
                            getPrayed = getPrayed,
                            prayerTimes = prayerTimes,
                            currentTime = currentTime,
                            timeOffsets = timeOffsets,
                            isLandscape = isLandscape,
                        )

                        2 -> DailyStatsTile(
                            getPrayerProgress = getPrayerProgress,
                            getDailyStatsTitle = getDailyStatsTitle,
                            getDailyStatsMessage = getDailyStatsMessage,
                            getPrayed = getPrayed,
                            isLandscape = isLandscape,
                            onSurahClick = onSurahClick,
                            onSurahClickWithAyah = onSurahClickWithAyah,
                        )

                        // A SurfaceView cannot safely travel inside a moving pager page.
                        // The single live globe is hoisted into
                        // the fixed overlay below; this moving card is only its backdrop.
                        3 -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    if (globeLive) Color.Transparent else Color(0xFF070B10),
                                ),
                        ) {
                            if (globeLive) {
                                IconButton(
                                    onClick = { showGlobePopup = true },
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                        .size(40.dp)
                                        .background(
                                            color = Color.Black.copy(alpha = 0.5f),
                                            shape = CircleShape,
                                        ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Fullscreen,
                                        contentDescription = "Open fullscreen globe",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isLandscape) 12.dp else 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(4) { index ->
                    val selected = currentTile == index
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(if (selected) 20.dp else 5.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                                },
                            )
                            .clickable {
                                if (index != currentTile) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    coroutineScope.launch { pagerState.animateScrollToPage(index) }
                                }
                            },
                    )
                    if (index < 3) Spacer(modifier = Modifier.width(6.dp))
                }
            }
        }

        // Keep one fixed, warmed GL surface alive after the globe tile is first visited.
        // It never participates in carousel transforms, eliminating SurfaceView ghosting,
        // neighbor bleed and EGL recreation on every swipe.
        globeOverlayRect?.let { bounds ->
            val overlayWidth = with(overlayDensity) { bounds.width.toDp() }
            val overlayHeight = with(overlayDensity) { bounds.height.toDp() }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = bounds.left.toInt(),
                            y = bounds.top.toInt(),
                        )
                    }
                    .requiredSize(overlayWidth, overlayHeight)
                    .clip(cardShape)
                    .alpha(if (globeLive) 1f else 0f)
                    .zIndex(-1f),
            ) {
                QiblaGlobeTile(
                    prayerTimes = prayerTimes,
                    isActiveTile = globeLive,
                    showFullscreenButton = false,
                )
            }
        }

        if (showGlobePopup) {
            prayerTimes?.location?.let { locationData ->
                GlobePopupScreen(
                    userLatitude = locationData.latitude,
                    userLongitude = locationData.longitude,
                    onDismiss = { showGlobePopup = false },
                )
            }
        }
    }
}

@Composable
private fun ReferenceTileIcon(
    glyph: String,
    contentDescription: String,
    accentColor: Color,
    compact: Boolean = false,
    onDarkSurface: Boolean = false,
) {
    val isDarkTheme = LocalDarkTheme.current
    val iconShape = RoundedCornerShape(if (compact) 10.dp else 12.dp)
    Box(
        modifier = Modifier
            .size(if (compact) 30.dp else 36.dp)
            .background(
                color = if (onDarkSurface) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                } else if (isDarkTheme) {
                    accentColor.copy(alpha = 0.24f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                },
                shape = iconShape,
            )
            .border(
                width = 1.dp,
                color = if (onDarkSurface) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                } else {
                    accentColor.copy(alpha = 0.26f)
                },
                shape = iconShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        FlaticonIcon(
            glyph = glyph,
            contentDescription = contentDescription,
            tint = if (onDarkSurface || isDarkTheme) Color.White else accentColor,
            fontSize = if (compact) 15.sp else 18.sp,
        )
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
private fun LegacySwipeableBigTilesDeck(
    prayerTimes: DayPrayerTimes?,
    currentTime: LocalTime,
    locationService: EnhancedLocationService,
    getNextPrayer: () -> Pair<String, LocalTime>?,
    getCurrentPrayer: () -> Pair<String, LocalTime>?,
    getPrayerStatus: (String) -> String,
    getPrayerTimeDisplay: (String) -> String,
    getTimeUntilNextPrayer: () -> String,
    getCurrentDate: () -> String,
    getSmartTitle: () -> String,
    getSmartContent: () -> String,
    getSmartFooter: () -> String,
    getTimeSinceCurrentPrayer: () -> String,
    getPrayerProgress: () -> Pair<Int, Int>,
    getDailyStatsTitle: () -> String,
    getDailyStatsMessage: () -> String,
    getPrayed: () -> Int = { 0 },
    getCurrentActivity: () -> String,
    onCompassClick: () -> Unit,
    timeOffsets: PrayerTimeOffsets = PrayerTimeOffsets(),
    isLandscape: Boolean = false,
    onSurahClick: (Int) -> Unit = {},
    onSurahClickWithAyah: (surahNumber: Int, ayahNumber: Int) -> Unit = { _, _ -> },
    goToMosqueDurationMinutes: (String) -> Int = { 20 },
) {
    // Swipeable Big Tiles — vertical card DECK with the 4 tiles and infinite
    // cycling. Swipe up to toss the front card to the back of the deck; swipe
    // down to bring the previous card back onto the front. Tile visuals unchanged.
    var currentTile by remember { mutableStateOf(0) }
    var deckSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(1, 1)) }
    // The GL globe (tile 3) shows/hides its surface when it enters/leaves the
    // front slot (a SurfaceView ignores the deck's transforms, so it can't be
    // visible mid-flight). The toggle is DEFERRED until the deck settles:
    // while a toss/wheel is animating the globe stays hidden, and a wheel
    // merely passing through tile 3 never touches it.
    var deckAnimating by remember { mutableStateOf(false) }
    // Where the current toss/wheel will land. Lets the globe surface unpark
    // the moment the deck COMMITS onto tile 3 — the exact instant motion
    // stops — instead of also waiting out the settle spring's invisible tail,
    // while a wheel merely PASSING THROUGH tile 3 keeps it parked.
    var deckTargetTile by remember { mutableStateOf(0) }
    var globeLive by remember { mutableStateOf(false) }
    LaunchedEffect(deckAnimating, currentTile, deckTargetTile) {
        globeLive = currentTile == 3 && (!deckAnimating || deckTargetTile == 3)
    }
    // The one in-flight deck animation (wheel spin, advance, spring home).
    // Every gesture/tap that moves the deck cancels this job first, so a new
    // flick never fights a wheel that is still spinning — it takes over from
    // wherever the cards are.
    var deckJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // True while a finger is scrubbing the deck — gates the self-healer so it
    // never commits a card out from under an active drag.
    var deckDragging by remember { mutableStateOf(false) }
    val view = LocalView.current

    // Coroutine scope for animated scroll when dots are tapped
    val coroutineScope = rememberCoroutineScope()

    // Globe fullscreen popup state
    var showGlobePopup by rememberSaveable { mutableStateOf(false) }

    // Activity Recognition Permission for Smart Tracking tile
    val context = LocalContext.current
    var hasActivityPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACTIVITY_RECOGNITION,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true // Pre-Android 10 doesn't need this permission
            },
        )
    }

    val activityPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        hasActivityPermission = isGranted
        if (isGranted) {
            android.util.Log.i("SmartTracking", "✅ Activity Recognition permission granted")
        } else {
            android.util.Log.w("SmartTracking", "❌ Activity Recognition permission denied")
        }
    }

    // Request Activity Recognition permission and ensure detection is running when on Smart Tracking tile (page 1)
    // Also track tile focus for sound/vibration notification suppression
    // currentTile only changes once a toss settles, so this fires post-swipe
    LaunchedEffect(currentTile) {
        val actualPage = currentTile

        if (actualPage == 1) {
            // User is on Smart Tracking tile - ensure detection is running
            android.util.Log.i("SmartTracking", "📍 User on Smart Tracking tile")

            // Mark tile as in focus - enables activity change notifications
            com.starception.submission.util.ActivityTracker.setSmartActivityTileInFocus(true)

            // Request permission if needed
            if (!hasActivityPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                android.util.Log.i("SmartTracking", "📱 Requesting Activity Recognition permission")
                activityPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            }

            // Ensure detection is initialized and running (in case it stopped)
            com.starception.submission.util.ActivityTracker.initialize(context, startDetectionNow = true)
        } else {
            // User swiped away from Smart Tracking tile - disable notifications
            com.starception.submission.util.ActivityTracker.setSmartActivityTileInFocus(false)
        }
    }

    // Use dynamic height based on orientation - wrapped in Box for popup overlay
    Box(modifier = if (isLandscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 2.dp else 2.dp),
            modifier = if (isLandscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        ) {
            // In landscape, pager takes most height but leaves room for indicators
            val pagerModifier = if (isLandscape) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f) // Take remaining space after indicators
            } else {
                Modifier
                    .fillMaxWidth()
                    // Card (~211dp) + 10.dp shadow clearance top & bottom; trimmed
                    // 2dp so the home column's location card clears the floating
                    // nav pill comfortably.
                    .height(231.dp)
            }

            // One tile card (shadow wrapper + content), reused for every deck layer.
            // `depth` (0 front .. 3 back) shades and de-shadows the stacked cards
            // progressively so the deck reads with physical depth; it is read at
            // draw time, never at composition.
            @Composable
            fun TileCard(
                actualPage: Int,
                modifier: Modifier = Modifier,
                isActiveOverride: Boolean? = null,
                depth: () -> Float = { 0f },
                elevated: Boolean = true,
            ) {
                // The card floats on an EVEN drop shadow (equal on all four edges). The
                // platform elevation shadow (Surface.shadowElevation) casts DOWNWARD, so
                // it pools a heavy dark band at the bottom and almost nothing at the top —
                // making the top/bottom edges look inconsistent with the left/right. To
                // avoid that we draw our OWN symmetric shadow: a shadow-tinted rounded box
                // sized to the card, uniformly blurred, sitting directly behind it (no
                // vertical offset) so the soft halo is identical top/bottom/left/right.
                // 10.dp inset gives the blur room to render fully rounded on every side.
                // Behind-cards are covered with a clean face in the tile's OWN
                // container color (matching each tile's real background) — raw
                // content would peek as a busy/dark lip, but a generic surface
                // scrim made every card in the stack look white.
                val scrimColor = when (actualPage) {
                    0 -> MaterialTheme.colorScheme.primaryContainer
                    1 -> MaterialTheme.colorScheme.secondaryContainer
                    2 -> MaterialTheme.colorScheme.tertiaryContainer
                    // The globe card is a space scene — its face is space-black,
                    // so the reveal never flashes a light frame around the globe.
                    else -> Color(0xFF070B10)
                }
                val evenShadowColor = Color.Black.copy(alpha = 0.16f)
                Box(modifier = modifier.fillMaxSize().padding(10.dp)) {
                    if (elevated) {
                        // Inset the shadow box a few dp INSIDE the card so the card's
                        // opaque surface fully covers the shadow's solid core. Otherwise
                        // the un-blurred edge of the tint box shows as a hard dark seam
                        // right at the card's straight edges (the corners hid it, the
                        // straight sides didn't). With the inset, only the soft blurred
                        // halo bleeds out past the card — even on all sides.
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .padding(4.dp)
                                .blur(8.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                                .background(evenShadowColor, RoundedCornerShape(28.dp)),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(32.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 0.dp,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    // Behind-cards in the fan show a clean face in their own
                                    // container color instead of their real content (so the
                                    // black globe card, etc. never peeks as a harsh dark lip).
                                    // Ramps in across the first depth unit so a card promoting
                                    // to front reveals its real face smoothly.
                                    val cover = depth().coerceIn(0f, 1f)
                                    // Fully covered cards skip their content ENTIRELY —
                                    // re-recording four full tile draw trees on every
                                    // animation frame was the deck's main per-frame cost
                                    // (13-25ms UI-thread frames during flings).
                                    if (cover < 0.999f) drawContent()
                                    if (cover > 0.005f) drawRect(scrimColor.copy(alpha = cover))
                                },
                        ) {
                            // Own layer boundary: the scrim draw above re-executes on
                            // every animation frame, and without this layer each pass
                            // re-issued the tile's entire draw tree; with it, the pass
                            // just re-references the cached layer.
                            Box(Modifier.fillMaxSize().graphicsLayer()) {
                                when (actualPage) {
                                    0 -> NextPrayerTile(
                                        prayerTimes = prayerTimes,
                                        currentTime = currentTime,
                                        locationService = locationService,
                                        getNextPrayer = getNextPrayer,
                                        getCurrentPrayer = getCurrentPrayer,
                                        getPrayerStatus = getPrayerStatus,
                                        getPrayerTimeDisplay = getPrayerTimeDisplay,
                                        getTimeUntilNextPrayer = getTimeUntilNextPrayer,
                                        getTimeSinceCurrentPrayer = getTimeSinceCurrentPrayer,
                                        onCompassClick = onCompassClick,
                                        timeOffsets = timeOffsets,
                                        isLandscape = isLandscape,
                                        goToMosqueDurationMinutes = goToMosqueDurationMinutes,
                                    )
                                    1 -> SmartInfoTile(
                                        getSmartTitle = getSmartTitle,
                                        getSmartContent = getSmartContent,
                                        getCurrentDate = getCurrentDate,
                                        getSmartFooter = getSmartFooter,
                                        getCurrentActivity = getCurrentActivity,
                                        getPrayed = getPrayed,
                                        prayerTimes = prayerTimes,
                                        currentTime = currentTime,
                                        timeOffsets = timeOffsets,
                                        isLandscape = isLandscape,
                                    )
                                    2 -> DailyStatsTile(
                                        getPrayerProgress = getPrayerProgress,
                                        getDailyStatsTitle = getDailyStatsTitle,
                                        getDailyStatsMessage = getDailyStatsMessage,
                                        getPrayed = getPrayed,
                                        isLandscape = isLandscape,
                                        onSurahClick = onSurahClick,
                                        onSurahClickWithAyah = onSurahClickWithAyah,
                                    )
                                    3 -> QiblaGlobeTile(
                                        prayerTimes = prayerTimes,
                                        onFullscreenClick = { showGlobePopup = true },
                                        // Surface visible only when front AND the deck is at
                                        // rest — a SurfaceView ignores the deck's transforms,
                                        // so it must never punch through mid-flight.
                                        isActiveTile = (isActiveOverride ?: true) && globeLive,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ── CARD DECK ENGINE ────────────────────────────────────────────────
            // Stacked-cards microinteraction (Dribbble reference): the extra cards
            // peek out BELOW the front card. Swiping up lifts the front card off
            // the deck, lays it back, and tucks it in at the BACK while the cards
            // behind promote one slot — a true restack, no card ever fades out of
            // existence. Swiping down plays the exact same flight in reverse: the
            // card at the back rises behind the deck and lands on the front.
            //
            // One progress value drives every card:
            //     0 at rest      +1 forward cycle done      -1 backward cycle done
            // Drag, release-spring and commit all travel the same curve, so the
            // deck is fully scrubbable and can be caught mid-flight and reversed.
            // Every continuous value is read inside graphicsLayer/draw lambdas —
            // a moving deck redraws but never recomposes.
            val density = LocalDensity.current
            val deckProgress = remember { Animatable(0f) }

            // Device-tilt parallax — tilting the phone shifts each layer by a
            // depth-scaled amount so the deck gains real 3D depth.
            val tilt by rememberParallaxTilt()
            val parallaxFrontPx = with(density) { (if (isLandscape) 8.dp else 12.dp).toPx() }
            val parallaxBackPx = parallaxFrontPx * 0.3f
            // Vertical (pitch) parallax gets a larger throw than horizontal so tilting
            // the phone up/down gives a more pronounced, engaging 3D lift. (The stack
            // rests neutral at any hold angle, so this only shows while actively
            // tilting — no overlap at rest.)
            val parallaxFrontPxY = with(density) { (if (isLandscape) 16.dp else 24.dp).toPx() }
            val parallaxBackPxY = parallaxFrontPxY * 0.3f

            // Resting geometry: a RIGHT-TO-LEFT fan. The front card sits in place; each
            // card behind it steps to the LEFT only (no vertical offset) and tapers
            // slightly smaller, so the deck peeks out on the LEFT side while the TOP and
            // BOTTOM edges stay single & clean — matching the left/right edges instead of
            // showing stacked horizontal "ledge" borders. Reserve space on the left so
            // the fanned cards aren't clipped.
            // fanX must exceed the shadow blur radius (8.dp) so each card steps far
            // enough left to clear the card-in-front's shadow halo — otherwise the next
            // card sits flush inside that halo and occludes it, leaving the front card's
            // left edge a hard cut with no visible shadow (unlike its other edges). With
            // a step wider than the blur, every card (including the front) shows an even
            // soft shadow on its left edge, so all the left edges match.
            val fanX = if (isLandscape) 14.dp else 16.dp // leftward step per slot (> blur radius)
            // Upward step per slot: slightly more than the bottom-anchored scale
            // taper pulls tops down (~7.5dp/slot), so each deeper card's top edge
            // peeks a couple of dp above the one in front — the stack reads as a
            // diagonal from top-left (back) to bottom-right (front).
            val fanY = 10.dp
            val fanXPx = with(density) { fanX.toPx() }
            val fanYPx = with(density) { fanY.toPx() }
            val scaleStep = 0.035f // subtle taper — deeper cards read slightly smaller
            // Kept for the flight math below (bottom peek band no longer used at rest).
            val fanStep = 0.dp
            val fanPx = 0f
            val fanReserve = 0.dp

            // Flight tuning for the travelling card.
            val liftFraction = 0.32f // apex height as a fraction of the deck height
            val apexScale = 0.90f // card size at the apex
            val apexTilt = 32f // rotationX at the apex — the card "lies back" in flight
            val flightSplit = 0.5f // progress where the card crosses the deck (z-order flips)

            // Promotion easing — ease-in, so the deck holds its shape while the
            // travelling card lifts clear (the "spread"), then restacks briskly.
            fun promote(x: Float) = x * x

            // Finger travel equal to one full cycle; keeps the lift ~1:1 with the finger.
            fun dragDistancePx() = (deckSize.height * 0.7f).coerceAtLeast(1f)
            var pastThreshold by remember { mutableStateOf(false) }

            // Toss ONE card in `dir` (+1 forward, -1 backward) with the given spring,
            // carrying `velocity` (progress units/sec) into the flight, then commit
            // with a haptic tick as the card lands.
            val settleSpring = spring(dampingRatio = 0.85f, stiffness = 340f, visibilityThreshold = 0.001f)
            val tossOne: suspend (Int, Float, AnimationSpec<Float>) -> Unit = { dir, velocity, spec ->
                val t0 = android.os.SystemClock.uptimeMillis()
                val from = deckProgress.value
                deckProgress.animateTo(dir.toFloat(), spec, initialVelocity = velocity)
                currentTile = (currentTile + if (dir > 0) 1 else 3) % 4
                deckProgress.snapTo(0f)
                Log.d(
                    "DeckFling",
                    "🃏 tossOne dir=$dir vel=%.2f from=%.2f flight=%dms -> tile=$currentTile"
                        .format(velocity, from, android.os.SystemClock.uptimeMillis() - t0),
                )
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }

            // Single deliberate advance (dots, hint row, gentle swipes).
            val advance: suspend (Int, Float) -> Unit = { dir, velocity ->
                deckAnimating = true
                try {
                    tossOne(dir, velocity, settleSpring)
                } finally {
                    deckAnimating = false
                }
            }

            // ROULETTE fling — a continuous decelerating spin across every card.
            // Per-card spring flights gave the wheel a pulsing fast-slow-fast
            // rhythm (each spring decelerates into its own landing). Instead the
            // velocity is the through-line: intermediate cards fly at constant
            // speed matched to the finger, friction decays it card to card, and
            // only the last card decelerates — one spin, ticking past like a
            // roulette wheel under friction (haptic per tick).
            val flingWheel: suspend (Int, Float) -> Unit = { dir, speed ->
                // Cap at 3 — all four would spin a full loop back to the same tile.
                val cards = (1 + (kotlin.math.abs(speed) / 3f).toInt()).coerceIn(1, 3)
                deckTargetTile = (((currentTile + dir * cards) % 4) + 4) % 4
                deckAnimating = true
                Log.d("DeckFling", "🎡 wheel start: speed=%.2f cards=$cards".format(speed))
                // DEBUG frame monitor: flags any frame gap over ~2 vsyncs while the
                // wheel spins — catches heavy tiles (GL globe restack, etc.)
                // stalling the flight at card boundaries.
                val monitor = coroutineScope.launch {
                    var last = androidx.compose.runtime.withFrameNanos { it }
                    while (true) {
                        val now = androidx.compose.runtime.withFrameNanos { it }
                        val ms = (now - last) / 1_000_000
                        if (ms > 20) Log.w("DeckFling", "🐢 SLOW FRAME ${ms}ms during wheel (tile=$currentTile)")
                        last = now
                    }
                }
                try {
                    // Each intermediate card flies at CONSTANT velocity, its tween
                    // duration derived from the live speed — so every card enters
                    // exactly as fast as the previous one left (no per-card spring
                    // landings, no pulsing). Friction decays the speed card to
                    // card, and the LAST card spring-settles from the remaining
                    // velocity, gliding the wheel to rest.
                    var vel = kotlin.math.abs(speed).coerceAtMost(8f)
                    for (i in 0 until cards - 1) {
                        // Remaining distance of this cycle (first card may already
                        // be partly carried by the finger).
                        val distance = 1f - (deckProgress.value * dir).coerceIn(0f, 1f)
                        val ms = (1000f * distance / vel).toInt().coerceIn(40, 400)
                        tossOne(dir, dir * vel, tween(ms, easing = LinearEasing))
                        vel *= 0.7f
                    }
                    tossOne(dir, dir * vel, settleSpring)
                } finally {
                    monitor.cancel()
                    deckAnimating = false
                    Log.d("DeckFling", "🎡 wheel done at tile=$currentTile")
                }
            }

            // SELF-HEALER: a release/tap job cancelled in the wrong window can
            // strand the deck displaced without a commit — worst case fully
            // promoted (|progress| ≈ 1), where the card the user SEES in front is
            // not the card `currentTile` says (dots point at the wrong tile and
            // the globe never activates). Whenever the deck sits idle displaced,
            // finish the toss it was on (or spring home from a small displacement).
            LaunchedEffect(Unit) {
                while (true) {
                    kotlinx.coroutines.delay(300)
                    if (deckDragging || deckAnimating) continue
                    if (deckJob?.isActive == true || deckProgress.isRunning) continue
                    val p = deckProgress.value
                    if (kotlin.math.abs(p) < 0.02f) continue
                    Log.w("DeckFling", "🩹 heal: deck stranded at %.2f — reconciling".format(p))
                    deckJob = coroutineScope.launch {
                        if (kotlin.math.abs(p) > 0.5f) {
                            val dir = if (p > 0f) 1 else -1
                            deckTargetTile = (((currentTile + dir) % 4) + 4) % 4
                            advance(dir, 0f)
                        } else {
                            deckProgress.animateTo(0f, settleSpring)
                        }
                    }
                }
            }

            Box(
                modifier = pagerModifier
                    // Reserve room on the START (left) so the right-to-left fan of
                    // behind-cards has space to peek left without being clipped.
                    // 2.5 steps is enough: the bottom-center scale taper pulls the
                    // deep cards back in, so the fan never reaches the full 3-step
                    // extent even with the blur halo — the saved space goes to
                    // card width.
                    .padding(
                        start = fanX * 2.5f,
                        end = if (isLandscape) 4.dp else 2.dp,
                    )
                    .onSizeChanged { deckSize = it }
                    // NOTE: no hard clip — the travelling card must rise above the
                    // deck. Every card clips itself to its own rounded shape.
                    // 2-AXIS TOSS: both axes scrub the deck — up OR LEFT tosses the
                    // front card back (matching the leftward fan and the ‹ › hint row),
                    // down or right brings the previous card forward. A gentle carry
                    // settles one card on the spring; a hard flick hands off to the
                    // wheel and keeps the stack shuffling, more cards for harder flicks.
                    .pointerInput(Unit) {
                        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        // Scrub target accumulated locally: reading deckProgress.value
                        // per event lags behind the queued snapTo coroutines and makes
                        // fast scrubs feel rubbery.
                        var target = 0f
                        detectDragGestures(
                            onDragStart = {
                                // Catch the deck mid-flight: stop the wheel/settle so
                                // the finger scrubs from wherever the cards are now.
                                deckJob?.cancel()
                                deckDragging = true
                                tracker.resetTracking()
                                target = deckProgress.value
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)
                                // Up (−y) and left (−x) both advance; clamped to one
                                // cycle per gesture. A tick marks the point of no return.
                                target = (target - (dragAmount.y + dragAmount.x) / dragDistancePx())
                                    .coerceIn(-1f, 1f)
                                val next = target
                                val crossed = kotlin.math.abs(next) > 0.3f
                                if (crossed && !pastThreshold) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                pastThreshold = crossed
                                coroutineScope.launch { deckProgress.snapTo(next) }
                            },
                            onDragEnd = {
                                pastThreshold = false
                                deckDragging = false
                                // Velocity in progress units/sec; up or left = forward = positive.
                                val pxPerSec = tracker.calculateVelocity()
                                val v = (-(pxPerSec.y + pxPerSec.x) / dragDistancePx()).coerceIn(-8f, 8f)
                                val here = target
                                val dir = when {
                                    v > 0.8f -> 1 // flick up/left
                                    v < -0.8f -> -1 // flick down/right
                                    here > 0.25f && v > -0.4f -> 1 // carried far enough, not flicked back
                                    here < -0.25f && v < 0.4f -> -1
                                    else -> 0
                                }
                                Log.d(
                                    "DeckFling",
                                    "👆 release: px/s=(%.0f, %.0f) v=%.2f here=%.2f dir=$dir -> %s"
                                        .format(
                                            pxPerSec.x,
                                            pxPerSec.y,
                                            v,
                                            here,
                                            when {
                                                dir == 0 -> "spring home"
                                                kotlin.math.abs(v) > 0.8f -> "WHEEL"
                                                else -> "single advance"
                                            },
                                        ),
                                )
                                deckJob = coroutineScope.launch {
                                    if (dir != 0) {
                                        if (kotlin.math.abs(v) > 0.8f) {
                                            // FAST FLING: harder flicks shuffle more cards.
                                            flingWheel(dir, v)
                                        } else {
                                            // Slow carry past the commit point — soft spring settle.
                                            deckTargetTile = (((currentTile + dir) % 4) + 4) % 4
                                            advance(dir, v)
                                        }
                                    } else {
                                        // Not enough intent — spring home with the leftover momentum.
                                        deckProgress.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f, visibilityThreshold = 0.001f),
                                            initialVelocity = v,
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                pastThreshold = false
                                deckDragging = false
                                deckJob = coroutineScope.launch { deckProgress.animateTo(0f, settleSpring) }
                            },
                        )
                    },
            ) {
                // The only discrete state the deck recomposes on: which card is in
                // flight (drag direction) and which side of the deck it is on.
                val forward by remember { derivedStateOf { deckProgress.value >= 0f } }
                val flyingOnTop by remember {
                    derivedStateOf {
                        val v = deckProgress.value
                        (if (v >= 0f) v else 1f + v) < flightSplit
                    }
                }

                repeat(4) { position ->
                    val page = (currentTile + position) % 4
                    val isFlying = if (forward) position == 0 else position == 3

                    // Keyed by page: when the deck order rotates on commit, Compose
                    // MOVES each tile's subtree instead of rebuilding it, so tile
                    // state (players, sensors, the GL globe) survives every toss.
                    key(page) {
                        TileCard(
                            actualPage = page,
                            isActiveOverride = if (position == 0) null else false,
                            // Every card in the fan casts a shadow so the stack reads with
                            // real depth (they're offset up-left, so shadows don't leak as
                            // a hard line behind the front card).
                            elevated = true,
                            depth = {
                                val v = deckProgress.value.coerceIn(-1f, 1f)
                                if (isFlying) {
                                    val q = if (v >= 0f) v else 1f + v
                                    if (q < flightSplit) {
                                        0f
                                    } else {
                                        3f * FastOutSlowInEasing.transform((q - flightSplit) / (1f - flightSplit))
                                    }
                                } else {
                                    val slot = if (v >= 0f) position - promote(v) else position + promote(-v)
                                    slot.coerceIn(0f, 3f)
                                }
                            },
                            modifier = Modifier
                                .zIndex(
                                    if (!isFlying) {
                                        6f - position
                                    } else if (flyingOnTop) {
                                        10f
                                    } else {
                                        2f
                                    },
                                )
                                .padding(bottom = fanReserve)
                                .graphicsLayer {
                                    val v = deckProgress.value.coerceIn(-1f, 1f)
                                    transformOrigin = TransformOrigin(0.5f, 1f)
                                    if (isFlying) {
                                        // FLIGHT: lift off ~1:1 with the finger, lie back
                                        // and shrink to the apex, then descend behind the
                                        // deck into the back slot. Backward runs q from 1
                                        // to 0 — the same path, time-reversed.
                                        cameraDistance = 20f * this.density
                                        val q = if (v >= 0f) v else 1f + v
                                        val lift = deckSize.height * liftFraction
                                        if (q < flightSplit) {
                                            val t = q / flightSplit
                                            translationX = tilt.x * parallaxFrontPx
                                            translationY = -lift * t + tilt.y * parallaxFrontPxY
                                            val s = 1f - (1f - apexScale) * t
                                            scaleX = s
                                            scaleY = s
                                            rotationX = apexTilt * t
                                        } else {
                                            val t = FastOutSlowInEasing.transform((q - flightSplit) / (1f - flightSplit))
                                            val par = lerp(parallaxFrontPx, parallaxBackPx, t)
                                            val parY = lerp(parallaxFrontPxY, parallaxBackPxY, t)
                                            // Descend into the deepest fan slot (slot 3):
                                            // up-and-left, matching the resting fan.
                                            translationX = lerp(0f, -fanXPx * 3f, t) + tilt.x * par
                                            translationY = lerp(-lift, -fanYPx * 3f, t) + tilt.y * parY
                                            val s = lerp(apexScale, 1f - scaleStep * 3f, t)
                                            scaleX = s
                                            scaleY = s
                                            rotationX = apexTilt * (1f - t)
                                        }
                                    } else {
                                        // STACK: diagonal right-to-left fan. `slot` runs 0
                                        // (front) .. 3 (deepest); each step shifts the card
                                        // up-and-to-the-left and tapers it smaller, so the
                                        // deck opens toward the top-left like a fanned hand.
                                        val slot = (if (v >= 0f) position - promote(v) else position + promote(-v))
                                            .coerceIn(0f, 3f)
                                        val par = lerp(parallaxFrontPx, parallaxBackPx, slot / 3f)
                                        val parY = lerp(parallaxFrontPxY, parallaxBackPxY, slot / 3f)
                                        translationX = -fanXPx * slot + tilt.x * par
                                        translationY = -fanYPx * slot + tilt.y * parY
                                        val s = 1f - scaleStep * slot
                                        scaleX = s
                                        scaleY = s
                                    }
                                },
                        )
                    }
                }
            }

            // Page indicators for swipeable tiles - compact in landscape, CLICKABLE & SWIPEABLE to navigate
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (isLandscape) 2.dp else 1.dp)
                    .pointerInput(Unit) {
                        // Swipe gesture on the dots row
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onDragEnd = {
                                // Swipe threshold: 50 pixels
                                if (kotlin.math.abs(totalDrag) > 50) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    deckJob?.cancel()
                                    deckTargetTile = (((currentTile + if (totalDrag < 0) 1 else -1) % 4) + 4) % 4
                                    deckJob = coroutineScope.launch {
                                        advance(if (totalDrag < 0) 1 else -1, 0f)
                                    }
                                }
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                totalDrag += dragAmount
                            },
                        )
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(4) { index ->
                    val isSelected = currentTile == index
                    // Smaller indicators in landscape
                    val selectedSize = if (isLandscape) 8.dp else 12.dp
                    val unselectedSize = if (isLandscape) 6.dp else 8.dp
                    Box(
                        modifier = Modifier
                            .size(if (isSelected) selectedSize else unselectedSize)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                },
                            )
                            .clickable {
                                // Haptic feedback on tap
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

                                // Tap on the tile that's already front with the deck
                                // at rest: nothing to do — and cancelling deckJob here
                                // could kill another toss's pending commit.
                                if (index == currentTile && kotlin.math.abs(deckProgress.value) < 0.02f) {
                                    return@clickable
                                }

                                // Toss the deck onto the tapped tile via the shortest
                                // path, one card at a time.
                                deckJob?.cancel()
                                deckTargetTile = index
                                deckJob = coroutineScope.launch {
                                    var guard = 0
                                    while (currentTile != index && guard < 4) {
                                        val fwd = ((index - currentTile) + 4) % 4
                                        advance(if (fwd <= 2) 1 else -1, 0f)
                                        guard++
                                    }
                                }
                            },
                    )
                    if (index < 3) {
                        Spacer(modifier = Modifier.width(if (isLandscape) 4.dp else 8.dp))
                    }
                }
            }

            // Professional swipe hint - hidden in landscape to maximize tile space, SWIPEABLE to navigate
            if (!isLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            // Swipe gesture on the hint row
                            var totalDrag = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { totalDrag = 0f },
                                onDragEnd = {
                                    // Swipe threshold: 50 pixels
                                    if (kotlin.math.abs(totalDrag) > 50) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        deckJob?.cancel()
                                        deckTargetTile = (((currentTile + if (totalDrag < 0) 1 else -1) % 4) + 4) % 4
                                        deckJob = coroutineScope.launch {
                                            advance(if (totalDrag < 0) 1 else -1, 0f)
                                        }
                                    }
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    totalDrag += dragAmount
                                },
                            )
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronLeft,
                        contentDescription = "Swipe left",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Swipe for more insights",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Swipe right",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Globe fullscreen popup overlay
        if (showGlobePopup) {
            prayerTimes?.location?.let { locationData ->
                GlobePopupScreen(
                    userLatitude = locationData.latitude,
                    userLongitude = locationData.longitude,
                    onDismiss = { showGlobePopup = false },
                )
            }
        }
    }
}

@Composable
private fun NextPrayerTile(
    prayerTimes: DayPrayerTimes?,
    currentTime: LocalTime,
    locationService: EnhancedLocationService,
    getNextPrayer: () -> Pair<String, LocalTime>?,
    getCurrentPrayer: () -> Pair<String, LocalTime>?,
    getPrayerStatus: (String) -> String,
    getPrayerTimeDisplay: (String) -> String,
    getTimeUntilNextPrayer: () -> String,
    getTimeSinceCurrentPrayer: () -> String,
    onCompassClick: () -> Unit,
    timeOffsets: PrayerTimeOffsets = PrayerTimeOffsets(),
    isLandscape: Boolean = false,
    isCarouselScrolling: Boolean = false,
    isActiveTile: Boolean = true,
    goToMosqueDurationMinutes: (String) -> Int = { 20 },
) {
    val view = LocalView.current
    val isDarkTheme = LocalDarkTheme.current
    val tileInk = MaterialTheme.colorScheme.onSurface
    val mainPrayer = getNextPrayer() ?: getCurrentPrayer()
    // Show prayer tile if we have prayer data, even if mainPrayer logic fails
    if (mainPrayer != null || prayerTimes != null) {
        // Match the deck's outer card exactly: 32dp corners, NO border. The inner
        // tile previously used 22dp + a 1.5dp border, which showed as a darker rim
        // and a mismatched corner against the 32dp outer card. Keep only the colored
        // fill + tonal elevation.
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = predictionHeroBrush(),
                    shape = RoundedCornerShape(32.dp),
                ),
            shape = RoundedCornerShape(32.dp),
            color = Color.Transparent,
            tonalElevation = 0.dp,
        ) {
            // Shared compass interaction state
            var isPressed by remember { mutableStateOf(false) }
            val compassScale by animateFloatAsState(
                targetValue = if (isPressed) 0.95f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessHigh,
                ),
                label = "compassPressScale",
            )
            val compassSizeFallback = if (isLandscape) 140.dp else 148.dp

            // Shared sync content
            val syncContent = remember(prayerTimes, currentTime, timeOffsets, goToMosqueDurationMinutes) {
                SmartContentUtils.getNotificationSyncContent(prayerTimes, currentTime, timeOffsets, goToMosqueDurationMinutes)
            }

            // Shared compass composable
            @Composable
            fun CompassGlobe(modifier: Modifier = Modifier) {
                Box(
                    modifier = Modifier
                        .then(
                            // Portrait: a larger globe that bleeds slightly past the row
                            // height into the tile padding, leaving the text column
                            // narrower (it wraps to more lines).
                            if (isLandscape) {
                                Modifier.fillMaxHeight(0.85f).aspectRatio(1f)
                            } else {
                                Modifier.requiredSize(148.dp)
                            },
                        )
                        .offset(x = if (isLandscape) 0.dp else 12.dp),
                ) {
                    Box(
                        modifier = modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = compassScale
                                scaleY = compassScale
                                clip = true
                                shape = CircleShape
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        isPressed = true
                                        tryAwaitRelease()
                                        isPressed = false
                                    },
                                    onTap = {
                                        view.performHapticFeedback(
                                            HapticFeedbackConstants.CONTEXT_CLICK,
                                            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
                                        )
                                        onCompassClick()
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        CompassProgressIndicator(
                            progress = 0.7f,
                            modifier = Modifier.fillMaxSize(),
                            size = compassSizeFallback,
                            locationService = locationService,
                            userLatitude = prayerTimes?.location?.latitude ?: 0.0,
                            userLongitude = prayerTimes?.location?.longitude ?: 0.0,
                            showGlobe = isActiveTile && !isCarouselScrolling,
                        )
                    }
                }
            }

            // Shared text content composable
            @Composable
            fun PrayerTextContent() {
                if (syncContent != null) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(if (isLandscape) 4.dp else 6.dp),
                    ) {
                        Text(
                            text = syncContent.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = tileInk.copy(alpha = 0.68f),
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = syncContent.content,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 22.sp,
                                letterSpacing = (-0.4).sp,
                            ),
                            color = tileInk,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 24.sp,
                        )
                        if (syncContent.nextPrayerInfo.isNotEmpty()) {
                            Column(
                                modifier = Modifier.padding(top = if (isLandscape) 2.dp else 8.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = "NEXT PRAYER",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        letterSpacing = 0.8.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = syncContent.nextPrayerInfo.substringAfter('•').trim(),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 14.sp,
                                        letterSpacing = 0.sp,
                                    ),
                                    color = tileInk.copy(alpha = 0.9f),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                } else if (mainPrayer != null) {
                    val prayerName = mainPrayer.first
                    val prayerStatus = getPrayerStatus(prayerName)
                    val prayerTime = getPrayerTimeDisplay(prayerName)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Next Prayer: ${getPrayerDisplayName(prayerName)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = tileInk.copy(alpha = 0.72f),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$prayerStatus • $prayerTime",
                            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, letterSpacing = (-0.4).sp),
                            color = tileInk,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 24.sp,
                        )
                    }
                } else if (prayerTimes != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Next Prayer: Fajr",
                            style = MaterialTheme.typography.titleSmall,
                            color = tileInk.copy(alpha = 0.72f),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Tomorrow • ${getPrayerTimeDisplay("Fajr")}",
                            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, letterSpacing = (-0.4).sp),
                            color = tileInk,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 24.sp,
                        )
                    }
                }
            }

            if (isLandscape) {
                // LANDSCAPE: Column(SpaceBetween) matching Smart Tracking layout
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Header at top
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ReferenceTileIcon(
                            glyph = FlaticonIcons.SCHEDULE,
                            contentDescription = "Smart Prediction",
                            accentColor = MaterialTheme.colorScheme.primary,
                            compact = true,
                        )
                        Text(
                            text = "Smart Prediction",
                            style = MaterialTheme.typography.labelLarge,
                            color = tileInk,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    // Content in middle with text + compass
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            PrayerTextContent()
                        }
                        CompassGlobe()
                    }
                }
            } else {
                // PORTRAIT: Column with header on top, then Row(text + compass) filling space
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 20.dp, top = 18.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ReferenceTileIcon(
                            glyph = FlaticonIcons.SCHEDULE,
                            contentDescription = "Smart Prediction",
                            accentColor = MaterialTheme.colorScheme.primary,
                            compact = true,
                        )
                        Text(
                            text = "Smart Prediction",
                            style = MaterialTheme.typography.labelLarge,
                            color = tileInk,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    // Content Row with text + compass
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(top = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 4.dp),
                            verticalArrangement = Arrangement.Top,
                        ) {
                            PrayerTextContent()
                        }
                        CompassGlobe()
                    }
                }
            }
        }
    } else {
        // Fallback if no prayer data - Beautiful loading state
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // Beautiful loading indicator
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 3.dp,
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Calculating Prayer Times",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Text(
                    text = "Getting your location...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SmartInfoTile(
    getSmartTitle: () -> String,
    getSmartContent: () -> String,
    getCurrentDate: () -> String,
    getSmartFooter: () -> String,
    getCurrentActivity: () -> String,
    getPrayed: () -> Int = { 0 },
    prayerTimes: DayPrayerTimes? = null,
    currentTime: LocalTime,
    timeOffsets: PrayerTimeOffsets = PrayerTimeOffsets(),
    isLandscape: Boolean = false,
) {
    // State for bubble popup
    var selectedPrayer by remember { mutableStateOf<com.starception.submission.feature.prayertimes.components.PrayerBubbleData?>(null) }
    val view = LocalView.current
    val isDarkTheme = LocalDarkTheme.current
    val tileInk = if (isDarkTheme) MaterialTheme.colorScheme.onSurface else HomeReferenceInk
    // Match the deck's outer card: 32dp corners, no border (see NextPrayerTile).
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = referenceHeroBrush(MaterialTheme.colorScheme.secondary),
                shape = RoundedCornerShape(32.dp),
            ),
        shape = RoundedCornerShape(32.dp),
        color = Color.Transparent,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isLandscape) 16.dp else 18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Header: Icon + Title (matching Quran Player style)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(bottom = if (isLandscape) 0.dp else 2.dp),
            ) {
                ReferenceTileIcon(
                    glyph = FlaticonIcons.SALAH_TRAINING,
                    contentDescription = "Smart Tracking",
                    accentColor = HomeReferenceGold,
                    compact = isLandscape,
                )
                Text(
                    text = "Smart Tracking",
                    style = if (isLandscape) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    color = tileInk,
                    fontWeight = FontWeight.Bold,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = if (isLandscape) 8.dp else 12.dp, bottom = if (isLandscape) 4.dp else 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Main content - Side-by-side layout with proper alignment
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.Top,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Content row with side-by-side columns for professional layout
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left: Prayers Done column
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Prayer indicators (F D A M I) - Compact to fit all 5
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val prayers = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
                                val prayerInitials = listOf("F", "D", "A", "M", "I")

                                prayerInitials.forEachIndexed { index, initial ->
                                    val isPrayed = com.starception.submission.util.PrayerTracker.isPrayerMarkedToday(prayers[index])
                                    val prayerName = prayers[index]

                                    // Get prayer time from prayerTimes
                                    val prayerTime = prayerTimes?.let {
                                        when (prayerName) {
                                            "Fajr" -> it.fajr
                                            "Dhuhr" -> it.dhuhr
                                            "Asr" -> it.asr
                                            "Maghrib" -> it.maghrib
                                            "Isha" -> it.isha
                                            else -> null
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clickable(
                                                indication = null,
                                                interactionSource = remember { MutableInteractionSource() },
                                            ) {
                                                // Create bubble data and show popup
                                                android.util.Log.d("PrayerBubble", "Prayer clicked: $prayerName, prayerTime: $prayerTime")
                                                if (prayerTime != null) {
                                                    selectedPrayer = com.starception.submission.feature.prayertimes.components.PrayerBubbleData(
                                                        name = prayerName,
                                                        arabicName = com.starception.submission.feature.prayertimes.components.getArabicPrayerName(prayerName),
                                                        time = prayerTime.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a")),
                                                        isPrayed = isPrayed,
                                                        initial = initial,
                                                        prayerTime = prayerTime, // Pass actual prayer time for countdown
                                                    )
                                                    android.util.Log.d("PrayerBubble", "Bubble data created, showing popup")
                                                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                                } else {
                                                    android.util.Log.e("PrayerBubble", "prayerTime is null for $prayerName")
                                                }
                                            }
                                            .background(
                                                color = if (isPrayed) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.15f)
                                                },
                                                shape = CircleShape,
                                            )
                                            .border(
                                                width = if (isPrayed) 0.dp else 1.dp,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.3f),
                                                shape = CircleShape,
                                            )
                                            .wrapContentSize(Alignment.Center),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = initial,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                lineHeight = 11.sp,
                                                platformStyle = PlatformTextStyle(
                                                    includeFontPadding = false,
                                                ),
                                            ),
                                            color = if (isPrayed) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.5f)
                                            },
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }

                            // Label
                            Text(
                                text = "Prayers Tracker",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    letterSpacing = 0.5.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f),
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            )
                        }

                        // Vertical divider with gradient effect
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(60.dp)
                                .background(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f),
                                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f),
                                            Color.Transparent,
                                        ),
                                    ),
                                    shape = RoundedCornerShape(1.dp),
                                ),
                        )

                        // Right: Current Activity column with Position detection
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            // Value - Use StateFlow for real-time updates
                            val currentActivityFlow = com.starception.submission.util.ActivityTracker.currentActivity
                            val currentActivity by currentActivityFlow.collectAsStateWithLifecycle()
                            val context = LocalContext.current
                            val needsPermissions = currentActivity.startsWith("Need:")

                            Column(
                                modifier = if (needsPermissions) {
                                    Modifier.clickable {
                                        // Request permissions when clicked if needed
                                        requestActivityPermissions(context)
                                    }
                                } else {
                                    Modifier
                                },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                // Animated flip text like airport board
                                AnimatedFlipText(
                                    text = currentActivity,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 22.sp,
                                        letterSpacing = (-0.3).sp,
                                    ),
                                    color = if (needsPermissions) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )

                                // Phone Position Display (text only, no icon)
                                val phonePositionFlow = com.starception.submission.util.ActivityTracker.phonePosition
                                val phonePosition by phonePositionFlow.collectAsStateWithLifecycle()

                                // Position badge without icon
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .padding(vertical = 2.dp)
                                        .background(
                                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                                            shape = RoundedCornerShape(8.dp),
                                        )
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = when (phonePosition) {
                                            "HAND" -> "In Hand"
                                            "POCKET" -> "In Pocket"
                                            "DESK" -> "On Desk"
                                            else -> "Unknown"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            letterSpacing = 0.3.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.tertiary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }

                                // Label - only show when permissions needed
                                if (needsPermissions) {
                                    Text(
                                        text = "Tap to grant permissions",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 11.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Footer with notification mode selector
            val context = androidx.compose.ui.platform.LocalContext.current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clickable {
                        // Cycle through notification modes with persistence
                        com.starception.submission.util.ActivityTracker.cycleNotificationMode(context)
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Dynamic icon and text based on notification mode
                val notificationMode by com.starception.submission.util.ActivityTracker.notificationMode.collectAsStateWithLifecycle()

                val (icon, text, alpha) = when (notificationMode) {
                    com.starception.submission.util.NotificationMode.SPEAKER ->
                        Triple(Icons.Default.VolumeUp, "Alerts Enabled", 0.8f)
                    com.starception.submission.util.NotificationMode.VIBRATE ->
                        Triple(Icons.Default.Vibration, "Haptics Only", 0.7f)
                    com.starception.submission.util.NotificationMode.MUTE ->
                        Triple(Icons.Default.VolumeOff, "Silent Mode", 0.4f)
                }

                Icon(
                    imageVector = icon,
                    contentDescription = "Notification mode: $text",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = alpha),
                    modifier = Modifier.size(20.dp),
                )

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = alpha),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    // Show 3D Bubble Popup when prayer is selected
    selectedPrayer?.let { prayerData ->
        com.starception.submission.feature.prayertimes.components.PrayerBubblePopup(
            prayerData = prayerData,
            onDismiss = { selectedPrayer = null },
            onTogglePrayer = { prayerName, newStatus ->
                // Toggle prayer status using PrayerTracker
                com.starception.submission.util.PrayerTracker.togglePrayerStatus(prayerName)
                android.util.Log.i("SmartTracking", "Prayer $prayerName ${if (newStatus) "marked" else "unmarked"} from balloon popup")

                // Update the selected prayer data to reflect the new status
                selectedPrayer = prayerData.copy(isPrayed = newStatus)
            },
        )
    }
}

/**
 * Qibla Globe Tile - 3D Earth showing direction from user location to Makkah
 *
 * Displays a NASA WorldWind 3D globe with:
 * - User's current location marker
 * - Kaaba location in Makkah
 * - Great circle path showing Qibla direction
 * - Fullscreen button to open interactive popup
 */
@Composable
private fun QiblaGlobeTile(
    prayerTimes: DayPrayerTimes?,
    onFullscreenClick: () -> Unit = {},
    isActiveTile: Boolean = true,
    showFullscreenButton: Boolean = true,
) {
    val density = LocalDensity.current
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh

    // Create backdrop for liquid glass effect
    val backdrop = rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }

    // Match the deck's outer card: 32dp corners, no border (see NextPrayerTile).
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(32.dp),
        color = surfaceColor,
        tonalElevation = 4.dp,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            prayerTimes?.location?.let { locationData ->
                // ONE live globe for the lifetime of the deck. Stacking the tile
                // no longer swaps the GL view for a static box (the recreate
                // flashed black every time the card came back); instead the view
                // stays composed and QiblaGlobeView hides its surface + pauses
                // its render thread and sensors while inactive, then shows and
                // refreshes when the card lands on front.
                QiblaGlobeView(
                    userLatitude = locationData.latitude,
                    userLongitude = locationData.longitude,
                    modifier = Modifier.fillMaxSize(),
                    showControls = isActiveTile,
                    isActiveTile = isActiveTile,
                    surfaceCornerRadius = 32.dp,
                )

                // Fullscreen button in top-left corner (with liquid glass effect)
                if (isActiveTile && showFullscreenButton) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .size(36.dp)
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { CircleShape },
                                effects = {
                                    vibrancy()
                                    lens(with(density) { 6.dp.toPx() }, with(density) { 12.dp.toPx() })
                                },
                            )
                            .clickable { onFullscreenClick() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Fullscreen,
                            contentDescription = "Open fullscreen globe",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            } ?: run {
                // Fallback when no location data - show loading or default
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(24.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Loading Qibla Globe...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/**
 * Animated flip text component like airport arrival/departure boards
 */
@Composable
private fun AnimatedFlipText(
    text: String,
    style: TextStyle,
    color: Color,
    fontWeight: FontWeight,
    maxLines: Int,
    modifier: Modifier = Modifier,
) {
    var currentText by remember { mutableStateOf(text) }
    var previousText by remember { mutableStateOf(text) }

    // Detect text change and trigger animation
    LaunchedEffect(text) {
        if (text != currentText) {
            previousText = currentText
            currentText = text
        }
    }

    // Animation for flip effect
    val animationProgress = remember { Animatable(0f) }

    LaunchedEffect(currentText) {
        if (currentText != previousText) {
            animationProgress.snapTo(0f)
            animationProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 400,
                    easing = FastOutSlowInEasing,
                ),
            )
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        // Show previous text flipping out
        if (animationProgress.value < 0.5f) {
            Text(
                text = previousText,
                style = style,
                color = color.copy(alpha = 1f - (animationProgress.value * 2)),
                textAlign = TextAlign.Center,
                fontWeight = fontWeight,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .graphicsLayer {
                        rotationX = animationProgress.value * 90f
                        cameraDistance = 8f * density
                    },
            )
        }
        // Show new text flipping in
        else {
            Text(
                text = currentText,
                style = style,
                color = color.copy(alpha = (animationProgress.value - 0.5f) * 2),
                textAlign = TextAlign.Center,
                fontWeight = fontWeight,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .graphicsLayer {
                        rotationX = -90f + ((animationProgress.value - 0.5f) * 180f)
                        cameraDistance = 8f * density
                    },
            )
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
private fun DailyStatsTile(
    getPrayerProgress: () -> Pair<Int, Int>,
    getDailyStatsTitle: () -> String,
    getDailyStatsMessage: () -> String,
    getPrayed: () -> Int = { 0 },
    isLandscape: Boolean = false,
    onSurahClick: (Int) -> Unit = {},
    onSurahClickWithAyah: (surahNumber: Int, ayahNumber: Int) -> Unit = { _, _ -> },
) {
    val view = LocalView.current
    val context = LocalContext.current
    val isDarkTheme = LocalDarkTheme.current
    val tileInk = if (isDarkTheme) MaterialTheme.colorScheme.onSurface else HomeReferenceInk
    val audioDownloadHelper = remember {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            AudioDownloadHelperEntryPoint::class.java,
        ).audioDownloadHelper()
    }
    val viewModel: QuranPlayerViewModel = viewModel {
        QuranPlayerViewModel(context, audioDownloadHelper)
    }

    // QuranRepository for notes search
    val quranRepository = remember { QuranRepository(context) }

    var showSurahList by remember { mutableStateOf(false) }

    // Audio permission state for Quran playback
    val audioPermissionState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        rememberPermissionState(permission = Manifest.permission.READ_MEDIA_AUDIO)
    } else {
        rememberPermissionState(permission = Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    // Handle permission changes
    LaunchedEffect(audioPermissionState.status) {
        if (audioPermissionState.status is PermissionStatus.Granted) {
            viewModel.clearPermissionError()
        }
    }

    // Match the deck's outer card: 32dp corners, no border (see NextPrayerTile).
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = referenceHeroBrush(MaterialTheme.colorScheme.tertiary),
                shape = RoundedCornerShape(32.dp),
            ),
        shape = RoundedCornerShape(32.dp),
        color = Color.Transparent,
        tonalElevation = 0.dp,
    ) {
        if (showSurahList) {
            // Search query state
            var searchQuery by remember { mutableStateOf("") }

            // Notes search state
            var filteredNotes by remember { mutableStateOf<List<AyahNoteEntity>>(emptyList()) }
            var isSearchingNotes by remember { mutableStateOf(false) }

            // Search notes when query changes
            LaunchedEffect(searchQuery) {
                if (searchQuery.isBlank()) {
                    filteredNotes = emptyList()
                } else {
                    isSearchingNotes = true
                    filteredNotes = quranRepository.searchNotes(searchQuery)
                    isSearchingNotes = false
                }
            }

            // Filter surahs based on search query
            val filteredSurahs = remember(searchQuery) {
                if (searchQuery.isBlank()) {
                    QuranData.surahs
                } else {
                    QuranData.surahs.filter { surah ->
                        surah.nameEnglish.contains(searchQuery, ignoreCase = true) ||
                            surah.nameArabic.contains(searchQuery, ignoreCase = true) ||
                            surah.number.toString().contains(searchQuery)
                    }
                }
            }

            // Get selected Arabic font from SharedPreferences
            val context = androidx.compose.ui.platform.LocalContext.current
            val prefs = context.getSharedPreferences("quran_prefs", android.content.Context.MODE_PRIVATE)
            val selectedFont = prefs.getString("arabic_font", "indopak_script") ?: "indopak_script"
            val arabicFontFamily = when (selectedFont) {
                "pdms_saleem" -> QuranFonts.PDMSSaleem
                "noor_e_hidayat" -> QuranFonts.NoorEHidayat
                "thabit" -> QuranFonts.Thabit
                "uthmani_script" -> QuranFonts.UthmanicScript
                "indopak_script" -> QuranFonts.IndoPakScript
                else -> QuranFonts.PDMSSaleem
            }

            // LIST VIEW - Show scrollable Surah list with Material 3 expressive design
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp, start = 16.dp, end = 16.dp, bottom = 8.dp),
            ) {
                // Header with search bar and close button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Search bar with Material 3 design - compact size
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        placeholder = {
                            Text(
                                text = "Search by name or number...",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.4f),
                            focusedIndicatorColor = MaterialTheme.colorScheme.tertiary,
                            unfocusedIndicatorColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f),
                        ),
                        textStyle = MaterialTheme.typography.bodySmall,
                    )

                    // Close button
                    Surface(
                        onClick = {
                            view.performHapticFeedback(
                                HapticFeedbackConstants.CONTEXT_CLICK,
                                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
                            )
                            showSurahList = false
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                    ) {
                        Text(
                            text = "Close",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Results count
                if (searchQuery.isNotEmpty()) {
                    val totalResults = filteredSurahs.size + filteredNotes.size
                    Text(
                        text = "$totalResults result${if (totalResults != 1) "s" else ""}" +
                            if (filteredNotes.isNotEmpty()) " (${filteredNotes.size} note${if (filteredNotes.size != 1) "s" else ""})" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }

                // Scrollable Surah list with compact spacing
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(filteredSurahs) { surah ->
                        val index = surah.number - 1
                        Surface(
                            onClick = {
                                view.performHapticFeedback(
                                    HapticFeedbackConstants.CONTEXT_CLICK,
                                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
                                )
                                // Navigate to Surah detail screen
                                showSurahList = false
                                onSurahClick(surah.number)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = if (index == viewModel.currentSurahIndex) {
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.4f)
                            },
                            border = if (index == viewModel.currentSurahIndex) {
                                androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.tertiary)
                            } else {
                                null
                            },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // Smaller number badge
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f),
                                    modifier = Modifier.size(26.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        Text(
                                            text = "${surah.number}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.tertiary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                        )
                                    }
                                }

                                // Surah names - compact and professional
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = surah.nameArabic,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = arabicFontFamily,
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = surah.nameEnglish,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 11.sp,
                                    )
                                }

                                // Play button - tap to play audio
                                IconButton(
                                    onClick = {
                                        view.performHapticFeedback(
                                            HapticFeedbackConstants.CONTEXT_CLICK,
                                            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
                                        )
                                        viewModel.selectSurah(index)
                                        if (viewModel.needsAudioPermission) {
                                            audioPermissionState.launchPermissionRequest()
                                        } else {
                                            viewModel.playSurah(index)
                                            showSurahList = false // Go back to player view
                                        }
                                    },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Play Surah",
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }

                                // Type badge - clean and simple
                                Text(
                                    text = surah.revelationType.take(1),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 10.sp,
                                    modifier = Modifier
                                        .background(
                                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f),
                                            RoundedCornerShape(4.dp),
                                        )
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }

                    // Notes section - show matching notes when searching
                    if (filteredNotes.isNotEmpty()) {
                        item {
                            Text(
                                text = "My Notes",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                            )
                        }
                        items(filteredNotes, key = { "note_${it.id}" }) { note ->
                            Surface(
                                onClick = {
                                    view.performHapticFeedback(
                                        HapticFeedbackConstants.CONTEXT_CLICK,
                                        HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
                                    )
                                    // Navigate to Surah with specific ayah
                                    showSurahList = false
                                    onSurahClickWithAyah(note.surahNumber, note.ayahNumber)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    // Ayah reference badge
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                    ) {
                                        Text(
                                            text = "${note.surahNumber}:${note.ayahNumber}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        )
                                    }

                                    // Note text preview
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = note.noteText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    // Note icon
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = "Go to ayah",
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Get selected Arabic font from SharedPreferences for player view
            val context = androidx.compose.ui.platform.LocalContext.current
            val prefs = context.getSharedPreferences("quran_prefs", android.content.Context.MODE_PRIVATE)
            val selectedFont = prefs.getString("arabic_font", "indopak_script") ?: "indopak_script"
            val arabicFontFamily = when (selectedFont) {
                "pdms_saleem" -> QuranFonts.PDMSSaleem
                "noor_e_hidayat" -> QuranFonts.NoorEHidayat
                "thabit" -> QuranFonts.Thabit
                "uthmani_script" -> QuranFonts.UthmanicScript
                "indopak_script" -> QuranFonts.IndoPakScript
                else -> QuranFonts.PDMSSaleem
            }

            // PLAYER VIEW
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = if (isLandscape) 8.dp else 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Header row: Title + Language badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left side: Icon + Title
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ReferenceTileIcon(
                            glyph = FlaticonIcons.QURAN,
                            contentDescription = "Quran",
                            accentColor = HomeReferenceRust,
                            compact = isLandscape,
                        )
                        Text(
                            text = "The Noble Quran",
                            style = MaterialTheme.typography.labelLarge,
                            color = tileInk,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    // Right side: Language badge
                    Surface(
                        onClick = {
                            view.performHapticFeedback(
                                HapticFeedbackConstants.CONTEXT_CLICK,
                                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
                            )
                            viewModel.toggleLanguage()
                        },
                        modifier = Modifier.compactGlow(),
                        shape = RoundedCornerShape(3.dp),
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                    ) {
                        Text(
                            text = when (viewModel.audioLanguage) {
                                com.starception.submission.feature.quran.AudioLanguage.ARABIC_ONLY -> "AR"
                                com.starception.submission.feature.quran.AudioLanguage.BENGALI_TRANSLATION -> "বাংলা"
                                com.starception.submission.feature.quran.AudioLanguage.ENGLISH_TRANSLATION -> "EN"
                                com.starception.submission.feature.quran.AudioLanguage.URDU_TRANSLATION -> "UR"
                                com.starception.submission.feature.quran.AudioLanguage.HINDI_TRANSLATION -> "HI"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }

                // Surah info and playback controls - fills middle space
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left: Compact surah badge + name
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        // Clickable number badge - tiny
                        Surface(
                            onClick = {
                                view.performHapticFeedback(
                                    HapticFeedbackConstants.CONTEXT_CLICK,
                                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
                                )
                                showSurahList = true
                            },
                            modifier = Modifier.compactGlow(),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f),
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.tertiary),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Text(
                                    text = "${viewModel.currentSurahIndex + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        // Surah names
                        Column {
                            Text(
                                text = QuranData.surahs[viewModel.currentSurahIndex].nameArabic,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = arabicFontFamily,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
                                    fontSize = 14.sp,
                                ),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                            )
                            Text(
                                text = QuranData.surahs[viewModel.currentSurahIndex].nameEnglish,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f),
                                maxLines = 1,
                                fontSize = 10.sp,
                            )
                        }
                    }

                    // Right: Inline playback controls
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Previous button
                        androidx.compose.material3.IconButton(
                            onClick = {
                                view.performHapticFeedback(
                                    HapticFeedbackConstants.CONTEXT_CLICK,
                                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
                                )
                                viewModel.playPrevious()
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = "Previous",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        // Play/Pause button - compact with circular glow
                        Surface(
                            onClick = {
                                view.performHapticFeedback(
                                    HapticFeedbackConstants.CONTEXT_CLICK,
                                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
                                )
                                if (viewModel.needsAudioPermission) {
                                    audioPermissionState.launchPermissionRequest()
                                } else {
                                    viewModel.togglePlayPause()
                                }
                            },
                            modifier = Modifier
                                .size(42.dp)
                                .compactGlow(),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiary,
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Icon(
                                    imageVector = if (viewModel.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (viewModel.isPlaying) "Pause" else "Play",
                                    tint = MaterialTheme.colorScheme.onTertiary,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        // Next button
                        androidx.compose.material3.IconButton(
                            onClick = {
                                view.performHapticFeedback(
                                    HapticFeedbackConstants.CONTEXT_CLICK,
                                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
                                )
                                viewModel.playNext()
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Next",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                // Download progress overlay - replaces slider when downloading
                if (viewModel.isDownloading) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Downloading... ${(viewModel.downloadProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { viewModel.downloadProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.tertiary,
                            trackColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f),
                        )
                    }
                } else if (viewModel.downloadError != null) {
                    // Download error with retry
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "Download failed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.sp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            onClick = { viewModel.retryDownload() },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.height(24.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Retry",
                                    tint = MaterialTheme.colorScheme.onTertiary,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "Retry",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                )
                            }
                        }
                    }
                } else {
                    // Bottom section: Seek slider with time display
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = formatTime(viewModel.currentPosition),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                            )
                            Text(
                                text = formatTime(viewModel.duration),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f),
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                            )
                        }
                        androidx.compose.material3.Slider(
                            value = viewModel.currentPosition.toFloat(),
                            onValueChange = { newValue ->
                                view.performHapticFeedback(
                                    HapticFeedbackConstants.TEXT_HANDLE_MOVE,
                                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
                                )
                                viewModel.seekTo(newValue.toInt())
                            },
                            valueRange = 0f..viewModel.duration.toFloat().coerceAtLeast(1f),
                            colors = androidx.compose.material3.SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.tertiary,
                                activeTrackColor = MaterialTheme.colorScheme.tertiary,
                                inactiveTrackColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                                .aiTextGlow(),
                        )
                    }
                }
            }
        }
    }
}

// Helper function to format time
private fun formatTime(milliseconds: Int): String {
    val seconds = (milliseconds / 1000) % 60
    val minutes = (milliseconds / 1000) / 60
    return String.format("%d:%02d", minutes, seconds)
}

// ── Insight page indicator ───────────────────────────────────────────────────
// Treatments for the row to the right of the "Insights" heading. The choice is a
// user setting, picked in the carousel bottom sheet and persisted; each option is
// previewed live there so it is judged by eye rather than by name.

private enum class InsightIndicatorStyle(val label: String) {
    /** Capsule dots; the active one widens and fills with the auto-advance. */
    Capsules("Capsules"),

    /** Uniform hairlines — the calmest of the four, closest to the editorial style. */
    Hairlines("Hairlines"),

    /** Position as a figure — the least decorated of the three. */
    Counter("Counter"),
}

@Composable
private fun InsightPageIndicator(
    style: InsightIndicatorStyle,
    pageCount: Int,
    currentIndex: Int,
    progress: Float,
    onSelect: (Int) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (style) {
        InsightIndicatorStyle.Capsules -> CapsuleIndicator(
            pageCount,
            currentIndex,
            progress,
            onSelect,
            onLongPress,
            modifier,
        )

        InsightIndicatorStyle.Hairlines -> HairlineIndicator(
            pageCount,
            currentIndex,
            progress,
            onSelect,
            onLongPress,
            modifier,
        )

        InsightIndicatorStyle.Counter -> CounterIndicator(
            pageCount,
            currentIndex,
            progress,
            onSelect,
            onLongPress,
            modifier,
        )
    }
}

/** Shared hit target: a comfortable 28dp tall row slot carrying its own gap. */
@Composable
private fun Modifier.indicatorSlot(
    index: Int,
    pageCount: Int,
    selected: Boolean,
    width: Dp,
    onSelect: (Int) -> Unit,
    onLongPress: () -> Unit,
): Modifier = this
    .size(width = width, height = 28.dp)
    .semantics {
        contentDescription = "Insight ${index + 1} of $pageCount"
        this.selected = selected
    }
    .combinedClickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = { onSelect(index) },
        onLongClick = onLongPress,
    )

@Composable
private fun CapsuleIndicator(
    pageCount: Int,
    currentIndex: Int,
    progress: Float,
    onSelect: (Int) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        repeat(pageCount) { index ->
            val selected = index == currentIndex
            val width by animateDpAsState(
                targetValue = if (selected) 18.dp else 6.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "capsuleWidth",
            )
            val track by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.30f)
                },
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                label = "capsuleTrack",
            )
            Box(
                modifier = Modifier.indicatorSlot(
                    index,
                    pageCount,
                    selected,
                    width + INSIGHT_INDICATOR_GAP,
                    onSelect,
                    onLongPress,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(width)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(track),
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.coerceIn(0.04f, 1f))
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HairlineIndicator(
    pageCount: Int,
    currentIndex: Int,
    progress: Float,
    onSelect: (Int) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Every segment keeps the same width. Nothing resizes as pages change, so the
    // row stays perfectly still and only the ink moves.
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        repeat(pageCount) { index ->
            val selected = index == currentIndex
            val restColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.20f)
            Box(
                modifier = Modifier.indicatorSlot(
                    index,
                    pageCount,
                    selected,
                    13.dp + 5.dp,
                    onSelect,
                    onLongPress,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(13.dp)
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(restColor),
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.coerceIn(0.06f, 1f))
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CounterIndicator(
    pageCount: Int,
    currentIndex: Int,
    progress: Float,
    onSelect: (Int) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // No row of marks at all — the position is stated, and the auto-advance runs
    // underneath it as a hairline. Takes the least width of the three.
    Row(
        modifier = modifier
            .height(28.dp)
            .semantics {
                contentDescription = "Insight ${currentIndex + 1} of $pageCount"
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onSelect((currentIndex + 1) % pageCount) },
                onLongClick = onLongPress,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "${currentIndex + 1}",
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 13.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = " / $pageCount",
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .width(30.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.20f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.coerceIn(0.04f, 1f))
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}
