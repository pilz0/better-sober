package foo.pilz.bettersober.data.room

import java.time.LocalDate

// Four-digit journal dates are representable in both Android calendars and alarm milliseconds.
private val journalSeconds = 0L..253_402_300_799L

fun Snapshot.validate() {
  require(version == 1)
  require(trackers.distinctBy { it.id }.size == trackers.size)
  require(streaks.distinctBy { it.id }.size == streaks.size)
  require(reasons.distinctBy { it.id }.size == reasons.size)
  require(photos.distinctBy { it.id }.size == photos.size)
  require(reviews.distinctBy { it.id }.size == reviews.size)
  require(pledges.distinctBy { it.id }.size == pledges.size)
  require(urges.distinctBy { it.id }.size == urges.size)
  require(goals.distinctBy { it.id }.size == goals.size)
  require(symptoms.distinctBy { it.id }.size == symptoms.size)
  require(answers.distinctBy { it.id }.size == answers.size)
  require(quotes.distinctBy { it.id }.size == quotes.size)
  require(reviews.distinctBy { it.tracker to it.date }.size == reviews.size)
  require(pledges.distinctBy { it.tracker to it.date }.size == pledges.size)
  require(photos.all { it.id.isNotBlank() && it.jpeg.length <= 1_800_000 })
  val parents = trackers.associateBy { it.id }
  val images = photos.map { it.id }.toSet()
  require(
      trackers.all {
        it.name.isNotBlank() &&
            it.since in journalSeconds &&
            it.first in 0..it.since &&
            listOf(it.money, it.minutes, it.calories, it.units).all { rate ->
              rate.isFinite() && rate >= 0
            }
      }
  )
  require(streaks.all { it.tracker in parents })
  require(reasons.all { it.tracker in parents })
  require(urges.all { it.tracker in parents })
  require(reviews.all { it.tracker in parents })
  require(pledges.all { it.tracker in parents })
  require(goals.all { it.tracker in parents })
  require(symptoms.all { it.tracker in parents })
  require(reasons.all { it.photo.isEmpty() || it.photo in images })
  require(reviews.all { it.difficulty in 1..5 && (it.photo.isEmpty() || it.photo in images) })
  (reviews.map { it.date } + pledges.map { it.date }).forEach { LocalDate.parse(it) }
  require(urges.all { it.at in journalSeconds && it.intensity in 1..10 && it.minutes >= 0 })
  require(
      goals.all { it.kind in setOf("Time", "Savings") && it.target.isFinite() && it.target > 0 }
  )
  streaks
      .groupBy { it.tracker }
      .forEach { (id, rows) ->
        val tracker = parents.getValue(id)
        var previous = tracker.first
        rows
            .sortedBy { it.start }
            .forEach {
              require(it.start >= previous && it.end in it.start..tracker.since)
              previous = it.end
            }
      }
}
