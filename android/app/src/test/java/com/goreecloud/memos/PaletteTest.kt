package com.goreecloud.memos

import com.goreecloud.memos.core.*
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The web app wrote these examples. Both apps have to give the same answers. */
class PaletteTest {
    private val examples = Json.parseToJsonElement(javaClass.getResource("/color-examples.json")!!.readText()).jsonObject
    private fun rows(name: String) = examples.getValue(name).jsonArray.map { it.jsonArray }.also { assertTrue(name, it.isNotEmpty()) }
    private fun JsonElement.text() = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonElement.papers() = jsonArray.map { Paper.of(it.text())!! }

    @Test fun `every color has the same shades as in the web app`() {
        for (row in rows("shades")) assertEquals(row.toString(), row.drop(1).map { it.text() }, Paper.of(row[0].text())!!.shades.let { listOf(it.paper, it.label, it.paperDark, it.labelDark) }.map(::hex))
    }

    @Test fun `old names are shown as a color of today, and keep their own name in the memo`() {
        for (row in rows("names")) { val paper = Paper.of(row[0].text())!!; assertEquals(row.map { it.text() }, listOf(paper.id, paper.now.id, paper.shown.id, paper.label)) }
        assertEquals(Paper.Neutral, Paper.of("future-1")!!.shown); assertEquals("future-1", Paper.of("future-1")!!.now.id)
    }

    @Test fun `a color is read and written in the same three ways`() {
        for (row in rows("written")) { val rgb = Paper.of(row[0].text())!!.source!!; assertEquals(row.drop(1).map { it.text() }, Way.entries.map { written(rgb, it) }) }
        for (row in rows("read")) assertEquals(row.toString(), row[2].text(), readColor(row[0].text()!!, Way.valueOf(row[1].text()!!))?.let(::hex))
        for ((from, to) in rows("round")) { val rgb = Paper.of(from.text())!!.source!!; val at = toHsv(rgb); assertEquals(rgb, fromHsv(at)); assertEquals(to.text(), hex(fromHsv(Hsv((at.h + 40) % 360, at.s / 2, at.v)))) }
    }

    @Test fun `the circles show the same colors`() {
        for (row in rows("recent")) {
            val value = row[0].text()?.let { Paper.of(it)!! }
            assertEquals(row[2].papers(), nearby(value, row[1].papers())); assertEquals(row[3].papers(), remember(value ?: Paper.Neutral, row[1].papers()))
        }
    }

    @Test fun `a color of your own has a closest one in the list`() {
        for (paper in Paper.entries) { assertEquals(paper, paper.nearest()); if (paper.source != null) assertEquals(paper, Paper.of(hex(paper.source))!!.nearest()) }
        assertEquals(Paper.Green, Paper.of("moss")!!.nearest()); assertEquals(Paper.Neutral, Paper.of("future-1")!!.nearest()); assertEquals(Paper.Red, Paper.of("#e5636b")!!.nearest())
    }
}
