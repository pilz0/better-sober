package foo.pilz.bettersober.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.room.withTransaction
import foo.pilz.bettersober.data.UserPreferences
import foo.pilz.bettersober.data.room.Photo
import foo.pilz.bettersober.data.room.Pledge
import foo.pilz.bettersober.data.room.Reason
import foo.pilz.bettersober.data.room.Review
import foo.pilz.bettersober.data.room.Tracker
import foo.pilz.bettersober.domain.MilestoneEngine
import foo.pilz.bettersober.domain.SavingsCalculator
import foo.pilz.bettersober.domain.StreakCalculator
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.delay

private fun timestamp(value: String) =
    runCatching { LocalDateTime.parse(value).atZone(ZoneId.systemDefault()).toEpochSecond() }
        .getOrNull()

@Composable
fun Onboard(j: Journal) {
  var step by rememberSaveable { mutableIntStateOf(0) }
  var name by rememberText()
  var category by rememberText("Other habits")
  var start by rememberText(LocalDateTime.now().withSecond(0).withNano(0).toString())
  var reason by rememberText()
  var money by rememberText("0")
  var minutes by rememberText("0")
  var calories by rememberText("0")
  var units by rememberText("0")
  var unit by rememberText("units")
  OnboardingHeader(step)
  when (step) {
    0 -> TrackerIdentity(j, name, category, { name = it }, { category = it })
    1 -> {
      Text("Enter your local start date and time, for example 2026-11-30T09:30.")
      Field("Start", start, { start = it })
    }
    2 -> {
      Text("Use your usual daily amounts.")
      Field("Money per day", money, { money = it })
      Field("Minutes per day", minutes, { minutes = it })
      Field("Calories per day", calories, { calories = it })
      Field("Custom quantity per day", units, { units = it })
      Field("Custom unit name", unit, { unit = it })
    }
    else -> Field("A reason to come back to (optional)", reason, { reason = it })
  }
  val rates = listOf(money, minutes, calories, units).map { it.toDoubleOrNull() }
  val at = timestamp(start)
  val valid =
      when (step) {
        0 -> name.isNotBlank()
        1 -> at != null && at in 0..now()
        2 -> rates.all { it != null && it.isFinite() && it >= 0 } && unit.isNotBlank()
        else -> true
      }
  var busy by remember { mutableStateOf(false) }
  Button(
      onClick = {
        if (step < 3) step++
        else {
          busy = true
          j.change(done = { j.open("") }) {
            try {
              val time = requireNotNull(at)
              val t =
                  Tracker(
                      name = name.trim(),
                      category = category,
                      first = time,
                      since = time,
                      money = money.toDouble(),
                      minutes = minutes.toDouble(),
                      calories = calories.toDouble(),
                      units = units.toDouble(),
                      unit = unit,
                  )
              j.db.withTransaction {
                j.db.trackers().save(t)
                if (reason.isNotBlank())
                    j.db.trackers().save(Reason(tracker = t.id, text = reason.trim()))
              }
              UserPreferences.set(j.context, "selected", t.id)
              j.trackerChanged()
            } finally {
              busy = false
            }
          }
        }
      },
      enabled = valid && !busy,
  ) {
    Text(if (step == 3) "Create tracker" else "Continue")
  }
  if (step == 0 && j.data.trackers.isEmpty())
      Action("Restore existing journal") { j.open("Restore backup") }
  if (step > 0) Action("Previous step") { step-- }
}

@Composable
fun Dashboard(j: Journal) {
  ScreenLazyColumn(back = { j.open("") }) {
    item(key = "heading") { Heading("All trackers") }
    items(j.data.trackers, key = { it.id }) { t ->
      Panel {
        Subhead(t.name)
        Text(StreakCalculator.clock(now() - t.since, "Days"))
        Action("View tracker") {
          j.change(done = { j.open("") }) { UserPreferences.set(j.context, "selected", t.id) }
        }
      }
    }
    item(key = "new_tracker") { Action("New tracker") { j.open("New tracker") } }
  }
}

@Composable
private fun rememberSummaryClock(): State<Long> {
  val clock = remember { mutableLongStateOf(now()) }
  val visible = LocalJournalVisible.current
  val lifecycleOwner = LocalLifecycleOwner.current
  LaunchedEffect(visible, lifecycleOwner) {
    if (visible) {
      lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        while (true) {
          clock.longValue = now()
          val millisInSecond = System.currentTimeMillis() % 1000L
          delay((1000L - millisInSecond).coerceIn(50L, 1000L))
        }
      }
    }
  }
  return clock
}

@Composable
fun Summary(j: Journal) {
  val t = j.tracker ?: return
  val clock = rememberSummaryClock()
  var switcher by remember { mutableStateOf(false) }
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Box {
      Action(t.name + "  ▾") { switcher = true }
      if (LocalJournalVisible.current)
          DropdownMenu(switcher, { switcher = false }) {
            j.data.trackers.forEach {
              DropdownMenuItem(
                  text = { Text(it.name) },
                  onClick = {
                    j.setting("selected", it.id)
                    switcher = false
                  },
              )
            }
          }
    }
    Action("All trackers") { j.open("All trackers") }
  }
  StreakPanel(j, t, clock)
  Button(onClick = { j.open("SOS") }) { Text("SOS · Work through an urge") }
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Action("Morning pledge") { j.open("Pledge") }
    Action("Evening review") { j.open("Review") }
  }
  Action("Log an urge") { j.open("Urge log") }
  SavingsPanel(j, t, clock)
  ReasonsPanel(j, t)
  Action("Reset streak") { j.open("Reset") }
}

@Composable
private fun StreakPanel(j: Journal, t: Tracker, clock: State<Long>) {
  val current = (clock.value - t.since).coerceAtLeast(0)
  Panel {
    Text("Current streak", style = MaterialTheme.typography.labelLarge)
    Heading(StreakCalculator.clock(current, j.prefs["clock"].orEmpty()))
    val next = MilestoneEngine.next(current)
    if (next != null) {
      LinearProgressIndicator(
          progress = { current.toFloat() / next },
          modifier = Modifier.fillMaxWidth(),
      )
      Text("Next milestone · " + MilestoneEngine.label(next))
    }
    Choice("Display", j.prefs["clock"] ?: "Days", listOf("Days", "Hours", "Minutes", "Seconds")) {
      j.setting("clock", it)
    }
  }
}

@Composable
private fun SavingsPanel(j: Journal, t: Tracker, clock: State<Long>) {
  val history = j.history(t, clock.value)
  Panel {
    Subhead("Savings")
    Text("Current streak   /   Lifetime")
    listOf("Money" to t.money, "Minutes" to t.minutes, "Calories" to t.calories, t.unit to t.units)
        .forEach { (label, rate) ->
          val current = number(SavingsCalculator.amount(rate, history.current))
          val total = number(SavingsCalculator.amount(rate, history.total))
          Text("$label   $current  /  $total")
        }
  }
}

@Composable
private fun ReasonsPanel(j: Journal, t: Tracker) {
  Panel {
    Subhead("Remember why")
    j.journalData.reasonsFor(t.id).forEach { r ->
      key(r.id) {
        Text(r.text)
        StoredPicture(j.db, r.photo)
      }
    }
    Action("Add a reason") { j.open("Reason") }
  }
}

@Composable
fun AddReason(j: Journal) {
  val t = j.tracker ?: return
  var text by rememberText()
  var photo by remember { mutableStateOf<Photo?>(null) }
  Heading("Remember why")
  Field("Personal reason", text, { text = it })
  PhotoField(j, photo) { photo = it }
  Action("Save reason", text.isNotBlank() || photo != null) {
    j.change(done = { j.open("") }) {
      j.db.withTransaction {
        photo?.let { j.db.journal().save(it) }
        j.db.trackers().save(Reason(tracker = t.id, text = text, photo = photo?.id.orEmpty()))
      }
    }
  }
}

@Composable
fun Reset(j: Journal) {
  val t = j.tracker ?: return
  val local = LocalDateTime.now().withNano(0).toString()
  var end by rememberText(local)
  var restart by rememberText(local)
  Heading("Start a new streak")
  Text(
      "Your previous streak, savings and check-ins stay in your history. Adjust the times to record any gap."
  )
  Field("Previous streak ended", end, { end = it })
  Field("New streak started", restart, { restart = it })
  val a = timestamp(end)
  val b = timestamp(restart)
  Action("Confirm reset", a != null && b != null && a in t.since..b && b <= now()) {
    j.change(done = { j.open("") }) {
      j.db.reset(t.id, requireNotNull(a), requireNotNull(b))
      j.trackerChanged()
    }
  }
}

@Composable
fun CheckIn(j: Journal, type: String, day: LocalDate, onSaved: () -> Unit = { j.open("") }) {
  val t = j.tracker ?: return
  val date = day.toString()
  val id = "${t.id}/$date"
  if (type == "Pledge") {
    val taken = j.journalData.hasPledge(t.id, date)
    Heading("Morning pledge")
    Text(date)
    Text(if (taken) "You made your pledge for today." else "For today, I choose to keep going.")
    Action("Make my pledge", !taken) { j.change { j.db.journal().save(Pledge(id, t.id, date)) } }
  } else {
    val review = j.journalData.reviewOn(t.id, date)
    var difficulty by rememberText(review?.difficulty?.toString() ?: "3")
    var mood by rememberText(review?.mood ?: "Steady")
    var triggers by rememberText(review?.triggers.orEmpty())
    var activities by rememberText(review?.activities.orEmpty())
    var notes by rememberText(review?.notes.orEmpty())
    var photoId by rememberSaveable(review?.id) { mutableStateOf(review?.photo.orEmpty()) }
    var pendingPhoto by remember(review?.id) { mutableStateOf<Photo?>(null) }
    Heading("Evening review")
    Text(date)
    Choice("Difficulty", difficulty, (1..5).map(Int::toString)) { difficulty = it }
    Choice("Mood", mood, listOf("Low", "Uneasy", "Steady", "Good", "Bright")) { mood = it }
    Field("Triggers", triggers, { triggers = it })
    Field("Activities", activities, { activities = it })
    Field("Notes", notes, { notes = it })
    StoredPhotoField(j, photoId, pendingPhoto) { picked ->
      pendingPhoto = picked
      photoId = picked?.id.orEmpty()
    }
    Action("Save review") {
      j.change(
          done = {
            j.message("Review saved")
            onSaved()
          }
      ) {
        j.db.saveReviewPreservingPhoto(
            Review(
                review?.id ?: id,
                t.id,
                date,
                difficulty.toInt(),
                mood,
                triggers,
                activities,
                notes,
                photoId,
            ),
            pendingPhoto,
        )
      }
    }
  }
}

@Composable
private fun OnboardingHeader(step: Int) {
  Text("New tracker  ·  ${step + 1} of 4", style = MaterialTheme.typography.labelLarge)
  Heading(
      listOf(
          "What are you tracking?",
          "When did you start?",
          "What will you save?",
          "Remember why",
      )[step]
  )
}

@Composable
private fun TrackerIdentity(
    j: Journal,
    name: String,
    category: String,
    setName: (String) -> Unit,
    setCategory: (String) -> Unit,
) {
  Choice("Preset", name.ifBlank { "Choose" }, j.library.presetNames) { value ->
    setName(if (value == "Custom habit") "" else value)
    setCategory(j.library.presetCategoryByName.getValue(value))
  }
  Field("Tracker name", name, setName)
  Choice("Category", category, j.library.timelineCategories, setCategory)
}
