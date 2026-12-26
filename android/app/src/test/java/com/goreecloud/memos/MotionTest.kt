package com.goreecloud.memos

import com.goreecloud.memos.ui.Finish
import com.goreecloud.memos.ui.FirstLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    @Test fun `a finished memo begins on the whole screen and ends exactly in its place`() {
        assertEquals(0f, Finish.way(0f)); assertEquals(1f, Finish.way(Finish.FLIGHT)); assertEquals(1f, Finish.words(Finish.FLIGHT))
        assertEquals(0f, Finish.turn(Finish.SECONDS)); assertEquals(1f, Finish.press(Finish.SECONDS), .0001f); assertNull(Finish.pin(Finish.SECONDS))
        val way = (0..50).map { Finish.way(it / 100f) }
        assertEquals("it never turns back", way.sorted(), way)
    }

    @Test fun `the swing is small and has nearly ended before the movement stops`() {
        val turns = (0..250).map { Finish.turn(it / 100f) }
        assertTrue(turns.maxOf { kotlin.math.abs(it) } < 3f); assertTrue(kotlin.math.abs(Finish.turn(Finish.SECONDS - .01f)) < .06f)
        assertTrue(kotlin.math.abs(FirstLines.turn(FirstLines.SECONDS - .01f)) < .15f)
    }

    @Test fun `the pin goes in flat so that it covers no words`() {
        // While the memo swings, only the head of the pin is there: 7.8 dp around a point 9 dp from the edge.
        for (time in 72..220) Finish.pin(time / 100f)!!.let { assertEquals(0f, it.stem); assertEquals(0f, it.lift, .0001f); assertEquals(1f, it.size); assertEquals(1f, it.alpha) }
    }

    @Test fun `the empty board ends as the drawing that does not move`() {
        assertEquals(listOf(1f, 1f, 1f), FirstLines.written(FirstLines.SECONDS)); assertNull(FirstLines.pencil(FirstLines.SECONDS))
        assertEquals(1f, FirstLines.pin(FirstLines.SECONDS)); assertEquals(0f, FirstLines.turn(FirstLines.SECONDS))
        assertEquals(listOf(0f, 0f, 0f), FirstLines.written(0f))
    }

    @Test fun `the pencil stands where the line ends`() {
        for (time in listOf(.7f, .9f, 1.1f)) assertEquals(74 + 42 * FirstLines.written(time)[0], FirstLines.pencil(time)!!.at.x, .001f)
        for (time in listOf(2.1f, 2.3f)) assertEquals(74 + 24 * FirstLines.written(time)[2], FirstLines.pencil(time)!!.at.x, .001f)
    }
}
