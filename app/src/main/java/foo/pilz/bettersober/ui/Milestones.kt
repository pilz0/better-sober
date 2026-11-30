package foo.pilz.bettersober.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import foo.pilz.bettersober.data.room.Goal
import foo.pilz.bettersober.data.room.Symptom
import foo.pilz.bettersober.domain.DAY
import foo.pilz.bettersober.domain.MilestoneEngine
import foo.pilz.bettersober.domain.SavingsCalculator

@Composable
fun Milestones(j: Journal) {
  val t = j.tracker ?: return
  val age = (now() - t.since).coerceAtLeast(0)
  var section by rememberText("Ladder")
  Heading("Milestones")
  Choice("View", section, listOf("Ladder", "Custom goals", "Withdrawal guide")) { section = it }
  val saved = j.data.goals.filter { it.tracker == t.id }
  if (section == "Withdrawal guide") {
    Text(
        "These check-ins are general information. Symptoms and timing vary. " +
            "Alcohol or sedative withdrawal can be life-threatening. " +
            "Seek urgent medical care for seizures, confusion or hallucinations."
    )
    val phases = j.library.timelines.firstOrNull { it.category == t.category }?.phases.orEmpty()
    val current = phases.indexOfLast { age / DAY >= it.day }
    phases.forEachIndexed { i, phase ->
      Panel {
        Subhead(phase.title + if (i == current) " · Current check-in" else "")
        Text(phase.guide)
        phase.symptoms.forEach { name ->
          val id = "${t.id}/$i/$name"
          val checked = j.data.symptoms.any { it.id == id && it.checked }
          Action((if (checked) "✓ " else "□ ") + name) {
            j.change { j.db.milestones().save(Symptom(id, t.id, i, name, !checked)) }
          }
        }
      }
    }
  } else {
    val goals =
        if (section == "Ladder")
            MilestoneEngine.ladder.map { seconds ->
              val id = "${t.id}/ladder/$seconds"
              saved.find { it.id == id }
                  ?: Goal(id, t.id, "Time", seconds.toDouble(), MilestoneEngine.label(seconds))
            }
        else saved.filterNot { it.id.startsWith("${t.id}/ladder/") }
    if (section == "Custom goals") NewGoal(j)
    goals.forEach { goal ->
      key(goal.id) {
        val reached =
            (if (goal.kind == "Time") age.toDouble() else SavingsCalculator.amount(t.money, age)) >=
                goal.target
        var expanded by remember { mutableStateOf(false) }
        Panel {
          Subhead((if (reached) "✓ " else "") + goal.label)
          Text(if (reached) "Reached" else "Ahead")
          Action(if (expanded) "Close reflection" else "Stage guide & reflection") {
            expanded = !expanded
          }
          if (expanded) {
            Text(
                when {
                  goal.kind == "Savings" ->
                      "Choose something meaningful you could do with what you have saved."
                  goal.target < DAY * 7 ->
                      "Name one small choice that helped you get through today."
                  goal.target < DAY * 90 -> "Which routines have become easier to return to?"
                  else -> "Look back at a difficult moment and what supported you through it."
                }
            )
            var note by rememberText(goal.note)
            Field("Reflection", note, { note = it })
            Action("Save reflection") {
              j.change(done = { expanded = false }) {
                j.db.milestones().save(goal.copy(note = note))
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun NewGoal(j: Journal) {
  val t = j.tracker ?: return
  var label by rememberText()
  var target by rememberText()
  var kind by rememberText("Time")
  Panel {
    Field("Goal name", label, { label = it })
    Choice("Measure", kind, listOf("Time", "Savings")) { kind = it }
    Field(if (kind == "Time") "Days" else "Amount saved", target, { target = it })
    val value = target.toDoubleOrNull()?.times(if (kind == "Time") DAY.toDouble() else 1.0)
    Action("Add goal", label.isNotBlank() && value != null && value.isFinite() && value > 0) {
      j.change(
          done = {
            label = ""
            target = ""
          }
      ) {
        j.db
            .milestones()
            .save(
                Goal(
                    tracker = t.id,
                    kind = kind,
                    target = requireNotNull(value),
                    label = label,
                )
            )
      }
    }
  }
}
