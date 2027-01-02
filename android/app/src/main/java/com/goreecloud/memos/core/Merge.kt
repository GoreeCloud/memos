package com.goreecloud.memos.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

// Two devices changed the same thing. These rules match core/merge.ts of the web app, and shared examples
// keep it that way. Everything is decided from three versions: the one both started from, the one on this
// device, and the one of the server. No clock decides about words.

/** A memo as it travels. The revision counts on one device only, so it stays at home. */
data class Words(val draft: Draft, val pinned: Boolean, val status: Status, val updatedAt: String)

data class Merged(val memo: Words, val clash: Boolean)

private const val MOST_STEPS = 4_000_000L

/** Which line of [other] is which line of [base]. Null when the texts are too long to compare. */
private fun matches(base: List<String>, other: List<String>): Map<Int, Int>? {
    val found = HashMap<Int, Int>()
    var start = 0
    var a = base.size
    var b = other.size
    while (start < a && start < b && base[start] == other[start]) { found[start] = start; start++ }
    while (a > start && b > start && base[a - 1] == other[b - 1]) found[--a] = --b
    val rows = a - start
    val columns = b - start
    if (rows.toLong() * columns > MOST_STEPS) return null
    val width = columns + 1
    val length = IntArray((rows + 1) * width)
    for (i in rows - 1 downTo 0) for (j in columns - 1 downTo 0) {
        length[i * width + j] = if (base[start + i] == other[start + j]) length[(i + 1) * width + j + 1] + 1 else maxOf(length[(i + 1) * width + j], length[i * width + j + 1])
    }
    var i = 0
    var j = 0
    while (i < rows && j < columns) when {
        base[start + i] == other[start + j] -> found[start + i++] = start + j++
        length[(i + 1) * width + j] >= length[i * width + j + 1] -> i++
        else -> j++
    }
    return found
}

/** Joins changes to different lines. New lines in the same place stay both. Null when the same line was changed twice. */
fun mergeText(base: String, mine: String, theirs: String): String? {
    if (mine == theirs || mine == base) return theirs
    if (theirs == base) return mine
    val old = base.split('\n')
    val left = mine.split('\n')
    val right = theirs.split('\n')
    val here = matches(old, left) ?: return null
    val there = matches(old, right) ?: return null
    val out = ArrayList<String>()
    var o = 0
    var l = 0
    var r = 0
    for (i in 0..old.size) {
        val nextLeft = (if (i == old.size) left.size else here[i]) ?: continue
        val nextRight = (if (i == old.size) right.size else there[i]) ?: continue
        val was = old.subList(o, i)
        val a = left.subList(l, nextLeft)
        val b = right.subList(r, nextRight)
        when {
            a == b || a == was -> out += b
            b == was -> out += a
            // An empty text is one empty line, so writing on a blank page is adding, not replacing.
            was.all { it.isEmpty() } -> { out += b; out += a }
            else -> return null
        }
        if (i < old.size) out += old[i]
        o = i + 1
        l = nextLeft + 1
        r = nextRight + 1
    }
    return out.joinToString("\n")
}

private fun mergeLabels(base: List<String>, mine: List<String>, theirs: List<String>): List<String> {
    // Labels that this device took away go, and those that it added come.
    val gone = base.filter { it !in mine }.toSet()
    return (theirs.filter { it !in gone } + mine.filter { it !in base }).distinct()
}

private fun mergeItems(base: List<Item>, mine: List<Item>, theirs: List<Item>): Pair<List<Item>, Boolean> {
    val was = base.associateBy { it.id }
    val here = mine.associateBy { it.id }
    val there = theirs.associateBy { it.id }
    val result = HashMap<String, Item>()
    var clash = false
    for (id in there.keys + here.keys) {
        val old = was[id]
        val a = here[id]
        val b = there[id]
        if (a == null || b == null) {
            // Removed on one side: it goes, unless the other side wrote in it since.
            val kept = a ?: b!!
            if (old == null || kept.text != old.text) result[id] = kept
            continue
        }
        val text = if (a.text == b.text || a.text == old?.text) b.text else if (b.text == old?.text) a.text else null
        if (text == null) clash = true
        val done = if (old != null && a.done == old.done) b.done else if (old != null && b.done == old.done) a.done else a.done || b.done
        result[id] = Item(id, text ?: b.text, done)
    }
    // The order of the side that moved something. New items follow the one they were written below.
    fun common(list: List<Item>) = list.map { it.id }.filter { it in was && it in here && it in there }
    val moved = common(theirs) == common(base) && common(mine) != common(base)
    val first = if (moved) mine else theirs
    val second = if (moved) theirs else mine
    val order = first.map { it.id }.filterTo(ArrayList()) { it in result }
    val placed = order.toHashSet()
    second.forEachIndexed { i, item ->
        if (item.id !in result || item.id in placed) return@forEachIndexed
        var before = i - 1
        while (before >= 0 && second[before].id !in placed) before--
        order.add(if (before < 0) 0 else order.indexOf(second[before].id) + 1, item.id)
        placed += item.id
    }
    return order.map { result.getValue(it) } to clash
}

internal fun wrote(base: Words, next: Words) = base.draft.title != next.draft.title || base.draft.body != next.draft.body ||
    base.draft.items.map { it.id to it.text } != next.draft.items.map { it.id to it.text }

/** The value of the side that changed it. Null when both did. */
private fun <T> pick(old: T, a: T, b: T): T? = if (a == old) b else if (b == old) a else null

/**
 * Without a common base, nobody knows who changed what: different words are a clash.
 * After a clash, `memo` has the words of the server. The caller keeps the version of this device beside it.
 */
fun mergeMemo(base: Words?, mine: Words, theirs: Words): Merged {
    if (mine == theirs) return Merged(theirs, false)
    val updatedAt = if (compareTimes(mine.updatedAt, theirs.updatedAt) > 0) mine.updatedAt else theirs.updatedAt
    val a = mine.draft
    val b = theirs.draft
    if (base == null) {
        if (a.title != b.title || a.body != b.body || a.items.map { it.text } != b.items.map { it.text }) return Merged(theirs, true)
        return Merged(theirs.copy(draft = b.copy(labels = mergeLabels(emptyList(), a.labels, b.labels).take(MAX_LABELS)), updatedAt = updatedAt), false)
    }
    val old = base.draft
    val title = pick(old.title, a.title, b.title) ?: b.title.takeIf { it == a.title }
    val body = mergeText(old.body, a.body, b.body)
    val (items, twice) = mergeItems(old.items, a.items, b.items)
    val labels = mergeLabels(old.labels, a.labels, b.labels)
    val clash = title == null || body == null || twice || body.length > MAX_BODY || items.size > MAX_ITEMS || labels.size > MAX_LABELS
    // Whoever wrote in a memo wants to find it again, so writing brings it back from the trash or the archive of the other device.
    val here = wrote(base, mine)
    val there = wrote(base, theirs)
    val status = if (mine.status == theirs.status) mine.status else if (here != there) (if (here) mine.status else theirs.status)
        else pick(base.status, mine.status, theirs.status) ?: if (mine.status == Status.Active || theirs.status == Status.Active) Status.Active else Status.Archived
    val color = pick(old.color, a.color, b.color) ?: b.color
    val draft = if (clash) b.copy(color = color) else Draft(title!!, body!!, labels, items, color)
    val pinned = status == Status.Active && (pick(base.pinned, mine.pinned, theirs.pinned) ?: theirs.pinned)
    return Merged(Words(draft, pinned, status, updatedAt), clash)
}

/** Settings and the colors of labels: each entry by itself. Where both changed the same one, the server stays. */
fun mergeEntries(base: JsonObject?, mine: JsonObject, theirs: JsonObject): JsonObject {
    val out = LinkedHashMap<String, JsonElement>(theirs)
    for (key in base.orEmpty().keys + mine.keys) {
        val old = base?.get(key) ?: JsonNull
        if ((mine[key] ?: JsonNull) != old && (theirs[key] ?: JsonNull) == old) mine[key].let { if (it == null) out.remove(key) else out[key] = it }
    }
    return JsonObject(out)
}

internal fun JsonElement?.asText() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
private fun JsonElement?.asTruth() = (this as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

/** What the server sent is checked like an imported file. Null when it is not a memo. */
fun readWords(value: JsonElement?): Words? {
    val row = value as? JsonObject ?: return null
    val status = Status.of(row["status"].asText()) ?: return null
    val pinned = row["pinned"].asTruth() ?: return null
    val updatedAt = row["updatedAt"].asText()?.takeIf(::isTimestamp) ?: return null
    val draft = Draft(
        title = row["title"].asText() ?: return null,
        body = row["body"].asText() ?: return null,
        labels = (row["labels"] as? JsonArray ?: return null).map { it.asText() ?: return null },
        items = (row["items"] as? JsonArray ?: return null).map { item ->
            val one = item as? JsonObject ?: return null
            Item(one["id"].asText() ?: return null, one["text"].asText() ?: return null, one["done"].asTruth() ?: return null)
        },
        color = Paper.of(row["color"].asText()) ?: return null,
    )
    val saved = try { validate(draft) } catch (_: MemoProblem) { return null }
    return Words(saved, pinned && status == Status.Active, status, updatedAt)
}

fun Words.json() = JsonObject(
    linkedMapOf(
        *BackupFile.content(draft),
        "status" to JsonPrimitive(status.id),
        "pinned" to JsonPrimitive(pinned),
        "updatedAt" to JsonPrimitive(updatedAt),
    ),
)

val Memo.words get() = Words(draft, pinned, status, updatedAt)
