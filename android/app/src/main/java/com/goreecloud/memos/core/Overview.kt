package com.goreecloud.memos.core

/** One thing to do: an item of a checklist that nobody ticked yet. */
data class Todo(val memo: Memo, val item: Item)

/**
 * Open items of the lists on the board, in the order of the board. [kept] are items that were ticked just now and stay in sight.
 * At most two of each list come first, so that a long list does not hide the others.
 */
fun openItems(memos: List<Memo>, kept: Set<String> = emptySet()): List<Todo> = memos.filter { it.status == Status.Active }.flatMap { memo -> memo.items.filter { it.text.isNotBlank() && (!it.done || "${memo.id}/${it.id}" in kept) }.map { Todo(memo, it) } }

fun firstItems(all: List<Todo>, most: Int): List<Todo> {
    val leading = all.groupBy { it.memo.id }.values.flatMapTo(HashSet()) { it.take(2) }
    val (first, later) = all.partition { it in leading }
    val chosen = (first.take(most) + later.take((most - first.size).coerceAtLeast(0))).toSet()
    return all.filter { it in chosen }
}

/** The memos that were written in last, without those that are offered as unfinished. */
fun recentMemos(memos: List<Memo>, drafts: List<KeptDraft>, most: Int): List<Memo> {
    val unfinished = drafts.mapNotNullTo(HashSet()) { it.target?.id }
    return memos.filter { it.status == Status.Active && it.id !in unfinished }.sortedWith { a, b -> compareTimes(b.updatedAt, a.updatedAt).takeIf { it != 0 } ?: a.id.compareTo(b.id) }.take(most)
}
