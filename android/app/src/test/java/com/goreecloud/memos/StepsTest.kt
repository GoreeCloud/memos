package com.goreecloud.memos

import com.goreecloud.memos.core.*
import com.goreecloud.memos.ui.EditorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The same cases as core/steps.test.ts. */
class StepsTest {
    private fun Steps.type(from: Draft, text: String, start: Long, gap: Long = 100): Draft { var now = from; var time = start; for (letter in text) { now = now.copy(body = now.body + letter); note(now, time); time += gap }; return now }
    private fun Steps.count(): Int { var n = 0; while (undo() != null) n++; return n }

    @Test fun `letters typed without a pause are one step, and a pause begins the next`() {
        val start = Draft(); val steps = Steps(start)
        assertFalse(steps.canUndo); assertNull(steps.undo())
        val one = steps.type(start, "Rain ", 0); val two = steps.type(one, "shell", 5_000)
        assertEquals(one, steps.undo()); assertEquals(start, steps.undo()); assertNull(steps.undo())
        assertEquals(one, steps.redo()); assertEquals(two, steps.redo()); assertFalse(steps.canRedo); assertNull(steps.redo())
    }

    @Test fun `somebody who never pauses still gets steps`() { val steps = Steps(Draft()); steps.type(Draft(), "x".repeat(200), 0); assertTrue(steps.count() in 4..6) }

    @Test fun `everything that is not typing is a step of its own`() {
        fun item(text: String, done: Boolean = false) = Item("1", text, done)
        val start = Draft(body = "Map", items = listOf(item("Boots"))); val steps = Steps(start); val ticked = start.copy(items = listOf(item("Boots!", true)))
        val all = listOf(start, start.copy(body = "Maps"), start, start.copy(body = "Map\n"), start.copy(body = "Map\nand a long pasted line"), start.copy(title = "P"), start.copy(items = listOf(item("Boots!"))), ticked, ticked.copy(color = Paper.Sky), ticked.copy(color = Paper.Sky, labels = listOf("Travel")), start.copy(body = "Map\n- Boots", items = emptyList()))
        for (next in all.drop(1)) steps.note(next, 10)
        for (before in all.dropLast(1).reversed()) assertEquals(before, steps.undo())
        assertFalse(steps.canUndo); for (after in all.drop(1)) assertEquals(after, steps.redo())
    }

    @Test fun `a new change after an undo leaves the old way, and no change is no step`() {
        val start = Draft(); val steps = Steps(start); val one = steps.type(start, "a", 0); steps.note(one.copy(), 1); steps.undo(); steps.note(Draft(), 2); assertTrue(steps.canRedo)
        val other = steps.type(start, "b", 3); assertFalse(steps.canRedo); assertEquals(start, steps.undo()); assertEquals(other, steps.redo())
    }

    @Test fun `long memos and long days do not fill the memory`() {
        val steps = Steps(Draft()); repeat(1_000) { steps.note(Draft(title = "$it", color = if (it % 2 == 1) Paper.Sky else Paper.Green), it.toLong()) }; assertEquals(200, steps.count())
        val long = Steps(Draft()); repeat(300) { long.note(Draft(body = "x".repeat(99_990) + "$it".padStart(4, '0'), color = if (it % 2 == 1) Paper.Sky else Paper.Green), it * 5_000L) }; assertTrue(long.count() in 38..40)
    }

    @Test fun `the cursor goes behind what changed`() {
        for ((before, after, at) in listOf(Triple("Rain", "Rain shell", 10), Triple("Rain shell", "Rain", 4), Triple("a **b** c", "a b c", 3), Triple("aaa", "aaaa", 4), Triple("", "", 0), Triple("one two", "one big two", 8))) assertEquals("$before -> $after", at, changeEnd(before, after))
    }

    /** What the board of Android does: the next one goes into the column that ends first. */
    private fun greedy(slots: List<Slot>, heights: Map<String, Int>, columns: Int, gap: Int): Map<String, Int> {
        val ends = IntArray(columns); val lanes = HashMap<String, Int>()
        for (slot in slots) { val lane = ends.indices.minBy { ends[it] }; if (slot.id != null) lanes[slot.id] = lane; ends[lane] += (if (slot.id == null) slot.space else heights.getValue(slot.id)) + gap }
        return lanes
    }

    @Test fun `no memo changes its column when one of them opens or closes`() {
        val chance = Random(20270102)
        repeat(400) {
            val columns = 1 + chance.nextInt(5); val ids = List(1 + chance.nextInt(40)) { "m$it" }
            val before = ids.associateWith { 60 + chance.nextInt(400) }; val lanes = greedy(ids.map { Slot(it) }, before, columns, 10)
            val after = before + (ids.random(chance) to 40 + chance.nextInt(3_000))
            val order = keepColumns(ids, lanes, after, columns, 10)
            assertEquals(lanes, greedy(order, after, columns, 10)); assertEquals(ids.sorted(), order.mapNotNull { it.id }.sorted())
            for (lane in 0 until columns) assertEquals("the order in a column", ids.filter { lanes[it] == lane }, order.mapNotNull { it.id }.filter { lanes[it] == lane })
            assertEquals("closed again, everything is as it was", lanes, greedy(keepColumns(ids, lanes, before, columns, 10), before, columns, 10))
        }
    }

    @Test fun `memos that nobody has seen yet find room, and none is lost`() {
        val ids = List(30) { "m$it" }; val seen = ids.take(12); val heights = ids.associateWith { 100 + 7 * it.hashCode().mod(40) }; val lanes = greedy(seen.map { Slot(it) }, heights, 2, 10)
        val order = keepColumns(ids, lanes, heights.filterKeys { it in seen }, 2, 10)
        assertEquals(ids.sorted(), order.mapNotNull { it.id }.sorted()); assertEquals(ids, keepColumns(ids, emptyMap(), emptyMap(), 3, 10).map { it.id }); assertEquals(emptyList<Slot>(), keepColumns(emptyList(), lanes, heights, 2, 10))
    }
}
