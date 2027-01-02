package com.goreecloud.memos

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.goreecloud.memos.core.*
import com.goreecloud.memos.data.Choices
import com.goreecloud.memos.data.Columns
import com.goreecloud.memos.data.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SetupTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(Drawn()).around(compose)
    private val model get() = ViewModelProvider(compose.activity)[MemosModel::class.java]
    private val choices get() = app.choices.choices.value

    private fun there(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun wait(text: String) = compose.waitUntil(15_000) { there(text) }
    private fun gone(text: String) = compose.waitUntil(15_000) { !there(text) }
    private fun tap(text: String) = compose.onNodeWithText(text).performClick()
    private fun picture(name: String) { compose.waitForIdle(); photograph(name) }
    private fun board() { tap("Memos"); wait("Search memos") }
    private fun set(next: Choices) = compose.runOnUiThread { app.choices.change(next) }

    /** Only these memos, as somebody has them who just began. */
    private fun only(vararg memos: Memo) {
        app.store.writableDatabase.run { delete("history", null, null); delete("memos", null, null) }
        if (memos.isNotEmpty()) app.store.restore(Backup(memos.toList(), memos.toList(), emptyList()))
        compose.runOnUiThread { model.read() }
        compose.waitUntil(15_000) { model.board.value.memos.size == memos.size }
    }

    @Test fun setupIsFourStepsAndEveryChoiceCounts() {
        wait("Groceries"); only()
        set(Choices(look = Look.Light)); wait("Capture everything.\nRemember effortlessly."); picture("setup-1")
        tap("Next"); wait("Make it yours")
        tap("Dark"); compose.onNodeWithText("Dark").assertIsSelected(); tap("Small"); picture("setup-2-small"); tap("Medium"); picture("setup-2")
        assertEquals(Look.Dark, choices.look); assertEquals(Columns.Comfortable, choices.columns)
        tap("Light"); tap("Next"); wait("On your home screen"); picture("setup-3")
        tap("Back"); wait("Make it yours"); tap("Next"); wait("On your home screen"); tap("Next"); wait("Your memos stay with you"); picture("setup-4")
        compose.activityRule.scenario.recreate(); wait("Your memos stay with you")
        assertFalse(choices.welcomed)
        tap("Start writing"); wait("Write something")
        assertTrue(choices.welcomed)
    }

    @Test fun setupCanBeLeftAndSeenAgain() {
        wait("Groceries"); set(Choices(look = Look.Light)); wait("Skip"); tap("Skip"); wait("Groceries")
        assertTrue(choices.welcomed)
        tap("Settings"); wait("Setup and tips"); tap("Setup and tips"); wait("See the setup again"); picture("settings-help"); tap("See the setup again"); wait("Skip")
        // With memos on the board, the last button goes to the board and does not open an empty memo.
        tap("Next"); wait("Make it yours"); tap("Next"); wait("On your home screen"); tap("Next"); wait("Start writing"); tap("Start writing"); wait("Groceries")
    }

    @Test fun setupWaitsForSomebodyWhoCameToWrite() {
        wait("Groceries"); compose.runOnUiThread { model.startWriting(false) }; wait("Write something")
        set(Choices(look = Look.Light)); compose.waitForIdle()
        compose.onAllNodesWithText("Skip").assertCountEquals(0)
        compose.onNode(hasSetTextAction() and hasContentDescription("Write something")).performTextInput("First")
        tap("Done"); wait("Skip")
        assertTrue(app.store.all().any { it.body == "First" })
    }

    @Test fun theTipForAListPointsAtItsButton() {
        wait("Groceries"); only(); set(Choices(look = Look.Light, welcomed = true)); wait("Nothing here yet")
        compose.onNodeWithContentDescription("New memo").performClick(); wait("Write something")
        compose.onNode(hasSetTextAction() and hasContentDescription("Title")).performTextInput("Groceries")
        compose.onNode(hasSetTextAction() and hasContentDescription("Write something")).performTextInput("Eggs\nLemons\nOlive oil")
        wait("Make it a checklist"); picture("tip-list"); compose.onNodeWithText("Later").assertIsDisplayed()
        compose.onNodeWithContentDescription("Turn the text into a list").performClick(); gone("Make it a checklist")
        compose.waitUntil(15_000) { Tip.Checklist in choices.tipsDone }
    }

    @Test fun theTipForAPinLeavesWithATapOnThePin() {
        wait("Groceries")
        only(create(Draft(body = "Ask Ana about the garden key", color = Paper.Rose), "ana", now()), create(Draft("Groceries", color = Paper.Green, items = listOf(Item("1", "Eggs", false), Item("2", "Lemons", false), Item("3", "Rice", true))), "list", "2026-12-01T10:00:00.000Z"))
        set(Choices(look = Look.Light, welcomed = true)); board(); wait("Keep it on top"); picture("tip-pin")
        // A list is there already, so its tip is not needed.
        compose.waitUntil(15_000) { Tip.Checklist in choices.tipsDone }
        compose.onNodeWithContentDescription("Pin: Ask Ana about the garden key").performClick(); gone("Keep it on top")
        compose.waitUntil(15_000) { app.store.get("ana")!!.pinned }
        compose.waitUntil(15_000) { Tip.Pin in choices.tipsDone }
    }

    @Test fun theTipForLinksAndNoMoreTips() {
        wait("Groceries")
        only(*listOf("Packing", "Cabin", "Books").map { create(Draft(it, "Words"), it.lowercase(), now()) }.toTypedArray())
        set(Choices(look = Look.Dark, welcomed = true, tipsDone = setOf(Tip.Pin)))
        tap("Cabin"); wait("Saved")
        compose.onNode(hasSetTextAction() and hasContentDescription("Write something")).run { performClick(); performTextInput("What to bring is in ") }
        wait("Connect two memos"); picture("tip-link")
        tap("No more tips"); gone("Connect two memos"); assertTrue(choices.tipsOff)
    }

    @Test fun theTipForTheSearchComesWithTenMemosAndLeavesWithLater() {
        wait("Groceries")
        app.store.add(Draft("Ferns", "Water them on Sunday")); app.store.add(Draft("Paint", "White"))
        set(Choices(look = Look.Dark, welcomed = true)); board(); wait("Find anything"); picture("tip-search")
        tap("Later"); gone("Find anything")
        assertFalse(choices.tipsOff); assertFalse(Tip.Search in choices.tipsDone)
        // Asking for them brings them back at once, also for what is done already.
        compose.runOnUiThread { app.choices.change(choices.copy(pinsFolded = true)); model.guide.again() }; wait("Keep it on top")
    }
}
