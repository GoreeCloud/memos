package com.goreecloud.memos

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.goreecloud.memos.core.*
import com.goreecloud.memos.data.Look
import com.goreecloud.memos.data.NumberStore
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DashboardTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(Drawn()).around(compose)
    private fun wait(text: String) = compose.waitUntil(15_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun gone(text: String) = compose.waitUntil(15_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }
    private fun named(text: String) = compose.waitUntil(15_000) { compose.onAllNodesWithContentDescription(text).fetchSemanticsNodes().isNotEmpty() }
    private fun until(what: () -> Boolean) = compose.waitUntil(15_000, what)
    private fun tap(text: String) = compose.onNodeWithText(text).performClick()
    private fun back() { compose.waitForIdle(); compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }
    private fun picture(name: String) { compose.waitForIdle(); photograph(name) }

    private fun analytics() { tap("Menu"); wait("Unfinished"); tap("Settings"); wait("Appearance"); tap("Analytics") }

    @Before fun start() { wait("Still to do") }

    @Test fun memosOpensOnTheDashboard() {
        compose.onNodeWithText("Search all memos").assertIsDisplayed()
        named("9 memos"); named("3 pinned"); named("7 things to do"); named("0 unfinished"); picture("dashboard-light")
        // A tick counts at once, stays in sight, and a second tap takes it back.
        val eggs = compose.onNode(isToggleable() and hasText("Eggs"))
        eggs.performClick(); named("6 things to do"); eggs.assertIsOn(); until { app.store.get("groceries")!!.items[0].done }
        eggs.performClick(); named("7 things to do"); eggs.assertIsOff(); until { !app.store.get("groceries")!!.items[0].done }
        tap("Show 2 more"); wait("Olive oil"); wait("Board game"); compose.onNodeWithText("Show fewer").performScrollTo().performClick(); gone("Board game")
        compose.runOnUiThread { app.choices.change(app.choices.choices.value.copy(look = Look.Dark)) }; picture("dashboard-dark")
    }

    @Test fun everythingOnItLeadsSomewhere() {
        // The bar floats above the end of the page, so the page is moved up as a finger would do it.
        repeat(3) { compose.onRoot().performTouchInput { swipeUp(startY = height * .7f, endY = height * .2f) } }; compose.waitForIdle()
        // The search stays in its place while the page moves.
        compose.onNodeWithText("Search all memos").assertIsDisplayed(); picture("dashboard-moved")
        tap("Labels"); wait("New label"); compose.onNodeWithText("Travel").performClick(); wait("Cabin weekend"); compose.onAllNodesWithText("Tomatoes").assertCountEquals(0)
        // The whole board is back, and it begins at its top.
        back(); wait("Groceries"); compose.onNodeWithText("Groceries").assertIsDisplayed(); wait("All memos")
        back(); wait("Still to do")
        compose.onNodeWithContentDescription("9 memos").performClick(); wait("All memos")
        // No title above the memos.
        compose.onAllNodesWithText("Memos").assertCountEquals(1)
        tap("Dashboard"); wait("Still to do")
        // The bar would take the tap if the card were only just in sight.
        compose.onNodeWithText("Tomatoes").performScrollTo(); compose.onRoot().performTouchInput { swipeUp(startY = height * .7f, endY = height * .2f) }; compose.onNodeWithText("Tomatoes").performClick(); wait("Saved"); tap("Done"); wait("Still to do")
        compose.onNodeWithContentDescription("New memo").performClick(); wait("Write something")
        compose.onNode(hasSetTextAction() and hasContentDescription("Write something")).performTextReplacement("Half"); tap("Done"); wait("Still to do"); wait("Half")
    }

    @Test fun everythingElseIsInTheMenu() {
        compose.onAllNodesWithText("Archive").assertCountEquals(0); compose.onAllNodesWithText("Trash").assertCountEquals(0)
        tap("Menu"); wait("Unfinished"); named("Archive, 1"); named("Trash, 1"); picture("menu")
        tap("Archive"); wait("Old plan"); compose.onNodeWithText("Menu").assertIsSelected(); picture("archive")
        compose.onNodeWithContentDescription("Back to Menu").performClick(); wait("Unfinished")
        tap("Trash"); wait("Gone"); back(); wait("Unfinished")
        tap("Backup and restore"); wait("Save a backup"); back(); wait("Unfinished"); tap("About"); wait("Apache-2.0"); back(); wait("Unfinished")
        tap("Settings"); wait("Appearance"); picture("settings"); compose.onNodeWithText("Menu").assertIsSelected()
        tap("Privacy"); wait("On this phone only"); compose.onNodeWithContentDescription("Back to Settings").performClick(); wait("Appearance")
        back(); wait("Unfinished"); back(); wait("Still to do")
    }

    @Test fun theSearchFindsWithWordsAndFilters() {
        tap("Search all memos"); wait("Labels"); picture("search")
        val field = compose.onNode(hasSetTextAction() and hasContentDescription("Search all memos"))
        field.performTextReplacement("seed"); wait("1 memo"); wait("Tomatoes")
        compose.onNodeWithContentDescription("Show the filters").performClick(); tap("Archive"); wait("Nothing matches"); tap("Archive"); wait("1 memo")
        field.performTextReplacement(""); tap("Lists"); wait("2 memos"); tap("Color"); wait("Find by color"); tap("Green"); wait("1 memo"); wait("Groceries"); picture("search-filters")
        // Without the filters, everything is there again.
        compose.onNodeWithContentDescription("Hide the filters").performClick(); wait("9 memos")
        back(); wait("Still to do"); compose.onNodeWithContentDescription("Search with filters").performClick(); wait("Color"); compose.onNodeWithContentDescription("Leave the search").performClick(); wait("Still to do")
    }

    @Test fun aLabelIsMadeBeforeAMemoHasIt() {
        tap("Labels"); wait("New label"); picture("labels"); tap("New label"); wait("Make this label")
        val name = compose.onNode(hasSetTextAction() and hasContentDescription("Name of the new label")); name.performTextReplacement("garden"); wait("“Garden” is there already.")
        name.performTextReplacement("Recipes"); compose.onNodeWithContentDescription("Coral").performClick(); picture("label-new"); tap("Make this label"); wait("No memo has it yet")
        assertEquals(Paper.Coral, app.store.labelColors()["Recipes"])
        // It can be given to a memo like any other.
        tap("Memos"); wait("Groceries"); compose.onNodeWithContentDescription("More actions: Groceries").performClick(); wait("Move to trash"); compose.onAllNodesWithText("Labels").onLast().performClick(); wait("Recipes")
    }

    @Test fun aLabelGetsAColorAndAnotherName() {
        tap("Labels"); wait("Garden")
        compose.onNodeWithContentDescription("Change Garden").performClick(); wait("See these memos"); compose.onNodeWithContentDescription("Green").performClick(); until { app.store.labelColors()["Garden"] == Paper.Green }
        picture("label-editor")
        val name = compose.onNode(hasSetTextAction() and hasContentDescription("Name of this label"))
        name.performTextReplacement("home"); wait("“Home” is there already. Both become one label.")
        name.performTextReplacement("Yard"); wait("Changes 1 memo."); tap("Rename"); until { app.store.get("tomatoes")!!.labels == listOf("Yard") }
        assertEquals(mapOf("Yard" to Paper.Green), app.store.labelColors())
        wait("Undo"); tap("Undo"); until { app.store.get("tomatoes")!!.labels == listOf("Garden") }
        assertEquals(mapOf("Garden" to Paper.Green), app.store.labelColors())
        wait("Garden"); compose.onNodeWithContentDescription("Change Garden").performClick(); wait("Remove this label"); tap("Remove this label"); wait("It is on 1 memo. The memo stays."); tap("Remove"); until { app.store.get("tomatoes")!!.labels.isEmpty() && app.store.labelColors().isEmpty() }
    }

    @Test fun aColorIsChosenWhileLabelingAMemo() {
        for ((name, color) in listOf("Travel" to Paper.Sky, "Garden" to Paper.Green, "Reading" to Paper.Lavender)) app.store.colorLabel(name, color)
        tap("Memos"); wait("All memos"); wait("Cabin weekend")
        compose.onNodeWithContentDescription("More actions: Groceries").performClick(); wait("Move to trash"); compose.onAllNodesWithText("Labels").onLast().performClick(); wait("Find or add a label")
        compose.onNodeWithContentDescription("Color of Home").performClick(); named("All colors"); picture("label-circles"); compose.onNodeWithContentDescription("All colors").performClick(); wait("Your own color"); compose.onNodeWithText("Sand").performClick(); until { app.store.labelColors()["Home"] == Paper.Sand }
        picture("label-colors")
        compose.runOnUiThread { app.choices.change(app.choices.choices.value.copy(look = Look.Dark)) }; picture("label-colors-dark")
        assertEquals("the memo itself did not change", 1L, app.store.get("groceries")!!.revision)
    }

    @Test fun analyticsCountsOnlyAfterAYes() {
        app.store.tick("groceries", "0", true); assertTrue(app.numbers.numbers.value.days.isEmpty())
        analytics(); wait("See how you use Memos"); picture("analytics-off")
        tap("Start counting"); wait("What you use")
        app.store.tick("groceries", "1", true); app.store.add(Draft("Counted"))
        until { app.numbers.numbers.value.days.singleOrNull()?.counts == mapOf(Feature.Ticked to 1L, Feature.Memos to 1L) }
        wait("memo written"); picture("analytics-new")
        tap("Memos"); wait("All memos"); analytics(); wait("What you use")
        compose.onNodeWithText("Count how I use Memos").performScrollTo().performClick(); until { !app.numbers.numbers.value.consent.on }
        app.store.tick("groceries", "2", true); assertEquals(1L, app.numbers.numbers.value.days.single().counts[Feature.Ticked])
        compose.onNodeWithText("Delete the numbers").performScrollTo().performClick(); wait("Delete these numbers?"); tap("Delete"); wait("See how you use Memos")
        assertFalse(app.numbers.numbers.value.consent.on)
    }

    @Test fun aMonthOfNumbersLooksLikeTheDrawing() {
        val today = LocalDate.now()
        app.getSharedPreferences("numbers", Context.MODE_PRIVATE).edit().run {
            clear(); putString("consent", NumbersFile.write(Consent(true, today.minusDays(200))))
            listOf(1, 0, 2, 3, 1, 0, 4, 2, 1, 3, 5, 2, 0, 1, 3, 4, 2, 6, 3, 1, 2, 4, 3, 5, 2, 7, 4, 3).forEachIndexed { i, memos ->
                val day = today.minusDays(27L - i)
                putString("day-$day", NumbersFile.write(Day(day).count(mapOf(Feature.Memos to memos.toLong(), Feature.Ticked to 4, Feature.Searches to 1L + i % 2, Feature.Checklists to (i % 4 / 3).toLong(), Feature.Pinned to (i % 9 / 8).toLong())).time(Speed.Opening, 600.0).time(Speed.Saving, 30.0).time(Speed.Searching, 20.0)))
            }
            commit()
        }
        val numbers = NumberStore(app).numbers.value
        assertEquals(28, numbers.days.size)
        compose.runOnUiThread { app.numbers.again() }
        analytics(); wait("74"); wait("in the last 4 weeks"); picture("analytics-light")
        compose.runOnUiThread { app.choices.change(app.choices.choices.value.copy(look = Look.Dark)) }; picture("analytics-dark")
        compose.onNodeWithContentDescription("74 memos written in the last 4 weeks, by day.", substring = true).performTouchInput { click(Offset(width * 25.5f / 28, height / 2f)) }
        wait("7"); tap("Week"); wait("in the last 7 days"); tap("Year"); wait("This week")
        compose.onNodeWithText("What each number means").performScrollTo().performClick(); compose.onNodeWithText("The words are never kept.", substring = true).performScrollTo().assertIsDisplayed()
    }
}
