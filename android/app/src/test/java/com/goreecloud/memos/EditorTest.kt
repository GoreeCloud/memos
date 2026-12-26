package com.goreecloud.memos

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.text.TextRange
import com.goreecloud.memos.core.*
import com.goreecloud.memos.ui.BODY
import com.goreecloud.memos.ui.EditorState
import com.goreecloud.memos.ui.paint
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
    private val EditorState.words get() = body.text.toString()
    private fun EditorState.write(at: Int, text: String) { items[at].text.setTextAndPlaceCursorAtEnd(text); split(items[at]) }
    private fun EditorState.text(text: String, from: Int, to: Int = from) { body.edit { replace(0, length, text); selection = TextRange(from, to) } }

    @Test fun `bold is put on and taken off`() {
        val it = editor()
        it.text("Leave now", 0, 5); it.wrap("**")
        assertEquals("**Leave** now" to TextRange(2, 7), it.words to it.body.selection)
        it.wrap("**"); assertEquals("Leave now" to TextRange(0, 5), it.words to it.body.selection)
        it.text("**Leave** now", 2, 7); it.wrap("*"); assertEquals("***Leave*** now", it.words)
        it.text("a ", 2); it.wrap("**"); assertEquals("a ****" to TextRange(4), it.words to it.body.selection)
    }

    @Test fun `headings and bullets begin every chosen line`() {
        val it = editor()
        it.text("one\ntwo\nthree", 1, 6); it.prefix("- "); assertEquals("- one\n- two\nthree", it.words)
        it.text(it.words, 0, 8); it.prefix("- "); assertEquals("one\ntwo\nthree", it.words)
        it.text("- one", 3); it.prefix("# "); assertEquals("# one", it.words)
        it.text("", 0); it.prefix("- "); assertEquals("- ", it.words)
    }

    @Test fun `a list keeps every word and tick`() {
        val it = editor(Draft(body = "Eggs\n- [x] Milk"))
        assertTrue(it.toggleList())
        assertEquals(listOf("Eggs" to false, "Milk" to true), it.draft().items.map { item -> item.text to item.done })
        assertEquals("", it.draft().body)
        assertTrue(it.toggleList()); assertEquals("- [ ] Eggs\n- [x] Milk", it.draft().body)
        it.text("a\nb", 0); it.toggleList(); it.toggleList(); assertEquals("- a\n- b", it.draft().body)
        it.text("x".repeat(1001), 0); assertFalse(it.toggleList()); assertEquals(1001, it.words.length)
    }

    @Test fun `enter starts the next item and pasted lines become items`() {
        val it = editor(asList = true)
        it.write(0, "Eggs\n")
        assertEquals(listOf("Eggs", ""), it.items.map { item -> item.text.text.toString() })
        assertEquals(it.items[1].id, it.wanted)
        it.write(1, "Milk\nRice\nTea")
        assertEquals(listOf("Eggs", "Milk", "Rice", "Tea"), it.items.map { item -> item.text.text.toString() })
        it.write(1, "Mi\nlk")
        assertEquals(listOf("Eggs", "Mi", "lk", "Rice", "Tea"), it.items.map { item -> item.text.text.toString() })
        assertEquals(TextRange(0), it.items[2].text.selection)
        it.cursorIn = it.items[2].id; it.remove(it.items[2]); assertEquals(it.items[1].id, it.wanted)
    }

    @Test fun `a link is picked by name and saved as a code`() {
        val it = editor(Draft(body = "Bring "))
        it.startLink(); assertEquals("Bring [[", it.words)
        it.text("Bring [[pa", 10); assertEquals("pa", it.linking!!.query)
        it.link(memo("p-1", "Packing"))
        assertEquals("Bring [[Packing]]" to TextRange(17), it.words to it.body.selection)
        assertEquals("Bring [[memo:p-1]]", it.draft().body)
        assertEquals("Bring [[Packing]]", editor(Draft(body = "Bring [[memo:p-1]]")).words)
    }

    @Test fun `an untouched memo stays exactly the same`() {
        val draft = Draft("Title", "**a** [[memo:p-1]]\n\n- x  \n", listOf("Home"), listOf(Item("1", "[[memo:p-1]]", true)), Paper.Rose)
        assertEquals(draft, editor(draft).draft())
    }

    @Test fun `marks hide until the cursor comes near`() {
        val source = "# Trip\n**Leave** by *four*, ~~five~~ [[Packing]]\n- rope\n2*3*4"
        fun shown(selection: TextRange?) = paint(source, selection, "", null, light)
        assertEquals("Trip\nLeave by four, five Packing\n• rope\n2*3*4", shown(null).text)
        assertEquals("Trip\n**Leave** by four, five Packing\n• rope\n2*3*4", shown(TextRange(10)).text)
        assertEquals("everything chosen, everything shown", source, shown(TextRange(0, source.length)).text)
        assertEquals(source, TextFieldState(source).also { field -> field.edit { } }.text.toString())
        assertEquals("Trip\n".length, shown(null).shown(source.indexOf("Leave")))
        assertEquals(shown(null).text.length, shown(null).shown(source.length))
    }

    @Test fun `what an editor shows is what it was told to paint`() {
        val source = "**Bold** and [[Packing]]\n- rope ~~off~~"
        for (selection in listOf(null, TextRange(3), TextRange(20))) {
            val painting = paint(source, selection, "a", 0, light)
            val field = TextFieldState(source)
            field.edit { painting.putOn(this) }
            assertEquals(painting.text, field.text.toString())
        }
    }

    @Test fun `a text that is drawn one letter late does not stop the app`() {
        val field = TextFieldState("Take [[pack")
        for (drawn in listOf("", "Take", "Take [[pa")) {
            val late = TextFieldState(drawn)
            late.edit { com.goreecloud.memos.ui.Paint(field, true, "", null, light).painting(toString()).putOn(this) }
            assertEquals(drawn, late.text.toString())
        }
    }

    @Test fun `dates are short`() {
        fun of(value: String, clock24: Boolean = false) = shortDate(value, clock24, ZoneId.of("UTC"), LocalDate.of(2026, 12, 26), Locale.US)
        assertEquals("8:05 AM", of("2026-12-26T08:05:00Z")); assertEquals("08:05", of("2026-12-26T08:05:00Z", true))
        assertEquals("Yesterday", of("2026-12-25T23:59:00Z")); assertEquals("Monday", of("2026-12-21T08:00:00Z"))
    }
}
