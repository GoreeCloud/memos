package com.goreecloud.memos.core

private val listLine = Regex("""^(?:[-*+•]\s+)?(?:\[([ xX])]\s*)?(.*)$""")

/** Turns lines of text into checklist items, and back, without losing ticks. */
fun linesToItems(body: String): List<Item> = body.lines().map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { line ->
    val (tick, text) = listLine.find(line)!!.destructured
    if (text.isEmpty()) null else Item(newId(), text, tick.isNotBlank())
}

fun itemsToLines(items: List<Item>) = items.filter { it.text.isNotBlank() }.joinToString("\n") { "- [${if (it.done) "x" else " "}] ${it.text}" }

/** Open items stay in their own order. Ticked ones follow when the reader prefers that. */
fun orderItems(items: List<Item>, tickedLast: Boolean) = if (tickedLast) items.filter { !it.done } + items.filter { it.done } else items
