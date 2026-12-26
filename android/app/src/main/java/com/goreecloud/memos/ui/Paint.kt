package com.goreecloud.memos.ui

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import com.goreecloud.memos.core.matches

/** What an editor shows for a text: which letters are hidden, and how the others look. Places count in the text that is saved. */
class Painting(private val source: String, private val hidden: BooleanArray, private val bullets: List<Int>, private val parts: List<Part>) {
    class Part(val from: Int, val to: Int, val style: SpanStyle)

    /** Where a letter of the saved text stands on the screen. */
    fun shown(place: Int) = (0 until place.coerceIn(0, source.length)).count { !hidden[it] }
    val text get() = source.mapIndexed { i, letter -> if (hidden[i]) "" else if (i in bullets) "•" else "$letter" }.joinToString("")

    fun putOn(buffer: TextFieldBuffer) = with(buffer) {
        for (part in parts) if (part.to > part.from) addStyle(part.style, part.from, part.to)
        for (at in bullets) replace(at, at + 1, "•")
        // From the end, so that the places before it stay right.
        var to = source.length
        while (to > 0) {
            if (!hidden[to - 1]) { to--; continue }
            var from = to
            while (from > 0 && hidden[from - 1]) from--
            replace(from, to, "")
            to = from
        }
    }
}

/**
 * Shows formatting while you write. The marks themselves, such as ** around bold words, only show where the cursor is.
 * The text that is saved is never touched.
 */
class Paint(private val field: TextFieldState, private val here: Boolean, private val query: String, private val currentMatch: Int?, private val colors: MemoColors) : OutputTransformation {
    // While somebody types, the field can already be one letter ahead of what is being drawn. Only what is drawn counts here.
    override fun TextFieldBuffer.transformOutput() = painting(toString()).putOn(this)
    fun painting(source: String = field.text.toString()): Painting {
        val cursor = field.selection.takeIf { here }?.let { TextRange(it.start.coerceAtMost(source.length), it.end.coerceAtMost(source.length)) }
        return paint(source, cursor, query, currentMatch, colors)
    }
}

private val bold = Regex("""\*\*(?=\S)([^\n]+?)(?<=\S)\*\*(?!\*)""")
private val struck = Regex("""~~(?=\S)([^\n]+?)(?<=\S)~~""")
private val slanted = Regex("""(?<![\w*])\*(?=[^\s*])([^\n*]+?)(?<=[^\s*])\*(?!\w)""")
private val link = Regex("""\[\[([^\[\]\n]{1,88})]]""")
private val address = Regex("""https?://[^\s<>"')\]]+""")
private val head = Regex("""(?m)^(#{1,3}\s+)(?=\S).*$""")
private val bullet = Regex("""(?m)^\s*[-*+](?=\s+\S)""")

fun paint(source: String, selection: TextRange?, query: String, currentMatch: Int?, colors: MemoColors): Painting {
    val hidden = BooleanArray(source.length)
    val parts = ArrayList<Painting.Part>()
    val soft = SpanStyle(color = colors.soft.copy(alpha = .7f), fontWeight = FontWeight.Normal, fontStyle = FontStyle.Normal, textDecoration = TextDecoration.None)
    val near = { from: Int, to: Int -> selection != null && selection.max >= from && selection.min <= to }

    fun around(found: MatchResult, size: Int, style: SpanStyle) {
        val from = found.range.first
        val to = found.range.last + 1
        parts += Painting.Part(from + size, to - size, style)
        if (near(from, to)) { parts += Painting.Part(from, from + size, soft); parts += Painting.Part(to - size, to, soft) }
        else for (i in (from until from + size) + (to - size until to)) hidden[i] = true
    }
    for (found in bold.findAll(source)) around(found, 2, SpanStyle(fontWeight = FontWeight.Bold))
    for (found in struck.findAll(source)) around(found, 2, SpanStyle(textDecoration = TextDecoration.LineThrough))
    for (found in slanted.findAll(source)) around(found, 1, SpanStyle(fontStyle = FontStyle.Italic))
    for (found in link.findAll(source)) around(found, 2, SpanStyle(color = colors.mark, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline))
    for (found in address.findAll(source)) parts += Painting.Part(found.range.first, found.range.last + 1, SpanStyle(color = colors.mark, textDecoration = TextDecoration.Underline))
    for (found in head.findAll(source)) {
        val size = found.groupValues[1].length
        val from = found.range.first
        val to = found.range.last + 1
        parts += Painting.Part(from + size, to, SpanStyle(fontWeight = FontWeight.Bold, fontSize = (1.3f - .1f * found.groupValues[1].count { it == '#' }).em))
        if (near(from, to)) parts += Painting.Part(from, from + size, soft) else for (i in from until from + size) hidden[i] = true
    }
    selection?.takeIf { it.collapsed }?.let { cursor ->
        val open = source.lastIndexOf("[[", cursor.start - 1)
        if (open >= 0 && source.substring(open + 2, maxOf(open + 2, cursor.start)).none { it == '\n' || it == ']' || it == '[' }) parts += Painting.Part(open, cursor.start, SpanStyle(color = colors.mark, fontWeight = FontWeight.SemiBold))
    }

    val bullets = bullet.findAll(source).filter { !near(it.range.first, it.range.last + 1) }.map { it.range.last }.toList()
    matches(source, query).forEachIndexed { i, range -> parts += Painting.Part(range.first, range.last + 1, if (i == currentMatch) SpanStyle(background = colors.brand, color = colors.onBrand) else SpanStyle(background = colors.found)) }
    return Painting(source, hidden, bullets, parts)
}
