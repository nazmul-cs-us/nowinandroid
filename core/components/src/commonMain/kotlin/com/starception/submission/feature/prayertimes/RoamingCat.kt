package com.starception.submission.feature.prayertimes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.stateDescription
import kotlin.time.TimeSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Pick a resting place and timing once per trip, independent of redraws.
internal class CatTrip {
    val restPosition = (if (kotlin.random.Random.nextBoolean()) .34f else .69f) +
        kotlin.random.Random.nextFloat() * .09f
    val turnInset = kotlin.random.Random.nextFloat() * 32f
    val restSeconds = 4f + kotlin.random.Random.nextFloat() * 4f
    val drinkSeconds = 4f + kotlin.random.Random.nextFloat() * 2f
}

/** Shared by the fixed scenery and its scrolling pager. Only the cat pauses during a pet. */
class ValleyCatState {
    internal val phase = mutableFloatStateOf(0f)
    internal val trip = mutableStateOf(CatTrip())
    internal val behavior = CatPettingModel()
    internal var network = PettingNetwork.bundled
        private set

    /** Each touch keeps the network it started with, even if a download finishes mid-stroke. */
    fun updatePettingModel(payload: String?) {
        network = PettingNetwork.parse(payload) ?: PettingNetwork.bundled
    }

    internal var touching by mutableStateOf(false)
    internal var affection by mutableFloatStateOf(0f)
    internal var lean by mutableFloatStateOf(0f)
    internal var comfort by mutableFloatStateOf(0f)
    internal var playfulness by mutableFloatStateOf(0f)
    internal var purrTime by mutableFloatStateOf(0f)

    internal fun advance(seconds: Float) {
        if (touching || affection > .01f) {
            purrTime = (purrTime + seconds) % 4f
            return
        }
        val next = phase.floatValue + seconds / 48f
        if (next >= 1f) trip.value = CatTrip()
        phase.floatValue = next % 1f
    }
}

/** A small moving button within the pager so swipes and taps elsewhere still reach the tile. */
@Composable
fun PetValleyCat(state: ValleyCatState, modifier: Modifier, scrollOffset: () -> Int = { 0 }) {
    val clock = remember(state) { TimeSource.Monotonic.markNow() }
    var response by remember(state) { mutableStateOf<CatPettingModel.Response?>(null) }
    var generation by remember(state) { mutableIntStateOf(0) }
    var startX by remember(state) { mutableFloatStateOf(0f) }

    fun respond(touch: CatPettingModel.Touch, x: Float, playfulScore: Float = 0f) {
        response = state.behavior.pet(touch, clock.elapsedNow().inWholeMilliseconds, x, playfulScore)
        generation++
    }

    LaunchedEffect(state, state.touching) {
        if (state.touching) {
            val before = generation
            delay(350)
            if (before == generation) respond(CatPettingModel.Touch.HOLD, startX)
        }
    }
    LaunchedEffect(generation, state.touching) {
        val current = response ?: return@LaunchedEffect
        if (!state.touching) {
            delay(current.lingerMs)
            response = null
        }
    }
    val amount = animateFloatAsState(if (response != null) 1f else 0f, tween(240), label = "Pet cat")
    val tilt = animateFloatAsState(response?.lean ?: 0f, tween(160), label = "Nuzzle")
    val comfort = animateFloatAsState(response?.comfort ?: 0f, tween(240), label = "Cat comfort")
    val playfulness = animateFloatAsState(response?.playfulness ?: 0f, tween(180), label = "Playful rub")
    LaunchedEffect(state) {
        snapshotFlow { playfulness.value }.collect { state.playfulness = it }
    }
    DisposableEffect(state) {
        onDispose {
            state.touching = false
            state.affection = 0f
            state.lean = 0f
            state.comfort = 0f
            state.playfulness = 0f
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { Triple(amount.value, tilt.value, comfort.value) }.collect { (pet, lean, calm) ->
            state.affection = pet
            state.lean = lean
            state.comfort = calm
        }
    }
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val unit = min(width / 400f, height / 500f)
        if (unit <= 0f) return@BoxWithConstraints
        val target = 52.dp
        Box(
            Modifier.align(Alignment.TopCenter).absoluteOffset {
                val pose = catPose(width / unit, state.trip.value, state.phase.floatValue * 48f)
                IntOffset((pose.x * unit).roundToInt(),
                    (height * valleyBaseline + (pose.y - 10f) * unit).roundToInt() - target.roundToPx() / 2 + scrollOffset())
            }.size(target)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Pet the cat"
                    role = Role.Button
                    stateDescription = response?.mood?.label ?: "Exploring"
                    onClick {
                        respond(CatPettingModel.Touch.TAP, 0f)
                        true
                    }
                }
                .pointerInput(state) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val gesture = CatPettingModel.Gesture(down.uptimeMillis, state.network)
                        val before = generation
                        val halfWidth = size.width / 2f
                        startX = (down.position.x - halfWidth) / halfWidth
                        state.touching = true
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.singleOrNull() ?: break
                                if (change.id != down.id || change.isConsumed) break
                                if (!change.pressed) {
                                    if (!gesture.rubbing && generation == before) {
                                        respond(CatPettingModel.Touch.TAP, startX)
                                    }
                                    change.consume()
                                    break
                                }
                                val delta = change.position - down.position
                                when (gesture.move(delta.x / density, delta.y / density, change.uptimeMillis)) {
                                    CatPettingModel.Gesture.Action.PASS -> break
                                    CatPettingModel.Gesture.Action.WAIT -> continue
                                    CatPettingModel.Gesture.Action.STROKE -> {
                                        respond(
                                            CatPettingModel.Touch.STROKE,
                                            (change.position.x - halfWidth) / halfWidth,
                                            gesture.playfulScore,
                                        )
                                    }
                                    CatPettingModel.Gesture.Action.TRACK -> Unit
                                }
                                change.consume()
                            }
                        } finally {
                            state.touching = false
                        }
                    }
                },
        )
    }
}

internal data class CatPose(
    val x: Float, val y: Float, val slope: Float, val direction: Float, val distance: Float,
    val facing: Float, val pause: Float, val duration: Float, val perch: Float,
)

internal fun catPose(span: Float, plan: CatTrip, time: Float): CatPose {
    val route = span - 72f // Leave room for the tail even on a slope.
    // Return from the water along the open slope. Crossing the oasis
    // to the left would take the cat through the palm crowns.
    val pond = time < 20f
    val right = route * .5f
    val left = if (pond) span * oasisX + 58f else -right + plan.turnInset
    val duration = if (pond) plan.drinkSeconds else plan.restSeconds
    val walking = (if (pond) 20f else 28f) - duration
    val local = if (pond) time else time - 20f
    val stop = if (pond) .5f else .5f + plan.restPosition * .5f
    val pause = local - walking * stop
    // Ramp speed down at each stop and both turnarounds.
    fun progress(t: Float, length: Float): Float {
        val ramp = min(1.05f, length * .4f)
        val x = t.coerceIn(0f, length)
        val remaining = length - x
        return when {
            x < ramp -> x * x / (2f * ramp)
            remaining < ramp -> length - ramp - remaining * remaining / (2f * ramp)
            else -> x - .5f * ramp
        } / (length - ramp)
    }
    val turn = walking * .5f
    val returning = local > turn + if (pond) duration else 0f
    // Turn through a front view at each endpoint, including the loop seam.
    // At the pond, finish lifting the head before starting the turn.
    val pivot = if (pond) turn + duration + .54f else turn
    val end = if (pond) 20f else 28f
    val fromTurn = min(min(local, end - local), kotlin.math.abs(local - pivot))
    val facing = ease(fromTurn / .54f)
    val direction = if (local > pivot) 1f else -1f
    val travel = when {
        !returning -> progress(local, turn)
        pond -> progress(pause - duration - .54f, turn - .54f)
        else -> plan.restPosition * progress(local - turn, turn * plan.restPosition) +
            (1f - plan.restPosition) * progress(pause - duration, walking * (1f - stop))
    }
    val distance = (right - left) * travel
    val x = if (returning) left + distance else right - distance
    fun floor(at: Float): Float {
        val crest = duneCrest(at * 400f / span)
        if (!pond) return crest
        val climb = ease((at - left - 12f) / (right - left - 18f))
        return -4f + (crest + 4f) * climb
    }
    val slope = (floor(x + 6f) - floor(x - 6f)) / 12f
    return CatPose(x, floor(x), slope, direction, distance, facing, pause, duration,
        left + (right - left) * plan.restPosition)
}

internal fun Modifier.roamingCat(state: ValleyCatState, coverHeightPx: Int, night: Boolean) = drawWithCache {
    val height = if (coverHeightPx > 0) coverHeightPx.toFloat() else size.height
    val unit = min(size.width / 400f, height / 500f)
    val cat = RoamingCat(night)
    onDrawBehind {
        if (unit <= 0f) return@onDrawBehind
        val span = size.width / unit
        val time = state.phase.floatValue * 48f
        val pond = time < 20f
        val (x, y, slope, direction, distance, facing, pause, duration, perch) = catPose(span, state.trip.value, time)
        val pet = state.affection
        // Slow strokes settle the cat. A quick rub perks it up to follow the hand.
        val playful = state.playfulness * pet
        val relaxed = ease((state.comfort - .16f) / .56f) * (1f - playful)
        val purr = sin(state.purrTime * PI.toFloat() * 2f) * relaxed
        val rest = ease(min(pause, duration - pause) / .8f)
        val drink = if (pond) rest else 0f
        val sit = if (pond) 0f else rest
        val play = if (pond) 0f else (pause / duration).coerceIn(0f, 1f)
        val reach = sit * ease((play - .35f) / .10f) * (1f - ease((play - .49f) / .16f))
        translate(size.width * .5f + x * unit, height * valleyBaseline + y * unit) {
            rotate(atan(slope) * 180f / PI.toFloat(), Offset.Zero) {
                scale(unit * direction, unit, Offset.Zero) {
                    // Settle onto the haunches and turn toward the hand as comfort builds.
                    val settled = sit + (1f - sit) * relaxed * pet
                    val lean = state.lean * direction * (1f + playful)
                    val look = facing * (1f - .6f * relaxed * pet)
                    with(cat) {
                        walk(distance, drink * (1f - pet), pause, settled, look, reach * (1f - pet),
                            time, pet, lean, purr, playful, state.purrTime)
                    }
                }
            }
        }
        if (!pond && pause in -1.4f..(duration + 1.4f)) {
            // Anchor the flight to the resting spot while the cat approaches and leaves.
            val approach = ease(-pause / 1.4f)
            val departure = ease((pause - duration) / 1.4f)
            val flutterX = 21f + 4f * sin(pause * 3f) - 5f * reach + 43f * approach - 73f * departure
            val flutterY = -30f + 4f * cos(pause * 4f) + 9f * reach - 31f * approach - 39f * departure
            translate(size.width * .5f + (perch + flutterX) * unit,
                height * valleyBaseline + (duneCrest(perch * 400f / span) + flutterY) * unit) {
                scale(unit, unit, Offset.Zero) {
                    with(cat) { butterfly(pause, 1f - approach - departure) }
                }
            }
        }
    }
}

private fun ease(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private class RoamingCat(night: Boolean) {
    private val coat = if (night) Color(0xFFC6D2DF) else Color(0xFFFFF3DB)
    private val ginger = if (night) Color(0xFF997860) else Color(0xFFD68B46)
    private val shade = if (night) Color(0xFF8492A8) else Color(0xFFCBB79F)
    private val dark = Color(0xFF332F36)
    private val body = PathParser().parsePathString(
        "M-9 -7 Q-10 -14 -3 -12 Q2 -11 7 -12 L8 -11 L9 -8 Q8 -4 4 -5 Q0 -6 -5 -5 Q-9 -4 -9 -7Z",
    ).toPath()
    private val head = PathParser().parsePathString(
        "M7 -12 L6 -17 L9 -15 L12 -17 L12 -14 L14 -12 Q13 -9 9 -10Z",
    ).toPath()

    private val tailTip = if (night) Color(0xFFE3CEAA) else Color(0xFF884A2D)
    private val heart = PathParser().parsePathString(
        "M0 4 C-10 -2 -4 -7 0 -3 C4 -7 10 -2 0 4Z",
    ).toPath()
    private val wing = PathParser().parsePathString(
        "M0 0 Q1 -5 5 -4 Q6 -1 2 0 Q5 1 3 3 Q1 3 0 0Z",
    ).toPath()
    private val wingColor = if (night) Color(0xFFFFCE77) else Color(0xFF147E89)

    fun DrawScope.butterfly(time: Float, opacity: Float) {
        val spread = .64f + .36f * sin(time * 26f)
        rotate(20f * sin(time * 5f), Offset.Zero) {
            for (side in -1..1 step 2) {
                scale(side * spread, 1f, Offset.Zero) {
                    drawPath(wing, wingColor, alpha = opacity)
                    drawCircle(Color(0xFFFFECAB), .75f, Offset(3.5f, -2.5f), alpha = opacity)
                }
            }
            drawLine(dark, Offset(0f, -2f), Offset(0f, 2f), .8f, StrokeCap.Round, alpha = opacity)
        }
    }

    // Fixed-length links carry the bend from the hips to a lighter, trailing tip.
    // Whole cycles over the 48-second trip keep the motion continuous at the seam.
    private fun DrawScope.swishTail(time: Float, facing: Float, drink: Float, sit: Float, reach: Float) {
        val phase = time * (2f * PI.toFloat() / 48f)
        val sweep = phase * 19f + .45f * sin(phase * 5f)
        val flick = phase * 37f + .7f * sin(phase * 8f)
        var joint = Offset((-7.5f + 2f * sit) * facing, -9f + 4.5f * sit)
        repeat(12) { i ->
            val t = (i + .5f) / 12f
            val wave = sin(sweep - 2.2f * t)
            val tip = t * t * sin(flick - 3f * t)
            val raised = .23f + 1.55f * sin(t * 2.35f) - drink * .94f +
                (.17f + .68f * t) * wave + .54f * tip
            val resting = -.35f + t * (.95f + .78f * wave + .55f * reach) + .46f * tip
            val angle = raised + (resting - raised) * sit
            val next = joint - Offset(cos(angle) * facing, sin(angle)) * 1.24f
            drawLine(if (i >= 9) tailTip else ginger, joint, next, 2.45f - 1.35f * t, StrokeCap.Round)
            joint = next
        }
    }

    fun DrawScope.walk(
        distance: Float, drink: Float, pause: Float, sit: Float, facing: Float, reach: Float, time: Float,
        pet: Float, lean: Float, purr: Float, playful: Float, petTime: Float,
    ) {
        val flick = playful * sin(petTime * 4f * PI.toFloat())
        val closed = pet * (1f - playful)
        if (pet > 0f) {
            translate(5f * facing, -23f - 8f * pet - 1.4f * purr - 2f * flick) {
                drawPath(heart, Color(0xFFFF8394), alpha = pet)
            }
        }
        val step = distance / 13f
        val sip = (pause * 1.5f).mod(1f)
        val nod = drink * (.5f - .5f * cos(2f * PI.toFloat() * sip))
        val strideWeight = (1f - drink - sit) * facing * (1f - pet)
        val bob = .35f * cos(step * 4f * PI.toFloat()) * strideWeight
        val halfShadow = 6f + 5f * facing
        drawOval(Color(0x480B1121), Offset(-halfShadow, -1.4f), Size(halfShadow * 2f, 3f))
        if (drink > 0f) {
            val radius = 1f + 5f * sip
            drawOval(Color.White, Offset(12f - radius, -1.5f - radius * .23f),
                Size(radius * 2f, radius * .46f), alpha = .72f * drink * (1f - sip), style = Stroke(.65f))
        }
        // Hindquarters and paws move inward while the tail swings behind the body.
        val hip = 2.2f + 3.8f * facing
        leg(-hip, step + .5f, shade, bob, drink, sit, strideWeight)
        leg(hip, step + .75f, shade, bob, drink, sit, strideWeight)
        translate(top = bob) {
            swishTail(time + pet * .6f + purr * .16f + flick * .65f, facing, drink, sit, reach)
            rotate(14f * drink - 53f * sit, Offset(0f, -9f)) {
                scale(.52f + .48f * facing, 1f, Offset.Zero) { drawPath(body, coat) }
                drawCircle(ginger, 3.6f, Offset(-5.6f * facing, -9f))
                drawCircle(dark, 2.1f, Offset(.4f * facing, -10f))
                rotate(35f * drink + 8f * nod + (37f + 4f * cos(pause * 4f)) * sit + 12f * reach - 22f * pet + lean * 16f + purr * 5f, Offset(6f, -9f)) {
                    translate(left = -9f * (1f - facing) + lean * 1.4f) {
                        drawPath(head, coat, alpha = facing)
                        drawCircle(coat, 4f, Offset(9f, -12.5f), alpha = 1f - facing)
                        for (side in -1..1 step 2) {
                            drawCircle(ginger, 1.45f, Offset(9f + side * 2.5f, -15.6f), alpha = 1f - facing)
                        }
                        drawCircle(ginger, 2f, Offset(8.5f, -13.6f), alpha = facing)
                        val eye = Offset(10.6f + .7f * facing, -13f)
                        drawCircle(dark, .65f, eye, alpha = 1f - closed)
                        if (closed > 0f) {
                            drawLine(dark, eye - Offset(.8f, 0f), eye + Offset(.8f, 0f), .5f, StrokeCap.Round, alpha = closed)
                        }
                        val farEye = Offset(7.4f, -13f)
                        drawCircle(dark, .65f, farEye, alpha = (1f - facing) * (1f - closed))
                        if (closed > 0f && facing < 1f) drawLine(dark, farEye - Offset(.8f, 0f),
                            farEye + Offset(.8f, 0f), .5f, StrokeCap.Round, alpha = closed * (1f - facing))
                        drawCircle(dark, .48f, Offset(9f + 4.7f * facing, -11.6f - .4f * facing))
                    }
                }
            }
        }
        leg(-hip, step, coat, bob, drink, sit, strideWeight)
        // Lift just the near paw while the far foreleg supports the cat.
        rotate(-116f * reach, Offset(hip, -7f + bob - hip * .85f * sit)) {
            leg(hip, step + .25f, coat, bob, drink, sit, strideWeight)
        }
    }

    // During stance the paw moves back at walking speed, keeping it planted.
    private fun DrawScope.leg(hip: Float, cycle: Float, color: Color, bob: Float, drink: Float, sit: Float, moving: Float) {
        val t = cycle % 1f
        val swing = ((t - .55f) / .45f).coerceAtLeast(0f)
        val stride = if (t < .55f) 13f * (.275f - t) else -3.575f * cos(PI.toFloat() * swing)
        val foot = Offset(hip + stride * moving + (if (hip < 0f) 4f else -1f) * sit,
            -.6f - 1.6f * sin(PI.toFloat() * swing) * moving)
        if (hip < 0f && sit > 0f) drawCircle(color, 4.2f * sit, Offset(-5f, -4.4f))
        val bend = if (hip > 0f) 2.6f * drink else 0f
        val joint = Offset(hip + stride * .55f * moving + if (hip < 0) 1f else -.6f, -3.8f + bob)
        drawLine(color, Offset(hip, -7f + bob + bend - hip * .85f * sit), joint, 2.5f, StrokeCap.Round)
        drawLine(color, joint, foot, 1.5f, StrokeCap.Round)
        drawLine(color, foot, foot + Offset(1f, 0f), 1.45f, StrokeCap.Round)
    }
}
