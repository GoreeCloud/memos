package com.goreecloud.memos.core

// What is read from a photo on its way into a memo. The reading itself is in public/reader, which the web app uses too.
// The web app has the same rules in core/photo-text.ts, with the same tests.

/** A line in a photo and where it stands there. [goesOn] says that the sentence continues in the next line. */
data class Found(val text: String, val goesOn: Boolean, val left: Float, val top: Float, val right: Float, val bottom: Float)
data class Line(val text: String, val goesOn: Boolean = false)

private val CUT = Regex("\\p{L}-$")
private val GOES_ON = Regex("^\\p{Ll}")
private val END = Regex("\\s+$")

private fun plain(text: String) = text.trim().lowercase()

/** The lines to offer. The name of the memo often stands on the paper too and need not be said twice. */
fun offered(lines: List<Found>, title: String): List<Line> = lines.filterIndexed { i, line -> !(i < 2 && plain(title).isNotEmpty() && plain(line.text) == plain(title)) }.map { Line(it.text.take(MAX_ITEM), it.goesOn) }

/** Lines of one paragraph become one again, also where a word was cut in two. */
fun asText(lines: List<Line>): String = buildString {
    lines.forEachIndexed { i, line ->
        val cut = line.goesOn && CUT.containsMatchIn(line.text) && GOES_ON.containsMatchIn(lines.getOrNull(i + 1)?.text.orEmpty())
        append(if (cut) line.text.dropLast(1) else line.text)
        append(if (i == lines.lastIndex || cut) "" else if (line.goesOn) " " else "\n")
    }
}

fun asLines(text: String): List<Line> = text.split('\n').filter { it.isNotBlank() }.map { Line(it.trim().take(MAX_ITEM)) }

/** Puts the lines behind what is there already. Null when they do not fit. */
fun addItems(draft: Draft, lines: List<Line>, id: () -> String = ::newId): Draft? {
    val items = draft.items.filter { it.text.isNotBlank() } + lines.filter { it.text.isNotBlank() }.map { Item(id(), it.text.trim(), false) }
    return if (items.size > MAX_ITEMS) null else draft.copy(items = items)
}

fun addText(draft: Draft, text: String): Draft? {
    val body = listOf(draft.body.replace(END, ""), text.trim()).filter { it.isNotEmpty() }.joinToString("\n\n")
    return if (body.length > MAX_BODY) null else draft.copy(body = body)
}
