package com.goreecloud.memos

import com.goreecloud.memos.core.MAX_BODY
import com.goreecloud.memos.core.arrive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrivedTest {
    private fun words(subject: String?, text: String?) = arrive(subject, text).draft.let { it.title to it.body }

    @Test fun `a page from a browser keeps its title and address`() {
        assertEquals("Start tomatoes indoors" to "https://garden.example/tomatoes", words("Start tomatoes indoors", "https://garden.example/tomatoes"))
        assertEquals("Start tomatoes indoors" to "Sow eight weeks before\n\nhttps://garden.example/t#a", words("Start tomatoes indoors", "\"Sow eight weeks before\"\n https://garden.example/t#a"))
        assertEquals("https://garden.example/t", arrive(null, "https://garden.example/t").address)
    }

    @Test fun `a title is not written twice`() {
        assertEquals("Lunch" to "at noon", words("Lunch", "Lunch\nat noon"))
        assertEquals("Lunch" to "https://food.example", words("Lunch", "Lunch https://food.example"))
        assertEquals("Lunch" to "Lunchbox and tea", words("Lunch", "Lunchbox and tea"))
    }

    @Test fun `an address in the middle stays where it is`() {
        assertEquals("" to "See https://a.example today", words(null, "See https://a.example today"))
        assertEquals(null, arrive(null, "See https://a.example today").address)
    }

    @Test fun `hidden letters are taken out and empty things stay empty`() {
        assertEquals("One two" to "a\nb", words("One\u202E\n two", "\u200Ba\r\nb\u0000"))
        assertTrue(arrive(null, null).draft.isBlank)
    }

    @Test fun `what is too long is cut and says so`() {
        val long = arrive("t", "x".repeat(MAX_BODY - 1) + "\uD83D\uDE00 more https://a.example")
        assertTrue(long.cut); assertEquals(MAX_BODY, long.draft.body.length); assertTrue(long.draft.body.endsWith("x\n\nhttps://a.example"))
        val half = arrive(null, "x".repeat(MAX_BODY - 1) + "\uD83D\uDE00")
        assertTrue(half.cut); assertFalse(half.draft.body.last().isSurrogate())
        assertFalse(arrive("t", "short").cut)
    }
}
