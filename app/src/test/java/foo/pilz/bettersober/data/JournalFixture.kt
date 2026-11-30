package foo.pilz.bettersober.data

import foo.pilz.bettersober.data.room.Answer
import foo.pilz.bettersober.data.room.Goal
import foo.pilz.bettersober.data.room.Photo
import foo.pilz.bettersober.data.room.Pledge
import foo.pilz.bettersober.data.room.Quote
import foo.pilz.bettersober.data.room.Reason
import foo.pilz.bettersober.data.room.Review
import foo.pilz.bettersober.data.room.Snapshot
import foo.pilz.bettersober.data.room.Streak
import foo.pilz.bettersober.data.room.Symptom
import foo.pilz.bettersober.data.room.Tracker
import foo.pilz.bettersober.data.room.Urge

internal fun journalFixture(): Snapshot {
  val t = Tracker("parent", "Coffee", "Stimulants", 0, 20, 3.0)
  return Snapshot(
      trackers = listOf(t),
      streaks = listOf(Streak("s", t.id, 0, 10)),
      photos = listOf(Photo("photo", "aGVsbG8=")),
      reasons = listOf(Reason("r", t.id, "Health", "photo")),
      reviews =
          listOf(
              Review("day", t.id, "2026-01-01", 3, "Okay", "work", "walk", "new\nline", "photo")
          ),
      pledges = listOf(Pledge("p", t.id, "2026-01-01")),
      urges = listOf(Urge("u", t.id, 22, 4, 6, "work", "tired", "walk", true)),
      goals = listOf(Goal("g", t.id, "Savings", 12.0, "Lunch", "good")),
      symptoms = listOf(Symptom("m", t.id, 0, "Tension", true)),
      answers = listOf(Answer("a", "ABC", "Plan")),
      quotes = listOf(Quote("q", "Breathe", true, true)),
  )
}
