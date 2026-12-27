package com.goreecloud.memos.core

/** The color of a label. Labels without a record are plain. */
data class LabelLook(val name: String, val color: Paper, val updatedAt: String)

/** What a new name for a label leads to. The same word in other letters is the label that already exists. */
data class LabelPlan(val to: String, val merges: Boolean, val memos: Int)

private fun usedBy(memos: List<Memo>) = memos.flatMapTo(LinkedHashSet()) { it.labels }

/** Null when nothing would change. The same rules as core/labels.ts of the web app. */
fun planLabel(memos: List<Memo>, from: String, typed: String): LabelPlan? {
    val name = cleanLabel(typed)
    if (name.isEmpty() || name == from) return null
    val others = usedBy(memos) - from
    val to = others.firstOrNull { it == name } ?: if (from.equals(name, ignoreCase = true)) null else others.firstOrNull { it.equals(name, ignoreCase = true) }
    return LabelPlan(to ?: name, to != null, memos.count { from in it.labels || to != null && to in it.labels })
}

/** Without [to], the label is removed. */
fun relabel(labels: List<String>, from: String, to: String?): List<String> = labels.mapNotNull { if (it != from) it else to }.distinct()

/** Every label of the memos outside the trash, with how many of them have it. */
fun allLabels(memos: List<Memo>): List<Pair<String, Int>> =
    memos.filter { it.status != Status.Trashed }.flatMap { it.labels }.groupingBy { it }.eachCount().toList().sortedBy { it.first.lowercase() }

/** What a label change did, so that it can be taken back. */
class LabelUndo(val labels: Map<String, Pair<List<String>, List<String>>>, val looks: List<LabelLook>, val gone: List<String>)

/** How many of several memos have a label. */
fun sharedLabels(memos: List<Memo>): Map<String, Int> = memos.flatMap { it.labels }.groupingBy { it }.eachCount()

/** Gives a label to a memo or takes it away. A memo that is full stays as it is. */
fun withLabel(labels: List<String>, label: String, on: Boolean): List<String> = when {
    !on -> labels - label
    label in labels || labels.size >= MAX_LABELS -> labels
    else -> labels + label
}
