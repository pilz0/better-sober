package foo.pilz.bettersober.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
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

private class DailyUrgeLookup(
    val daily: Map<String, List<Urge>>,
    val slippedDates: Set<String>,
)

private fun buildDailyUrgeLookup(urges: List<Urge>, zone: ZoneId): DailyUrgeLookup {
  if (urges.isEmpty()) return DailyUrgeLookup(emptyMap(), emptySet())
  val daily = HashMap<String, MutableList<Urge>>()
  val slipped = HashSet<String>()
  for (urge in urges) {
    val date = Instant.ofEpochSecond(urge.at).atZone(zone).toLocalDate().toString()
    daily.getOrPut(date) { ArrayList() }.add(urge)
    if (!urge.resisted) slipped.add(date)
  }
  return DailyUrgeLookup(daily, slipped)
}

@Composable
fun CalendarTab(j: Journal) {
  val t = j.tracker ?: return
  val zone = ZoneId.systemDefault()
  val current = YearMonth.now(zone)
  val start =
      remember(t.first, current, zone) {
        minOf(YearMonth.from(Instant.ofEpochSecond(t.first).atZone(zone)), current.minusYears(1))
      }
  val calendar =
      rememberCalendarState(
          startMonth = start,
          endMonth = current,
          firstVisibleMonth = current,
          firstDayOfWeek = DayOfWeek.MONDAY,
      )
  val month = calendar.firstVisibleMonth.yearMonth
  var selected by rememberText(LocalDate.now().toString())
  val reviews = j.journalData.reviewsFor(t.id)
  val reviewsByDate = j.journalData.reviewsByDateFor(t.id)
  val pledgeDates = j.journalData.pledgeDatesFor(t.id)
  val urges = j.journalData.urgesFor(t.id)
  val urgeLookup = remember(urges, zone) { buildDailyUrgeLookup(urges, zone) }
  val streaks = j.journalData.streaksFor(t.id)
  val streakRanges =
      remember(streaks, zone) {
        streaks
            .sortedByDescending { it.start }
            .map {
              it.id to
                  "${Instant.ofEpochSecond(it.start).atZone(zone).toLocalDate()} — " +
                      "${Instant.ofEpochSecond(it.end).atZone(zone).toLocalDate()}"
            }
      }
  var editing by remember { mutableStateOf(false) }

  ScreenLazyColumn {
    item(key = "heading") { Heading("Calendar") }
    item(key = "month_header") { MonthHeader(calendar, month, start, current) }
    item(key = "calendar_grid") {
      CalendarGrid(calendar, selected, urgeLookup, reviewsByDate, pledgeDates) { date ->
        selected = date
        editing = false
      }
    }
    item(key = "selected_day") {
      SelectedDayPanel(
          j = j,
          selected = selected,
          pledgeDates = pledgeDates,
          reviewsByDate = reviewsByDate,
          dailyUrges = urgeLookup.daily,
          editing = editing,
          onToggleEditing = { editing = !editing },
      )
    }
    item(key = "patterns") { Patterns(urges, reviews, zone) }
    item(key = "projections") { Projections(t) }
    item(key = "streak_summary") { StreakHistorySummary(j, t) }
    items(streakRanges, key = { it.first }) { (_, rangeText) ->
      Text(rangeText, Modifier.padding(horizontal = 18.dp))
    }
  }
}

@Composable
private fun CalendarGrid(
    calendar: CalendarState,
    selected: String,
    urgeLookup: DailyUrgeLookup,
    reviewsByDate: Map<String, Review>,
    pledgeDates: Set<String>,
    onSelect: (String) -> Unit,
) {
  HorizontalCalendar(
      state = calendar,
      dayContent = { day ->
        val date = day.date.toString()
        val background =
            when {
              selected == date -> MaterialTheme.colorScheme.primaryContainer
              date in urgeLookup.slippedDates -> MaterialTheme.colorScheme.errorContainer
              date in reviewsByDate || date in pledgeDates || date in urgeLookup.daily ->
                  MaterialTheme.colorScheme.tertiaryContainer
              else -> MaterialTheme.colorScheme.surface
            }
        Box(
            Modifier.aspectRatio(1f).background(background).clickable { onSelect(date) },
            contentAlignment = Alignment.Center,
        ) {
          Text(day.date.dayOfMonth.toString())
        }
      },
  )
}

@Composable
private fun SelectedDayPanel(
    j: Journal,
    selected: String,
    pledgeDates: Set<String>,
    reviewsByDate: Map<String, Review>,
    dailyUrges: Map<String, List<Urge>>,
    editing: Boolean,
    onToggleEditing: () -> Unit,
) {
  val selectedDate = remember(selected) { LocalDate.parse(selected) }
  Panel {
    Subhead(selected)
    if (selected in pledgeDates) Text("Morning pledge recorded")
    val review = reviewsByDate[selected]
    if (review != null)
        Text("Review · ${review.mood} · difficulty ${review.difficulty}\n${review.notes}")
    dailyUrges[selected].orEmpty().forEach {
      Text(
          "Urge · ${it.intensity}/10 · ${if (it.resisted) "resisted" else "slipped"} · ${it.triggers}"
      )
    }
    Action(
        if (review == null) "Add review" else "Edit review",
        selectedDate <= LocalDate.now(),
        onToggleEditing,
    )
    if (editing) key(selected) { CheckIn(j, "Review", selectedDate, onToggleEditing) }
  }
}

@Composable
private fun Patterns(urges: List<Urge>, reviews: List<Review>, zone: ZoneId) {
  val logs = remember(urges) { urges.map { Craving(it.at, it.triggers, it.resisted) } }
  val topTriggersText =
      remember(logs) {
        TriggerAnalyticsEngine.top(logs)
            .take(5)
            .joinToString("  ·  ") { "${it.key} (${it.value})" }
            .ifEmpty { "No triggers recorded" }
      }
  val resistedCount = remember(urges) { urges.count { it.resisted } }
  val hourRows = remember(logs, zone) { TriggerAnalyticsEngine.hours(logs, zone).chunked(6) }
  val maxHours =
      remember(hourRows) {
        var max = 1
        for (row in hourRows) {
          for (count in row) {
            if (count > max) max = count
          }
        }
        max
      }
  val recentReviews = remember(reviews) { reviews.sortedByDescending { it.date }.take(7) }

  Panel {
    Subhead("Patterns")
    Text("Top triggers")
    Text(topTriggersText)
    Text("Urges resisted · $resistedCount of ${urges.size}")
    LinearProgressIndicator(
        progress = { resistedCount.toFloat() / urges.size.coerceAtLeast(1) },
        modifier = Modifier.fillMaxWidth(),
    )
    Text("Hourly craving heatmap · local time")
    hourRows.forEachIndexed { block, counts ->
      Row {
        counts.forEachIndexed { index, count ->
          Text(
              "${block * 6 + index}h\n$count",
              Modifier.weight(1f)
                  .background(
                      MaterialTheme.colorScheme.primary.copy(alpha = .08f + .36f * count / maxHours)
                  )
                  .padding(3.dp),
          )
        }
      }
    }
    Subhead("Mood and difficulty")
    recentReviews.forEach {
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
private fun StreakHistorySummary(j: Journal, t: Tracker) {
  Panel {
    Subhead("Streak history")
    val h = j.history(t, now())
    Text("Longest · ${StreakCalculator.clock(h.longest, "Days")}")
    Text("Average · ${StreakCalculator.clock(h.average.toLong(), "Days")}")
    Text("Total · ${StreakCalculator.clock(h.total, "Days")}   ·   ${number(h.percent)}% sober")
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
  val locale = LocalConfiguration.current.locales[0]
  val formatter = remember(locale) { DateTimeFormatter.ofPattern("MMMM yyyy", locale) }
  Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Action("‹", month > start) {
      scope.launch { calendar.animateScrollToMonth(month.minusMonths(1)) }
    }
    Subhead(month.format(formatter))
    Action("›", month < current) {
      scope.launch { calendar.animateScrollToMonth(month.plusMonths(1)) }
    }
  }
  Row(Modifier.fillMaxWidth()) {
    listOf("M", "T", "W", "T", "F", "S", "S").forEach { Text(it, Modifier.weight(1f)) }
  }
}
