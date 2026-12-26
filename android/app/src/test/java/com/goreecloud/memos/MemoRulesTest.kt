package com.goreecloud.memos

import com.goreecloud.memos.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val T1 = "2026-12-20T08:00:00.000Z"
private const val T2 = "2026-12-21T08:00:00.000Z"
fun memo(id: String, title: String = id, at: String = T1, body: String = "", items: List<Item> = emptyList(), labels: List<String> = emptyList()) = create(Draft(title, body, labels, items), id, at)

class MemoRulesTest {
    @Test fun `only new words give a memo a new date`() {
        val memo = memo("a", items = listOf(Item("1", "Eggs", false)))
        for (draft in listOf(memo.draft.copy(color = Paper.Sky), memo.draft.copy(labels = listOf("Home")), memo.draft.copy(items = listOf(Item("1", "Eggs", true))))) assertEquals(T1, revise(memo, 1, T2, draft).updatedAt)
        assertEquals(T1, revise(memo, 1, T2, pinned = true).updatedAt)
        assertEquals(T2, revise(memo, 1, T2, memo.draft.copy(items = listOf(Item("1", "Egg", false)))).updatedAt)
        assertEquals(2, revise(memo, 1, T2, pinned = true).revision)
    }

    @Test fun `a memo that changed in the meantime is not replaced`() {
        assertThrows(MemoProblem::class.java) { revise(memo("a"), 2, T2, pinned = true) }
        assertFalse(revise(revise(memo("a"), 1, T2, pinned = true), 2, T2, status = Status.Archived).pinned)
    }

    @Test fun `limits and empty memos`() {
        assertThrows(MemoProblem::class.java) { validate(Draft(title = "  ", items = listOf(Item("1", " ", false)))) }
        assertThrows(MemoProblem::class.java) { validate(Draft("x".repeat(241))) }
        assertThrows(MemoProblem::class.java) { validate(Draft("a", items = List(301) { Item("$it", "x", false) })) }
        assertEquals(listOf("a", "b"), validate(Draft("t", labels = listOf(" a", "b ", "a", " "))).labels)
    }

    @Test fun `the board shows pinned memos first and then the newest`() {
        val old = memo("a", at = "2026-01-01T00:00:00Z")
        val new = memo("b", at = "2026-01-01T00:00:00.001Z")
        val pinned = memo("c", at = "2025-01-01T00:00:00Z").copy(pinned = true)
        assertEquals(listOf(pinned, new, old), listOf(old, pinned, new).sortedWith(boardOrder))
        assertEquals(0, compareTimes("2026-01-01T00:00:00Z", "2026-01-01T00:00:00.000Z"))
    }

    @Test fun `the search looks everywhere but never into codes`() {
        val memos = listOf(memo("a", "Groceries", items = listOf(Item("1", "Olive OIL", false))), memo("b", "Trip", body = "see [[memo:abc-oil]]", labels = listOf("Travel")))
        assertEquals(listOf("a"), find(memos, " oil ", Status.Active).map { it.id })
        assertEquals(listOf("b"), find(memos, "TRAVEL", Status.Active).map { it.id })
        assertEquals(listOf("b"), find(memos, "", Status.Active, "Travel").map { it.id })
        assertTrue(find(memos, "", Status.Trashed).isEmpty())
    }

    @Test fun `a memo without a title is called by its first words`() {
        assertEquals("Buy stamps", create(Draft(body = "**Buy stamps**\nand more"), "a", T1).name)
        assertEquals("Eggs", create(Draft(items = listOf(Item("1", "Eggs", false))), "a", T1).name)
        assertEquals("Untitled memo", create(Draft(body = "[[memo:x]]"), "a", T1).name)
    }

    @Test fun `text turns into a list and back`() {
        val items = linesToItems("- [x] Boots\n* Rope\n\n  3 candles\n[ ] Map")
        assertEquals(listOf("Boots" to true, "Rope" to false, "3 candles" to false, "Map" to false), items.map { it.text to it.done })
        assertEquals("- [x] Boots\n- [ ] Rope\n- [ ] 3 candles\n- [ ] Map", itemsToLines(items))
        assertEquals(listOf("Rope", "3 candles", "Map", "Boots"), orderItems(items, true).map { it.text })
    }

    @Test fun `links show names and are saved as codes`() {
        val titles = mapOf("a" to "Packing", "b" to "Packing", "c" to "To [do]")
        val names = LinkNames(titles::get) { name -> titles.filterValues { linkName(it) == name }.keys.toList() }
        assertEquals("[[Packing]] [[Packing (2)]] [[To (do)]] [[$NOT_AVAILABLE]]", names.toNames("[[memo:a]] [[memo:b]] [[memo:c]] [[memo:gone]]"))
        assertEquals("[[memo:a]] [[memo:b]] [[memo:c]] [[memo:gone]] [[Nobody]]", names.toCodes("[[Packing]] [[Packing (2)]] [[To (do)]] [[$NOT_AVAILABLE]] [[Nobody]]"))
        val fresh = LinkNames(titles::get) { name -> titles.filterValues { linkName(it) == name }.keys.toList() }
        assertEquals("two memos have this name, so it stays text", "[[Packing]]", fresh.toCodes("[[Packing]]"))
        assertEquals("[[memo:c]]", fresh.toCodes("[[To (do)]]"))
        assertEquals("a \$1 \\ b", plainNames("a [[memo:x]] b") { "\$1 \\" })
    }

    @Test fun `a link is offered while its name is typed`() {
        assertEquals(LinkTyping(5, "pack"), linkTyping("Take [[pack", 11))
        assertNull(linkTyping("Take [[pack]] and", 17))
        assertNull(linkTyping("Take [[pack\nnext", 16))
        val memos = listOf(memo("1", "Backpack"), memo("2", "Packing"), memo("3", "Pack mule").copy(status = Status.Trashed), memo("4", "Package"))
        assertEquals(listOf("2", "1"), suggestLinks(memos, "pack", "4").map { it.id })
    }

    @Test fun `markdown reads like in the web app`() {
        assertEquals(
            listOf(
                Block.Heading(1, listOf(Inline.Text("Trip"))),
                Block.Paragraph(listOf(listOf(Inline.Strong(listOf(Inline.Text("Leave"))), Inline.Text(" by 4, 2*3*4 and _a_b")), listOf(Inline.Text("see "), Inline.ToMemo("p-1")))),
                Block.Bullets(false, 1, listOf(0 to listOf(Inline.Text("one")), 1 to listOf(Inline.Text("two")))),
                Block.Bullets(true, 3, listOf(0 to listOf(Inline.Text("three")))),
                Block.Rule,
                Block.CodeBlock("x **y**"),
                Block.Quote(listOf(listOf(Inline.Text("said")))),
            ),
            parseMarkdown("# Trip\n**Leave** by 4, 2*3*4 and _a_b\nsee [[memo:p-1]]\n\n- one\n  - two\n3. three\n---\n```\nx **y**\n```\n> said"),
        )
        assertEquals(listOf(Inline.Web("https://a.example/x", "https://a.example/x"), Inline.Text(".")), parseInline("https://a.example/x."))
        assertEquals(listOf(Inline.Text("[tap](javascript:alert)")), parseInline("[tap](javascript:alert)"))
        assertEquals(null, safeAddress("https://me:secret@a.example"))
        assertEquals(null, safeAddress("intent://x"))
    }

    @Test fun `matches are found in any letters`() {
        assertEquals(listOf(0..1, 3..4), matches("Oi OI", "oi"))
        assertTrue(matches("İstanbul", "stan").isEmpty())
        assertTrue(matches("abc", "  ").isEmpty())
    }

    @Test fun `labels are cleaned`() = assertEquals("Big trip", cleanLabel(" ##Big,  trip "))
}
