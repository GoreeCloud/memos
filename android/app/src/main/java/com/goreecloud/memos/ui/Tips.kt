package com.goreecloud.memos.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.goreecloud.memos.core.Area
import com.goreecloud.memos.core.Tip
import com.goreecloud.memos.core.placeTip
import com.goreecloud.memos.data.Choices
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One tip at a time, only for what this person has not done yet, and quiet for a while after each. */
@Stable
class Guide(private val scope: CoroutineScope, private val choices: () -> Choices, private val choose: ((Choices) -> Choices) -> Unit) {
    private var quiet by mutableStateOf(false)
    private var later = false
    private var resting: Job? = null

    fun open(tip: Tip, choices: Choices) = !quiet && choices.welcomed && !choices.tipsOff && tip !in choices.tipsDone

    /** Doing it is enough, with or without the tip. */
    fun done(tip: Tip) {
        if (tip in choices().tipsDone) return
        choose { it.copy(tipsDone = it.tipsDone + tip) }
        if (choices().tipsOff || !choices().welcomed) return
        quiet = true
        resting?.cancel()
        resting = scope.launch { delay(30_000); if (!later) quiet = false }
    }

    /** No tip until Memos is opened the next time. */
    fun later() { later = true; quiet = true }
    fun off() = choose { it.copy(tipsOff = true) }
    fun again() { later = false; quiet = false; resting?.cancel(); choose { it.copy(tipsOff = false, tipsDone = emptySet(), tipsAgain = true) } }
}

/** Where things are on the screen, for the tips. */
typealias Spots = MutableMap<String, Rect>

@Composable
fun rememberSpots(): Spots = remember { mutableStateMapOf() }
fun Modifier.spot(spots: Spots, name: String) = onGloballyPositioned { spots[name] = Rect(it.positionInRoot(), it.size.toSize()) }

private val noteYellow = Color(0xFFFFD75E)
private val foldYellow = Color(0xFFDBA400)
private val noteInk = Color(0xFF3A2A00)

/** A note with one corner turned over. */
private val noteShape = GenericShape { size, direction ->
    val round = 22f * size.width / 300
    val fold = 34f * size.width / 300
    arcTo(Rect(0f, 0f, 2 * round, 2 * round), 180f, 90f, false)
    arcTo(Rect(size.width - 2 * round, 0f, size.width, 2 * round), 270f, 90f, false)
    lineTo(size.width, size.height - fold); lineTo(size.width - fold, size.height)
    arcTo(Rect(0f, size.height - 2 * round, 2 * round, size.height), 90f, 90f, false)
    close()
}

/**
 * A note on a red thread that ends at a real control. It takes no focus and leaves everything around it usable.
 * [target] is null while the control is not there. [keep] is what the note must not cover.
 */
@Composable
fun TipNote(tip: Tip?, guide: Guide, target: Rect?, keep: List<Rect> = emptyList(), around: Rect? = null) {
    var ready by remember { mutableStateOf<Tip?>(null) }
    LaunchedEffect(tip) { ready = null; if (tip != null) { delay(900); ready = tip } }
    val shown = ready?.takeIf { it == tip } ?: return
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val free = WindowInsets.systemBars.union(WindowInsets.ime)
    var screen by remember { mutableStateOf(IntSize.Zero) }
    var note by remember(shown) { mutableStateOf(IntSize.Zero) }
    fun area(rect: Rect) = with(density) { Area(rect.left / density.density, rect.top / density.density, rect.width / density.density, rect.height / density.density) }
    val view = Rect(free.getLeft(density, direction).toFloat(), free.getTop(density).toFloat(), (screen.width - free.getRight(density, direction)).toFloat(), (screen.height - free.getBottom(density)).toFloat())
    val place = if (target == null || screen == IntSize.Zero || note == IntSize.Zero) null else placeTip(area(target), note.width / density.density, note.height / density.density, area(view), keep.map(::area), around?.let(::area))
    val seen by animateFloatAsState(if (place == null) 0f else 1f, label = "tip")

    Box(Modifier.fillMaxSize().onSizeChanged { screen = it }) {
        if (place != null && target != null) Canvas(Modifier.fillMaxSize().alpha(seen).clearAndSetSemantics { }) {
            val line = Stroke(2.8.dp.toPx(), cap = StrokeCap.Round)
            val ring = target.inflate(1.dp.toPx())
            drawRoundRect(pinRed, ring.topLeft, ring.size, CornerRadius(minOf(ring.height / 2, 32.dp.toPx())), line)
            val from = Offset(place.pinX.dp.toPx(), place.pinY.dp.toPx()); val to = Offset(place.endX.dp.toPx(), place.endY.dp.toPx())
            val middle = (from.y + to.y) / 2
            drawPath(Path().apply { moveTo(from.x, from.y); cubicTo(from.x, middle, to.x, middle, to.x, to.y) }, pinRed, style = line)
        }
        Column(
            Modifier.offset { if (place == null) IntOffset(0, 0) else IntOffset(place.left.dp.toPx().roundToInt(), place.top.dp.toPx().roundToInt()) }
                .width(minOf(300f, maxOf(200f, screen.width / density.density - 24)).dp).onSizeChanged { note = it }
                // The pin stands out of the note. Fading each part by itself keeps it whole.
                .graphicsLayer { alpha = seen; compositingStrategy = CompositingStrategy.ModulateAlpha }
                .then(if (place == null) Modifier.clearAndSetSemantics { } else Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                .drawWithContent {
                    drawContent()
                    val head = Offset(size.width * .42f, 2.dp.toPx())
                    drawCircle(pinRed, 12.dp.toPx(), head); drawCircle(pinShine, 3.1.dp.toPx(), head - Offset(4.dp.toPx(), 4.dp.toPx()))
                }
                .shadow(14.dp, noteShape, ambientColor = Color(0x803C2800), spotColor = Color(0x803C2800)).clip(noteShape).background(noteYellow)
                // A tap on the note itself does not reach what is below it.
                .then(if (place == null) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null) {})
                .drawWithContent {
                    val fold = 34f * size.width / 300
                    drawPath(Path().apply { moveTo(size.width - fold, size.height); lineTo(size.width - fold, size.height - fold * .65f); quadraticTo(size.width - fold, size.height - fold, size.width - fold * .65f, size.height - fold); lineTo(size.width, size.height - fold); close() }, foldYellow)
                    drawContent()
                }
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 4.dp),
        ) {
            Text(shown.title, Modifier.semantics { heading(); contentDescription = "Tip: ${shown.title}" }, color = noteInk, style = Type.thought.copy(fontWeight = FontWeight.Bold))
            Text(shown.text, Modifier.padding(top = 4.dp), color = noteInk, style = Type.help.copy(fontSize = 15.sp, lineHeight = 21.sp))
            Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
                for ((text, act) in listOf("Later" to guide::later, "No more tips" to guide::off)) Box(
                    Modifier.heightIn(min = 48.dp).clip(CircleShape).then(if (place == null) Modifier else Modifier.clickable(role = Role.Button) { act() }).padding(horizontal = 12.dp), contentAlignment = Alignment.Center,
                ) { Text(text, color = noteInk, style = Type.section.copy(fontSize = 14.5.sp)) }
            }
        }
    }
}
