package foo.pilz.bettersober

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class JournalE2ETest {
  @get:Rule val ui = createAndroidComposeRule<MainActivity>()

  @Test fun createTrackerPledgeAndLogUrge() = exerciseJournal(ui)
}
