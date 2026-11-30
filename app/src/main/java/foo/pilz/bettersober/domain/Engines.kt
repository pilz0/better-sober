package foo.pilz.bettersober.domain

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

const val DAY = 86_400L

data class Window(val start: Long, val end: Long) {
  val seconds
    get() = (end - start).coerceAtLeast(0)
}

data class History(
    val current: Long,
    val longest: Long,
    val average: Double,
    val total: Long,
    val percent: Double,
)

object StreakCalculator {
  fun history(first: Long, since: Long, now: Long, closed: List<Window>): History {
    val current = Window(since, now).seconds
    val durations = closed.map { it.seconds } + current
    val total = durations.sum()
    val elapsed = (now - first).coerceAtLeast(1)
    return History(
        current,
        durations.max(),
        durations.average(),
        total,
        (100.0 * total / elapsed).coerceIn(0.0, 100.0),
    )
  }

  fun clock(seconds: Long, mode: String): String {
    val s = seconds.coerceAtLeast(0)
    return when (mode) {
      "Hours" -> String.format(Locale.getDefault(), "%.2f hours", s / 3600.0)
      "Minutes" -> String.format(Locale.getDefault(), "%,d minutes", s / 60)
      "Seconds" -> String.format(Locale.getDefault(), "%,d seconds", s)
      else ->
          String.format(
              Locale.getDefault(),
              "%dd %02d:%02d:%02d",
              s / DAY,
              s / 3600 % 24,
              s / 60 % 60,
              s % 60,
          )
    }
  }
}

object SavingsCalculator {
  fun amount(daily: Double, seconds: Long): Double {
    require(daily.isFinite() && daily >= 0)
    return daily * (seconds.coerceAtLeast(0) / DAY.toDouble())
  }

  fun projections(daily: Double) = listOf(7, 30, 365, 1825).map { amount(daily, it * DAY) }
}

object MilestoneEngine {
  val ladder =
      listOf(1L, 6L, 12L).map { it * 3600 } +
          listOf(1, 2, 3, 7, 14, 21, 30, 60, 90, 120, 180, 270, 365, 548, 730, 1095, 1825, 3650)
              .map { it * DAY }

  fun next(seconds: Long) = ladder.firstOrNull { it > seconds }

  fun label(seconds: Long): String =
      when {
        seconds < DAY -> "${seconds / 3600}h"
        seconds % (365 * DAY) == 0L -> "${seconds / (365 * DAY)}y"
        else -> "${seconds / DAY}d"
      }
}

data class Craving(val at: Long, val triggers: String, val resisted: Boolean)

object TriggerAnalyticsEngine {
  fun top(logs: List<Craving>) =
      logs
          .flatMap { event ->
            event.triggers
                .split(',')
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter(String::isNotBlank)
                .distinct()
          }
          .groupingBy { it }
          .eachCount()
          .entries
          .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })

  fun hours(logs: List<Craving>, zone: ZoneId): List<Int> {
    val counts = IntArray(24)
    logs.forEach { counts[Instant.ofEpochSecond(it.at).atZone(zone).hour]++ }
    return counts.toList()
  }
}

object ReminderSchedule {
  fun next(now: Instant, time: LocalTime, zone: ZoneId): Instant {
    val date = now.atZone(zone).toLocalDate()
    val today = date.atTime(time).atZone(zone).toInstant()
    return if (today > now) today else date.plusDays(1).atTime(time).atZone(zone).toInstant()
  }
}
