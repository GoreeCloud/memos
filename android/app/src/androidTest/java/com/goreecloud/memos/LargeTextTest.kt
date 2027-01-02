package com.goreecloud.memos

import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.memos.data.Choices
import com.goreecloud.memos.data.Look
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

private fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }

/** The largest letters that older phones offer, almost twice the usual size in newer ones. */
private class Large : ExternalResource() {
    override fun before() { shell("settings put system font_scale 1.8"); Thread.sleep(1_500) }
    override fun after() { shell("settings put system font_scale 1.0"); Thread.sleep(1_500) }
}

@RunWith(AndroidJUnit4::class)
class LargeTextTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(Large()).around(Drawn()).around(compose)
    private fun wait(text: String) = compose.waitUntil(15_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun picture(name: String) { compose.waitForIdle(); photograph(name) }

    @Test fun everythingCanStillBeReadAndReached() {
        assertTrue(compose.activity.resources.configuration.fontScale > 1.7f)
        wait("Still to do"); picture("large-dashboard")
        for (name in listOf("Memos", "Labels", "Menu")) compose.onAllNodesWithText(name).onFirst().assertIsDisplayed()
        compose.onNodeWithText("Memos").performClick(); wait("All memos"); wait("Groceries"); picture("large-board")
        compose.onNodeWithContentDescription("New memo").performClick(); wait("Done")
        compose.onNodeWithText("Done").assertIsDisplayed().assertHeightIsAtLeast(44.dp)
        compose.onNode(hasSetTextAction() and hasContentDescription("Write something")).performTextInput("Eggs\nLemons\nOlive oil"); picture("large-editor")
        for (name in listOf("Turn the text into a list", "Bold", "Link to a memo", "Color", "Labels")) compose.onNodeWithContentDescription(name).assertIsDisplayed()
        compose.onNodeWithText("Done").performClick(); wait("Groceries")
        // The bar comes back when the keyboard has left.
        compose.waitUntil(15_000) { runCatching { compose.onNodeWithText("Menu").assertIsDisplayed() }.isSuccess }
        compose.waitForIdle(); Thread.sleep(600)
        compose.onNodeWithText("Labels").performClick(); wait("New label"); picture("large-labels"); compose.onNodeWithText("Menu").performClick(); wait("Unfinished"); picture("large-menu")
        compose.onNodeWithText("Settings").performScrollTo().performClick(); wait("Appearance"); picture("large-settings")
        compose.onNodeWithText("Analytics").performScrollTo().performClick(); wait("Start counting"); picture("large-analytics"); repeat(3) { compose.onRoot().performTouchInput { swipeUp(startY = height * .7f, endY = height * .2f) } }; compose.waitForIdle(); compose.onNodeWithText("Start counting").assertIsDisplayed().performClick(); wait("What you use"); picture("large-numbers")
    }

    @Test fun setupFitsAndTheTipsDoToo() {
        wait("Groceries"); compose.runOnUiThread { app.choices.change(Choices(look = Look.Light)) }
        for ((step, title) in listOf("Capture everything.\nRemember effortlessly.", "Make it yours", "On your home screen", "Your memos stay with you").withIndex()) {
            wait(title); picture("large-setup-${step + 1}")
            compose.onNodeWithText(if (step == 0) "Skip" else "Back").assertIsDisplayed()
            if (step == 1) compose.onNodeWithText("Wide").performScrollTo().assertIsDisplayed()
            if (step == 3) compose.onNodeWithText("Bring in a backup").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(if (step == 3) "Start writing" else "Next").assertIsDisplayed().performClick()
        }
        wait("Still to do"); compose.onNodeWithText("Memos").performClick(); wait("All memos")
        compose.runOnUiThread { app.choices.change(app.choices.choices.value.copy(tipsAgain = true, tipsDone = emptySet(), pinsFolded = true)) }
        wait("Keep it on top"); picture("large-tip")
        compose.onNodeWithText("No more tips").assertIsDisplayed()
    }

    @Test fun theSmallSheetFits() {
        androidx.test.core.app.ActivityScenario.launch<QuickActivity>(Go.sheet(app, false)).use {
            wait("Save"); compose.onNode(hasSetTextAction() and hasContentDescription("Write a memo")).performTextInput("Buy stamps and post the card for Ana"); picture("large-quick")
            compose.onNodeWithText("Save").assertIsDisplayed()
        }
    }
}
