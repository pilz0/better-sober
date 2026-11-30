package foo.pilz.bettersober.ui

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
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
}
