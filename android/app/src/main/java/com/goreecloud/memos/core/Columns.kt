package com.goreecloud.memos.core

/** A place on the board: a memo, or an empty [space] below the last memo of a [lane]. */
data class Slot(val id: String?, val space: Int = 0, val lane: Int = 0)

/**
 * The board of Android puts every memo into the column that ends first. When one memo opens, all below it would then look for new columns.
 * This gives the memos an order in which each one finds the column where it already was. What nobody has seen yet still goes where there is room.
 */
fun keepColumns(ids: List<String>, lanes: Map<String, Int>, heights: Map<String, Int>, columns: Int, gap: Int): List<Slot> {
    val (known, unseen) = ids.partition { (lanes[it] ?: columns) < columns && it in heights }
    val waiting = List(columns) { lane -> ArrayDeque(known.filter { lanes[it] == lane }) }
    val free = ArrayDeque(unseen)
    val usual = if (known.isEmpty()) 1 else known.sumOf { heights.getValue(it) } / known.size
    val ends = IntArray(columns)
    return buildList {
        while (free.isNotEmpty() || waiting.any { it.isNotEmpty() }) {
            val lane = ends.indices.minBy { ends[it] }
            val id = waiting[lane].removeFirstOrNull() ?: free.removeFirstOrNull()
            if (id != null) { add(Slot(id, lane = lane)); ends[lane] += (heights[id] ?: usual) + gap; continue }
            // This column is at its end, and the others are not. An empty space down to the end of the board keeps their memos out of it.
            val bottom = ends.indices.maxOf { other -> ends[other] + waiting[other].sumOf { heights.getValue(it) + gap } }
            add(Slot(null, maxOf(1, bottom - ends[lane]), lane)); ends[lane] = maxOf(bottom, ends[lane] + 1) + gap
        }
    }
}
