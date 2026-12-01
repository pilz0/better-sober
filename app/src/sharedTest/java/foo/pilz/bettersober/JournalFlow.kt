package foo.pilz.bettersober

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString

fun exerciseJournal(rule: ComposeContentTestRule) {
  fun press(label: String) {
    rule.onNodeWithText(label).performScrollTo().performClick()
  }
  fun enter(label: String, text: String) {
    rule
        .onNode(hasText(label) and hasSetTextAction() and isEnabled())
        .performScrollTo()
        .performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(text)) }
  }
  fun waitFor(text: String) {
    rule.waitUntil(15_000) { rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
  }
  waitFor("Tracker name")
  enter("Tracker name", "Evening routine")
  press("Continue")
  press("Continue")
  press("Continue")
  enter("A reason to come back to (optional)", "Restful mornings")
  press("Create tracker")
  waitFor("Morning pledge")
  press("Morning pledge")
  press("Make my pledge")
  waitFor("You made your pledge for today.")
  press("‹ Back")
  press("Log an urge")
  enter("Triggers (comma separated)", "work")
  press("Save urge")
  waitFor("All trackers")
}
