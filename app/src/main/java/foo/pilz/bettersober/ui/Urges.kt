package foo.pilz.bettersober.ui

import android.os.SystemClock
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import foo.pilz.bettersober.data.room.Urge
import kotlinx.coroutines.delay

@Composable
fun UrgeForm(j: Journal) {
  val t = j.tracker ?: return
  var intensity by rememberText("5")
  var duration by rememberText("1")
  var triggers by rememberText()
  var emotion by rememberText()
  var tactic by rememberText()
  var outcome by rememberText("Resisted")
  Heading("Log an urge")
  Choice("Intensity", intensity, (1..10).map(Int::toString)) { intensity = it }
  Field("Duration in minutes", duration, { duration = it })
  Field("Triggers (comma separated)", triggers, { triggers = it })
  Field("Emotion", emotion, { emotion = it })
  Field("Coping tactic", tactic, { tactic = it })
  Choice("Outcome", outcome, listOf("Resisted", "Slipped")) { outcome = it }
  Action("Save urge", (duration.toIntOrNull() ?: -1) >= 0) {
    j.change(done = { j.open("") }) {
      j.db
          .journal()
          .save(
              Urge(
                  tracker = t.id,
                  at = now(),
                  intensity = intensity.toInt(),
                  minutes = duration.toInt(),
                  triggers = triggers,
                  emotion = emotion,
                  tactic = tactic,
                  resisted = outcome == "Resisted",
              )
          )
    }
  }
}

@Composable
fun Toolkit(j: Journal) {
  val tools =
      listOf("Box breathing", "4-7-8 breathing", "Urge surfing", "Grounding", "Remember why")
  var tool by rememberText(tools.first())
  Heading("SOS toolkit")
  Choice("Practice", tool, tools) { tool = it }
  key(tool) {
    when (tool) {
      "Grounding" -> {
        val prompts =
            listOf(
                "5 things you see",
                "4 things you feel",
                "3 things you hear",
                "2 things you smell",
                "1 thing you taste",
            )
        var i by rememberSaveable { mutableIntStateOf(0) }
        Panel {
          Subhead(prompts.getOrElse(i) { "Grounding complete" })
          Action(if (i < 5) "Continue" else "Start again") { i = (i + 1) % 6 }
        }
      }
      "Remember why" -> {
        val reasons = j.journalData.reasonsFor(j.tracker?.id.orEmpty())
        var i by rememberSaveable { mutableIntStateOf(0) }
        Panel {
          val r = reasons.getOrNull(i)
          Text(r?.text ?: "Add a personal reason from Summary.")
          StoredPicture(j.db, r?.photo.orEmpty())
          if (reasons.size > 1) Action("Next reason") { i = (i + 1) % reasons.size }
        }
      }
      else -> Timer(tool)
    }
  }
  Action("Log this urge") { j.open("Urge log") }
}

@Composable
private fun Timer(mode: String) {
  val surfing = mode == "Urge surfing"
  var minutes by rememberText("10")
  var start by rememberSaveable { mutableLongStateOf(-1) }
  var elapsed by remember { mutableIntStateOf(0) }
  var complete by rememberSaveable { mutableStateOf(false) }
  val phases =
      remember(mode) {
        if (mode == "Box breathing") listOf("Inhale" to 4, "Hold" to 4, "Exhale" to 4, "Rest" to 4)
        else listOf("Inhale" to 4, "Hold" to 7, "Exhale" to 8)
      }
  val cycleSeconds = remember(phases) { phases.sumOf { it.second } }
  val visible = LocalJournalVisible.current
  val lifecycleOwner = LocalLifecycleOwner.current
  LaunchedEffect(start, visible, lifecycleOwner) {
    if (start >= 0 && visible) {
      lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        while (true) {
          val elapsedMs = (SystemClock.elapsedRealtime() - start).coerceAtLeast(0L)
          val currentElapsed = (elapsedMs / 1000L).toInt()
          elapsed = currentElapsed
          if (surfing && currentElapsed >= minutes.toInt() * 60) {
            start = -1
            complete = true
            break
          }
          val nextDelay = (1000L - (elapsedMs % 1000L)).coerceIn(50L, 1000L)
          delay(nextDelay)
        }
      }
    }
  }
  var offset = elapsed % cycleSeconds
  val phase = phases.first {
    if (offset < it.second) true
    else {
      offset -= it.second
      false
    }
  }
  val haptics = LocalHapticFeedback.current
  LaunchedEffect(phase.first, start) {
    if (!surfing && start >= 0) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
  }
  if (surfing) {
    if (start < 0) Choice("Minutes", minutes, listOf("10", "15")) { minutes = it }
    Text("Notice where you feel the urge. Observe how the sensation changes with each breath.")
    val remaining = (minutes.toInt() * 60 - elapsed).coerceAtLeast(0)
    Heading(
        if (complete) "Practice complete"
        else "%d:%02d".format(java.util.Locale.ROOT, remaining / 60, remaining % 60)
    )
  } else {
    Text("Follow at a comfortable pace. You can return to normal breathing at any time.")
    val large = start >= 0 && (phase.first == "Inhale" || phase.first == "Hold")
    val size by
        animateDpAsState(if (large) 156.dp else 92.dp, tween(phase.second * 1000), label = "Breath")
    Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
      Box(
          Modifier.size(size).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
          contentAlignment = Alignment.Center,
      ) {
        Text(if (start < 0) "Ready" else "${phase.first} · ${phase.second-offset}")
      }
    }
  }
  Action(if (start < 0) "Start practice" else "Stop practice") {
    if (start < 0) {
      complete = false
      elapsed = 0
      start = SystemClock.elapsedRealtime()
    } else {
      start = -1
      elapsed = 0
    }
  }
}
