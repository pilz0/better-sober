package foo.pilz.bettersober.scheduled

import foo.pilz.bettersober.domain.ReminderSchedule
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderSchedulePropertyTest {
  @Test
  fun firingAReminderPreservesOtherDueAlarms() {
    reminderKinds.forEach { assertEquals(listOf(it), remindersToSchedule(it)) }
    listOf(
            android.content.Intent.ACTION_BOOT_COMPLETED,
            android.content.Intent.ACTION_TIME_CHANGED,
            android.content.Intent.ACTION_TIMEZONE_CHANGED,
        )
        .forEach { assertEquals(reminderKinds, remindersToSchedule(it)) }
    assertEquals(emptyList<String>(), remindersToSchedule(null))
  }

  @Test
  fun malformedReminderTimesReturnNullInsteadOfThrowing() {
    assertEquals(LocalTime.of(8, 30), parseReminderTime("08:30"))
    listOf("", "Off", "25:99", "not-a-time").forEach {
      org.junit.Assert.assertNull(parseReminderTime(it))
    }
  }

  @Test
  fun nextIsAlwaysFutureIncludingDstTransitions() {
    for (zone in listOf("Europe/Berlin", "America/New_York", "Asia/Tokyo")) {
      var now = Instant.parse("2026-01-01T00:00:00Z")
      repeat(400) {
        val next = ReminderSchedule.next(now, LocalTime.of(2, 30), ZoneId.of(zone))
        assertTrue(next > now)
        assertTrue(next.epochSecond - now.epochSecond <= 25 * 3600)
        assertEquals(30, next.atZone(ZoneId.of(zone)).minute)
        now = next
      }
    }
  }
}
