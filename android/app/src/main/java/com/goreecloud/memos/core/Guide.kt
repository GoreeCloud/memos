package com.goreecloud.memos.core

/** The four tips, the same ones as in the web app. */
enum class Tip(val title: String, val text: String) {
    Checklist("Make it a checklist", "Tap here and every line becomes something to tick off."),
    Pin("Keep it on top", "Tap the pin on a memo that matters. It stays first on your board."),
    Link("Connect two memos", "Tap here and choose a memo. A tap on its name opens it later."),
    Search("Find anything", "Search looks in titles, text, lists and labels. Your labels are here too."),
}

/** A part of the screen. All of them count from the same corner and in the same unit. */
data class Area(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right get() = left + width
    val bottom get() = top + height
    val isEmpty get() = width <= 0 || height <= 0
    fun meets(other: Area) = !isEmpty && !other.isEmpty && right > other.left && left < other.right && bottom > other.top && top < other.bottom
}

/** Where a note stands, where its pin is, and where the thread ends at the control. */
data class TipPlace(val left: Float, val top: Float, val pinX: Float, val pinY: Float, val endX: Float, val endY: Float)

private const val GAP = 38f
private const val MARGIN = 12f

/**
 * A tip points at a real control. It never covers what somebody is writing or the button that finishes it. When there is no such place, it waits.
 * [view] is the part of the screen without the keyboard and the bars of the phone, [around] what the control belongs to, such as the whole memo. All in dp.
 */
fun placeTip(target: Area, noteWidth: Float, noteHeight: Float, view: Area, keep: List<Area> = emptyList(), around: Area? = null): TipPlace? {
    if (target.isEmpty || target.left < view.left || target.right > view.right || target.top < view.top || target.bottom > view.bottom) return null
    val middle = target.left + target.width / 2
    val left = maxOf(view.left + MARGIN, minOf(middle - noteWidth / 2, view.right - noteWidth - MARGIN))
    val near = (target.top - GAP - noteHeight) to (target.bottom + GAP)
    // Best is outside of what the control belongs to. Close by is the second choice.
    val far = around?.let { (minOf(it.top, target.top) - GAP - noteHeight) to (maxOf(it.bottom, target.bottom) + GAP) } ?: near
    val up = target.top + target.height / 2 > view.top + view.height / 2
    val top = listOf(far, near).flatMap { (above, below) -> if (up) listOf(above, below) else listOf(below, above) }.firstOrNull { top ->
        val note = Area(left, top, noteWidth, noteHeight)
        top >= view.top + MARGIN && note.bottom <= view.bottom - MARGIN && keep.none(note::meets)
    } ?: return null
    return TipPlace(left, top, left + noteWidth * .42f, top + 2, middle.coerceIn(target.left + minOf(14f, target.width / 2), target.right - minOf(14f, target.width / 2)), if (top < target.top) target.top else target.bottom)
}

private val structure = Regex("""^(#{1,3}\s|>|```|\d+[.)]\s).*""")

/** Two or more short plain lines look like something to tick off. */
fun looksLikeList(body: String): Boolean {
    val lines = body.lineSequence().map(String::trim).filter(String::isNotEmpty).take(41).toList()
    return lines.size in 2..40 && lines.all { it.length <= 48 && !structure.matches(it) && it.last() !in ".!?:" }
}

/** Somebody who already does something does not need its tip. */
fun usedTips(memos: List<Memo>): Set<Tip> = buildSet {
    val active = memos.filter { it.status != Status.Trashed }
    if (active.any { it.pinned }) add(Tip.Pin)
    if (active.any { it.items.isNotEmpty() }) add(Tip.Checklist)
    if (active.any { "[[memo:" in it.body }) add(Tip.Link)
}
