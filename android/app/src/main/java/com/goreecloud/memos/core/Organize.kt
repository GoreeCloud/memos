package com.goreecloud.memos.core

enum class MemoOrder { Newest, Oldest, Title }
enum class Category { All, Pinned, Notes, Checklists, Unlabeled }

fun organize(
    memos: List<Memo>,
    order: MemoOrder = MemoOrder.Newest,
    category: Category = Category.All,
    status: Status = Status.Active,
    label: String? = null,
): List<Memo> {
    val selected = find(memos, "", status, label).filter {
        when (category) {
            Category.All -> true
            Category.Pinned -> it.pinned
            Category.Notes -> it.items.isEmpty()
            Category.Checklists -> it.items.isNotEmpty()
            Category.Unlabeled -> it.labels.isEmpty()
        }
    }
    val byPin = compareByDescending<Memo> { it.pinned }
    return selected.sortedWith(when (order) {
        MemoOrder.Newest -> boardOrder
        MemoOrder.Oldest -> byPin.thenComparator { a, b -> compareTimes(a.updatedAt, b.updatedAt) }.thenBy { it.id }
        MemoOrder.Title -> byPin.thenBy { it.name.lowercase() }.thenBy { it.id }
    })
}

/** Count the editor's visible body and checklist text in Unicode code points. No title or label metadata. */
fun writingCount(body: String, items: List<String> = emptyList()): Int =
    body.codePointCount(0, body.length) + items.sumOf { it.codePointCount(0, it.length) }

// Only apply this to deliberate editor saves. Never truncate or prevent recovery of longer writing.
fun fitsWritingLimit(count: Int, limit: Int?, previous: Int = 0): Boolean {
    require(count >= 0 && previous >= 0 && (limit == null || limit in 1..MAX_BODY))
    return limit == null || count <= maxOf(limit, previous)
}
