package foo.pilz.bettersober.domain

import java.time.ZoneId
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EnginePropertyTest {
  @Test
  fun closedStreaksPreserveEarnedTimeAcrossGaps() {
    val random = Random(42)
    repeat(500) {
      val end = random.nextLong(1, DAY * 90)
      val since = end + random.nextLong(10, 100)
      val current = random.nextLong(1, DAY * 365)
      val h = StreakCalculator.history(0, since, since + current, listOf(Window(0, end)))
      val summary = StreakCalculator.summarizeClosed(listOf(Window(0, end)))
      assertEquals(h, StreakCalculator.history(0, since, since + current, summary))
      assertEquals(current, h.current)
      assertEquals(maxOf(current, end), h.longest)
      assertEquals(end + current, h.total)
      assertEquals(h.total / 2.0, h.average, .00001)
      assertTrue(h.percent in 0.0..100.0)
    }
    assertEquals(
        StreakCalculator.history(0, 10, 50, emptyList()),
        StreakCalculator.history(0, 10, 50, StreakCalculator.summarizeClosed(emptyList())),
    )
  }

  @Test
  fun displaysAndSavingsUseElapsedTime() {
    assertTrue(StreakCalculator.clock(DAY + 3661, "Days").endsWith("01:01:01"))
    listOf("Hours", "Minutes", "Seconds").forEach {
      assertTrue(StreakCalculator.clock(-1, it).isNotBlank())
    }
    val random = Random(7)
    repeat(400) {
      val rate = random.nextDouble(1000.0)
      val days = random.nextInt(200)
      assertEquals(rate * days, SavingsCalculator.amount(rate, days * DAY), 1e-9)
      assertEquals(0.0, SavingsCalculator.amount(rate, -5), 0.0)
    }
    assertEquals(listOf(14.0, 60.0, 730.0, 3650.0), SavingsCalculator.projections(2.0))
    listOf(Double.NaN, -1.0, Double.POSITIVE_INFINITY).forEach {
      assertThrows(IllegalArgumentException::class.java) { SavingsCalculator.amount(it, 50) }
    }
  }

  @Test
  fun milestonesAreOrderedAndExclusiveAtThreshold() {
    val ladder = MilestoneEngine.ladder
    assertEquals(21, ladder.size)
    assertEquals(3600L, ladder.first())
    assertEquals(3650 * DAY, ladder.last())
    ladder.zipWithNext().forEach { (a, b) ->
      assertTrue(b > a)
      assertEquals(b, MilestoneEngine.next(a))
      assertEquals(a, MilestoneEngine.next(a - 1))
    }
    assertNull(MilestoneEngine.next(ladder.last()))
    assertEquals("10y", MilestoneEngine.label(ladder.last()))
    assertEquals("1h", MilestoneEngine.label(3600))
    assertEquals("7d", MilestoneEngine.label(7 * DAY))
  }

  @Test
  fun heatmapAccountsForEveryUrgeAndUsesLocalHours() {
    val logs =
        listOf(
            Craving(0, "  Coffee, coffee , work , , ", true),
            Craving(3600, "Work,   , STRESS", false),
            Craving(7200, "   ,  ", true),
        )
    val top = TriggerAnalyticsEngine.top(logs)
    assertEquals(listOf("work", "coffee", "stress"), top.map { it.key })
    assertEquals(listOf(2, 1, 1), top.map { it.value })
    assertEquals(emptyList<Map.Entry<String, Int>>(), TriggerAnalyticsEngine.top(emptyList()))
    val hours = TriggerAnalyticsEngine.hours(logs, ZoneId.of("Asia/Tokyo"))
    assertEquals(3, hours.sum())
    assertEquals(1, hours[9])
    assertEquals(1, hours[10])
    assertEquals(1, hours[11])
  }
}
