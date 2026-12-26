package com.goreecloud.memos.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import com.goreecloud.memos.Landing
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// The two movements that only Memos has, as in the approved previews. They are drawn beside the work and never hold it up:
// the memo is saved before the first one begins, and taps go to the board as soon as the page has faded, after 0.14 seconds.
// When the phone is set to remove animations, Compose sends each clock to its end at once, and everything is simply there.

private fun part(time: Float, from: Float, length: Float) = ((time - from) / length).coerceIn(0f, 1f)
private fun lerp(from: Float, to: Float, part: Float) = from + (to - from) * part
private fun smooth(x: Float) = x * x * (3 - 2 * x)

/** Degrees of a memo that hangs on its pin and comes to rest. */
private fun swing(since: Float, most: Float) = if (since <= 0) 0f else (most * exp(-2.3 * since) * sin(2 * PI * 1.35 * since)).toFloat()

/** A finished memo flies to its place, gets the pin and swings once. Seconds, and places on the memo in dp. */
object Finish {
    const val FLIGHT = .5f
    const val SECONDS = 2.5f

    /** From the whole screen (0) to the place on the board (1). */
    fun way(time: Float) = part(time, 0f, FLIGHT).let { if (it < .5f) 4 * it * it * it else 1 - (-2 * it + 2).pow(3) / 2 }
    fun words(time: Float) = part(way(time), .55f, .35f)
    fun turn(time: Float) = if (time >= SECONDS) 0f else swing(time - .65f, 3.6f)
    fun press(time: Float) = 1 - .03f * sin(PI.toFloat() * part(time, .61f, .18f))

    class Pin(val lift: Float, val stem: Float, val size: Float, val alpha: Float)

    fun pin(time: Float): Pin? {
        if (time <= .45f || time >= SECONDS) return null
        val down = part(time, .45f, .17f)
        val inside = part(time, .61f, .09f)
        val leaving = part(time, 2.25f, .25f)
        return Pin(40 * (1 - down * down) + 17 * (1 - inside) + 12 * leaving, 22 * (1 - inside), 1 + .45f * (1 - down) + .25f * leaving, minOf(1f, down * 2) * (1 - leaving))
    }
}

/** On an empty board a pencil writes three lines, and the memo is pinned. */
object FirstLines {
    const val SECONDS = 4.4f
    private class Line(val x: Float, val y: Float, val width: Float, val from: Float, val length: Float)
    private val lines = listOf(Line(74f, 48f, 42f, .55f, .6f), Line(74f, 63f, 42f, 1.3f, .6f), Line(74f, 78f, 24f, 2.05f, .4f))

    /** How much of each line is written. */
    fun written(time: Float) = lines.map { smooth(part(time, it.from, it.length)) }

    class Pencil(val at: Offset, val turn: Float, val alpha: Float)

    fun pencil(time: Float): Pencil? {
        val come = smooth(part(time, 0f, .5f))
        val go = smooth(part(time, 2.5f, .45f))
        if (go == 1f) return null
        var at = Offset(lines[0].x, lines[0].y)
        lines.forEachIndexed { i, line ->
            if (time < line.from) return@forEachIndexed
            at = Offset(line.x + line.width * smooth(part(time, line.from, line.length)), line.y)
            val next = lines.getOrNull(i + 1) ?: return@forEachIndexed
            val end = line.from + line.length
            if (time > end) smooth(part(time, end, next.from - end)).let { at = Offset(lerp(line.x + line.width, next.x, it), lerp(line.y, next.y, it) - 9 * sin(PI.toFloat() * it)) }
        }
        val hand = if (lines.any { time > it.from && time < it.from + it.length }) sin(time * 34) * 1.1f else 0f
        return Pencil(at + Offset(34 * (1 - come) + 44 * go, -26 * (1 - come) - 34 * go + hand / 2), hand * 1.6f, come * (1 - go))
    }

    /** 0 while there is no pin, 1 when it holds the memo. */
    fun pin(time: Float) = part(time, 2.75f, .2f)
    fun turn(time: Float) = if (time >= SECONDS) 0f else swing(time - 2.95f, 4.2f)
}

val pinRed = Color(0xFFE5383B)
val pinShine = Color(0xFFFFC9C5)
val pinStem = Color(0xFF5A0F12)

/** Follows one memo from the closed editor to its place. */
@Stable
class LandingState(val landing: Landing) {
    /** Where its tile is. Null while the board has not laid it out, for example because it is further down. */
    var place by mutableStateOf<Rect?>(null)

    /** The part of the screen where the board shows. A memo can end partly outside of it. */
    var window by mutableStateOf<Rect?>(null)
    val clock = Animatable(0f)
    var over by mutableStateOf(false)
    val flying get() = !over && clock.value < Finish.FLIGHT
}

/** On the tile of the memo that is landing. The tile is laid out from the start and shows when the flight has ended. */
fun Modifier.lands(state: LandingState): Modifier = zIndex(1f)
    .onGloballyPositioned { state.place = Rect(it.positionInRoot(), it.size.toSize()) }
    .graphicsLayer {
        val time = state.clock.value
        alpha = if (state.flying) 0f else 1f
        if (state.landing.fresh && !state.over) {
            transformOrigin = TransformOrigin(.5f, if (size.height > 0) 9.dp.toPx() / size.height else 0f)
            rotationZ = Finish.turn(time)
            scaleX = Finish.press(time); scaleY = scaleX
        }
    }
    .drawWithContent {
        drawContent()
        // Its head stays above the first line of words.
        if (state.landing.fresh && !state.over) Finish.pin(state.clock.value)?.let { pin(it) }
    }

private fun DrawScope.pin(pin: Finish.Pin) {
    val unit = 1.dp.toPx() * .706f * pin.size
    val head = Offset(size.width / 2, 9.dp.toPx() - pin.lift.dp.toPx())
    if (pin.stem > 0) drawLine(pinStem, head, head + Offset(0f, (2 + pin.stem) * unit), 4 * unit, StrokeCap.Round, alpha = pin.alpha)
    drawCircle(pinRed, 11 * unit, head, pin.alpha)
    drawCircle(pinShine, 3 * unit, head + Offset(-3.8f, -3.8f) * unit, pin.alpha)
}

/** The paper on its way. [tile] is the memo as it looks on the board. Taps go through to the board. */
@Composable
fun Flight(state: LandingState, onEnd: () -> Unit, tile: @Composable () -> Unit) {
    val density = LocalDensity.current
    var screen by remember { mutableStateOf(Size.Zero) }
    LaunchedEffect(state) {
        // The board needs a moment to lay itself out. A memo that is out of sight only fades.
        var waited = 0
        while (state.place == null && waited++ < 8) withFrameNanos { }
        if (state.place != null) state.clock.animateTo(if (state.landing.fresh) Finish.SECONDS else Finish.FLIGHT, tween(((if (state.landing.fresh) Finish.SECONDS else Finish.FLIGHT) * 1000).toInt(), easing = LinearEasing))
        state.over = true
        onEnd()
    }
    Box(
        Modifier.fillMaxSize().onSizeChanged { screen = it.toSize() }.clearAndSetSemantics { }.drawWithContent {
            val window = state.window ?: Rect(Offset.Zero, size)
            val way = Finish.way(state.clock.value)
            clipRect(lerp(0f, window.left, way), lerp(0f, window.top, way), lerp(size.width, window.right, way), lerp(size.height, window.bottom, way)) { this@drawWithContent.drawContent() }
        },
    ) {
        val place = state.place
        if (!state.flying || place == null || screen == Size.Zero) return@Box
        val way = Finish.way(state.clock.value)
        val left = lerp(0f, place.left, way); val top = lerp(0f, place.top, way)
        val width = lerp(screen.width, place.width, way); val height = lerp(screen.height, place.height, way)
        val shape = RoundedCornerShape(lerp(0f, 20f, way).dp)
        with(density) {
            Box(Modifier.offset { IntOffset(left.roundToInt(), top.roundToInt()) }.size(width.toDp(), height.toDp()).shadow(if (colors.dark) 0.dp else (24 * way * (1 - way) * 4 + 3 * way).dp, shape).clip(shape).background(colors.paper(state.landing.memo.color))) {
                Box(
                    Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredWidth(place.width.toDp())
                        .graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); scaleX = width / place.width; scaleY = scaleX; alpha = Finish.words(state.clock.value) },
                ) { tile() }
            }
        }
    }
}
