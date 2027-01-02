package com.goreecloud.memos.core

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

// These rules match core/model.ts of the web app. Both apps read each other's backup files.

/** A color. A newer app can have some that this one does not know: the memo keeps its color, and this app shows it plain. */
class Paper private constructor(val id: String, val label: String) {
    /** The color that this app paints. */
    val shown get() = if (this in entries) this else Neutral
    val ordinal get() = entries.indexOf(shown)

    override fun equals(other: Any?) = other is Paper && other.id == id
    override fun hashCode() = id.hashCode()
    override fun toString() = id

    companion object {
        val Neutral = Paper("neutral", "Plain")
        val Iris = Paper("iris", "Iris")
        val Moss = Paper("moss", "Moss")
        val Sand = Paper("sand", "Sand")
        val Sky = Paper("sky", "Sky")
        val Rose = Paper("rose", "Rose")
        val Peach = Paper("peach", "Peach")
        val Teal = Paper("teal", "Teal")
        val Lilac = Paper("lilac", "Lilac")
        val Slate = Paper("slate", "Slate")

        /** The colors to choose from, in this order. */
        val entries = listOf(Neutral, Iris, Moss, Sand, Sky, Rose, Peach, Teal, Lilac, Slate)
        private val valid = Regex("[a-z][a-z0-9-]{0,19}|#[0-9a-f]{6}")

        /** Null when this cannot be a color at all. */
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: id?.takeIf(valid::matches)?.let { Paper(it, "Another color") }
    }
}

enum class Status(val id: String) {
    Active("active"), Archived("archived"), Trashed("trashed");

    companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } }
}

data class Item(val id: String, val text: String, val done: Boolean)

data class Draft(
    val title: String = "",
    val body: String = "",
    val labels: List<String> = emptyList(),
    val items: List<Item> = emptyList(),
    val color: Paper = Paper.Neutral,
) {
    val isBlank get() = title.isBlank() && body.isBlank() && items.none { it.text.isNotBlank() }
}

data class Memo(
    val id: String,
    val title: String,
    val body: String,
    val labels: List<String>,
    val items: List<Item>,
    val color: Paper,
    val pinned: Boolean,
    val status: Status,
    val revision: Long,
    val updatedAt: String,
) {
    val draft get() = Draft(title, body, labels, items, color)

    /** What a search looks through. Prepared once, because a memo is never changed in place. */
    val searchText: String by lazy {
        (listOf(title, body) + labels + items.map { it.text }).joinToString(" ").replace(linkCode, " ").lowercase()
    }

    /** What to call a memo that has no title. */
    val name: String by lazy {
        title.ifEmpty { null }
            ?: body.replace(linkCode, "").replace(Regex("[#*_~`>]"), "").trim().lineSequence().first().take(60).ifEmpty { null }
            ?: items.firstOrNull { it.text.isNotEmpty() }?.text?.replace(linkCode, "")?.trim()?.take(60)?.ifEmpty { null }
            ?: "Untitled memo"
    }

    /** A short thought on its own reads better large. */
    val isShortThought get() = title.isEmpty() && items.isEmpty() && body.length <= 70 && '\n' !in body
    val done get() = items.count { it.done }
}

/** The title and text exceed what a memo can hold, or there is nothing to keep. The message is for people. */
class MemoProblem(message: String) : Exception(message)

const val MAX_TITLE = 240
const val MAX_BODY = 100_000
const val MAX_LABELS = 32
const val MAX_LABEL = 80
const val MAX_ITEMS = 300
const val MAX_ITEM = 1_000
const val MAX_REVISION = 9_007_199_254_740_991L

private val memoId = Regex("[A-Za-z0-9][A-Za-z0-9-]{0,79}")
private val timestamp = Regex("""\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:\.\d{1,3})?Z""")
private val stamp = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

fun isMemoId(value: String) = memoId.matches(value)
fun isTimestamp(value: String) = timestamp.matches(value) && runCatching { Instant.parse(value) }.isSuccess
fun newId(): String = UUID.randomUUID().toString()
fun now(): String = stamp.format(Instant.now())

/** Up to three fractional digits are allowed, so "…:05Z" and "…:05.000Z" are the same moment. */
fun compareTimes(a: String, b: String): Int {
    fun key(value: String) = if (value.length == 20) value.dropLast(1) + ".000Z" else value.take(19) + "." + value.substring(20, value.length - 1).padEnd(3, '0') + "Z"
    return if (a.length == b.length) a.compareTo(b) else key(a).compareTo(key(b))
}

/** Pinned first, then the newest. */
val boardOrder = Comparator<Memo> { a, b ->
    if (a.pinned != b.pinned) if (a.pinned) -1 else 1
    else compareTimes(b.updatedAt, a.updatedAt).takeIf { it != 0 } ?: a.id.compareTo(b.id)
}

fun validate(draft: Draft): Draft {
    if (draft.title.length > MAX_TITLE) throw MemoProblem("A title can hold $MAX_TITLE characters.")
    if (draft.body.length > MAX_BODY) throw MemoProblem("A memo can hold 100,000 characters.")
    if (draft.labels.size > MAX_LABELS || draft.labels.any { it.length > MAX_LABEL }) throw MemoProblem("A memo can have $MAX_LABELS labels of $MAX_LABEL characters.")
    if (draft.items.size > MAX_ITEMS) throw MemoProblem("A checklist can hold $MAX_ITEMS items.")
    if (draft.items.any { it.text.length > MAX_ITEM }) throw MemoProblem("A checklist item can hold 1,000 characters.")
    if (draft.items.any { it.id.isEmpty() || it.id.length > 80 } || draft.items.distinctBy { it.id }.size != draft.items.size) throw MemoProblem("This checklist is damaged.")
    if (draft.isBlank) throw MemoProblem("Write something first.")
    return draft.copy(title = draft.title.trim(), labels = draft.labels.map { it.trim() }.filter { it.isNotEmpty() }.distinct())
}

fun create(draft: Draft, id: String, now: String): Memo {
    require(isMemoId(id) && isTimestamp(now))
    val saved = validate(draft)
    return Memo(id, saved.title, saved.body, saved.labels, saved.items, saved.color, pinned = false, status = Status.Active, revision = 1, updatedAt = now)
}

/** Every change names the version it was based on. A memo that changed in between is never replaced. */
fun revise(current: Memo, expected: Long, now: String, draft: Draft = current.draft, pinned: Boolean = current.pinned, status: Status = current.status): Memo {
    if (current.revision != expected) throw MemoProblem("This memo changed in the meantime. Open it again before saving.")
    require(expected in 1 until MAX_REVISION && isTimestamp(now))
    val saved = validate(draft)
    // Ticking, pinning, coloring, labeling and filing arrange a memo. Only a change to its words
    // gives it a new date, so a memo never jumps to the top of the board for being ticked.
    val rewritten = saved.title != current.title || saved.body != current.body || saved.items.map { it.id to it.text } != current.items.map { it.id to it.text }
    return Memo(
        current.id, saved.title, saved.body, saved.labels, saved.items, saved.color,
        pinned = status == Status.Active && pinned, status = status, revision = expected + 1,
        updatedAt = if (rewritten) now else current.updatedAt,
    )
}

/** Memos in the order of [memos] that belong to a place, a label and a search. */
fun find(memos: List<Memo>, query: String, status: Status, label: String? = null): List<Memo> {
    val wanted = query.trim().lowercase()
    return memos.filter { it.status == status && (label == null || label in it.labels) && (wanted.isEmpty() || wanted in it.searchText) }
}

fun labelCounts(memos: List<Memo>): List<Pair<String, Int>> =
    memos.filter { it.status == Status.Active }.flatMap { it.labels }.groupingBy { it }.eachCount().toList().sortedBy { it.first.lowercase() }

/** A label as it can be typed everywhere: no leading # and no comma. */
fun cleanLabel(value: String) = value.replace(',', ' ').replace(Regex("^[\\s#]+"), "").replace(Regex("\\s+"), " ").trim().take(MAX_LABEL).trim()
