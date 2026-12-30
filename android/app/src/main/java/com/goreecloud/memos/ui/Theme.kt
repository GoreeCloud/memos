package com.goreecloud.memos.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.data.Look
import com.goreecloud.ui.material3.GoreeCloudExpressiveTheme

/**
 * The approved colors of Memos, tuned separately for light and dark.
 * Yellow is only a fill with dark words on it. Pins, ticks, links and outlines use [mark], a dark gold in light mode.
 */
@Immutable
class MemoColors(
    val dark: Boolean, val canvas: Color, val surface: Color, val tonal: Color, val text: Color, val soft: Color, val line: Color,
    val brand: Color, val onBrand: Color, val chosen: Color, val onChosen: Color, val mark: Color, val onMark: Color,
    val shade: Color, val edge: Color, val bar: Color, val found: Color, val danger: Color, val outline: Color, private val papers: List<Color>, private val tints: List<Color>,
) {
    fun paper(paper: Paper) = papers[paper.ordinal]

    /** The same colors for labels, stronger, so that a label stands out on a memo of its own color. */
    fun tint(paper: Paper) = tints[paper.ordinal]
}

internal val light = MemoColors(
    dark = false, canvas = Color(0xFFF7F5EF), surface = Color.White, tonal = Color(0xFFEDEADE), text = Color(0xFF23200F), soft = Color(0xFF5D5847), line = Color(0xFFE0DBCA),
    brand = Color(0xFFFFC21A), onBrand = Color(0xFF3A2A00), chosen = Color(0xFFFFE9A8), onChosen = Color(0xFF4A3500), mark = Color(0xFF7D5700), onMark = Color.White,
    shade = Color(0x1223200F), edge = Color(0x1723200F), bar = Color(0xFBFFFFFF), found = Color(0xFFFFD84D), danger = Color(0xFFB3261E), outline = Color(0x4D5A5032),
    papers = listOf(0xFFFFFFFF, 0xFFE9E3FB, 0xFFDCEFDD, 0xFFFBEAC0, 0xFFD7E8FA, 0xFFFBDCE4, 0xFFFFE1CB, 0xFFCCEFEA, 0xFFF5DFF8, 0xFFE2E7EF).map(::Color),
    tints = listOf(0xFFDEDACB, 0xFFC9BAF8, 0xFFA3DBB0, 0xFFF5CD63, 0xFF9FCBF8, 0xFFF6A9C0, 0xFFFBB37F, 0xFF82D6CA, 0xFFE6A4EE, 0xFFB4C2D5).map(::Color),
)
internal val night = MemoColors(
    dark = true, canvas = Color(0xFF151410), surface = Color(0xFF201F19), tonal = Color(0xFF2C2A22), text = Color(0xFFF5F2E8), soft = Color(0xFFC1BBA8), line = Color(0xFF3D3A2F),
    brand = Color(0xFFFFC21A), onBrand = Color(0xFF2A1E00), chosen = Color(0xFF54400A), onChosen = Color(0xFFFFE9A8), mark = Color(0xFFFFCF4D), onMark = Color(0xFF2A1E00),
    shade = Color(0x14FFFFFF), edge = Color(0x17FFFFFF), bar = Color(0xFB26241D), found = Color(0xFF7A5C00), danger = Color(0xFFFFB4AB), outline = Color(0x59C1BBA8),
    papers = listOf(0xFF22211A, 0xFF352D55, 0xFF1F3D2C, 0xFF46391A, 0xFF1C3850, 0xFF4F2937, 0xFF503222, 0xFF163E40, 0xFF46284C, 0xFF303944).map(::Color),
    tints = listOf(0xFF4A4739, 0xFF5F4FA3, 0xFF2F7350, 0xFF7D5F17, 0xFF2C659C, 0xFF8F3F5F, 0xFF944C27, 0xFF226F70, 0xFF803D88, 0xFF52667D).map(::Color),
)

private val LocalMemoColors = staticCompositionLocalOf { light }
val colors: MemoColors @Composable get() = LocalMemoColors.current

object Type {
    val page = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.02).em)
    val title = TextStyle(fontSize = 27.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.015).em)
    val writing = TextStyle(fontSize = 17.5.sp, lineHeight = 27.sp)
    val section = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    val tileTitle = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    val tile = TextStyle(fontSize = 14.5.sp, lineHeight = 20.5.sp)
    val thought = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp)
    val row = TextStyle(fontSize = 16.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    val help = TextStyle(fontSize = 14.5.sp, lineHeight = 20.sp)
    val button = TextStyle(fontSize = 15.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun isDark(look: Look) = when (look) { Look.System -> isSystemInDarkTheme(); Look.Light -> false; Look.Dark -> true }

@Composable
fun MemosTheme(dark: Boolean, content: @Composable () -> Unit) {
    val chosen = if (dark) night else light
    GoreeCloudExpressiveTheme(customAccent = chosen.brand, darkTheme = dark) {
        MaterialTheme(
            // GoreeCloud UI gives shapes, motion and controls. The surfaces are the warm ones of Memos.
            colorScheme = MaterialTheme.colorScheme.copy(
                primary = chosen.mark, onPrimary = chosen.onMark, primaryContainer = chosen.chosen, onPrimaryContainer = chosen.onChosen,
                background = chosen.canvas, onBackground = chosen.text, surface = chosen.canvas, onSurface = chosen.text, onSurfaceVariant = chosen.soft,
                surfaceContainerLow = chosen.surface, surfaceContainer = chosen.surface, surfaceContainerHigh = chosen.surface, outline = chosen.soft, outlineVariant = chosen.line, error = chosen.danger,
            ),
            shapes = MaterialTheme.shapes, typography = MaterialTheme.typography,
        ) {
            CompositionLocalProvider(LocalMemoColors provides chosen, LocalContentColor provides chosen.text, LocalTextStyle provides Type.tile, content = content)
        }
    }
}
