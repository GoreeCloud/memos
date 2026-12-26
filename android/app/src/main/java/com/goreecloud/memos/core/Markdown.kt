package com.goreecloud.memos.core

import java.net.URI

// A small Markdown reader, the same as in the web app. It returns plain data.
// Anything it does not recognize stays visible as typed text.

sealed interface Inline {
    data class Text(val text: String) : Inline
    data class Strong(val children: List<Inline>) : Inline
    data class Emphasis(val children: List<Inline>) : Inline
    data class Strike(val children: List<Inline>) : Inline
    data class Code(val text: String) : Inline
    data class Web(val address: String, val text: String) : Inline
    data class ToMemo(val id: String) : Inline
}

sealed interface Block {
    data class Heading(val level: Int, val children: List<Inline>) : Block
    data class Paragraph(val lines: List<List<Inline>>) : Block
    data class Quote(val lines: List<List<Inline>>) : Block
    data class Bullets(val ordered: Boolean, val start: Int, val items: List<Pair<Int, List<Inline>>>) : Block
    data class CodeBlock(val text: String) : Block
    data object Rule : Block
}

private const val MAX_NESTING = 6
private val token = Regex(
    """\[\[memo:([A-Za-z0-9][A-Za-z0-9-]{0,79})]]|`([^`\n]+)`|\*\*(?=\S)([^\n]+?)(?<=\S)\*\*(?!\*)|~~(?=\S)([^\n]+?)(?<=\S)~~|(?<![\w*])\*(?=[^\s*])([^\n*]+?)(?<=[^\s*])\*(?!\w)|(?<!\w)_(?=[^\s_])([^\n_]+?)(?<=[^\s_])_(?!\w)|\[([^]\n]{1,500})]\(([^()\s]{1,2000})\)|https?://[^\s<>"']{1,2000}""",
)

/** Only ordinary web, mail and phone links can be tapped. */
fun safeAddress(value: String): String? = runCatching {
    val uri = URI(value)
    val scheme = uri.scheme?.lowercase()
    value.takeIf {
        when (scheme) {
            "http", "https" -> !uri.host.isNullOrEmpty() && uri.rawUserInfo == null
            "mailto", "tel" -> true
            else -> false
        }
    }
}.getOrNull()

fun parseInline(source: String, depth: Int = 0): List<Inline> {
    if (source.isEmpty()) return emptyList()
    if (depth >= MAX_NESTING) return listOf(Inline.Text(source))
    val result = ArrayList<Inline>()
    var index = 0
    fun text(value: String) {
        if (value.isEmpty()) return
        val last = result.lastOrNull()
        if (last is Inline.Text) result[result.lastIndex] = Inline.Text(last.text + value) else result += Inline.Text(value)
    }
    for (match in token.findAll(source)) {
        text(source.substring(index, match.range.first))
        var whole = match.value
        val (memo, code, strong, strike, star, underscore, label, target) = match.destructured
        when {
            memo.isNotEmpty() -> result += Inline.ToMemo(memo)
            code.isNotEmpty() -> result += Inline.Code(code)
            strong.isNotEmpty() -> result += Inline.Strong(parseInline(strong, depth + 1))
            strike.isNotEmpty() -> result += Inline.Strike(parseInline(strike, depth + 1))
            star.isNotEmpty() || underscore.isNotEmpty() -> result += Inline.Emphasis(parseInline(star.ifEmpty { underscore }, depth + 1))
            label.isNotEmpty() && target.isNotEmpty() -> safeAddress(target)?.let { result += Inline.Web(it, label) } ?: text(whole)
            else -> {
                // Punctuation after a bare address is not part of it.
                whole = whole.trimEnd('.', ',', ';', ':', '!', '?', ')', ']')
                safeAddress(whole)?.let { result += Inline.Web(it, whole) } ?: text(whole)
            }
        }
        index = match.range.first + whole.length
    }
    text(source.substring(index))
    return result
}

private val heading = Regex("""^(#{1,3})\s+(.+)$""")
private val rule = Regex("""^\s*(?:-{3,}|\*{3,}|_{3,})\s*$""")
private val quoted = Regex("""^>\s?(.*)$""")
private val listed = Regex("""^(\s*)(?:([-*+•])|(\d{1,9})[.)])\s+(.+)$""")
private val fence = Regex("""^```\s*$""")

fun parseMarkdown(source: String): List<Block> {
    val blocks = ArrayList<Block>()
    val lines = source.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val adjacent = i > 0 && lines[i - 1].isNotBlank()
        val previous = blocks.lastOrNull()
        if (line.isBlank()) { i++; continue }
        if (line.startsWith("```")) {
            val close = (i + 1..lines.lastIndex).firstOrNull { fence.matches(lines[it]) }
            if (close != null) {
                blocks += Block.CodeBlock(lines.subList(i + 1, close).joinToString("\n"))
                i = close + 1
                continue
            }
        }
        val head = heading.find(line)
        val item = listed.find(line)
        when {
            head != null -> blocks += Block.Heading(head.groupValues[1].length, parseInline(head.groupValues[2].trim()))
            rule.matches(line) -> blocks += Block.Rule
            item != null -> {
                val ordered = item.groupValues[2].isEmpty()
                val row = minOf(4, item.groupValues[1].replace("\t", "  ").length / 2) to parseInline(item.groupValues[4])
                if (previous is Block.Bullets && previous.ordered == ordered && adjacent) blocks[blocks.lastIndex] = previous.copy(items = previous.items + row)
                else blocks += Block.Bullets(ordered, item.groupValues[3].toIntOrNull() ?: 1, listOf(row))
            }
            else -> {
                val quote = quoted.find(line)
                val content = parseInline(quote?.groupValues?.get(1) ?: line)
                when {
                    quote != null && previous is Block.Quote && adjacent -> blocks[blocks.lastIndex] = Block.Quote(previous.lines + listOf(content))
                    quote != null -> blocks += Block.Quote(listOf(content))
                    previous is Block.Paragraph && adjacent -> blocks[blocks.lastIndex] = Block.Paragraph(previous.lines + listOf(content))
                    else -> blocks += Block.Paragraph(listOf(content))
                }
            }
        }
        i++
    }
    return blocks
}

/** Every place where the words stand, no matter if letters are large or small. */
fun matches(text: String, query: String): List<IntRange> {
    val needle = query.trim().lowercase()
    val all = text.lowercase()
    // Some letters change length when they get small. Marks would then stand in the wrong place.
    if (needle.isEmpty() || all.length != text.length) return emptyList()
    val found = ArrayList<IntRange>()
    var at = all.indexOf(needle)
    while (at >= 0) {
        found += at until at + needle.length
        at = all.indexOf(needle, at + needle.length)
    }
    return found
}
