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

data class ClosedStreakSummary(val count: Int = 0, val total: Long = 0L, val longest: Long = 0L)

object StreakCalculator {
  fun summarizeClosed(closed: List<Window>): ClosedStreakSummary {
    var total = 0L
    var longest = 0L
    for (window in closed) {
      val duration = window.seconds
      total += duration
      if (duration > longest) longest = duration
    }
    return ClosedStreakSummary(count = closed.size, total = total, longest = longest)
  }

  fun history(first: Long, since: Long, now: Long, closed: ClosedStreakSummary): History {
    val current = Window(since, now).seconds
    val total = closed.total + current
    val longest = maxOf(closed.longest, current)
    val average = total.toDouble() / (closed.count + 1)
    val elapsed = (now - first).coerceAtLeast(1)
    return History(
        current,
        longest,
        average,
        total,
        (100.0 * total / elapsed).coerceIn(0.0, 100.0),
    )
  }

  fun history(first: Long, since: Long, now: Long, closed: List<Window>): History =
      history(first, since, now, summarizeClosed(closed))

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
  fun top(logs: List<Craving>): List<Map.Entry<String, Int>> {
    if (logs.isEmpty()) return emptyList()
    val counts = HashMap<String, Int>()
    val seenInEvent = HashSet<String>()
    for (event in logs) {
      seenInEvent.clear()
      accumulateUniqueTriggers(event.triggers, seenInEvent, counts)
    }
    return counts.entries.sortedWith(
        compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }
    )
  }

  private fun accumulateUniqueTriggers(
      raw: String,
      seenInEvent: HashSet<String>,
      counts: HashMap<String, Int>,
  ) {
    val length = raw.length
    var segmentStart = 0
    for (i in 0..length) {
      if (i == length || raw[i] == ',') {
        var start = segmentStart
        var end = i
        while (start < end && raw[start].isWhitespace()) start++
        while (end > start && raw[end - 1].isWhitespace()) end--
        if (start < end) {
          val token = raw.substring(start, end).lowercase(Locale.ROOT)
          if (seenInEvent.add(token)) {
            counts[token] = (counts[token] ?: 0) + 1
          }
        }
        segmentStart = i + 1
      }
    }
  }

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
