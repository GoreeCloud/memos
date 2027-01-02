package com.goreecloud.memos.core

enum class MemoOrder { Newest, Oldest, Title }
enum class Category { All, Pinned, Notes, Checklists, Unlabeled }

fun organize(
    memos: List<Memo>,
    order: MemoOrder = MemoOrder.Newest,
    category: Category = Category.All,
    status: Status = Status.Active,
    label: String? = null,
    color: Paper? = null,
): List<Memo> {
    val selected = find(memos, "", status, label).filter {
        (color == null || it.color.now == color.now) && when (category) {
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

/** What a search is limited to. */
data class Filter(val label: String? = null, val color: Paper? = null, val lists: Boolean = false, val archived: Boolean = false) {
    val any get() = label != null || color != null || lists || archived
}

fun search(memos: List<Memo>, query: String, filter: Filter): List<Memo> = find(memos, query, if (filter.archived) Status.Archived else Status.Active, filter.label)
    .filter { (filter.color == null || it.color.now == filter.color.now) && (!filter.lists || it.items.isNotEmpty()) }

/** The colors that memos have, in the order of the list, and how many have each. Plain and colors of your own come last. */
fun usedColors(memos: List<Memo>): List<Pair<Paper, Int>> = memos.groupingBy { memo -> memo.color.now.let { if (it.shown == Paper.Neutral) Paper.Neutral else it } }.eachCount().toList()
    .sortedWith(compareBy({ (color, _) -> Paper.entries.indexOf(color).let { if (it < 1) Paper.entries.size - it else it } }, { (color, _) -> color.id }))

private val marks = Regex("""^\s*(?:#{1,3}\s+|[-*+•]\s+(?:\[[ xX]]\s+)?|\d+[.)]\s+|>\s?)|\*\*|~~|`""")

/** One line of a memo that shows why it was found, or else how it begins. */
fun excerpt(memo: Memo, query: String, titleOf: (String) -> String?): String {
    val wanted = query.trim()
    val lines = (memo.body.lineSequence().map { plainNames(it, titleOf).replace(marks, "") } + memo.items.sortedBy { it.done }.map { plainNames(it.text, titleOf) }).map(String::trim).filter { it.isNotEmpty() }.toList()
    val line = lines.firstOrNull { wanted.isNotEmpty() && it.contains(wanted, ignoreCase = true) }
    if (line == null) return if (memo.body.isBlank() && memo.items.isNotEmpty()) lines.take(4).joinToString(", ") else lines.firstOrNull { it != memo.name }.orEmpty().take(160)
    // The word stays in sight, also when it stands at the end of a long line.
    val at = line.indexOf(wanted, ignoreCase = true)
    val from = if (at <= 24) 0 else line.indexOf(' ', at - 20).let { if (it in 0 until at) it + 1 else at }
    return (if (from > 0) "…" else "") + line.substring(from).take(160)
}

/** Count the editor's visible body and checklist text in Unicode code points. No title or label metadata. */
fun writingCount(body: String, items: List<String> = emptyList()): Int =
    body.codePointCount(0, body.length) + items.sumOf { it.codePointCount(0, it.length) }

// Only apply this to deliberate editor saves. Never truncate or prevent recovery of longer writing.
fun fitsWritingLimit(count: Int, limit: Int?, previous: Int = 0): Boolean {
    require(count >= 0 && previous >= 0 && (limit == null || limit in 1..MAX_BODY))
    return limit == null || count <= maxOf(limit, previous)
}
