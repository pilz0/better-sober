package foo.pilz.bettersober

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput

fun exerciseJournal(rule: ComposeContentTestRule) {
  fun press(label: String) {
    rule.onNodeWithText(label).performScrollTo().performClick()
  }
  rule.waitUntil(15_000) {
    rule
        .onAllNodes(androidx.compose.ui.test.hasText("Tracker name"))
        .fetchSemanticsNodes()
        .isNotEmpty()
  }
  rule.onNodeWithText("Tracker name").performTextInput("Evening routine")
  press("Continue")
  press("Continue")
  press("Continue")
  rule.onNodeWithText("A reason to come back to (optional)").performTextInput("Restful mornings")
  press("Create tracker")
  rule.waitUntil(15_000) {
    rule
        .onAllNodes(androidx.compose.ui.test.hasText("Morning pledge"))
        .fetchSemanticsNodes()
        .isNotEmpty()
  }
  press("Morning pledge")
  press("Make my pledge")
  rule.waitUntil(15_000) {
    rule
        .onAllNodes(androidx.compose.ui.test.hasText("You made your pledge for today."))
        .fetchSemanticsNodes()
        .isNotEmpty()
  }
  press("‹ Back")
  press("Log an urge")
  rule.onNodeWithText("Triggers (comma separated)").performScrollTo().performTextInput("work")
  press("Save urge")
  rule.waitUntil(15_000) {
    rule
        .onAllNodes(androidx.compose.ui.test.hasText("All trackers"))
        .fetchSemanticsNodes()
        .isNotEmpty()
  }
}
