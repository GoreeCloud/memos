package com.goreecloud.memos

import com.goreecloud.memos.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The same cases as core/photo-text.test.ts. What the engine reads is tested there and on the phone. */
class PhotoTextTest {
    private fun found(vararg lines: String) = lines.map { Found(it, false, 0f, 0f, 1f, 1f) }

    @Test fun `a paragraph becomes one again and a list stays a list`() {
        val letter = listOf(Line("Dear Ana, we will come on", true), Line("Friday with the early ex-", true), Line("press train and stay until", true), Line("Sunday."), Line("Bring these things along:"), Line("a warm coat"))
        assertEquals("Dear Ana, we will come on Friday with the early express train and stay until Sunday.\nBring these things along:\na warm coat", asText(letter))
        assertEquals("200 g flour\n3 eggs", asText(listOf(Line("200 g flour"), Line("3 eggs")))); assertEquals("", asText(emptyList()))
        assertEquals("the Ana-\nBen", asText(listOf(Line("the Ana-"), Line("Ben")))); assertEquals("Ana- Ben", asText(listOf(Line("Ana-", true), Line("Ben"))))
        assertEquals(listOf(Line("a"), Line("b")), asLines("a\n\n b \n"))
    }

    @Test fun `the name of the memo is not offered a second time`() {
        assertEquals(listOf("200 g flour", "Lemon cake"), offered(found("LEMON CAKE", "200 g flour", "Lemon cake"), "Lemon cake ").map { it.text })
        assertEquals(3, offered(found("LEMON CAKE", "200 g flour", "Lemon cake"), "").size)
    }

    @Test fun `found lines go behind what is there and never beyond what a memo can hold`() {
        var n = 0
        val draft = Draft("Cake", "For Sunday.\n\n", items = listOf(Item("a", "Call Ana", true), Item("b", " ", false)))
        val lines = asLines("3 eggs\n2 lemons")
        assertEquals(draft.copy(items = listOf(draft.items[0], Item("n0", "3 eggs", false), Item("n1", "2 lemons", false))), addItems(draft, lines) { "n${n++}" })
        assertEquals("For Sunday.\n\n3 eggs\n2 lemons", addText(draft, " 3 eggs\n2 lemons ")!!.body); assertEquals("3 eggs", addText(Draft(), "3 eggs")!!.body)
        assertNull(addItems(draft, List(300) { lines[0] })); assertNull(addText(draft.copy(body = "x".repeat(99_999)), "yy"))
    }
}
