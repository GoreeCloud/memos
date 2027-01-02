package com.goreecloud.memos.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.core.Paper

private fun shape(points: List<Offset>) = Path().apply { points.forEachIndexed { i, it -> if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }; close() }
private val wood = shape(listOf(Offset(0f, 0f), Offset(6f, -15f), Offset(32f, -41f), Offset(41f, -32f), Offset(15f, -6f)))
private val tip = shape(listOf(Offset(0f, 0f), Offset(6f, -15f), Offset(15f, -6f)))
private val lead = shape(listOf(Offset(0f, 0f), Offset(2.3f, -5.6f), Offset(5.6f, -2.3f)))

/** A small board with a yellow memo and the red pin of the icon. With [writing], a pencil writes on it once. */
@Composable
fun EmptyArt(writing: Boolean = false) {
    val look = colors
    // Coming back to the empty board or turning the phone does not start it again.
    var seen by rememberSaveable { mutableStateOf(!writing) }
    val clock = remember { Animatable(if (seen) FirstLines.SECONDS else 0f) }
    LaunchedEffect(Unit) {
        if (seen) return@LaunchedEffect
        clock.animateTo(FirstLines.SECONDS, tween((FirstLines.SECONDS * 1000).toInt(), easing = LinearEasing))
        seen = true
    }
    Canvas(Modifier.size(190.dp, 112.dp)) {
        val time = clock.value
        scale(size.width / 190f, Offset.Zero) {
            fun DrawScope.paper(x: Float, y: Float, w: Float, h: Float, color: Color) = drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(12f))
            fun DrawScope.line(x: Float, y: Float, w: Float) { if (w > 0) drawLine(look.onBrand, Offset(x, y), Offset(x + w, y), 5f, StrokeCap.Round) }
            paper(0f, 22f, 52f, 40f, look.paper(Paper.Sky)); paper(0f, 70f, 52f, 34f, look.paper(Paper.Lavender))
            paper(138f, 14f, 52f, 52f, look.paper(Paper.Green)); paper(138f, 74f, 52f, 30f, look.paper(Paper.Rose))
            val turn = FirstLines.turn(time)
            val written = FirstLines.written(time)
            rotate(turn, Offset(95f, 16f)) {
                paper(60f, 14f, 70f, 90f, look.brand)
                line(74f, 48f, 42 * written[0]); line(74f, 63f, 42 * written[1]); line(74f, 78f, 24 * written[2])
            }
            val held = FirstLines.pin(time)
            if (held > 0) translate(0f, -26 * (1 - held * held)) {
                rotate(turn * .6f, Offset(95f, 32f)) {
                    drawLine(pinStem, Offset(95f, 16f), Offset(95f, 32f), 4f, StrokeCap.Round, alpha = held)
                    drawCircle(pinRed, 10f, Offset(95f, 13f), held)
                    drawCircle(pinShine, 2.6f, Offset(91.5f, 9.5f), held)
                }
            }
            FirstLines.pencil(time)?.takeIf { it.alpha > 0 }?.let { pencil ->
                translate(pencil.at.x, pencil.at.y) {
                    rotate(pencil.turn, Offset.Zero) {
                        // The outline of the pencil stays visible on the yellow memo. In the dark it also has to show beside it.
                        val edge = Stroke(2f, join = StrokeJoin.Round)
                        val ink = if (look.dark) Color(0xFF7A5C1C) else look.onBrand
                        drawPath(wood, look.brand, pencil.alpha); drawPath(tip, Color(0xFFF6DFAE), pencil.alpha); drawPath(lead, look.onBrand, pencil.alpha)
                        drawPath(wood, ink, pencil.alpha, edge); drawPath(tip, ink, pencil.alpha, edge)
                        drawLine(ink, Offset(27f, -36f), Offset(36f, -27f), 2f, alpha = pencil.alpha)
                    }
                }
            }
        }
    }
}
