package com.goreecloud.memos.core

import kotlin.math.abs

// Undo and redo for everything in an open memo: words, ticks, lists, labels and colors.
// The web app has the same rules in core/steps.ts, with the same tests.
private const val PAUSE = 900L
private const val LONGEST = 4_000L
private const val MOST = 200
private const val ROOM = 4_000_000

private val Draft.size get() = title.length + body.length + items.sumOf { it.text.length + 40 }

/** The one field that somebody types in, and whether it grows. Empty for everything that is a step of its own. */
private fun typedIn(a: Draft, b: Draft): String {
    if (a.color != b.color || a.labels != b.labels || a.items.map { it.id to it.done } != b.items.map { it.id to it.done }) return ""
    val fields = listOf(Triple("title", a.title, b.title), Triple("body", a.body, b.body)) + a.items.zip(b.items) { was, now -> Triple(was.id, was.text, now.text) }
    val (name, was, now) = fields.filter { it.second != it.third }.singleOrNull() ?: return ""
    val more = now.length - was.length
    // A pasted text, a chosen word or a mark around words is more than a few letters at once. So is a new line.
    return if (more == 0 || abs(more) > 3 || now.count { it == '\n' } != was.count { it == '\n' }) "" else name + if (more > 0) "+" else "-"
}

class Steps(private var now: Draft) {
    private val past = ArrayDeque<Draft>()
    private val next = ArrayDeque<Draft>()
    private var kind = ""
    private var at = 0L
    private var began = 0L

    val canUndo get() = past.isNotEmpty()
    val canRedo get() = next.isNotEmpty()

    /** Remembers a change. Letters typed without a pause are one step. */
    fun note(draft: Draft, time: Long) {
        if (draft == now) return
        val typed = typedIn(now, draft)
        if (typed.isEmpty() || typed != kind || time - at >= PAUSE || time - began >= LONGEST) {
            past.addLast(now); began = time
            var room = ROOM
            val kept = past.reversed().takeWhile { room -= it.size; room >= 0 }.size.coerceAtMost(MOST)
            while (past.size > kept) past.removeFirst()
        }
        now = draft; next.clear(); kind = typed; at = time
    }

    fun undo(): Draft? { val before = past.removeLastOrNull() ?: return null; next.addLast(now); kind = ""; now = before; return before }
    fun redo(): Draft? { val after = next.removeLastOrNull() ?: return null; past.addLast(now); kind = ""; now = after; return after }
}

/** Where the cursor belongs after a step: behind what changed. */
fun changeEnd(before: String, after: String): Int {
    val most = minOf(before.length, after.length)
    var start = 0
    while (start < most && before[start] == after[start]) start++
    var end = 0
    while (end < most - start && before[before.length - 1 - end] == after[after.length - 1 - end]) end++
    return after.length - end
}
