package com.goreecloud.memos

import com.goreecloud.memos.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    private val day = "2027-01-02T08:00:00.000Z"
    private val tomatoes = create(Draft("Tomatoes", "Start the **seeds** inside", listOf("Garden")), "tomatoes", day)
    private val plan = create(Draft("Garden plan", items = listOf(Item("1", "Order seeds", false), Item("2", "Soil", true)), labels = listOf("Garden"), color = Paper.Lime), "plan", day)
    private val old = create(Draft("Old plan", "Seeds from last year", color = Paper.of("moss")!!), "old", day).copy(status = Status.Archived)
    private val gone = create(Draft("Gone", "seeds"), "gone", day).copy(status = Status.Trashed)
    private val own = create(Draft("Paint", "Two liters", color = Paper.of("#3e8fb0")!!), "own", day)
    private val all = listOf(tomatoes, plan, old, gone, own)
    private fun ids(query: String, filter: Filter = Filter()) = search(all, query, filter).map { it.id }

    @Test fun `filters and words work together, and the trash is never searched`() {
        assertEquals(listOf("tomatoes", "plan"), ids("seed")); assertEquals(listOf("plan"), ids("SEED", Filter(lists = true)))
        assertEquals(listOf("tomatoes", "plan"), ids("", Filter(label = "Garden"))); assertEquals(listOf("plan"), ids("", Filter(label = "Garden", color = Paper.Lime)))
        assertEquals(listOf("old"), ids("seed", Filter(archived = true))); assertEquals("an old color is found by its color of today", listOf("old"), ids("", Filter(color = Paper.Green, archived = true)))
        assertEquals(listOf("own"), ids("", Filter(color = Paper.of("#3e8fb0")))); assertEquals(emptyList<String>(), ids("seed", Filter(color = Paper.Red)))
        assertFalse(Filter().any); assertTrue(Filter(archived = true).any)
    }

    @Test fun `the line below a name shows why it was found`() {
        fun line(memo: Memo, query: String) = excerpt(memo, query) { id -> if (id == "plan") "Garden plan" else null }
        assertEquals("Start the seeds inside", line(tomatoes, "seed")); assertEquals("Order seeds", line(plan, "seed")); assertEquals("Order seeds, Soil", line(plan, "")); assertEquals("Start the seeds inside", line(tomatoes, "garden"))
        val far = tomatoes.copy(body = "# Plan\n\nFirst a long sentence that has nothing to do with it at all, and then the seeds.")
        assertEquals("…all, and then the seeds.", line(far, "seeds")); assertEquals("Plan", line(far, ""))
        assertEquals("See Garden plan", line(tomatoes.copy(body = "- [ ] See [[memo:plan]]"), "garden plan").replace("[[", "").replace("]]", ""))
        // A memo without a title is called by its first line. It is not said twice.
        assertEquals("second", line(tomatoes.copy(title = "", body = "first\nsecond"), "")); assertEquals("", line(tomatoes.copy(title = "", body = "first"), ""))
    }

    @Test fun `only colors that are used can be chosen, in the order of the list`() {
        assertEquals(listOf("lime" to 1, "green" to 1, "neutral" to 2, "#3e8fb0" to 1), usedColors(all).map { (color, many) -> color.id to many })
        assertEquals(listOf("neutral" to 1), usedColors(listOf(tomatoes.copy(color = Paper.of("future-1")!!))).map { (color, many) -> color.id to many })
        assertEquals(listOf("plan"), organize(all, color = Paper.Lime).map { it.id }); assertEquals(listOf("own", "plan", "tomatoes"), organize(all).map { it.id })
    }

    @Test fun `every place leads back to the bar`() {
        for (place in com.goreecloud.memos.ui.Place.entries) {
            var at = place; var steps = 0
            while (at != com.goreecloud.memos.ui.Place.Dashboard) { at = at.parent; steps++; assertTrue("$place", steps < 4) }
            assertEquals(place.inBar, place.inBar.inBar)
        }
        assertEquals(listOf("Dashboard", "Memos", "Labels", "Menu"), com.goreecloud.memos.ui.Place.entries.filter { it.inBar == it }.map { it.label })
    }
}
