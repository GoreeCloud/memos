package com.goreecloud.memos.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val filled = "filled:"

private fun symbol(vararg paths: String) = lazy {
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        for (path in paths) addPath(
            pathData = addPathNodes(path.removePrefix(filled)),
            fill = if (path.startsWith(filled)) SolidColor(Color.Black) else null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }.build()
}

/** The same symbols as in the web app: GoreeCloud UI, and a few of Memos on the same 24 px grid. */
object Symbols {
    val Search by symbol("M4.000000000000001,10.8a6.8,6.8 0 1 0 13.6,0a6.8,6.8 0 1 0 -13.6,0z", "m16 16 5 5")
    val Moon by symbol("M20.5 14.1A8.7 8.7 0 0 1 9.9 3.5 8.7 8.7 0 1 0 20.5 14.1z")
    val Sun by symbol("M8,12a4,4 0 1 0 8,0a4,4 0 1 0 -8,0z", "M12 2v2M12 20v2M2 12h2M20 12h2M4.9 4.9l1.4 1.4m11.4 11.4 1.4 1.4M19.1 4.9l-1.4 1.4M6.3 17.7l-1.4 1.4")
    val Memo by symbol("M5 3.5h14a1.5 1.5 0 0 1 1.5 1.5v9.5l-6 6H5A1.5 1.5 0 0 1 3.5 19V5A1.5 1.5 0 0 1 5 3.5z", "M20.5 14.5h-4.5a1.5 1.5 0 0 0-1.5 1.5v4.5M7.5 8.5h9M7.5 12h5.5")
    val Archive by symbol("M3.5 4.5h17v4.2h-17zM5 8.7V19a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8.7M9.8 12.5h4.4")
    val Plus by symbol("M12 4v16M4 12h16")
    val Trash by symbol("M4 7h16M9 7V4h6v3m3 0-1 14H7L6 7M10 11v6M14 11v6")
    val Settings by symbol("M10 3h4l1 2.5 2.5.9L20 5l2 3.5-2 1.9v3.2l2 1.9-2 3.5-2.5-1.4-2.5.9L14 21h-4l-1-2.5-2.5-.9L4 19l-2-3.5 2-1.9v-3.2L2 8.5 4 5l2.5 1.4 2.5-.9z", "M9,12a3,3 0 1 0 6,0a3,3 0 1 0 -6,0z")
    val ChevronDown by symbol("m6 9 6 6 6-6")
    val ChevronUp by symbol("m6 15 6-6 6 6")
    val ChevronRight by symbol("m9 6 6 6-6 6")
    val ArrowLeft by symbol("m12 5-7 7 7 7M5 12h15")
    val More by symbol("M4,12a1,1 0 1 0 2,0a1,1 0 1 0 -2,0z", "M11,12a1,1 0 1 0 2,0a1,1 0 1 0 -2,0z", "M18,12a1,1 0 1 0 2,0a1,1 0 1 0 -2,0z")
    val Check by symbol("m4 12 5 5L20 6")
    val Close by symbol("M5 5l14 14M19 5 5 19")
    val Pin by symbol("M9 3h6l-1 6 3.5 3.5v1.7h-11v-1.7L10 9z", "M12 14.2V21")
    val Pinned by symbol(filled + "M9 3h6l-1 6 3.5 3.5v1.7h-11v-1.7L10 9z", "M12 14.2V21")
    val Checklist by symbol("m3.5 6.5 1.7 1.7 3-3.4M3.5 16.5l1.7 1.7 3-3.4M12 7h8.5M12 17h8.5")
    val Bold by symbol("M7.5 4.5h5a3.6 3.6 0 0 1 0 7.2h-5zM7.5 11.7h6a3.9 3.9 0 0 1 0 7.8h-6z")
    val Italic by symbol("M10.5 4.5h6M7.5 19.5h6M14 4.5l-4 15")
    val Heading by symbol("M6 4.5v15M18 4.5v15M6 12h12")
    val Bullets by symbol("M9.5 6.5H20M9.5 12H20M9.5 17.5H20M4.5 6.5h.01M4.5 12h.01M4.5 17.5h.01")
    val Link by symbol("M10 14a4 4 0 0 0 6 .4l2.8-2.8a4 4 0 0 0-5.7-5.7L11.7 7.3M14 10a4 4 0 0 0-6-.4l-2.8 2.8a4 4 0 0 0 5.7 5.7l1.4-1.4")
    val Scan by symbol("M4 8V6.2A2.2 2.2 0 0 1 6.2 4H8M16 4h1.8A2.2 2.2 0 0 1 20 6.2V8M20 16v1.8a2.2 2.2 0 0 1-2.2 2.2H16M8 20H6.2A2.2 2.2 0 0 1 4 17.8V16M8 9h8M12 9v7")
    val Camera by symbol("M4 8h3.5L9.5 5.5h5l2 2.5H20v11H4z", "M8.7,13a3.3,3.3 0 1 0 6.6,0a3.3,3.3 0 1 0 -6.6,0z")
    val Picture by symbol("M6.5,5h11a2.5,2.5 0 0 1 2.5,2.5v9a2.5,2.5 0 0 1 -2.5,2.5h-11a2.5,2.5 0 0 1 -2.5,-2.5v-9a2.5,2.5 0 0 1 2.5,-2.5z", "M7.4,10a1.6,1.6 0 1 0 3.2,0a1.6,1.6 0 1 0 -3.2,0z", "m5 17 4.5-4 3 2.5 3-3.5 4.2 4")
    val Undo by symbol("M8.5 5 4.5 9l4 4M4.5 9h9.3a5.2 5.2 0 0 1 0 10.4H9")
    val Redo by symbol("m15.5 5 4 4-4 4M19.5 9h-9.3a5.2 5.2 0 0 0 0 10.4H15")
    val Menu by symbol("M4.5 7h15M4.5 12h15M4.5 17h9")
    val Sort by symbol("M7.5 5v13.5M4 15.2l3.5 3.5 3.5-3.5M13.5 6.5h7M13.5 11.5h5M13.5 16.5h3")
    val Columns by symbol("M5.8,4.5h3.4a1.8,1.8 0 0 1 1.8,1.8v5.4a1.8,1.8 0 0 1 -1.8,1.8h-3.4a1.8,1.8 0 0 1 -1.8,-1.8v-5.4a1.8,1.8 0 0 1 1.8,-1.8z", "M5.5,16h4a1.5,1.5 0 0 1 1.5,1.5v0.5a1.5,1.5 0 0 1 -1.5,1.5h-4a1.5,1.5 0 0 1 -1.5,-1.5v-0.5a1.5,1.5 0 0 1 1.5,-1.5z", "M14.5,4.5h4a1.5,1.5 0 0 1 1.5,1.5v1.5a1.5,1.5 0 0 1 -1.5,1.5h-4a1.5,1.5 0 0 1 -1.5,-1.5v-1.5a1.5,1.5 0 0 1 1.5,-1.5z", "M14.8,11.5h3.4a1.8,1.8 0 0 1 1.8,1.8v4.4a1.8,1.8 0 0 1 -1.8,1.8h-3.4a1.8,1.8 0 0 1 -1.8,-1.8v-4.4a1.8,1.8 0 0 1 1.8,-1.8z")
    val OneWide by symbol("M5.8,4.5h12.4a1.8,1.8 0 0 1 1.8,1.8v2.9a1.8,1.8 0 0 1 -1.8,1.8h-12.4a1.8,1.8 0 0 1 -1.8,-1.8v-2.9a1.8,1.8 0 0 1 1.8,-1.8z", "M5.8,13.5h12.4a1.8,1.8 0 0 1 1.8,1.8v2.4a1.8,1.8 0 0 1 -1.8,1.8h-12.4a1.8,1.8 0 0 1 -1.8,-1.8v-2.4a1.8,1.8 0 0 1 1.8,-1.8z")
    val Filter by symbol("M4 7h9M17.5 7H20M4 12h2.5M11 12h9M4 17h9M17.5 17H20", "M13,7a2.2,2.2 0 1 0 4.4,0a2.2,2.2 0 1 0 -4.4,0z", "M6.5,12a2.2,2.2 0 1 0 4.4,0a2.2,2.2 0 1 0 -4.4,0z", "M13,17a2.2,2.2 0 1 0 4.4,0a2.2,2.2 0 1 0 -4.4,0z")
    val Unfinished by symbol("M5 19h4L19 9l-4-4L5 15zM13 7l4 4")
    val Palette by symbol("M12 3.2a8.8 8.8 0 1 0 0 17.6c1.4 0 2-.9 1.7-2-.4-1.4.4-2.5 1.9-2.5h2.2c1.7 0 3-1.3 3-3.1C20.8 7.5 16.8 3.2 12 3.2z", "M7.6 12.2h.01M9.7 8h.01M14.4 8h.01")
    val Tag by symbol("M3.5 4.5v6.6l9 9 7.3-7.3-9-9H4.2a.7.7 0 0 0-.7.7z", "M7.7 8h.01")
    val TagOff by symbol("M3.5 4.5v6.6l9 9 7.3-7.3-9-9H4.2a.7.7 0 0 0-.7.7z", "m9.5 9.5 5 5M14.5 9.5l-5 5")
    val Chart by symbol("M4 20h16M7 16v-4M12 16V5M17 16V9")
    val Dashboard by symbol(
        "M5.7,3.5h3.1a2.2,2.2 0 0 1 2.2,2.2v5.1a2.2,2.2 0 0 1 -2.2,2.2h-3.1a2.2,2.2 0 0 1 -2.2,-2.2v-5.1a2.2,2.2 0 0 1 2.2,-2.2z", "M15.5,3.5h3a2,2 0 0 1 2,2v1.5a2,2 0 0 1 -2,2h-3a2,2 0 0 1 -2,-2v-1.5a2,2 0 0 1 2,-2z",
        "M15.7,11.5h2.6a2.2,2.2 0 0 1 2.2,2.2v4.6a2.2,2.2 0 0 1 -2.2,2.2h-2.6a2.2,2.2 0 0 1 -2.2,-2.2v-4.6a2.2,2.2 0 0 1 2.2,-2.2z", "M5.5,15.5h3.5a2,2 0 0 1 2,2v1a2,2 0 0 1 -2,2h-3.5a2,2 0 0 1 -2,-2v-1a2,2 0 0 1 2,-2z",
    )
    val Copy by symbol("M11,8.5h6.5a2.5,2.5 0 0 1 2.5,2.5v6.5a2.5,2.5 0 0 1 -2.5,2.5h-6.5a2.5,2.5 0 0 1 -2.5,-2.5v-6.5a2.5,2.5 0 0 1 2.5,-2.5z", "M15.5 8.5V6A2 2 0 0 0 13.5 4H6a2 2 0 0 0-2 2v7.5a2 2 0 0 0 2 2h2.5")
    val Share by symbol("M14.8,5.5a2.7,2.7 0 1 0 5.4,0a2.7,2.7 0 1 0 -5.4,0z", "M3.8,12a2.7,2.7 0 1 0 5.4,0a2.7,2.7 0 1 0 -5.4,0z", "M14.8,18.5a2.7,2.7 0 1 0 5.4,0a2.7,2.7 0 1 0 -5.4,0z", "m9 10.7 6-3.7M9 13.3l6 3.7")
    val Select by symbol("M3.3000000000000007,12a8.7,8.7 0 1 0 17.4,0a8.7,8.7 0 1 0 -17.4,0z", "m8.3 12.3 2.500 2.500 5-5.400")
    val Restore by symbol("M4.5 12a7.5 7.5 0 1 0 2.4-5.5L4 9.2M4 4.5v4.7h4.7")
    val Clock by symbol("M3,12a9,9 0 1 0 18,0a9,9 0 1 0 -18,0z", "M12 7v5l4 2")
    val Info by symbol("M3,12a9,9 0 1 0 18,0a9,9 0 1 0 -18,0z", "M12 11v6M12 7.5h.01")
    val Shield by symbol("M12 2 4 5v6c0 5 3.3 8.5 8 11 4.7-2.5 8-6 8-11V5z", "m8.5 12 2.5 2.5 4.5-5")
    val Lock by symbol("M7,10h10a2,2 0 0 1 2,2v7a2,2 0 0 1 -2,2h-10a2,2 0 0 1 -2,-2v-7a2,2 0 0 1 2,-2z", "M8 10V7a4 4 0 0 1 8 0v3")
    val Edit by symbol("m4 16-1 5 5-1L20 8l-4-4L4 16zM13 7l4 4")
    val Alert by symbol("M12 3 2 21h20L12 3zM12 9v5M12 18h.01")
    val External by symbol("M13 4h7v7M20 4l-9 9M20 14v6H4V4h6")
    val Help by symbol("M3,12a9,9 0 1 0 18,0a9,9 0 1 0 -18,0z", "M9.5 9a2.6 2.6 0 0 1 5.2 0c0 2-2.7 2.3-2.7 4.5M12 17h.01")
}
