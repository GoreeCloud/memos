package com.goreecloud.memos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.core.Block
import com.goreecloud.memos.core.Inline
import com.goreecloud.memos.core.NOT_AVAILABLE
import com.goreecloud.memos.core.matches
import com.goreecloud.memos.core.parseMarkdown

/** Marks the words of a search. */
fun marked(text: AnnotatedString, query: String, colors: MemoColors): AnnotatedString {
    val found = matches(text.text, query)
    return if (found.isEmpty()) text else buildAnnotatedString {
        append(text)
        for (range in found) addStyle(SpanStyle(background = colors.found), range.first, range.last + 1)
    }
}

/** Memo text as it reads. On the board [lines] says how much of it shows. */
@Composable
fun RichText(source: String, query: String, titleOf: (String) -> String?, openMemo: ((String) -> Unit)?, style: TextStyle, lines: Int = Int.MAX_VALUE) {
    // A long text is only read as far as it can show.
    val blocks = remember(source, lines) { parseMarkdown(if (lines == Int.MAX_VALUE) source else source.take(lines * 160).replace(Regex("""\[\[memo:[^]]*]?$"""), "")) }
    val look = colors

    fun AnnotatedString.Builder.add(parts: List<Inline>) {
        for (part in parts) when (part) {
            is Inline.Text -> append(part.text)
            is Inline.Code -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = look.shade)) { append(part.text) }
            is Inline.Strong -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { add(part.children) }
            is Inline.Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { add(part.children) }
            is Inline.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { add(part.children) }
            // While memos are being selected, a link is only text. A tap on it chooses the memo.
            is Inline.Web -> if (openMemo == null) withStyle(SpanStyle(color = look.mark, textDecoration = TextDecoration.Underline)) { append(part.text) } else withLink(LinkAnnotation.Url(part.address, TextLinkStyles(SpanStyle(color = look.mark, textDecoration = TextDecoration.Underline)))) { append(part.text) }
            is Inline.ToMemo -> {
                val title = titleOf(part.id)
                if (title == null) withStyle(SpanStyle(color = look.soft, fontStyle = FontStyle.Italic)) { append(NOT_AVAILABLE) }
                else if (openMemo == null) withStyle(SpanStyle(color = look.mark, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline)) { append(title) }
                else withLink(LinkAnnotation.Clickable(part.id, TextLinkStyles(SpanStyle(color = look.mark, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline))) { openMemo(part.id) }) { append(title) }
            }
        }
    }

    fun text(rows: List<List<Inline>>) = marked(buildAnnotatedString { rows.forEachIndexed { i, row -> if (i > 0) append('\n'); add(row) } }, query, look)
    val weight = @Composable { rows: List<List<Inline>>, its: TextStyle, modifier: Modifier -> Text(text(rows), modifier, style = its, maxLines = lines, overflow = TextOverflow.Ellipsis) }

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        var left = lines
        for (block in blocks) {
            if (left <= 0) break
            when (block) {
                is Block.Heading -> {
                    weight(listOf(block.children), style.copy(fontWeight = FontWeight.Bold, fontSize = style.fontSize * (1.3f - .1f * block.level)), Modifier.semantics { heading() })
                    left--
                }
                is Block.Paragraph -> { weight(block.lines, style, Modifier); left -= block.lines.size }
                is Block.Quote -> {
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Box(Modifier.width(3.dp).fillMaxHeight().background(look.mark.copy(alpha = .4f), RoundedCornerShape(2.dp)))
                        weight(block.lines, style.copy(color = look.soft), Modifier.padding(start = 10.dp))
                    }
                    left -= block.lines.size
                }
                is Block.CodeBlock -> {
                    Text(marked(AnnotatedString(block.text), query, look), Modifier.fillMaxWidth().background(look.shade, RoundedCornerShape(10.dp)).padding(10.dp), style = style.copy(fontFamily = FontFamily.Monospace, fontSize = style.fontSize * .9f), maxLines = lines, overflow = TextOverflow.Ellipsis)
                    left -= block.text.count { it == '\n' } + 1
                }
                Block.Rule -> { Box(Modifier.padding(vertical = 5.dp).fillMaxWidth().height(1.dp).background(look.edge)); left-- }
                is Block.Bullets -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    block.items.take(left).forEachIndexed { i, (depth, words) ->
                        Row(Modifier.padding(start = (depth * 14).dp)) {
                            Text(if (block.ordered) "${block.start + i}." else "•", Modifier.width(if (block.ordered) 22.dp else 15.dp), style = style)
                            weight(listOf(words), style, Modifier)
                        }
                    }
                    left -= block.items.size
                }
            }
        }
    }
}
