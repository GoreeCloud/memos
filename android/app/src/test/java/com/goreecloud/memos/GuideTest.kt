package com.goreecloud.memos

import com.goreecloud.memos.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same rules as core/guide.test.ts of the web app. */
class GuideTest {
    private val view = Area(0f, 0f, 390f, 844f)
    private fun place(target: Area, keep: List<Area> = emptyList(), around: Area? = null, view: Area = this.view) = placeTip(target, 286f, 150f, view, keep, around)

    @Test fun `a tip stands on the side with room and stays on the screen`() {
        val low = place(Area(200f, 760f, 44f, 44f))!!
        assertTrue(low.top + 150 < 760); assertEquals(760f, low.endY)
        val high = place(Area(14f, 10f, 320f, 52f))!!
        assertEquals(100f, high.top); assertEquals(62f, high.endY)
        for (left in listOf(0f, 40f, 180f, 330f)) for (top in listOf(60f, 300f, 700f)) place(Area(left, top, 44f, 44f))!!.let {
            assertTrue(it.left >= 12 && it.left + 286 <= 378 && it.top >= 12 && it.top + 150 <= 832); assertTrue(it.pinX > it.left && it.pinX < it.left + 286)
        }
    }

    @Test fun `a tip never covers what is being written, and waits when nothing is free`() {
        val target = Area(200f, 500f, 44f, 44f); val text = Area(0f, 60f, 390f, 380f)
        assertTrue(place(target, listOf(text))!!.top >= 544)
        assertNull(place(target, listOf(text, Area(250f, 600f, 120f, 60f))))
        assertNull(place(target, listOf(text), view = Area(0f, 0f, 390f, 560f)))
    }

    @Test fun `a tip stays clear of the clock and the keyboard`() {
        val free = Area(0f, 40f, 390f, 480f)
        val list = place(Area(14f, 460f, 48f, 48f), view = free)!!
        assertTrue(list.top >= 52 && list.top + 150 <= 460)
        assertNull("the control itself is behind the keyboard", place(Area(14f, 700f, 48f, 48f), view = free))
        assertNull(place(Area(14f, 20f, 48f, 48f), view = free))
    }

    @Test fun `a tip stands outside of the memo its control belongs to, or close by when that is too far`() {
        val pin = Area(140f, 200f, 34f, 34f)
        assertEquals(388f, place(pin, around = Area(14f, 190f, 176f, 160f))!!.top); assertEquals(272f, place(pin, around = Area(14f, 190f, 176f, 600f))!!.top)
    }

    @Test fun `a control that is hidden or partly off the screen gets no tip`() {
        for (box in listOf(Area(10f, 10f, 0f, 0f), Area(-5f, 100f, 44f, 44f), Area(370f, 100f, 44f, 44f), Area(10f, 820f, 44f, 44f), Area(10f, -3f, 44f, 44f))) assertNull(place(box))
        assertNotNull("narrower than the thread needs", place(Area(100f, 300f, 20f, 20f)))
    }

    @Test fun `short plain lines look like a list, sentences and Markdown do not`() {
        assertTrue(looksLikeList("Eggs\nLemons\n\nOlive oil")); assertTrue(looksLikeList("- Boots\n- Rope"))
        for (text in listOf("Eggs", "", "Leave Friday by 4.\nKeys are in the box.", "# Plan\nSoil", "> quote\nmore", "1. one\n2. two", "x".repeat(60) + "\ny")) assertFalse(text, looksLikeList(text))
    }

    @Test fun `somebody who already does it needs no tip`() {
        fun one(draft: Draft, pinned: Boolean = false, status: Status = Status.Active) = create(draft, newId(), now()).copy(pinned = pinned, status = status)
        assertEquals(emptySet<Tip>(), usedTips(listOf(one(Draft(body = "a")), one(Draft(body = "b"), pinned = true, status = Status.Trashed))))
        assertEquals(setOf(Tip.Pin, Tip.Checklist, Tip.Link), usedTips(listOf(one(Draft(body = "[[memo:abc]]"), pinned = true), one(Draft(items = listOf(Item("1", "Eggs", false)))))))
    }
}
