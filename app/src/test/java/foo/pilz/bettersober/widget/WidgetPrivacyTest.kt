package foo.pilz.bettersober.widget

import foo.pilz.bettersober.data.room.Tracker
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetPrivacyTest {
  @Test
  fun openSessionRespondsToSelectionPrivacyAndTrackerChanges() = runBlocking {
    withTimeout(5000) {
      val prefs = MutableStateFlow(emptyMap<String, String>())
      val a = Tracker("a", "Coffee", "Other", 0, 0)
      val b = a.copy(id = "b", name = "Tea")
      val rows = MutableStateFlow(listOf(a, b))
      val shown = Channel<String>(Channel.UNLIMITED)
      val observer = launch {
        widgetMessages(WidgetType.SINGLE, prefs, rows) { error("unexpected quote") }
            .collect { shown.send(it.substringBefore(" · ")) }
      }
      try {
        assertEquals("Coffee", shown.receive())
        prefs.value = mapOf("selected" to "b")
        assertEquals("Tea", shown.receive())
        prefs.value = mapOf("pin" to "set")
        assertEquals("Open for a private check-in", shown.receive())
        rows.value = listOf(b.copy(name = "Private tracker"))
        prefs.value = mapOf("discreet" to "On")
        assertEquals("Open for a private check-in", shown.receive())
        prefs.value = emptyMap()
        assertEquals("Private tracker", shown.receive())
        rows.value = emptyList()
        assertEquals("Start your first tracker", shown.receive())
      } finally {
        observer.cancel()
      }
    }
  }
}
