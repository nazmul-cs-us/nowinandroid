package com.starception.submission.feature.prayertimes

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.ui.MotionDurationScale
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.math.*
import kotlin.random.Random

internal const val valleyBaseline = .735f

private fun localTowerMinute(now: Instant): Int {
    val time = now.toLocalDateTime(TimeZone.currentSystemDefault())
    return time.hour % 12 * 60 + time.minute
}

private val towerMinutes = flow {
    while (true) {
        val now = Clock.System.now()
        emit(localTowerMinute(now))
        delay(60_000L - now.toEpochMilliseconds().mod(60_000L))
    }
}

fun valleyDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val tail = (s / 60 % 60).toString().padStart(2, '0') + ":" + (s % 60).toString().padStart(2, '0')
    return if (s >= 3600) "${s / 3600}:$tail" else tail
}

@Composable
fun ValleyClockFace(text: String, subtitle: String, modifier: Modifier = Modifier, dashboard: Boolean = false) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // The time crosses both sunlit stone and the illuminated modern skyline.
        val shadow = with(LocalDensity.current) { Shadow(Color.Black, Offset(0f, 1.dp.toPx()), 3.dp.toPx()) }
        val style = TextStyle(fontFamily = HomeHeaderTypography.detail.fontFamily, color = Color.White, shadow = shadow)
        Column(
            Modifier.drawWithCache {
                val radius = size.width.coerceAtLeast(1f) * .7f
                val shadowColor = if (dashboard) Color(0xCC111A25) else Color(0x78111A25)
                val shade = Brush.radialGradient(listOf(shadowColor, Color.Transparent), radius = radius)
                onDrawBehind {
                    scale(1f, size.height / radius) { drawCircle(shade, radius) }
                }
            }.padding(horizontal = 28.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text, style = style, fontSize = if (dashboard) 44.sp else 23.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(subtitle, style = style, fontSize = if (dashboard) 18.sp else 14.sp, maxLines = 1)
        }
    }
}

/** Overscan the ridges so each one can slide independently during a pager gesture. */
@Composable
fun PrayerValley(
    skyState: ValleySky,
    moving: Boolean,
    pagePosition: Float,
    coverHeightPx: Int = 0,
    coverTopPx: Float = 0f,
    captionHeightPx: Int = 0,
    panorama: HaramPanorama? = null,
    cacheScenery: Boolean = false,
    catState: ValleyCatState? = null,
    lake: PrayerLakeState? = null,
) {
    // Keep one playhead outside the pager. Pausing and recycling a page must
    // preserve its pose. Limit catch-up after a stall or app suspension.
    val phase = remember { mutableFloatStateOf(0f) }
    val discovery = remember { mutableFloatStateOf(1f) }
    val sky = rememberUpdatedState(skyState)
    val fleet = remember { LakeFleet() }
    val position = rememberUpdatedState(pagePosition)
    val cat = catState ?: remember { ValleyCatState() }
    // Keep the door in view. The courtyard and the Kaaba share a four-degree
    // excursion either side of the central view, easing into each turn.
    val pitch = remember(panorama) { derivedStateOf { (panorama?.tilt ?: 0f) * PI.toFloat() * .5f } }
    val orbit = remember(panorama) {
        derivedStateOf {
            ((panorama?.turns ?: 0f) + sin(phase.floatValue * 2f * PI.toFloat()) / 90f).mod(1f)
        }
    }
    LaunchedEffect(moving, cat, panorama) {
        discovery.floatValue = 1f
        if (!moving) return@LaunchedEffect
        var previous = sky.value
        var tile = position.value.roundToInt()
        var elapsed = phase.floatValue * 48.0
        var last = withInfiniteAnimationFrameNanos { it }
        while (true) {
            val now = withInfiniteAnimationFrameNanos { it }
            val speedScale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
            if (speedScale > 0f) {
                val delta = (now - last).coerceIn(0L, 50_000_000L)
                elapsed = (elapsed + delta / 1e9 / speedScale) % 48.0
                val seconds = delta / 1e9f / speedScale
                cat.advance(seconds)
                if (abs((position.value + 2.5f) % 5f - 2.5f) < .05f) panorama?.timeline?.advance(seconds, walkingDelta = delta / 1e9f / speedScale.coerceAtLeast(1f))
                if (abs(position.value - 2f) < 1f) fleet.advance(seconds)
                val current = sky.value
                // A manual sky flip keeps the disc in place. Real sunrise and sunset reset it.
                if (current.night != previous.night && abs(current.progress - previous.progress) < .02f) {
                    tile = position.value.roundToInt()
                    discovery.floatValue = 0f
                }
                previous = current
                if (discovery.floatValue < 1f) {
                    discovery.floatValue = if (abs(position.value - tile) > .05f) 1f
                        else (discovery.floatValue + seconds / 3.2f).coerceAtMost(1f)
                }
                phase.floatValue = (elapsed / 48.0).toFloat()
            }
            last = now
        }
    }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Box(Modifier.fillMaxSize().clipToBounds()) {
        val cityOffset = (pagePosition + 7.5f) % 5f - 2.5f
        val lakeOffset = (pagePosition + 4.5f) % 5f - 2.5f
        val activeLake = lake?.takeIf { abs(lakeOffset) < 1f && it.mesh != null }
        val light = activeLake?.light
        val sceneSky = if (light == null) skyState else skyState.copy(progress = light)
        ValleySkyBackdrop(sceneSky, phase, position, direction, coverHeightPx, coverTopPx, activeLake != null)
        if (activeLake != null) PrayerLake(activeLake, sceneSky, phase, coverHeightPx, coverTopPx, lakeOffset * direction)
        // Keep the landmark still while the sky and distant ridges move.
        for (page in 1..4) {
            // Artwork 3 is Makkah. Keep the other illustrations at their original pager slots.
            val slot = if (page == 3) 0 else page
            val offset = (slot - pagePosition + 7.5f) % 5f - 2.5f
            if (abs(offset) >= 1f) continue
            key(page) {
                val camera = if (page == 3 && panorama != null) Modifier.graphicsLayer {
                    val height = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = panorama.zoom
                    scaleY = panorama.zoom
                    translationX = panorama.offsetX * size.width
                    translationY = panorama.offsetY * height
                } else Modifier
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val distance = abs(offset)
                    val blend = distance * distance * (3f - 2f * distance)
                    alpha = 1f - blend
                    // Overscan as the artwork moves so its far edge never enters the viewport.
                    scaleX = 1f + .105f * blend
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(.5f, .35f)
                    translationX = sign(offset) * direction * size.width * .05f * blend
                    // Move the mosque, lake and courtyard as complete scenes, clear of the captions.
                    val height = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
                    val drop = if (page in 1..3 && !(page == 3 && panorama?.timeline?.loadFailed == false)) min(height * .036f, 18.dp.toPx()) else 0f
                    // Reserve room for the stand or projected base and the caption gap.
                    val clearance = height * (1f - valleyBaseline) - captionHeightPx - 20.dp.toPx()
                    translationY = coverTopPx + min(drop, clearance.coerceAtLeast(0f))
                }.then(camera)) scene@{
                    if (page == 3 && panorama != null && panorama.showingCity) {
                        val minute = towerMinutes.collectAsStateWithLifecycle(remember { localTowerMinute(Clock.System.now()) })
                        // Sky position changes every second. Only the light level affects city colors.
                        val daylight = (skyState.daylight * 255).roundToInt() / 255f
                        val city = remember(panorama, daylight, coverHeightPx, minute) {
                            Modifier.makkahCity(panorama, daylight, coverHeightPx, minute, sky)
                        }
                        Box(Modifier.matchParentSize().graphicsLayer().then(city))
                        return@scene
                    }
                    if (page == 3 && panorama != null && !panorama.timeline.loadFailed) {
                        panorama.timeline.pass?.let { terrain ->
                            Box(Modifier.matchParentSize().openingPass(panorama, terrain, coverHeightPx, skyState.daylight))
                        }
                        return@scene
                    }
                    // At rest draw only the marble floor. The panoramic gallery is
                    // expensive and is only visible as the camera zooms or lifts.
                    val detailed = page == 3 && panorama != null && remember(panorama) {
                        derivedStateOf { panorama.zoom > 1f || panorama.tilt > 0f }
                    }.value
                    val towerMinute = if (detailed) {
                        towerMinutes.collectAsStateWithLifecycle(remember { localTowerMinute(Clock.System.now()) })
                    } else null
                    if (page == 3) {
                        val floor = if (cacheScenery) Modifier.graphicsLayer() else Modifier
                        Box(Modifier.matchParentSize().then(floor).drawBehind {
                            drawStationaryMataf(skyState, if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height)
                        })
                    }
                    if (page != 3 || detailed) {
                        Box(Modifier.matchParentSize().graphicsLayer {
                            alpha = if (page == 3) panorama?.galleryReveal() ?: 0f else 1f
                        }.drawBehind {
                            val h = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
                            drawValleyLandmark(
                                page, h, skyState,
                                if (page == 3) orbit.value else 0f,
                                towerMinute?.value ?: 0,
                                if (page == 3) sin(pitch.value) else 0f,
                            )
                        })
                    }
                    if (page == 1) {
                        for (side in listOf(-1, 1)) {
                            Box(Modifier.matchParentSize().graphicsLayer {
                                val h = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
                                val unit = min(size.width / 400f, h / 500f)
                                transformOrigin = TransformOrigin(
                                    .5f + side * 118f * unit / size.width.coerceAtLeast(1f),
                                    valleyBaseline * h / size.height.coerceAtLeast(1f),
                                )
                                val wind = phase.value * 2f * PI.toFloat()
                                rotationZ = (.65f + .23f * sin(wind * 2)) *
                                    sin(wind * 5 + side * .65f) + .14f * sin(wind * 9 + side)
                            }.drawBehind {
                                val h = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
                                drawValleyCypresses(side, h, skyState)
                            })
                        }
                    }
                    Box(Modifier.matchParentSize().graphicsLayer().valleyMotion(page, phase, skyState, coverHeightPx, orbit, pitch, fleet))
                    if (page == 2) {
                        Box(Modifier.matchParentSize().graphicsLayer().drawBehind {
                            val h = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
                            drawLakeBank(h, skyState)
                        })
                    } else if (page == 3) {
                        Box(Modifier.matchParentSize().qiblaHorizon(skyState, coverHeightPx, panorama))
                        ValleyKaaba(skyState, coverHeightPx, orbit, pitch)
                    } else if (page == 4) {
                        Box(Modifier.matchParentSize().roamingCat(cat, coverHeightPx, skyState.night))
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize().drawWithCache {
            val h = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
            val base = lerp(Color(0xFF0A142B), Color(0xFF102D35), skyState.daylight)
            val shade = Brush.verticalGradient(
                0f to base.copy(alpha = 0f),
                .19f to base.copy(alpha = .14f),
                .52f to base.copy(alpha = .84f),
                1f to base,
                startY = coverTopPx + h * .74f,
                endY = coverTopPx + h * .98f,
            )
            // When zooming past the header, keep the controls on a quiet
            // background without clipping the tower at a hard boundary.
            val header = Brush.verticalGradient(
                listOf(base.copy(alpha = .88f), base.copy(alpha = .56f), base.copy(alpha = .12f), base.copy(alpha = 0f)),
                coverTopPx + h * .08f, coverTopPx + h * .36f,
            )
            onDrawBehind {
                if (discovery.floatValue < 1f) translate(top = coverTopPx) {
                    drawDiscovery(position.value.roundToInt().mod(5), discovery.floatValue, skyState, h)
                }
                drawRect(shade)
                if (panorama != null && abs(cityOffset) < 1f) {
                    val opacity = ((panorama.zoom - 1f) * 1.6f).coerceIn(0f, 1f)
                    if (opacity > 0f) drawRect(header, alpha = opacity * (1f - abs(cityOffset)))
                }
            }
        })
    }
}

@Composable
private fun ValleySkyBackdrop(
    skyState: ValleySky,
    phase: State<Float>,
    position: State<Float>,
    direction: Float,
    coverHeightPx: Int,
    coverTopPx: Float,
    hasLake: Boolean,
) {
    val night = skyState.night
    Box(Modifier.fillMaxSize().drawWithCache {
        val w = size.width
        val h = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
        val random = Random(721)
        fun blend(dark: Long, light: Long) = lerp(Color(dark), Color(light), skyState.daylight)
        fun skyColor(dark: Long, light: Long, sunset: Long) =
            lerp(blend(dark, light), Color(sunset), skyState.warmth * skyState.warmth * .78f)
        // Keep the upper sky deep behind the header and the warmest light
        // close to the horizon. The engraved lines sit at about 40% of the cover.
        val sky = Brush.verticalGradient(
            0f to skyColor(0xFF080F25, 0xFF24628D, 0xFF323754),
            .23f to skyColor(0xFF18284C, 0xFF559ACA, 0xFF655C82),
            .54f to skyColor(0xFF304671, 0xFF9DCEEF, 0xFFE7A78E),
            .78f to skyColor(0xFF4D608C, 0xFFD5E9F1, 0xFFFFBF84),
            1f to skyColor(0xFF9991AE, 0xFFFFE8C3, 0xFFFFDCA3),
            endY = coverTopPx + h * .68f,
        )
        // Broad, diffused light below the disc gives the recesses a midtone
        // to cut into without changing the opacity or weight of the type.
        val haze = blend(0xFFB9D3F2, 0xFFFFF9E9)
        val hazeRadius = (h * .30f).coerceAtLeast(1f)
        val illumination = Brush.radialGradient(
            0f to haze.copy(alpha = .51f - .29f * skyState.daylight),
            .5f to haze.copy(alpha = .30f - .17f * skyState.daylight),
            1f to haze.copy(alpha = 0f),
            center = Offset.Zero, radius = hazeRadius,
        )
        val colors = listOf(
            blend(0xFF626B90, 0xFF91B5C4), blend(0xFF424F75, 0xFF648E9D),
            blend(0xFF283B60, 0xFF417179), blend(0xFF142544, 0xFF20555A),
            blend(0xFF09172D, 0xFF123D42),
        )
        val mist = blend(0xFF99AFDA, 0xFFFFEFD8)
        val vapor = Brush.radialGradient(
            0f to mist.copy(alpha = .34f),
            .54f to mist.copy(alpha = .15f),
            1f to mist.copy(alpha = 0f),
            center = Offset.Zero, radius = 1f,
        )
        val wings = Path()
        val ridges = colors.indices.map { layer ->
            val baseline = coverTopPx + h * (valleyBaseline - .093f + layer * .057f)
            val path = Path()
            val trees = Path()
            val steps = 480
            for (i in -60..steps + 60) {
                val u = i.toFloat() / steps
                val x = u * w
                val side = if (layer % 2 == 0) u else 1 - u
                val slope = abs(u - .5f) * .14f + side * (.04f + layer * .015f)
                val waves = sin(u * 10 + layer * 4f) * .018f + sin(u * 23 + layer) * .007f +
                    sin(u * 59 + layer) * .003f + random.nextFloat() * .003f
                val y = baseline + h * (waves - slope + .056f)
                if (i == -60) path.moveTo(x, y) else path.lineTo(x, y)
                if (layer >= 2 && random.nextFloat() < .44f) {
                    val pine = h * (.002f + random.nextFloat() * .0024f * layer * layer)
                    trees.moveTo(x - pine * .22f, y + 3f)
                    trees.lineTo(x, y - pine)
                    trees.lineTo(x + pine * .22f, y + 3f)
                    trees.close()
                }
            }
            path.lineTo(w * 1.15f, size.height)
            path.lineTo(-w * .15f, size.height)
            path.close()
            Triple(path, trees, Brush.verticalGradient(listOf(Color.Transparent, mist.copy(.22f + .33f * skyState.daylight)),
                startY = baseline - h * .055f, endY = baseline + h * .058f))
        }
        val treeColors = colors.mapIndexed { layer, base ->
            skyState.foliage(base, .38f - layer * .035f)
        }
        val stars = List(124) { Offset(random.nextFloat() * w, random.nextFloat() * h * .55f) }
            .filter { it.y > h * .19f && (it.y < h * .29f || abs(it.x - w / 2) > w * .36f) }
        val orb = if (night) Color(0xFFCFE4FF) else Color(0xFFFFEAC6)
        // One silhouette keeps the translucent cloud free of overlap seams.
        val cloud = Path().apply {
            moveTo(-.17f * w, 0f)
            cubicTo(-.14f * w, -.007f * h, -.10f * w, -.004f * h, -.074f * w, -.009f * h)
            cubicTo(-.035f * w, -.021f * h, .011f * w, -.018f * h, .043f * w, -.008f * h)
            cubicTo(.09f * w, -.012f * h, .11f * w, -.002f * h, .17f * w, 0f)
            cubicTo(.083f * w, .004f * h, -.095f * w, .007f * h, -.17f * w, 0f)
            close()
        }
        val radius = min(w, h) * .032f
        val disc = Brush.linearGradient(
            listOf(Color(0xFFFFFDF1), if (night) Color(0xFFC6DCFF) else Color(0xFFFFCA68)),
            start = Offset(0f, -radius), end = Offset(radius * .5f, radius),
        )
        onDrawBehind {
            val t = phase.value
            val pan = -sin(position.value * 2f * PI.toFloat() / 5f) * w * .055f * direction
            drawRect(sky)
            translate(w * .5f, coverTopPx + h * .40f) {
                scale(w * .57f / hazeRadius, 1f, Offset.Zero) {
                    drawCircle(illumination, hazeRadius, Offset.Zero)
                }
            }
            if (night) stars.forEachIndexed { i, point ->
                drawCircle(orb.copy(alpha = (1f - skyState.warmth) * (.62f + .18f * sin(2 * PI.toFloat() * t * (3 + i % 4) + i))), (i % 3 + 1) * .32.dp.toPx(), point + Offset(0f, coverTopPx))
            }
            val desert = (1f - abs((position.value + 7.5f) % 5f - 2.5f)).coerceAtLeast(0f)
            // Diffuse the disc where it crosses the year controls. Keep the sky's tap target in place.
            val overlap = ((.34f - abs(skyState.x - .5f)) / .12f).coerceIn(0f, 1f) *
                ((.36f - skyState.y) / .08f).coerceIn(0f, 1f)
            translate(w * skyState.x, coverTopPx + h * skyState.y) {
                drawCircle(disc, radius, Offset.Zero, alpha = 1f - .94f * desert * overlap)
            }
            if (desert > 0f) repeat(3) { i ->
                val drift = ((t + .36f * i) % 1f * 1.6f - .3f) * w
                val y = coverTopPx + h * (.16f + i * .064f)
                translate(drift, y) {
                    scale(1f - .13f * i, 1f - .18f * i, Offset.Zero) {
                        drawPath(cloud, orb.copy(alpha = desert * if (night) .06f else .18f))
                    }
                }
            }
            if (!night) drawValleyFlight(wings, w, h, coverTopPx, pan, t)
            val distance = abs((position.value + 4.5f) % 5f - 2.5f).coerceAtMost(1f)
            val lakeWeight = 1f - distance * distance * (3f - 2f * distance)
            // Keep the Qibla lake grounded. Camera parallax follows the user's swipe.
            val sway = (1f - lakeWeight) * sin(2f * PI.toFloat() * t) * min(w * .013f, 6.dp.toPx())
            // Fade out the valley behind the dunes, including the high outer ridges.
            val valleyAlpha = if (hasLake) 1f - lakeWeight else 1f - desert
            if (valleyAlpha > 0f) ridges.forEachIndexed { layer, (path, trees, fog) ->
                translate(left = pan * (.35f + layer * .3f) + sway * (.21f + layer * .1975f)) {
                    drawPath(path, colors[layer], alpha = valleyAlpha)
                    if (layer >= 2) drawPath(trees, treeColors[layer], alpha = valleyAlpha)
                    if (layer < ridges.lastIndex) drawPath(path, fog, alpha = valleyAlpha)
                    if (lakeWeight > 0f && layer in 0..2) {
                        drawValleyMist(vapor, layer, w, h, coverTopPx, t, lakeWeight)
                    }
                }
            }
        }
    })
}

// The nearer banks travel faster. Each passes completely out of view before wrapping.
// Drawing between ridges lets the next slope occlude the bottom of the mist.
private fun DrawScope.drawValleyMist(
    vapor: Brush, layer: Int, w: Float, h: Float, top: Float, t: Float, opacity: Float,
) {
    val base = top + h * (.666f + .046f * layer)
    val period = w * 1.8f
    val strength = opacity * (1f - .19f * layer)
    repeat(3) { i ->
        val seed = layer * 3 + i
        val travel = (t * (1 + layer) + i / 3f + layer * .17f) % 1f
        val x = travel * period - .4f * w
        val y = base + h * (.009f * sin(seed * 3.7f) + .004f * sin(2f * PI.toFloat() * t + seed))
        val width = w * (.28f + .055f * cos(seed * 2.3f))
        translate(x, y) {
            scale(width, h * (.031f + .006f * cos(seed * 4f)), Offset.Zero) {
                drawCircle(vapor, 1f, Offset.Zero, alpha = strength)
            }
            translate(-.09f * w, -.012f * h) {
                scale(width * .64f, .011f * h, Offset.Zero) {
                    drawCircle(vapor, 1f, Offset.Zero, alpha = strength * .72f)
                }
            }
        }
    }
}

private data class ValleyBird(val offset: Float, val height: Float, val span: Float, val beats: Int)

private val flock = listOf(
    ValleyBird(-.047f, .252f, .009f, 91),
    ValleyBird(.028f, .229f, .012f, 83),
    ValleyBird(.094f, .225f, .013f, 77),
    ValleyBird(.065f, .264f, .010f, 87),
    ValleyBird(.171f, .246f, .011f, 81),
)

private fun DrawScope.drawValleyFlight(wings: Path, w: Float, h: Float, top: Float, pan: Float, t: Float) {
    val angle = t * 2f * PI.toFloat()
    val lead = w * (((t * 2f + .61f) % 1f) * 1.44f - .26f) + pan * .3f
    if (lead < -.22f * w || lead > w * 1.1f) return
    flock.forEachIndexed { i, bird ->
        val glide = angle * 2f + (i - 2) * .6f
        val x = lead + w * (bird.offset + .016f * sin(angle * 3f + i))
        val y = top + h * (bird.height + .012f * sin(glide) + .004f * sin(angle * 5f + i))
        val span = min(w, h) * bird.span
        // Short bursts of flapping separated by long glides, with a slight bank.
        val burst = (.5f + .5f * cos(angle * (7 + i % 3) + i * 2.3f))
        val lift = .22f + .52f * burst * burst * sin(angle * bird.beats + i)
        val bank = .16f * cos(glide)
        wings.rewind()
        for (side in -1..1 step 2) {
            val tip = span * side
            val rise = span * (lift + side * bank)
            wings.moveTo(x, y + span * .15f)
            wings.quadraticTo(x + tip * .44f, y - rise * .62f, x + tip, y - rise)
            wings.quadraticTo(x + tip * .54f, y - rise * .62f - span * .28f, x, y - span * .04f)
            wings.close()
        }
        drawPath(wings, Color(0xAD344953))
    }
}
