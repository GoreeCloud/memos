package com.goreecloud.memos.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.core.Paper

/** A small board with a yellow memo and the red pin of the icon. */
@Composable
fun EmptyArt() {
    val look = colors
    Canvas(Modifier.size(190.dp, 112.dp)) {
        val unit = size.width / 190f
        fun DrawScope.paper(x: Float, y: Float, w: Float, h: Float, color: Color) = drawRoundRect(color, Offset(x, y) * unit, Size(w, h) * unit, CornerRadius(12 * unit))
        fun DrawScope.line(x: Float, y: Float, w: Float) = drawLine(look.onBrand, Offset(x, y) * unit, Offset(x + w, y) * unit, 5 * unit, StrokeCap.Round)
        paper(0f, 22f, 52f, 40f, look.paper(Paper.Sky)); paper(0f, 70f, 52f, 34f, look.paper(Paper.Iris))
        paper(138f, 14f, 52f, 52f, look.paper(Paper.Moss)); paper(138f, 74f, 52f, 30f, look.paper(Paper.Rose))
        paper(60f, 14f, 70f, 90f, look.brand)
        line(74f, 48f, 42f); line(74f, 63f, 42f); line(74f, 78f, 24f)
        drawLine(Color(0xFF5A0F12), Offset(95f, 16f) * unit, Offset(95f, 32f) * unit, 4 * unit, StrokeCap.Round)
        drawCircle(Color(0xFFE5383B), 10 * unit, Offset(95f, 13f) * unit)
        drawCircle(Color(0xFFFFC9C5), 2.6f * unit, Offset(91.5f, 9.5f) * unit)
    }
}
