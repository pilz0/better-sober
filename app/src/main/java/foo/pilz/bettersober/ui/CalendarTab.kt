package foo.pilz.bettersober.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.kizitonwose.calendar.compose.CalendarState
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.compose.rememberCalendarState
import foo.pilz.bettersober.data.room.Review
import foo.pilz.bettersober.data.room.Tracker
import foo.pilz.bettersober.data.room.Urge
import foo.pilz.bettersober.domain.Craving
import foo.pilz.bettersober.domain.SavingsCalculator
import foo.pilz.bettersober.domain.StreakCalculator
import foo.pilz.bettersober.domain.TriggerAnalyticsEngine
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable
fun CalendarTab(j: Journal) {
  val t = j.tracker ?: return
  val zone = ZoneId.systemDefault()
  val current = YearMonth.now(zone)
  val start =
      minOf(YearMonth.from(Instant.ofEpochSecond(t.first).atZone(zone)), current.minusYears(1))
  val calendar =
      rememberCalendarState(
          startMonth = start,
          endMonth = current,
          firstVisibleMonth = current,
          firstDayOfWeek = DayOfWeek.MONDAY,
      )
  val month = calendar.firstVisibleMonth.yearMonth
  var selected by rememberText(LocalDate.now().toString())
  val reviews = j.data.reviews.filter { it.tracker == t.id }
  val pledges = j.data.pledges.filter { it.tracker == t.id }
  val urges = j.data.urges.filter { it.tracker == t.id }
  val daily = urges.groupBy { Instant.ofEpochSecond(it.at).atZone(zone).toLocalDate().toString() }
  var editing by remember { mutableStateOf(false) }
  Heading("Calendar")
  MonthHeader(calendar, month, start, current)
  HorizontalCalendar(
      state = calendar,
      dayContent = { day ->
        val date = day.date.toString()
        val background =
            when {
              selected == date -> MaterialTheme.colorScheme.primaryContainer
              daily[date]?.any { !it.resisted } == true -> MaterialTheme.colorScheme.errorContainer
              reviews.any { it.date == date } || pledges.any { it.date == date } || date in daily ->
                  MaterialTheme.colorScheme.tertiaryContainer
              else -> MaterialTheme.colorScheme.surface
            }
        Box(
            Modifier.aspectRatio(1f).background(background).clickable {
              selected = date
              editing = false
            },
            contentAlignment = Alignment.Center,
        ) {
          Text(day.date.dayOfMonth.toString())
        }
      },
  )
  Panel {
    Subhead(selected)
    if (pledges.any { it.date == selected }) Text("Morning pledge recorded")
    val review = reviews.find { it.date == selected }
    if (review != null)
        Text("Review · ${review.mood} · difficulty ${review.difficulty}\n${review.notes}")
    daily[selected].orEmpty().forEach {
      Text(
          "Urge · ${it.intensity}/10 · ${if (it.resisted) "resisted" else "slipped"} · ${it.triggers}"
      )
    }
    Action(
        if (review == null) "Add review" else "Edit review",
        LocalDate.parse(selected) <= LocalDate.now(),
    ) {
      editing = !editing
    }
    if (editing)
        key(selected) { CheckIn(j, "Review", LocalDate.parse(selected)) { editing = false } }
  }
  Patterns(urges, reviews, zone)
  Projections(t)
  StreakHistory(j, t, zone)
}

@Composable
private fun Patterns(urges: List<Urge>, reviews: List<Review>, zone: ZoneId) {
  val logs = urges.map { Craving(it.at, it.triggers, it.resisted) }
  Panel {
    Subhead("Patterns")
    Text("Top triggers")
    val triggers = TriggerAnalyticsEngine.top(logs)
    Text(
        triggers
            .take(5)
            .joinToString("  ·  ") { "${it.key} (${it.value})" }
            .ifEmpty { "No triggers recorded" }
    )
    Text("Urges resisted · ${urges.count { it.resisted }} of ${urges.size}")
    LinearProgressIndicator(
        progress = { urges.count { it.resisted }.toFloat() / urges.size.coerceAtLeast(1) },
        modifier = Modifier.fillMaxWidth(),
    )
    Text("Hourly craving heatmap · local time")
    val hours = TriggerAnalyticsEngine.hours(logs, zone)
    val max = hours.max().coerceAtLeast(1)
    hours.chunked(6).forEachIndexed { block, counts ->
      Row {
        counts.forEachIndexed { index, count ->
          Text(
              "${block*6+index}h\n$count",
              Modifier.weight(1f)
                  .background(
                      MaterialTheme.colorScheme.primary.copy(alpha = .08f + .36f * count / max)
                  )
                  .padding(3.dp),
          )
        }
      }
    }
    Subhead("Mood and difficulty")
    reviews
        .sortedByDescending { it.date }
        .take(7)
        .forEach {
          Text("${it.date} · ${it.mood} · ${it.difficulty}/5")
          LinearProgressIndicator(
              progress = { it.difficulty / 5f },
              modifier = Modifier.fillMaxWidth(),
          )
        }
  }
}

@Composable
private fun Projections(t: Tracker) {
  Panel {
    Subhead("Projected savings")
    val periods = listOf("1 week", "1 month", "1 year", "5 years")
    listOf("Money" to t.money, "Minutes" to t.minutes, "Calories" to t.calories, t.unit to t.units)
        .forEach { (label, rate) ->
          Text(label)
          Text(
              periods.zip(SavingsCalculator.projections(rate)).joinToString("   ") { (p, n) ->
                "$p · ${number(n)}"
              }
          )
        }
  }
}

@Composable
private fun StreakHistory(j: Journal, t: Tracker, zone: ZoneId) {
  Panel {
    Subhead("Streak history")
    val h = j.history(t, now())
    Text("Longest · ${StreakCalculator.clock(h.longest, "Days")}")
    Text("Average · ${StreakCalculator.clock(h.average.toLong(), "Days")}")
    Text("Total · ${StreakCalculator.clock(h.total, "Days")}   ·   ${number(h.percent)}% sober")
    j.data.streaks
        .filter { it.tracker == t.id }
        .sortedByDescending { it.start }
        .forEach {
          Text(
              "${Instant.ofEpochSecond(it.start).atZone(zone).toLocalDate()} — ${Instant.ofEpochSecond(it.end).atZone(zone).toLocalDate()}"
          )
        }
  }
}

@Composable
private fun MonthHeader(
    calendar: CalendarState,
    month: YearMonth,
    start: YearMonth,
    current: YearMonth,
) {
  val scope = rememberCoroutineScope()
  Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Action("‹", month > start) {
      scope.launch { calendar.animateScrollToMonth(month.minusMonths(1)) }
    }
    Subhead(
        month.format(
            DateTimeFormatter.ofPattern("MMMM yyyy", LocalConfiguration.current.locales[0])
        )
    )
    Action("›", month < current) {
      scope.launch { calendar.animateScrollToMonth(month.plusMonths(1)) }
    }
  }
  Row(Modifier.fillMaxWidth()) {
    listOf("M", "T", "W", "T", "F", "S", "S").forEach { Text(it, Modifier.weight(1f)) }
  }
}
