package com.goreecloud.memos

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.goreecloud.memos.core.*
import com.goreecloud.memos.ui.light
import com.goreecloud.memos.ui.night
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OverviewTest {
    private fun memo(id: String, vararg labels: String, status: Status = Status.Active, items: String = "", at: String = "2026-12-20T08:00:00.000Z") =
        create(Draft(id, labels = labels.toList(), items = items.filter { it != ' ' }.mapIndexed { i, it -> Item("$i", "$id $i", it == 'x') }), id, at).copy(status = status)

    @Test fun `a new name renames, and an existing one joins both labels`() {
        val memos = listOf(memo("a", "Home", "Garden"), memo("b", "garden shed"), memo("c", "Home", status = Status.Archived))
        assertEquals(LabelPlan("House", false, 2), planLabel(memos, "Home", " #House, "))
        assertEquals(LabelPlan("Garden", true, 2), planLabel(memos, "Home", "garden"))
        assertEquals("only other letters", LabelPlan("HOME", false, 2), planLabel(memos, "Home", "HOME"))
        assertNull(planLabel(memos, "Home", "Home")); assertNull(planLabel(memos, "Home", " # "))
        assertEquals(listOf("Garden"), relabel(listOf("Home", "Garden"), "Home", "Garden"))
        assertEquals(listOf("Garden"), relabel(listOf("Home", "Garden"), "Home", null))
        assertEquals(listOf("Garden" to 1, "garden shed" to 1, "Home" to 2), allLabels(memos + memo("d", "Gone", status = Status.Trashed)))
    }

    @Test fun `several memos get a label together`() {
        val memos = listOf(memo("a", "Home"), memo("b", "Home", "Garden"), memo("c"))
        assertEquals(mapOf("Home" to 2, "Garden" to 1), sharedLabels(memos))
        assertEquals(listOf(listOf("Home"), listOf("Home", "Garden"), listOf("Home")), memos.map { withLabel(it.labels, "Home", true) })
        assertEquals(listOf(emptyList(), listOf("Garden"), emptyList()), memos.map { withLabel(it.labels, "Home", false) })
        val full = List(MAX_LABELS) { "l$it" }
        assertEquals("a full memo stays as it is", full, withLabel(full, "one more", true))
    }

    @Test fun `a long list does not hide the others`() {
        val memos = listOf(memo("a", items = "....x"), memo("b", items = "x.."), memo("c", items = "..", status = Status.Archived))
        val open = openItems(memos)
        assertEquals(6, open.size)
        assertEquals(listOf("a 0", "a 1", "b 1", "b 2"), firstItems(open, 4).map { it.item.text })
        assertEquals(listOf("a 0", "a 1", "a 2", "a 3"), firstItems(openItems(memos.take(1)), 4).map { it.item.text })
        assertEquals("a tick from just now stays in sight", 7, openItems(memos, setOf("a/4")).size)
    }

    @Test fun `the last ones written come first, without those that wait as unfinished`() {
        val memos = listOf(memo("a", at = "2026-12-20T08:00:00.000Z"), memo("b", at = "2026-12-22T08:00:00.000Z"), memo("c", at = "2026-12-21T08:00:00Z"), memo("d", at = "2026-12-23T08:00:00.000Z", status = Status.Trashed))
        assertEquals(listOf("b", "c"), recentMemos(memos, emptyList(), 2).map { it.id })
        assertEquals(listOf("c", "a"), recentMemos(memos, listOf(KeptDraft("x", now(), Draft("b"), DraftTarget("b", 1))), 2).map { it.id })
    }

    @Test fun `label colors travel in the backup and never replace one that is here`() {
        val look = LabelLook("Home", Paper.Sand, "2026-12-20T08:00:00.000Z")
        val backup = Backup(listOf(memo("a", "Home")), listOf(memo("a", "Home")), emptyList(), listOf(look))
        val bytes = BackupFile.encode(backup)
        assertEquals(backup, BackupFile.decode(bytes))
        assertEquals(listOf(look), planRestore(backup, emptyMap(), emptySet()) { emptyList() }.labels)
        assertEquals(emptyList<LabelLook>(), planRestore(backup, emptyMap(), emptySet(), setOf("Home")) { emptyList() }.labels)
        for ((from, to) in listOf("\"color\":\"sand\"" to "\"color\":\"Berry!\"", "\"name\":\"Home\"" to "\"name\":\"\"", "\"name\":\"Home\"" to "\"name\":7")) assertThrows(to, BackupProblem::class.java) { BackupFile.decode(String(bytes).replace(from, to).toByteArray()) }
    }

    @Test fun `every label can be read in both themes, and stands out on its own paper`() {
        fun contrast(a: Color, b: Color): Float { val (x, y) = listOf(a.luminance(), b.luminance()).sorted(); return (y + .05f) / (x + .05f) }
        for (theme in listOf(light, night)) for (paper in Paper.entries) {
            assertTrue("$paper ${contrast(theme.text, theme.tint(paper))}", contrast(theme.text, theme.tint(paper)) >= 4.5f)
            assertNotEquals(theme.paper(paper), theme.tint(paper))
        }
        for (theme in listOf(light, night)) { val newer = Paper.of("future-1")!!; assertEquals(theme.paper(Paper.Neutral), theme.paper(newer)); assertEquals(theme.tint(Paper.Neutral), theme.tint(newer)) }
    }
}
