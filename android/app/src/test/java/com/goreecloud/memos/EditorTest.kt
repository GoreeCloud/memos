package com.goreecloud.memos

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.goreecloud.memos.core.*
import com.goreecloud.memos.ui.BODY
import com.goreecloud.memos.ui.EditorState
import com.goreecloud.memos.ui.Paint
import com.goreecloud.memos.ui.shortDate
import com.goreecloud.memos.ui.light
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class EditorTest {
    private val titles = mapOf("p-1" to "Packing")
    private fun editor(draft: Draft = Draft(), asList: Boolean = false) = EditorState(Writing("k", draft, null, asList = asList), LinkNames(titles::get) { name -> titles.filterValues { it == name }.keys.toList() }).also { it.cursorIn = BODY }
    private fun EditorState.text(text: String, from: Int, to: Int = from) { body = TextFieldValue(text, TextRange(from, to)) }

    @Test fun `bold is put on and taken off`() {
        val it = editor()
        it.text("Leave now", 0, 5); it.wrap("**")
        assertEquals("**Leave** now" to TextRange(2, 7), it.body.text to it.body.selection)
        it.wrap("**"); assertEquals("Leave now" to TextRange(0, 5), it.body.text to it.body.selection)
        it.text("**Leave** now", 2, 7); it.wrap("*"); assertEquals("***Leave*** now", it.body.text)
        it.text("a ", 2); it.wrap("**"); assertEquals("a ****" to TextRange(4), it.body.text to it.body.selection)
    }

    @Test fun `headings and bullets begin every chosen line`() {
        val it = editor()
        it.text("one\ntwo\nthree", 1, 6); it.prefix("- "); assertEquals("- one\n- two\nthree", it.body.text)
        it.text(it.body.text, 0, 8); it.prefix("- "); assertEquals("one\ntwo\nthree", it.body.text)
        it.text("- one", 3); it.prefix("# "); assertEquals("# one", it.body.text)
        it.text("", 0); it.prefix("- "); assertEquals("- ", it.body.text)
    }

    @Test fun `a list keeps every word and tick`() {
        val it = editor(Draft(body = "Eggs\n- [x] Milk"))
        assertTrue(it.toggleList())
        assertEquals(listOf("Eggs" to false, "Milk" to true), it.draft().items.map { item -> item.text to item.done })
        assertEquals("", it.draft().body)
        assertTrue(it.toggleList()); assertEquals("- [ ] Eggs\n- [x] Milk", it.draft().body)
        it.text("a\nb", 0); it.toggleList(); it.toggleList(); assertEquals("- a\n- b", it.draft().body)
        it.text("x".repeat(1001), 0); assertFalse(it.toggleList()); assertEquals(1001, it.body.text.length)
    }

    @Test fun `enter starts the next item and pasted lines become items`() {
        val it = editor(asList = true)
        val first = it.items.single()
        it.type(first, TextFieldValue("Eggs\n", TextRange(5)))
        assertEquals(listOf("Eggs", ""), it.items.map { item -> item.value.text })
        assertEquals(it.items[1].id, it.wanted)
        it.type(it.items[1], TextFieldValue("Milk\nRice\nTea", TextRange(13)))
        assertEquals(listOf("Eggs", "Milk", "Rice", "Tea"), it.items.map { item -> item.value.text })
        it.type(it.items[1], TextFieldValue("Mi\nlk", TextRange(3)))
        assertEquals(listOf("Eggs", "Mi", "lk", "Rice", "Tea"), it.items.map { item -> item.value.text })
        it.cursorIn = it.items[2].id; it.remove(it.items[2]); assertEquals(it.items[1].id, it.wanted)
    }

    @Test fun `a link is picked by name and saved as a code`() {
        val it = editor(Draft(body = "Bring "))
        it.startLink(); assertEquals("Bring [[", it.body.text)
        it.text("Bring [[pa", 10); assertEquals("pa", it.linking!!.query)
        it.link(memo("p-1", "Packing"))
        assertEquals("Bring [[Packing]]" to TextRange(17), it.body.text to it.body.selection)
        assertEquals("Bring [[memo:p-1]]", it.draft().body)
        assertEquals("Bring [[Packing]]", editor(Draft(body = "Bring [[memo:p-1]]")).body.text)
    }

    @Test fun `an untouched memo stays exactly the same`() {
        val draft = Draft("Title", "**a** [[memo:p-1]]\n\n- x  \n", listOf("Home"), listOf(Item("1", "[[memo:p-1]]", true)), Paper.Rose)
        assertEquals(draft, editor(draft).draft())
    }

    @Test fun `marks hide until the cursor comes near, and every place maps back`() {
        val source = "# Trip\n**Leave** by *four*, ~~five~~ [[Packing]]\n- rope\n2*3*4"
        fun shown(selection: TextRange?) = Paint(selection, "", null, light).filter(AnnotatedString(source))
        assertEquals("Trip\nLeave by four, five Packing\n• rope\n2*3*4", shown(null).text.text)
        assertEquals("Trip\n**Leave** by four, five Packing\n• rope\n2*3*4", shown(TextRange(10)).text.text)
        for (selection in listOf(null, TextRange(0), TextRange(12), TextRange(0, source.length))) {
            val painted = shown(selection)
            val map = painted.offsetMapping
            var last = 0
            for (i in 0..source.length) { val at = map.originalToTransformed(i); assertTrue(at in last..painted.text.length); last = at }
            assertEquals(painted.text.length, last)
            last = 0
            for (i in 0..painted.text.length) { val at = map.transformedToOriginal(i); assertTrue(at in last..source.length); assertEquals(i, map.originalToTransformed(at)); last = at }
        }
    }

    @Test fun `dates are short`() {
        fun of(value: String, clock24: Boolean = false) = shortDate(value, clock24, ZoneId.of("UTC"), LocalDate.of(2026, 12, 26), Locale.US)
        assertEquals("8:05 AM", of("2026-12-26T08:05:00Z")); assertEquals("08:05", of("2026-12-26T08:05:00Z", true))
        assertEquals("Yesterday", of("2026-12-25T23:59:00Z")); assertEquals("Monday", of("2026-12-21T08:00:00Z"))
    }
}
