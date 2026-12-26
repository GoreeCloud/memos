package com.goreecloud.memos.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import com.goreecloud.memos.core.matches

/**
 * Shows formatting while you write. The marks themselves, such as ** around bold words, only show where the cursor is.
 * The text that is saved is never touched.
 */
class Paint(private val selection: TextRange?, private val query: String, private val currentMatch: Int?, private val colors: MemoColors) : VisualTransformation {
    private class Part(val from: Int, val to: Int, val style: SpanStyle)

    override fun filter(text: AnnotatedString): TransformedText {
        val source = text.text
        val hidden = BooleanArray(source.length)
        val parts = ArrayList<Part>()
        val soft = SpanStyle(color = colors.soft.copy(alpha = .7f), fontWeight = FontWeight.Normal, fontStyle = FontStyle.Normal, textDecoration = TextDecoration.None)
        val near = { from: Int, to: Int -> selection != null && selection.max >= from && selection.min <= to }

        fun around(found: MatchResult, size: Int, style: SpanStyle) {
            val from = found.range.first
            val to = found.range.last + 1
            parts += Part(from + size, to - size, style)
            if (near(from, to)) { parts += Part(from, from + size, soft); parts += Part(to - size, to, soft) }
            else for (i in (from until from + size) + (to - size until to)) hidden[i] = true
        }
        for (found in bold.findAll(source)) around(found, 2, SpanStyle(fontWeight = FontWeight.Bold))
        for (found in struck.findAll(source)) around(found, 2, SpanStyle(textDecoration = TextDecoration.LineThrough))
        for (found in slanted.findAll(source)) around(found, 1, SpanStyle(fontStyle = FontStyle.Italic))
        for (found in link.findAll(source)) around(found, 2, SpanStyle(color = colors.mark, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline))
        for (found in head.findAll(source)) {
            val size = found.groupValues[1].length
            val from = found.range.first
            val to = found.range.last + 1
            parts += Part(from + size, to, SpanStyle(fontWeight = FontWeight.Bold, fontSize = (1.3f - .1f * found.groupValues[1].count { it == '#' }).em))
            if (near(from, to)) parts += Part(from, from + size, soft) else for (i in from until from + size) hidden[i] = true
        }
        selection?.takeIf { it.collapsed }?.let { cursor ->
            val open = source.lastIndexOf("[[", cursor.start - 1)
            if (open >= 0 && source.substring(open + 2, maxOf(open + 2, cursor.start)).none { it == '\n' || it == ']' || it == '[' }) parts += Part(open, cursor.start, SpanStyle(color = colors.mark, fontWeight = FontWeight.SemiBold))
        }

        // Where each letter stands on the screen, and back.
        val shown = IntArray(source.length + 1)
        val letters = StringBuilder(source.length)
        val back = ArrayList<Int>(source.length + 1)
        for (i in source.indices) {
            shown[i] = letters.length
            if (!hidden[i]) { back += i; letters.append(source[i]) }
        }
        shown[source.length] = letters.length
        back += source.length
        for (found in bullet.findAll(source)) if (!near(found.range.first, found.range.last + 1)) letters[shown[found.range.last]] = '•'

        val painted = AnnotatedString.Builder(letters.toString())
        for (part in parts) if (shown[part.to] > shown[part.from]) painted.addStyle(part.style, shown[part.from], shown[part.to])
        matches(source, query).forEachIndexed { i, range ->
            val from = shown[range.first]
            val to = shown[range.last + 1]
            if (to > from) painted.addStyle(if (i == currentMatch) SpanStyle(background = colors.brand, color = colors.onBrand) else SpanStyle(background = colors.found), from, to)
        }
        return TransformedText(painted.toAnnotatedString(), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = shown[offset.coerceIn(0, source.length)]
            override fun transformedToOriginal(offset: Int) = back[offset.coerceIn(0, back.lastIndex)]
        })
    }

    override fun equals(other: Any?) = other is Paint && other.selection == selection && other.query == query && other.currentMatch == currentMatch && other.colors === colors
    override fun hashCode() = selection.hashCode() * 31 + query.hashCode()

    private companion object {
        val bold = Regex("""\*\*(?=\S)([^\n]+?)(?<=\S)\*\*(?!\*)""")
        val struck = Regex("""~~(?=\S)([^\n]+?)(?<=\S)~~""")
        val slanted = Regex("""(?<![\w*])\*(?=[^\s*])([^\n*]+?)(?<=[^\s*])\*(?!\w)""")
        val link = Regex("""\[\[([^\[\]\n]{1,88})]]""")
        val head = Regex("""(?m)^(#{1,3}\s+)(?=\S).*$""")
        val bullet = Regex("""(?m)^\s*[-*+](?=\s+\S)""")
    }
}
