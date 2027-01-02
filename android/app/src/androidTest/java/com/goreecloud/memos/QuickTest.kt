package com.goreecloud.memos

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.data.Look
import com.goreecloud.memos.data.Shown
import com.goreecloud.memos.widget.BoardWidget
import com.goreecloud.memos.widget.ChooseActivity
import com.goreecloud.memos.widget.ListWidget
import com.goreecloud.memos.widget.Widgets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickTest {
    private val compose = createEmptyComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(Drawn()).around(compose)

    private fun wait(text: String) = compose.waitUntil(15_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun until(what: () -> Boolean) = compose.waitUntil(15_000, what)
    private fun field(name: String) = compose.onNode(hasSetTextAction() and hasContentDescription(name))
    private fun picture(name: String) { compose.waitForIdle(); photograph(name) }
    private val newest get() = app.store.all().maxBy { it.updatedAt }
    private fun share(subject: String?, text: String) = Intent(app, QuickActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text)

    @Test fun aThoughtIsWrittenAndSaved() {
        ActivityScenario.launch<QuickActivity>(Go.sheet(app, false)).use {
            until { compose.onAllNodesWithText("Write a memo").fetchSemanticsNodes().isNotEmpty() }
            field("Write a memo").performTextInput("Buy stamps and post the card for Ana")
            compose.onNodeWithContentDescription("Coral").performClick(); picture("quick-text")
            compose.onNodeWithText("Save").performClick()
            until { app.store.all().any { memo -> memo.body == "Buy stamps and post the card for Ana" } }
            until { it.state == Lifecycle.State.DESTROYED }
        }
        assertEquals(Paper.Coral, newest.color); assertTrue(app.store.drafts().isEmpty())
    }

    @Test fun aListIsWrittenInTheDark() {
        app.choices.change(app.choices.choices.value.copy(look = Look.Dark))
        ActivityScenario.launch<QuickActivity>(Go.sheet(app, true)).use {
            wait("List"); compose.onNodeWithText("List").assertIsSelected()
            field("Item").performTextInput("Batteries\nLight bulbs\nTape")
            compose.onNodeWithContentDescription("Lavender").performClick(); picture("quick-list")
            compose.onNodeWithText("Save").performClick()
            until { app.store.all().any { memo -> memo.items.map { item -> item.text } == listOf("Batteries", "Light bulbs", "Tape") } }
        }
    }

    @Test fun leavingEarlyKeepsADraft() {
        ActivityScenario.launch<QuickActivity>(Go.sheet(app, false)).use {
            until { compose.onAllNodesWithText("Write a memo").fetchSemanticsNodes().isNotEmpty() }
            field("Write a memo").performTextInput("Half a")
            it.onActivity { sheet -> sheet.onBackPressedDispatcher.onBackPressed() }
            until { app.store.drafts().singleOrNull()?.draft?.body == "Half a" }
            until { it.state == Lifecycle.State.DESTROYED }
        }
        assertEquals("nothing is saved as a memo", 11, app.store.all().size)
    }

    @Test fun aSharedPageIsSeenBeforeItIsSaved() {
        ActivityScenario.launch<QuickActivity>(share("Start tomatoes indoors", "\"Sow eight weeks before the last frost\"\n https://garden.example/tomatoes")).use {
            wait("Garden")
            // Nobody asked for the keyboard yet. On Android 8 it came by itself and moved the buttons away.
            Thread.sleep(1_500)
            it.onActivity { sheet -> assertTrue("no keyboard", ViewCompat.getRootWindowInsets(sheet.window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) != true) }
            compose.onNodeWithText("Garden").performClick(); compose.onNodeWithContentDescription("Green").performClick(); picture("share")
            assertEquals(11, app.store.all().size)
            compose.onNodeWithText("Save").performClick(); until { app.store.all().size == 12 }
        }
        assertEquals(listOf("Start tomatoes indoors", "Sow eight weeks before the last frost\n\nhttps://garden.example/tomatoes", listOf("Garden"), Paper.Green), newest.let { listOf(it.title, it.body, it.labels, it.color) })
    }

    @Test fun somethingSharedLeavesNothingBehindUnlessItWasChanged() {
        ActivityScenario.launch<QuickActivity>(share(null, "From another app")).use {
            until { compose.onAllNodes(hasSetTextAction() and hasText("From another app")).fetchSemanticsNodes().isNotEmpty() }
            it.onActivity { sheet -> sheet.onBackPressedDispatcher.onBackPressed() }
            until { it.state == Lifecycle.State.DESTROYED }
        }
        assertTrue(app.store.drafts().isEmpty()); assertEquals(11, app.store.all().size)
    }

    @Test fun theFullEditorGoesOn() {
        ActivityScenario.launch<QuickActivity>(Go.sheet(app, false)).use {
            until { compose.onAllNodesWithText("Write a memo").fetchSemanticsNodes().isNotEmpty() }
            field("Write a memo").performTextInput("More to say")
            compose.onNodeWithContentDescription("Open in the full editor").performClick()
            wait("Done"); compose.onNode(hasSetTextAction() and hasText("More to say")).fetchSemanticsNode()
            compose.onNodeWithText("Done").performClick()
            until { app.store.all().any { memo -> memo.body == "More to say" } && app.store.drafts().isEmpty() }
        }
    }

    @Test fun aTickOnTheHomeScreenReachesTheOpenList() {
        ActivityScenario.launch<MainActivity>(Go.app(app, Go.ADD, "groceries")).use {
            wait("Done"); until { compose.onAllNodes(hasSetTextAction() and hasContentDescription("Item") and hasText("")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasSetTextAction() and hasContentDescription("Item") and hasText("")).performTextInput("Tea")
            app.scope.run { kotlinx.coroutines.runBlocking(app.lane) { app.store.tick("groceries", "0", true) } }
            compose.waitForIdle(); Thread.sleep(1_500)
            compose.onNodeWithText("Done").performClick()
            until { app.store.get("groceries")!!.items.any { item -> item.text == "Tea" } }
        }
        assertTrue(app.store.get("groceries")!!.items.first { it.id == "0" }.done)
    }

    @Test fun aWidgetShowsOnlyWhatWasChosen() {
        fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)).use { it.readBytes() }
        shell("appwidget grantbind --package com.goreecloud.memos --user 0")
        val host = AppWidgetHost(app, 78)
        try {
            fun choose(type: Class<*>, picture: String, tap: String): Int {
                val id = host.allocateAppWidgetId()
                assertTrue(AppWidgetManager.getInstance(app).bindAppWidgetIdIfAllowed(id, ComponentName(app, type)))
                ActivityScenario.launch<ChooseActivity>(Widgets.choose(app, id, type)).use {
                    wait(tap); picture(picture)
                    compose.onNodeWithText(tap).performClick(); until { it.state == Lifecycle.State.DESTROYED }
                }
                return id
            }
            assertEquals("packing", app.widgetChoices.list(choose(ListWidget::class.java, "choose-list", "Packing")))
            assertEquals(Shown.Label("Travel"), app.widgetChoices.board(choose(BoardWidget::class.java, "choose-memos", "Travel")))
        } finally { host.deleteHost() }
        // Without a widget of ours, it closes at once and shows nothing.
        ActivityScenario.launch<ChooseActivity>(Intent(app, ChooseActivity::class.java)).use { until { it.state == Lifecycle.State.DESTROYED } }
    }
}
