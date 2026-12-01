package foo.pilz.bettersober.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import foo.pilz.bettersober.MainActivity
import foo.pilz.bettersober.data.UserPreferences
import foo.pilz.bettersober.exerciseJournal
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class JournalFlowTest {
  @get:Rule val ui = createAndroidComposeRule<MainActivity>()

  @Test
  fun backgroundingInvalidatesAnUnfinishedUnlock() {
    val pinRecord = "test-pin-record"
    runBlocking { UserPreferences.set(ui.activity, "pin", pinRecord) }
    fun waitFor(text: String) {
      ui.waitUntil(15_000) { ui.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
    }
    try {
      waitFor("Private journal")
      val pending = ui.runOnIdle { ui.activity.beginUnlock(pinRecord) }
      ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
      ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
      ui.runOnIdle { pending() }
      waitFor("Private journal")
      ui.runOnIdle { ui.activity.beginUnlock(pinRecord)() }
      waitFor("Tracker name")
    } finally {
      runBlocking { UserPreferences.set(ui.activity, "pin", "") }
    }
  }

  @Test fun createTrackerPledgeAndLogUrge() = exerciseJournal(ui)

  @Test
  fun navigateAcrossLazyTabsAndScreens() {
    exerciseJournal(ui)
    fun waitFor(text: String) {
      ui.waitUntil(15_000) {
        ui.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
      }
    }

    ui.onNodeWithText("Milestones").performClick()
    waitFor("1h")
    ui.onNodeWithText("View · Ladder  ▾").performClick()
    ui.onNodeWithText("Withdrawal guide").performClick()
    waitFor("Alcohol or sedative withdrawal can be life-threatening.")
    ui.onNodeWithText("View · Withdrawal guide  ▾").performClick()
    ui.onNodeWithText("Custom goals").performClick()
    waitFor("Add goal")

    val verticalList = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    ui.onNodeWithText("Calendar").performClick()
    waitFor("Patterns")
    ui.onNode(hasScrollToNodeAction() and verticalList)
        .performScrollToNode(hasText("Projected savings"))
    waitFor("Projected savings")

    ui.onNodeWithText("Workbook").performClick()
    waitFor("Notice your patterns")
    ui.onNodeWithText("View · Exercises  ▾").performClick()
    ui.onNodeWithText("Motivation").performClick()
    waitFor("Daily motivation")
    ui.onNode(hasScrollToNodeAction() and verticalList).performScrollToIndex(20)

    ui.onNodeWithText("Settings").performClick()
    waitFor("Backups and reports")

    ui.onNodeWithText("Summary").performClick()
    waitFor("All trackers")
    ui.onNodeWithText("All trackers").performScrollTo().performClick()
    waitFor("Evening routine")
    ui.onNodeWithText("View tracker").performClick()
    waitFor("Morning pledge")
  }
}
