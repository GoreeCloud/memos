package com.goreecloud.memos

import com.goreecloud.memos.core.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NumbersTest {
    private val today = LocalDate.of(2026, 12, 27)

    @Test fun `anything but a clear yes means no`() {
        assertTrue(NumbersFile.consent("""{"on":true,"since":"2026-12-01"}""").on)
        for (source in listOf(null, "", "{", "[]", """{"on":true}""", """{"on":"true","since":"2026-12-01"}""", """{"on":1,"since":"2026-12-01"}""", """{"on":true,"since":"2026-02-30"}""")) assertFalse("$source", NumbersFile.consent(source).on)
        val off = Consent(false, today.minusDays(9), today)
        assertEquals(off, NumbersFile.consent(NumbersFile.write(off)))
    }

    @Test fun `a day holds numbers and nothing else`() {
        val day = Day(today).count(mapOf(Feature.Memos to 2, Feature.Links to 0)).time(Speed.Saving, 30.0).time(Speed.Saving, 31.0).time(Speed.Opening, 70_000.0).fail(Trouble.Files)
        assertEquals(mapOf(Feature.Memos to 2L), day.counts)
        assertNull("a minute is a sleeping phone", day.times[Speed.Opening])
        assertEquals(day, NumbersFile.day(today, NumbersFile.write(day)))
        val odd = NumbersFile.day(today, """{"counts":{"memos":-3,"ticked":"4","secret":"words","pinned":2},"times":{"saving":{"900":1,"5":2}},"title":"Groceries","problems":[]}""")
        assertEquals(Day(today, mapOf(Feature.Pinned to 2L), mapOf(Speed.Saving to mapOf(5 to 2L))), odd)
    }

    @Test fun `a change counts for what it did`() {
        val first = create(Draft("List", items = listOf(Item("1", "a", true), Item("2", "b", false))), "a", now())
        assertEquals(mapOf(Feature.Memos to 1L, Feature.Checklists to 1L, Feature.Ticked to 1L), usedIn(null, first))
        val next = revise(first, 1, now(), first.draft.copy(body = "[[memo:b]] [[memo:a]]", items = listOf(Item("1", "a", false), Item("2", "b", true))), pinned = true)
        assertEquals(mapOf(Feature.Pinned to 1L, Feature.Ticked to 1L, Feature.Links to 1L), usedIn(first, next))
        assertEquals("nothing twice", emptyMap<Feature, Long>(), usedIn(next, revise(next, 2, now(), next.draft.copy(title = "Other"))))
        assertEquals("restored", emptyMap<Feature, Long>(), usedIn(null, next))
    }

    @Test fun `the summary covers its period and no more`() {
        val days = listOf(0L, 6L, 7L, 27L, 28L, 363L, 364L).map { Day(today.minusDays(it)).count(mapOf(Feature.Memos to 1)).time(Speed.Searching, 20.0) }
        assertEquals(listOf(2L, 4L, 6L), Period.entries.map { summarize(days, it, today).counts[Feature.Memos] })
        assertEquals(listOf(7, 28, 52), Period.entries.map { summarize(days, it, today).bars.size })
        for (period in Period.entries) { val all = summarize(days, period, today); assertEquals(all.counts[Feature.Memos], all.bars.sumOf { it.count }); assertEquals(today, all.bars.last().to) }
        val typical = summarize(days, Period.Week, today).typical
        assertTrue("${typical[Speed.Searching]}", typical[Speed.Searching]!! in 17.0..23.0); assertNull(typical[Speed.Opening])
    }

    @Test fun `the table is plain`() {
        val rows = toTable(listOf(Day(today).count(mapOf(Feature.Ticked to 3)), Day(today.minusDays(1)).fail(Trouble.Other))).trimEnd().split("\r\n")
        assertEquals(3, rows.size); assertTrue(rows[0].startsWith("Day,Memos written,Items ticked off,")); assertEquals("2026-12-26,0,0,0,0,0,0,0,,,,0,0,0,1", rows[1]); assertTrue(rows[2].startsWith("2026-12-27,0,3,"))
        assertTrue(rows.all { it.split(",").size == 15 })
    }
}
