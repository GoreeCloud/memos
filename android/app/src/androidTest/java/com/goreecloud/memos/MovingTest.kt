package com.goreecloud.memos

import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.goreecloud.memos.data.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** The two movements of Memos, stopped at the moments that the approved previews show. */
@RunWith(AndroidJUnit4::class)
class MovingTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(Drawn()).around(compose)
    private val model get() = ViewModelProvider(compose.activity)[MemosModel::class.java]

    private fun there(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** The keyboard leaves in real time, whatever the clock of the test says. While it is there, the bar of the board is not. */
    private fun closeKeyboard() {
        val window = compose.activity.window
        compose.runOnUiThread { WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.ime()) }
        compose.waitUntil(15_000) { ViewCompat.getRootWindowInsets(window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) != true }
        compose.waitForIdle()
    }

    /** Goes on frame by frame, because the store works in real time and the screen in the time of the test. */
    private fun until(what: String, ready: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!ready()) { check(System.currentTimeMillis() < end) { "waited for $what" }; compose.mainClock.advanceTimeByFrame(); Thread.sleep(20) }
    }

    @Test fun aFinishedMemoFliesToItsPlaceAndIsPinned() {
        compose.waitUntil(10_000) { there("Groceries") }
        compose.onNodeWithText("Memos").performClick(); compose.waitUntil(10_000) { there("Search memos") && there("Pinned") }
        for (look in listOf(Look.Light, Look.Dark)) {
            compose.runOnUiThread { app.choices.change(app.choices.choices.value.copy(look = look)) }
            compose.onNodeWithContentDescription("New memo").performClick(); compose.waitUntil(10_000) { there("Write something") }
            compose.onNode(hasSetTextAction() and hasContentDescription("Write something")).performTextInput("Buy stamps, ${look.name}")
            closeKeyboard()
            compose.mainClock.autoAdvance = false
            compose.onNodeWithText("Done").performClick()
            until("the memo") { model.landing.value != null && there("Pinned") }
            repeat(4) { compose.mainClock.advanceTimeByFrame() }
            compose.mainClock.advanceTimeBy(220); photograph("moving-flight-${look.name}")
            compose.mainClock.advanceTimeBy(560); photograph("moving-swing-${look.name}")
            // It is a real memo on a real board all the time.
            compose.onNodeWithText("Buy stamps, ${look.name}").assertIsDisplayed()
            compose.mainClock.advanceTimeBy(2_200)
            until("the end") { model.landing.value == null }
            photograph("moving-end-${look.name}")
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun nobodyHasToWaitForIt() {
        compose.waitUntil(10_000) { there("Groceries") }
        compose.onNodeWithText("Memos").performClick(); compose.waitUntil(10_000) { there("Search memos") && there("Pinned") }
        compose.onNodeWithText("Call the dentist before Tuesday").performClick(); compose.waitUntil(10_000) { there("Saved") }
        compose.onNode(hasSetTextAction() and hasContentDescription("Write something")).performTextInput("Now ")
        closeKeyboard(); compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Done").performClick(); until("the board") { model.landing.value != null && there("Pinned") }
        // The page has faded after 0.14 seconds, and the bar is back soon after. The memo is still moving then.
        compose.mainClock.advanceTimeBy(700); checkNotNull(model.landing.value)
        until("the bar") { runCatching { compose.onNodeWithContentDescription("New memo").assertIsDisplayed() }.isSuccess }
        compose.onNodeWithContentDescription("New memo").performClick(); until("the next memo") { model.writing.value != null }
        repeat(10) { compose.mainClock.advanceTimeByFrame() }
        until("nothing left of the first one") { model.landing.value == null }
        compose.mainClock.autoAdvance = true
        compose.waitUntil(10_000) { there("Write something") }
    }

    @Test fun thePencilWritesOnAnEmptyBoard() {
        compose.waitUntil(10_000) { there("Groceries") }
        compose.onNodeWithText("Memos").performClick(); compose.waitUntil(10_000) { there("Search memos") && there("Pinned") }
        compose.mainClock.autoAdvance = false
        app.store.writableDatabase.run { delete("history", null, null); delete("memos", null, null) }
        compose.runOnUiThread { model.read() }
        until("the empty board") { there("Nothing here yet") }
        compose.mainClock.advanceTimeBy(900); photograph("moving-pencil")
        compose.mainClock.advanceTimeBy(2_250); photograph("moving-pinned")
        compose.mainClock.advanceTimeBy(3_000); photograph("moving-empty-end")
        compose.mainClock.autoAdvance = true
    }
}

/** A phone that is set to remove animations. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class StillTest {
    private val compose = createAndroidComposeRule<MainActivity>(ComposeUiTestConfig(effectContext = object : MotionDurationScale { override val scaleFactor = 0f }))
    @get:Rule val rules: RuleChain = RuleChain.outerRule(Drawn()).around(compose)

    @Test fun withoutAnimationsEverythingIsThereAtOnce() {
        fun there(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        compose.waitUntil(10_000) { there("Groceries") }
        compose.onNodeWithText("Memos").performClick(); compose.waitUntil(10_000) { there("Search memos") && there("Pinned") }
        compose.onNodeWithContentDescription("New memo").performClick(); compose.waitUntil(10_000) { there("Write something") }
        compose.onNode(hasSetTextAction() and hasContentDescription("Write something")).performTextInput("Quiet")
        compose.onNodeWithText("Done").performClick()
        val model = ViewModelProvider(compose.activity)[MemosModel::class.java]
        compose.waitUntil(10_000) { there("Quiet") && model.writing.value == null }
        val before = compose.mainClock.currentTime
        compose.waitUntil(10_000) { model.landing.value == null }
        assertNull(model.landing.value); assertEquals("it took no time", true, compose.mainClock.currentTime - before < 400)
        compose.onNodeWithText("Quiet").assertIsDisplayed()
    }
}
